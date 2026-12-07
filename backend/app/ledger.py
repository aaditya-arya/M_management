"""Transactional accounting operations. Call inside one Session.begin() unit of work."""
import hashlib
import json
from datetime import date
from decimal import Decimal, ROUND_HALF_UP
from fastapi import HTTPException
from sqlalchemy import select, func, update
from .models import (Application, AuditLog, Investment, Journal, LedgerAccount, LedgerEntry,
                     Participant, IPO, ProfitAgreement, ProfitAllocation, Settlement, Trade, now, uid)
from .schemas import CapitalInput


def fail(message, code=422):
    raise HTTPException(code, message)


def paise(value, positive=False):
    amount = Decimal(str(value))
    if not amount.is_finite() or amount < 0 or amount > Decimal('999999999.99'):
        fail('Amount must be finite, nonnegative and below INR 1 billion')
    scaled = amount * 100
    if scaled != scaled.to_integral_value():
        fail('Amounts support at most two decimal places')
    result = int(scaled)
    if positive and result <= 0:
        fail('Amount must be greater than zero')
    return result


def money(value):
    return f'{Decimal(value) / 100:.2f}'


def rounded(value):
    return int(value.quantize(Decimal('1'), rounding=ROUND_HALF_UP))


def get(db, model, ident, lock=False):
    query = select(model).where(model.id == ident)
    if lock:
        query = query.with_for_update()
    obj = db.scalar(query)
    if not obj:
        fail(f'{model.__name__} not found', 404)
    return obj


def audit(db, user, action, entity, detail):
    db.add(AuditLog(user_id=user.id, action=action, entity_id=entity,
                    detail=json.dumps(detail, default=str, ensure_ascii=False)))


def lock_ledger(db, key):
    # Serializes financial writes in PostgreSQL and SQLite. No read-modify-write races.
    db.execute(update(LedgerAccount).where(LedgerAccount.code == 'bank').values(
        lock_version=LedgerAccount.lock_version + 1))
    if db.scalar(select(Journal).where(Journal.idempotency_key == key)):
        fail('This transaction has already been recorded. Refresh before retrying.', 409)


def balance(db, code, participant_id=None, application_id=None):
    q = select(func.coalesce(func.sum(LedgerEntry.signed_paise), 0)).join(Journal).where(LedgerEntry.account_code == code)
    if participant_id:
        q = q.where(Journal.participant_id == participant_id)
    if application_id:
        q = q.where(Journal.application_id == application_id)
    return int(db.scalar(q) or 0)


def journal(db, user, data, kind, lines, participant_id=None, application_id=None, reversal_of=None, source_type=None, source_record_id=None):
    lines = {account: value for account, value in lines.items() if value}
    if sum(lines.values()) != 0 or len(lines) < 2:
        raise ValueError('Journal must have at least two nonzero lines and balance exactly')
    j = Journal(kind=kind, date=data.date, reference=data.reference, idempotency_key=data.idempotency_key,
                participant_id=participant_id, application_id=application_id,
                created_by=user.id, reversal_of=reversal_of, source_type=source_type, source_record_id=source_record_id)
    db.add(j)
    db.flush()
    for account, amount in lines.items():
        db.add(LedgerEntry(journal_id=j.id, account_code=account, signed_paise=amount))
    audit(db, user, kind, j.id, {'reference': data.reference, 'lines_paise': lines,
                                'application_id': application_id, 'participant_id': participant_id})
    db.flush()
    return j


def eligible(app):
    if app.compliance_status != 'Approved':
        fail('Professional compliance review must be approved before operational updates', 409)


def capital(db, user, data):
    lock_ledger(db, data.idempotency_key)
    amount = paise(data.amount, True)
    if not data.confirmed:
        fail('A verified receipt/payment is required; reported transfers do not change cash')
    person = get(db, Participant, data.participant_id) if data.participant_id else None
    app = get(db, Application, data.application_id) if data.application_id else None
    if app and (not person or app.participant_id != person.id):
        fail('Application must belong to the selected participant')
    kind = data.kind
    if kind in ('Opening Capital', 'Additional Capital'):
        if person or app:
            fail('Capital contributions belong to the capital provider')
        lines = {'bank': amount, 'capital': -amount}
    elif kind in ('Advance to Participant', 'Unused Funds Returned', 'Capital Returned'):
        if not person:
            fail('Choose a participant for an advance or return')
        if kind == 'Advance to Participant':
            if person.status != 'Active':
                fail('Participant is inactive')
            if balance(db, 'bank') < amount:
                fail('Insufficient administrator cash')
            lines = {'advances': amount, 'bank': -amount}
        else:
            if balance(db, 'advances', person.id, app.id if app else None) < amount:
                fail('Return exceeds outstanding advances for the selected scope')
            lines = {'bank': amount, 'advances': -amount}
    elif kind == 'Brokerage / Charges':
        if balance(db, 'bank') < amount:
            fail('Insufficient administrator cash')
        lines = {'charges': amount, 'bank': -amount}
    else:
        if balance(db, 'bank') < amount:
            fail('Insufficient administrator cash')
        lines = {'suspense': amount, 'bank': -amount}
    return journal(db, user, data, kind, lines, person.id if person else None, app.id if app else None)


def capital_batch(db, user, data):
    key = str(data.request_id)
    lock_ledger(db, 'capital-batch-' + key)
    fingerprint = hashlib.sha256(data.model_dump_json().encode()).hexdigest()
    previous = db.scalar(select(AuditLog).where(
        AuditLog.action == 'Capital batch saved', AuditLog.entity_id == key))
    if previous:
        details = json.loads(previous.detail)
        if previous.user_id != user.id or details['fingerprint'] != fingerprint:
            fail('This save identifier belongs to another change. Refresh and try again.', 409)
        return [get(db, Journal, jid) for jid in details['journal_ids']]
    if not data.confirmed:
        fail('A verified receipt/payment is required; reported transfers do not change cash')
    scopes = [(item.participant_id, item.application_id) for item in data.items]
    if len(scopes) != len(set(scopes)):
        fail('Choose each participant and application scope once')
    journals = []
    for index, item in enumerate(data.items):
        entry = CapitalInput(
            kind=data.kind,
            amount=item.amount,
            participant_id=item.participant_id,
            application_id=item.application_id,
            date=data.date,
            reference=data.reference,
            idempotency_key=f'capital-batch-{key}-{index}',
            confirmed=True,
        )
        journals.append(capital(db, user, entry))
    audit(db, user, 'Capital batch saved', key,
          {'fingerprint': fingerprint, 'journal_ids': [j.id for j in journals]})
    db.flush()
    return journals


def application(db, user, data):
    ipo = get(db, IPO, data.ipo_id)
    for person_id in (data.participant_id, data.holder_id, data.beneficial_owner_id):
        person = get(db, Participant, person_id)
        if person.status != 'Active':
            fail('All selected persons must have active profiles')
    if not ipo.open_date <= data.applied_date <= ipo.close_date:
        fail('Application date must be within the recorded issue window')
    bid = paise(data.bid, True)
    if not ipo.price_low_paise <= bid <= ipo.price_paise:
        fail('Bid must be within the recorded price band')
    amount = bid * ipo.lot_size * data.lots
    if amount > 99999999999:
        fail('Application value is above the supported limit')
    blocked = amount if data.block_confirmed else 0
    mandate = 'Confirmed' if data.block_confirmed else 'Pending'
    a = Application(ipo_id=ipo.id, participant_id=data.participant_id, holder_id=data.holder_id,
                    beneficial_owner_id=data.beneficial_owner_id, capital_provider_id=user.id,
                    reference=data.reference or 'APP-' + uid().replace('-', '').upper(), applied_date=data.applied_date, category=data.category,
                    lots=data.lots, bid_paise=bid, amount_paise=amount, mandate_status=mandate,
                    blocked_paise=blocked, block_confirmed=data.block_confirmed, notes=data.notes)
    db.add(a)
    db.flush()
    if data.agreement_reference:
        db.add(ProfitAgreement(application_id=a.id, participant_bps=data.participant_bps,
                              owner_bps=data.owner_bps, loss_participant_bps=data.loss_participant_bps,
                              effective_date=data.effective_date, reference=data.agreement_reference,
                              loss_reference=data.loss_reference))
    audit_detail = {**data.model_dump(exclude_unset=True), 'reference': a.reference}
    if data.block_confirmed:
        audit_detail['block_confirmed'] = True
        audit_detail['blocked_paise'] = blocked
    audit(db, user, 'Application registered', a.id, audit_detail)
    return a


def allot(db, user, app_id, data):
    lock_ledger(db, data.idempotency_key)
    a = get(db, Application, app_id, True)
    eligible(a)
    if a.status not in ('Block Confirmed', 'Allotment Pending'):
        fail('Allotment requires a confirmed block or pending allotment', 409)
    ipo = get(db, IPO, a.ipo_id)
    if data.date < ipo.close_date or data.date < a.applied_date:
        fail('Allotment debit date cannot precede issue close')
    if data.quantity > a.lots * ipo.lot_size:
        fail('Allotted shares cannot exceed shares applied for')
    if not data.confirmed:
        fail('Verify the actual bank debit before creating an investment')
    debit = paise(data.actual_debit, True)
    charges = paise(data.purchase_charges)
    if not data.quantity * ipo.price_low_paise <= debit <= data.quantity * a.bid_paise:
        fail('Actual acquisition debit must match allotted quantity at a price within the recorded bid band; enter purchase charges separately')
    if debit > a.amount_paise:
        fail('Allotment debit exceeds the application amount')
    cost = debit + charges
    if balance(db, 'advances', a.participant_id) < cost:
        fail('Confirmed acquisition cost exceeds outstanding participant advances')
    a.allotted_qty, a.debit_paise, a.status = data.quantity, debit, 'Allotted'
    a.blocked_paise = max(0, a.blocked_paise - debit)
    i = db.scalar(select(Investment).where(Investment.application_id == a.id).with_for_update())
    if i:
        if not i.cancelled:
            fail('An active acquisition already exists', 409)
        audit(db, user, 'Corrected acquisition materialized', a.id, {'prior_holding': {'quantity': i.quantity, 'cost_paise': i.cost_paise,
            'date': i.allotment_date}, 'corrected_holding': {'quantity': data.quantity, 'cost_paise': cost, 'date': data.date}})
        i.quantity, i.remaining_qty, i.cost_paise, i.remaining_cost_paise = data.quantity, data.quantity, cost, cost
        i.cancelled, i.allotment_date, i.market_price_paise, i.price_at = False, data.date, None, None
    else:
        i = Investment(application_id=a.id, quantity=data.quantity, remaining_qty=data.quantity,
                       cost_paise=cost, remaining_cost_paise=cost, allotment_date=data.date)
        db.add(i)
    journal(db, user, data, 'Allotment debit confirmed', {'investments': cost, 'advances': -cost}, a.participant_id, a.id)
    db.flush()
    return i


def sell(db, user, data):
    lock_ledger(db, data.idempotency_key)
    a = get(db, Application, data.application_id, True)
    eligible(a)
    i = db.scalar(select(Investment).where(Investment.application_id == a.id).with_for_update())
    if not i or i.cancelled:
        fail('This application has no allotted investment')
    if data.date < i.allotment_date:
        fail('Sale date cannot precede acquisition')
    if data.quantity > i.remaining_qty:
        fail('Sale quantity exceeds remaining holdings')
    price, charges = paise(data.price, True), paise(data.charges)
    gross = price * data.quantity
    if gross > 99999999999:
        fail('Gross sale proceeds exceed the supported amount limit')
    if charges > gross:
        fail('Charges cannot exceed sale proceeds')
    agreement = db.scalar(select(ProfitAgreement).where(ProfitAgreement.application_id == a.id).with_for_update())
    if agreement and data.agreement is not None:
        fail('This application already has a frozen profit and loss split; its history cannot be overwritten', 409)
    if not agreement:
        terms = data.agreement
        if not terms:
            fail('Choose the agreed profit and loss split for this first sale', 409)
        if terms.effective_date > data.date:
            fail('The split must be effective on or before the sale date')
        agreement = ProfitAgreement(application_id=a.id, participant_bps=terms.participant_bps,
                                    owner_bps=terms.owner_bps, loss_participant_bps=terms.loss_participant_bps,
                                    effective_date=terms.effective_date,
                                    reference=terms.agreement_reference or f'Ledger profit split {a.reference}',
                                    loss_reference=terms.loss_reference or f'Ledger loss split {a.reference}')
        db.add(agreement)
        db.flush()
        audit(db, user, 'Profit and loss split recorded', a.id,
              {**terms.model_dump(), 'agreement_id': agreement.id,
               'reference': agreement.reference, 'loss_reference': agreement.loss_reference})
    cost = i.remaining_cost_paise if data.quantity == i.remaining_qty else rounded(
        Decimal(i.remaining_cost_paise) * data.quantity / i.remaining_qty)
    net, pnl = gross - charges, gross - charges - cost
    t = Trade(investment_id=i.id, application_id=a.id, quantity=data.quantity, price_paise=price,
              gross_paise=gross, charges_paise=charges, net_paise=net, cost_paise=cost,
              pnl_paise=pnl, date=data.date, reference=data.reference)
    db.add(t)
    db.flush()
    percent = agreement.participant_bps if pnl >= 0 else agreement.loss_participant_bps
    entitlement = rounded(Decimal(pnl) * percent / 10000)
    db.add(ProfitAllocation(trade_id=t.id, agreement_id=agreement.id, participant_id=a.participant_id,
                            participant_paise=entitlement, owner_paise=pnl-entitlement))
    # Combined trade and entitlement journal; gross gains less charges is net P&L.
    lines = {'receivables': net, 'charges': charges, 'investments': -cost,
             'gains': -(gross - cost), 'distributions': entitlement, 'payable': -entitlement}
    # At-cost trades without charges/profit still have receivable and investment lines.
    journal(db, user, data, 'Shares sold', lines, a.participant_id, a.id, source_type='trade', source_record_id=t.id)
    i.remaining_qty -= data.quantity
    i.remaining_cost_paise -= cost
    a.status = 'Fully Sold' if i.remaining_qty == 0 else 'Partially Sold'
    return t


def sale_receipt(db, user, trade_id, data):
    lock_ledger(db, data.idempotency_key)
    t = get(db, Trade, trade_id, True)
    if t.reversed:
        fail('This trade has been reversed', 409)
    if t.received:
        fail('Proceeds already received', 409)
    if not data.confirmed:
        fail('Confirm an independently verified bank receipt')
    if data.date < t.date:
        fail('Receipt cannot precede the trade date')
    if t.net_paise == 0:
        fail('This trade has zero net proceeds; no receipt is necessary')
    a = get(db, Application, t.application_id)
    j = journal(db, user, data, 'Sale proceeds received', {'bank': t.net_paise, 'receivables': -t.net_paise}, a.participant_id, a.id,
                source_type='trade', source_record_id=t.id)
    t.received = True
    return j


def settle(db, user, data):
    lock_ledger(db, data.idempotency_key)
    a = get(db, Application, data.application_id, True)
    if not data.confirmed:
        fail('Settlements require confirmation of actual payment')
    amount = paise(data.amount, True)
    available = -balance(db, 'payable', a.participant_id, a.id)
    overall = -balance(db, 'payable', a.participant_id)
    if amount > min(available, overall):
        fail('Settlement exceeds current payable entitlement')
    latest_trade_date = db.scalar(select(func.max(Trade.date)).where(Trade.application_id == a.id, Trade.reversed == False))
    if latest_trade_date and data.date < latest_trade_date:
        fail('Settlement date cannot precede the latest entitlement calculation')
    if balance(db, 'bank') < amount:
        fail('Insufficient administrator cash for settlement')
    s = Settlement(participant_id=a.participant_id, application_id=a.id, amount_paise=amount,
                    date=data.date, reference=data.reference, confirmed=True)
    db.add(s)
    db.flush()
    journal(db, user, data, 'Profit settlement recorded', {'payable': amount, 'bank': -amount}, a.participant_id, a.id,
            source_type='settlement', source_record_id=s.id)
    return s


def reverse(db, user, journal_id, data):
    lock_ledger(db, data.idempotency_key)
    original = get(db, Journal, journal_id, True)
    if original.reversal_of or db.scalar(select(Journal).where(Journal.reversal_of == original.id)):
        fail('Journal has already been reversed or is a reversal', 409)
    if data.date < original.date:
        fail('A correction cannot precede the original transaction')
    lines = {e.account_code: -e.signed_paise for e in db.scalars(select(LedgerEntry).where(LedgerEntry.journal_id == original.id))}
    for code in ('bank', 'advances'):
        if code in lines:
            current = balance(db, code, original.participant_id if code == 'advances' else None)
            if current + lines[code] < 0:
                fail('Reversal would create a negative cash or advance balance; reverse dependent entries first')
    a = get(db, Application, original.application_id, True) if original.application_id else None
    state_before = {}
    if original.kind == 'Shares sold':
        t = get(db, Trade, original.source_record_id, True) if original.source_record_id else db.scalar(select(Trade).where(Trade.reference == original.reference))
        if not t or t.reversed:
            fail('Original active trade cannot be uniquely identified', 409)
        if t.received:
            fail('Reverse the independently recorded sale receipt before reversing this trade', 409)
        if balance(db, 'payable', a.participant_id, a.id) + lines.get('payable', 0) > 0:
            fail('Reverse dependent profit settlements before reversing this trade', 409)
        i = get(db, Investment, t.investment_id, True)
        state_before = {'trade_id': t.id, 'remaining_qty': i.remaining_qty, 'remaining_cost_paise': i.remaining_cost_paise}
        i.remaining_qty += t.quantity
        i.remaining_cost_paise += t.cost_paise
        if i.remaining_qty > i.quantity or i.remaining_cost_paise > i.cost_paise:
            fail('Trade correction would exceed original acquired shares or cost', 409)
        t.reversed = True
        a.status = 'Allotted' if i.remaining_qty == i.quantity else 'Partially Sold'
    elif original.kind == 'Sale proceeds received':
        t = get(db, Trade, original.source_record_id, True) if original.source_record_id else None
        if t is None:
            # Legacy demo journals may predate explicit source links; require an unambiguous match.
            amount = lines.get('receivables', 0)
            candidates = list(db.scalars(select(Trade).where(Trade.application_id == a.id, Trade.net_paise == amount,
                                                              Trade.received == True, Trade.reversed == False)))
            if len(candidates) == 1:
                t = candidates[0]
        if not t or not t.received or t.reversed:
            fail('Receipt source cannot be uniquely identified; retain the record for reviewed reconciliation', 409)
        state_before = {'trade_id': t.id, 'received': t.received}
        t.received = False
    elif original.kind == 'Profit settlement recorded':
        s = get(db, Settlement, original.source_record_id, True) if original.source_record_id else db.scalar(select(Settlement).where(Settlement.reference == original.reference))
        if not s or s.reversed:
            fail('Original settlement is not active', 409)
        state_before = {'settlement_id': s.id, 'confirmed': s.confirmed, 'amount_paise': s.amount_paise}
        s.reversed = True
    elif original.kind == 'Allotment debit confirmed':
        i = db.scalar(select(Investment).where(Investment.application_id == a.id).with_for_update())
        if not i or i.cancelled or i.remaining_qty != i.quantity or i.remaining_cost_paise != i.cost_paise:
            fail('Reverse all dependent share sales before reversing the acquisition', 409)
        if db.scalar(select(Trade).where(Trade.investment_id == i.id, Trade.reversed == False)):
            fail('Reverse all dependent trades first', 409)
        state_before = {'investment_id': i.id, 'quantity': i.quantity, 'cost_paise': i.cost_paise,
                        'allotted_qty': a.allotted_qty, 'debit_paise': a.debit_paise}
        i.cancelled, i.remaining_qty, i.remaining_cost_paise = True, 0, 0
        a.allotted_qty, a.debit_paise, a.status = 0, 0, 'Allotment Pending'
    elif original.kind not in ('Opening Capital', 'Additional Capital', 'Advance to Participant',
                              'Unused Funds Returned', 'Capital Returned', 'Brokerage / Charges', 'Other Adjustment'):
        fail('This journal type cannot be reversed', 409)
    if a:
        a.reconciled = False
    result = journal(db, user, data, 'Correction / reversal', lines, original.participant_id,
                     original.application_id, original.id)
    audit(db, user, 'Reversal explanation', result.id, {'reason': data.reason, 'original': original.id, 'linked_state_before': state_before})
    return result
