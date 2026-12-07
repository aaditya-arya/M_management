from collections import defaultdict
from datetime import date, datetime, timezone
from decimal import Decimal
from sqlalchemy import select, func
from .models import (Participant, IPO, Application, ProfitAgreement, Investment, Trade,
                     ProfitAllocation, Settlement, Journal, LedgerEntry, AuditLog, Attachment, Notification)
from .ledger import balance, money


def serialize(obj):
    result = {}
    for col in obj.__table__.columns:
        key, value = col.name, getattr(obj, col.name)
        if key.endswith('_paise'):
            key, value = key[:-6], money(value) if value is not None else None
        elif isinstance(value, (date, datetime)):
            value = value.isoformat() + ('Z' if isinstance(value, datetime) else '')
        result[key] = value
    return result


def snapshot(db, user, demo):
    pid = user.participant_id if user.role == 'participant' else None
    people = list(db.scalars(select(Participant).where(Participant.id == pid) if pid else select(Participant)))
    apps = list(db.scalars(select(Application).where(Application.participant_id == pid) if pid else select(Application)))
    ids = [a.id for a in apps]
    ipos = list(db.scalars(select(IPO).order_by(IPO.open_date.desc())))
    investments = list(db.scalars(select(Investment).where(Investment.application_id.in_(ids), Investment.cancelled == False)))
    trades = list(db.scalars(select(Trade).where(Trade.application_id.in_(ids), Trade.reversed == False).order_by(Trade.date.desc())))
    agreements = list(db.scalars(select(ProfitAgreement).where(ProfitAgreement.application_id.in_(ids))))
    allocations = list(db.scalars(select(ProfitAllocation).where(ProfitAllocation.trade_id.in_([t.id for t in trades]))))
    settlements = list(db.scalars(select(Settlement).where(Settlement.application_id.in_(ids), Settlement.reversed == False)))
    jq = select(Journal).order_by(Journal.date.desc(), Journal.created_at.desc())
    if pid:
        jq = jq.where(Journal.participant_id == pid)
    journals = list(db.scalars(jq))
    entries = list(db.scalars(select(LedgerEntry).where(LedgerEntry.journal_id.in_([j.id for j in journals]))))
    audits = list(db.scalars(select(AuditLog).where(AuditLog.entity_id.in_(ids + [j.id for j in journals]))
                            .order_by(AuditLog.created_at.desc()).limit(150))) if pid else list(db.scalars(
        select(AuditLog).order_by(AuditLog.created_at.desc()).limit(150)))
    notifications = list(db.scalars(select(Notification).where(Notification.participant_id == pid) if pid else select(Notification)))
    by_account = defaultdict(int)
    journal_lines = defaultdict(list)
    for e in entries:
        by_account[e.account_code] += e.signed_paise
        journal_lines[e.journal_id].append(e)
    unrealized = sum(i.market_price_paise * i.remaining_qty - i.remaining_cost_paise
                     for i in investments if i.market_price_paise is not None)
    unpriced = sum(1 for i in investments if i.remaining_qty and i.market_price_paise is None)
    net_realized = -by_account['gains'] - by_account['charges']
    blocked = sum(a.blocked_paise for a in apps if not a.unblocked and a.block_confirmed)
    kpis = {
        'capital': money(-by_account['capital']) if not pid else None,
        'cash': money(by_account['bank']) if not pid else None,
        'advances': money(by_account['advances']), 'invested': money(by_account['investments']),
        'blocked': money(blocked), 'applied_total': money(sum(a.amount_paise for a in apps)),
        'applications': len(apps),
        'allotments': sum(1 for a in apps if a.allotted_qty > 0),
        'not_allotted': sum(1 for a in apps if a.status == 'Not Allotted'),
        'realized': money(net_realized), 'unrealized': money(unrealized),
        'payable': money(-by_account['payable']), 'receivables': money(by_account['receivables']),
        'suspense': money(by_account['suspense']), 'charges': money(by_account['charges']),
        'entitlement': money(sum(p.participant_paise for p in allocations)),
        'owner_share': money(net_realized - sum(p.participant_paise for p in allocations)),
        'settled': money(sum(s.amount_paise for s in settlements)), 'unpriced_holdings': unpriced,
        'distributed': money(sum(e.signed_paise for j in journals if j.kind == 'Advance to Participant'
                                  and not any(r.reversal_of == j.id for r in journals)
                                  for e in journal_lines[j.id] if e.account_code == 'advances')),
    }
    profiles = []
    for p in people:
        own_apps = [a for a in apps if a.participant_id == p.id]
        own_ids = {a.id for a in own_apps}
        entitlement = sum(x.participant_paise for x in allocations if x.participant_id == p.id)
        paid = sum(s.amount_paise for s in settlements if s.participant_id == p.id)
        profiles.append({**serialize(p), 'applications': len(own_apps),
                         'allotments': sum(a.allotted_qty > 0 for a in own_apps),
                         'outstanding': money(balance(db, 'advances', p.id)),
                         'blocked': money(sum(a.blocked_paise for a in own_apps if not a.unblocked and a.block_confirmed)),
                         'unconfirmed_block_count': sum(1 for a in own_apps if not a.block_confirmed and not a.unblocked and a.allotted_qty == 0 and a.status != 'Reconciled'),
                         'capital_advanced': money(sum(e.signed_paise for j in journals
                            if j.participant_id == p.id and j.kind == 'Advance to Participant'
                            and not any(r.reversal_of == j.id for r in journals)
                            for e in journal_lines[j.id] if e.account_code == 'advances')),
                         'entitlement': money(entitlement), 'paid': money(paid),
                         'pending': money(-balance(db, 'payable', p.id)),
                         'shares': sum(i.remaining_qty for i in investments if i.application_id in own_ids)})
    issues = []
    def issue(title, detail, severity, app_id=None, person=None):
        issues.append({'title': title, 'detail': detail, 'severity': severity,
                       'application_id': app_id, 'participant_id': person})
    for a in apps:
        if a.compliance_status != 'Approved' and a.status not in ('Draft', 'Not Allotted', 'Rejected', 'Reconciled'):
            issue('Professional review required', f'{a.reference} · {a.compliance_status}', 'warning', a.id, a.participant_id)
        if a.unblocked and balance(db, 'advances', a.participant_id) > 0:
            issue('Unblocked funds awaiting return', f'{a.reference} · unblock is not a capital receipt', 'warning', a.id, a.participant_id)
        if a.status in ('Allotment Pending', 'Block Confirmed'):
            issue('Allotment update pending', a.reference, 'info', a.id, a.participant_id)
        if a.allotted_qty and not any(i.application_id == a.id and i.quantity == a.allotted_qty for i in investments):
            issue('Holding quantity mismatch', a.reference, 'error', a.id, a.participant_id)
    attachment_apps = {x.application_id for x in db.scalars(select(Attachment).where(Attachment.application_id.in_(ids)))}
    for a in apps:
        if a.allotted_qty and a.id not in attachment_apps:
            issue('Acquisition evidence missing', a.reference, 'warning', a.id, a.participant_id)
    for t in trades:
        if not t.received and t.net_paise > 0:
            issue('Sale receipt unconfirmed', f'{t.reference} · INR {money(t.net_paise)}', 'warning', t.application_id)
    for p in profiles:
        if Decimal(p['pending']) > 0:
            issue('Profit settlement pending', f"{p['name']} · INR {p['pending']}", 'info', person=p['id'])
    if by_account['suspense']:
        issue('Suspense amount requires reconciliation', f"INR {money(by_account['suspense'])}", 'warning')
    balanced = all(sum(e.signed_paise for e in journal_lines[j.id]) == 0 for j in journals)
    holdings_match = sum(i.remaining_cost_paise for i in investments) == by_account['investments']
    monthly = defaultdict(lambda: {'realized_paise': 0, 'participant_paise': 0})
    for j in journals:
        key = j.date.strftime('%Y-%m')
        for e in journal_lines[j.id]:
            if e.account_code in ('gains', 'charges'):
                monthly[key]['realized_paise'] -= e.signed_paise
    for a in allocations:
        trade = next(t for t in trades if t.id == a.trade_id)
        monthly[trade.date.strftime('%Y-%m')]['participant_paise'] += a.participant_paise
    return {
        'demo': demo, 'as_of': datetime.now(timezone.utc).isoformat(),
        'user': {'id': user.id, 'name': user.name, 'email': user.email, 'role': user.role, 'participant_id': user.participant_id},
        'kpis': kpis, 'people': profiles, 'ipos': [serialize(x) for x in ipos],
        'applications': [serialize(x) for x in apps], 'agreements': [serialize(x) for x in agreements],
        'investments': [serialize(x) for x in investments], 'trades': [serialize(x) for x in trades],
        'allocations': [serialize(x) for x in allocations], 'settlements': [serialize(x) for x in settlements],
        'journals': [{**serialize(j), 'lines': [serialize(e) for e in journal_lines[j.id]],
                      'amount': money(max([abs(e.signed_paise) for e in journal_lines[j.id]] or [0]))} for j in journals],
        'activity': [serialize(x) for x in audits], 'notifications': [serialize(x) for x in notifications],
        'reconciliation': {'balanced': balanced, 'holdings_match': holdings_match, 'issues': issues,
                           'journal_count': len(journals)},
        'monthly': [{'month': k, 'realized': money(v['realized_paise']), 'participant': money(v['participant_paise'])}
                    for k, v in sorted(monthly.items())],
    }
