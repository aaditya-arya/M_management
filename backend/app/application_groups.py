"""One-IPO operations. Each request and its per-person audits commit together."""
import hashlib
import json
from datetime import datetime
from zoneinfo import ZoneInfo
from uuid import uuid5

from sqlalchemy import select

from . import ledger
from .models import Application, AuditLog, IPO


def begin(db, user, data):
    key = str(data.request_id)
    # Serialize writers using the same ledger lock as existing operations.
    ledger.lock_ledger(db, 'application-group-' + key)
    fingerprint = hashlib.sha256(data.model_dump_json().encode()).hexdigest()
    previous = db.scalar(select(AuditLog).where(
        AuditLog.action == 'Application group saved', AuditLog.entity_id == key))
    if previous:
        details = json.loads(previous.detail)
        if previous.user_id != user.id or details['fingerprint'] != fingerprint:
            ledger.fail('This save identifier belongs to another change. Refresh and try again.', 409)
        return key, fingerprint, details['application_ids']
    return key, fingerprint, None


def finish(db, user, key, fingerprint, apps):
    ledger.audit(db, user, 'Application group saved', key,
                 {'fingerprint': fingerprint, 'application_ids': [a.id for a in apps]})
    db.flush()
    return apps


def register(db, user, data):
    key, fingerprint, previous = begin(db, user, data)
    if previous is not None:
        return [ledger.get(db, Application, ident) for ident in previous]
    issues = {item.ipo_id for item in data.applications}
    people = [item.participant_id for item in data.applications]
    if len(issues) != 1 or len(people) != len(set(people)):
        ledger.fail('Choose one IPO and each applicant once')
    ipo_id = next(iter(issues))
    ledger.get(db, IPO, ipo_id, True)
    if db.scalar(select(Application.id).where(
            Application.ipo_id == ipo_id, Application.participant_id.in_(people))):
        ledger.fail('An applicant already has an application for this IPO. Refresh the list.', 409)
    apps = []
    for index, item in enumerate(data.applications):
        generated = 'APP-' + uuid5(data.request_id, str(index)).hex.upper()
        apps.append(ledger.application(db, user, item.model_copy(update={'reference': item.reference or generated})))
    return finish(db, user, key, fingerprint, apps)


def update(db, user, data):
    key, fingerprint, previous = begin(db, user, data)
    if previous is not None:
        return [ledger.get(db, Application, ident) for ident in previous]
    if not data.confirmed:
        ledger.fail('Confirm the selected update before saving')
    if len(data.application_ids) != len(set(data.application_ids)):
        ledger.fail('Choose each application once')
    ipo = ledger.get(db, IPO, data.ipo_id, True)
    apps = [ledger.get(db, Application, ident, True) for ident in sorted(data.application_ids)]
    if any(a.ipo_id != ipo.id for a in apps):
        ledger.fail('Every selected application must belong to this IPO')
    if data.date > datetime.now(ZoneInfo('Asia/Kolkata')).date():
        ledger.fail('The recorded date cannot be in the future')
    for a in apps:
        if data.action == 'review':
            if a.status != 'Draft':
                ledger.fail('Only draft applications can receive a professional review', 409)
            if len(data.reference) < 5:
                ledger.fail('Enter the professional name and genuine review reference')
        else:
            # Reporting a zero-share outcome or a bank release posts no money and
            # does not approve the arrangement for future financial operations.
            if data.date < a.applied_date:
                ledger.fail('The recorded date cannot precede an application')
            if data.action == 'not_allotted':
                if a.status not in ('Draft', 'Submitted', 'Mandate Pending', 'Block Confirmed', 'Allotment Pending') or a.allotted_qty:
                    ledger.fail('Only applications awaiting an outcome can be marked Not Allotted', 409)
                if data.date < ipo.close_date:
                    ledger.fail('Record the outcome after the IPO closes')
            elif data.action == 'block':
                if a.block_confirmed or a.unblocked or a.allotted_qty or a.status not in (
                        'Draft', 'Submitted', 'Mandate Pending', 'Allotment Pending', 'Not Allotted', 'Rejected'):
                    ledger.fail('Select applications without a recorded block or share debit', 409)
            elif a.unblocked or (a.status in ('Allotted', 'Partially Sold', 'Fully Sold') and not a.block_confirmed) or a.status not in (
                    'Not Allotted', 'Rejected', 'Allotted', 'Partially Sold', 'Fully Sold'):
                ledger.fail('Select final outcomes awaiting bank release', 409)
    for a in apps:
        detail = {'group_id': key, 'date': data.date, 'reference': data.reference,
                  'confirmed': True, 'before': a.status}
        if data.action == 'review':
            a.compliance_status, a.compliance_reference, a.compliance_date = 'Approved', data.reference, data.date
            ledger.audit(db, user, 'Professional review recorded', a.id, {**detail, 'status': 'Approved'})
        elif data.action == 'not_allotted':
            # A verified final outcome does not invent submission or bank-block history.
            a.status = 'Not Allotted'
            ledger.audit(db, user, 'Application status updated', a.id, {**detail, 'status': 'Not Allotted'})
        elif data.action == 'block':
            a.block_confirmed, a.blocked_paise, a.mandate_status = True, a.amount_paise, 'Confirmed'
            if a.compliance_status == 'Approved' and a.status in ('Draft', 'Submitted', 'Mandate Pending'):
                a.status = 'Block Confirmed'
            ledger.audit(db, user, 'Mandate block confirmed', a.id,
                         {**detail, 'blocked_paise': a.amount_paise, 'cash_moved': False})
        else:
            a.unblocked, a.unblock_date, a.blocked_paise, a.mandate_status = True, data.date, 0, 'Unblocked'
            ledger.audit(db, user, 'Funds unblock reported', a.id, {**detail, 'cash_returned': False})
    return finish(db, user, key, fingerprint, apps)
