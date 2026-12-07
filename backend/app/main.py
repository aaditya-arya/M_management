import hashlib
import asyncio
import os
import secrets
import time
from collections import defaultdict, deque
from contextlib import asynccontextmanager
from datetime import date, timedelta
from pathlib import Path

from fastapi import Depends, FastAPI, File, HTTPException, Request, Response, UploadFile
from fastapi.responses import FileResponse, StreamingResponse
from fastapi.openapi.docs import get_swagger_ui_html
from sqlalchemy import select, delete, func, or_
from sqlalchemy import text
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from . import ledger, schemas as S, ipo_import, application_groups
from .models import (SessionLocal, User, Participant, IPO, Application, ProfitAgreement, Investment,
                     Trade, Attachment, Notification, SessionToken, Journal, CapitalAccount,
                     AuditLog, AttachmentContent, initialize, now, uid)
from .security import hash_password, verify_password, token_hash, new_session
from .views import snapshot, serialize
from .reports import report

DEMO = os.getenv('DEMO_MODE', 'true').lower() == 'true'
SECURE = os.getenv('COOKIE_SECURE', 'false' if DEMO else 'true').lower() == 'true'
STORAGE = Path(os.getenv('STORAGE_PATH', './storage')).resolve()
ORIGIN = os.getenv('APP_ORIGIN') or os.getenv('RENDER_EXTERNAL_URL') or 'http://127.0.0.1:5180'
EVIDENCE_STORAGE = os.getenv('EVIDENCE_STORAGE', 'filesystem')
attempts = defaultdict(deque)
EVIDENCE_MAX_BYTES = (4 if os.getenv('VERCEL') else 10) * 1024 * 1024


@asynccontextmanager
async def lifespan(app):
    if os.getenv('RENDER') and not os.getenv('DATABASE_URL'):
        raise RuntimeError('Configure an external PostgreSQL DATABASE_URL before deploying on Render')
    if EVIDENCE_STORAGE not in ('database', 'filesystem'):
        raise RuntimeError('EVIDENCE_STORAGE must be database or filesystem')
    if os.getenv('VERCEL'):
        # Builds run prepare.py once. Cold starts must never race schema changes.
        with SessionLocal() as db:
            if db.scalar(text('SELECT version_num FROM alembic_version')) != '0004':
                raise RuntimeError('Run the deployment build to prepare the database before serving requests')
        if DEMO or not SECURE or EVIDENCE_STORAGE != 'database':
            raise RuntimeError('Vercel requires DEMO_MODE=false, COOKIE_SECURE=true and EVIDENCE_STORAGE=database')
    else:
        from .migrate import migrate
        migrate()
        initialize()
        from .seed import bootstrap
        bootstrap(DEMO)
    STORAGE.mkdir(exist_ok=True, parents=True)
    yield


app = FastAPI(title='Ledger API', version='1.0.0', lifespan=lifespan,
              description='Exact-paise double-entry recordkeeping. No financial actions are automated.')


@app.get('/api/v1/docs', include_in_schema=False)
def api_docs():
    return get_swagger_ui_html(openapi_url='/api/v1/openapi.json', title='Ledger API')


@app.get('/api/v1/openapi.json', include_in_schema=False)
def api_schema():
    return app.openapi()


@app.middleware('http')
async def security_headers(request, call_next):
    if request.method not in ('GET', 'HEAD', 'OPTIONS') and request.cookies.get('ipo_session') and not request.headers.get('authorization'):
        if request.headers.get('x-requested-with') != 'IPO-Ledger':
            return Response('Missing CSRF request header', status_code=403)
        origin = request.headers.get('origin')
        allowed = {ORIGIN, str(request.base_url).rstrip('/')}
        if origin and origin not in allowed:
            return Response('Origin not allowed', status_code=403)
    response = await call_next(request)
    response.headers['X-Content-Type-Options'] = 'nosniff'
    response.headers['X-Frame-Options'] = 'DENY'
    response.headers['Referrer-Policy'] = 'same-origin'
    response.headers['Cache-Control'] = 'no-store'
    if SECURE:
        response.headers['Strict-Transport-Security'] = 'max-age=31536000'
    return response


def db_session():
    with SessionLocal() as db:
        try:
            with db.begin():
                yield db
        except IntegrityError:
            raise HTTPException(409, 'Duplicate reference or conflicting record. Refresh and check the original transaction.')


def current_user(request: Request, db: Session = Depends(db_session, scope='function')):
    auth = request.headers.get('authorization', '')
    raw = auth[7:] if auth.startswith('Bearer ') else request.cookies.get('ipo_session', '')
    session = db.scalar(select(SessionToken).where(SessionToken.token_hash == token_hash(raw), SessionToken.expires_at > now()))
    if not session:
        raise HTTPException(401, 'Session expired. Please sign in.')
    return ledger.get(db, User, session.user_id)


def admin(user=Depends(current_user)):
    if user.role != 'admin':
        raise HTTPException(403, 'Administrator access is required')
    return user


def scoped_application(db, user, app_id):
    a = ledger.get(db, Application, app_id)
    if user.role == 'participant' and a.participant_id != user.participant_id:
        raise HTTPException(404, 'Application not found')
    return a


def set_cookies(response, access, refresh):
    response.set_cookie('ipo_session', access, httponly=True, secure=SECURE, samesite='strict', max_age=1800, path='/api')
    response.set_cookie('ipo_refresh', refresh, httponly=True, secure=SECURE, samesite='strict', max_age=1209600, path='/api/v1/auth')


@app.get('/api/v1/health')
def health():
    return {'status': 'ok', 'demo': DEMO, 'currency': 'INR', 'money_scale': 2, 'evidence_max_bytes': EVIDENCE_MAX_BYTES}


@app.post('/api/v1/auth/login')
def login(data: S.Login, request: Request, response: Response, db: Session = Depends(db_session, scope='function')):
    ip = request.client.host if request.client else 'unknown'
    bucket = attempts[ip]
    clock = time.monotonic()
    while bucket and clock - bucket[0] > 60:
        bucket.popleft()
    if len(bucket) >= 10:
        raise HTTPException(429, 'Too many sign-in attempts. Try again in a minute.')
    bucket.append(clock)
    user = db.scalar(select(User).where(User.email == data.email.lower()))
    # Run the same expensive KDF even for an unknown account.
    valid = verify_password(data.password, user.password_hash) if user else verify_password(data.password, hash_password(secrets.token_urlsafe(24)))
    if not user or not valid:
        raise HTTPException(401, 'Email or password is incorrect')
    access, refresh = new_session(db, user.id)
    ledger.audit(db, user, 'Signed in', user.id, {'client': 'android' if data.mobile else 'web'})
    if not data.mobile:
        set_cookies(response, access, refresh)
    result = {'user': {'id': user.id, 'name': user.name, 'role': user.role}, 'demo': DEMO}
    if data.mobile:
        result.update(access_token=access, refresh_token=refresh)
    return result


@app.post('/api/v1/auth/refresh')
def refresh(request: Request, response: Response, db: Session = Depends(db_session, scope='function')):
    raw = request.headers.get('x-refresh-token') or request.cookies.get('ipo_refresh', '')
    # A write lock makes a refresh token single-use, including simultaneous requests.
    from sqlalchemy import update
    from .models import LedgerAccount
    db.execute(update(LedgerAccount).where(LedgerAccount.code == 'bank').values(lock_version=LedgerAccount.lock_version+1))
    old = db.scalar(select(SessionToken).where(SessionToken.refresh_hash == token_hash(raw), SessionToken.refresh_expires_at > now()).with_for_update())
    if not old:
        raise HTTPException(401, 'Refresh session expired')
    user_id = old.user_id
    db.delete(old)
    db.flush()
    access, refresh_token = new_session(db, user_id)
    if request.headers.get('x-refresh-token'):
        return {'access_token': access, 'refresh_token': refresh_token}
    set_cookies(response, access, refresh_token)
    return {'ok': True}


@app.post('/api/v1/auth/logout')
def logout(request: Request, response: Response, user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    auth = request.headers.get('authorization', '')
    raw = auth[7:] if auth.startswith('Bearer ') else request.cookies.get('ipo_session', '')
    db.execute(delete(SessionToken).where(SessionToken.token_hash == token_hash(raw)))
    response.delete_cookie('ipo_session', path='/api')
    response.delete_cookie('ipo_refresh', path='/api/v1/auth')
    return {'ok': True}


@app.get('/api/v1/snapshot')
def read_snapshot(user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    return snapshot(db, user, DEMO)


@app.get('/api/v1/events')
def events(request: Request):
    """Authenticated invalidation stream. Only a version marker leaves the server."""
    auth = request.headers.get('authorization', '')
    raw = auth[7:] if auth.startswith('Bearer ') else request.cookies.get('ipo_session', '')
    hashed = token_hash(raw)
    with SessionLocal() as db:
        if not db.scalar(select(SessionToken).where(SessionToken.token_hash == hashed, SessionToken.expires_at > now())):
            raise HTTPException(401, 'Session expired')
    async def stream():
        previous = None
        deadline = time.monotonic() + 240 if os.getenv('VERCEL') else float('inf')
        while not await request.is_disconnected():
            if time.monotonic() >= deadline:
                return  # Clients reconnect before Vercel's function deadline.
            with SessionLocal() as db:
                session = db.scalar(select(SessionToken).where(SessionToken.token_hash == hashed, SessionToken.expires_at > now()))
                if not session:
                    yield 'event: session-expired\ndata: expired\n\n'
                    return
                user = db.get(User, session.user_id)
                q = select(func.max(AuditLog.created_at))
                if user.role == 'participant':
                    own_apps = select(Application.id).where(Application.participant_id == user.participant_id)
                    own_journals = select(Journal.id).where(Journal.participant_id == user.participant_id)
                    q = q.where(or_(AuditLog.user_id == user.id, AuditLog.entity_id.in_(own_apps), AuditLog.entity_id.in_(own_journals)))
                stamp = db.scalar(q)
                version = stamp.isoformat() if stamp else 'empty'
            if version != previous:
                yield f'data: {version}\n\n'
                previous = version
            else:
                yield ': keepalive\n\n'
            await asyncio.sleep(1)
    return StreamingResponse(stream(), media_type='text/event-stream', headers={'X-Accel-Buffering': 'no', 'Cache-Control': 'no-cache'})


@app.get('/api/v1/people/{person_id}')
def person_detail(person_id: str, user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    if user.role == 'participant' and person_id != user.participant_id:
        raise HTTPException(404, 'Participant not found')
    ledger.get(db, Participant, person_id)
    data = snapshot(db, user, DEMO)
    return {'person': next(x for x in data['people'] if x['id'] == person_id),
            'applications': [x for x in data['applications'] if x['participant_id'] == person_id],
            'journals': [x for x in data['journals'] if x['participant_id'] == person_id]}


@app.post('/api/v1/people', status_code=201)
def add_person(data: S.PersonInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    count = len(list(db.scalars(select(Participant))))
    if count >= 9:
        ledger.fail('This personal workspace supports up to nine participants')
    p = Participant(**data.model_dump())
    db.add(p)
    db.flush()
    db.add(CapitalAccount(label=f'{p.name} advance account', participant_id=p.id))
    ledger.audit(db, user, 'Participant added', p.id, data.model_dump())
    return serialize(p)


@app.patch('/api/v1/people/{person_id}')
def edit_person(person_id: str, data: S.PersonInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    p = ledger.get(db, Participant, person_id, True)
    before = serialize(p)
    for k, v in data.model_dump().items():
        setattr(p, k, v)
    ledger.audit(db, user, 'Participant updated', p.id, {'before': before, 'after': data.model_dump()})
    return serialize(p)


@app.post('/api/v1/participant-accounts', status_code=201)
def add_account(data: S.AccountInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    p = ledger.get(db, Participant, data.participant_id)
    if '@' not in data.email:
        ledger.fail('Enter a valid email address')
    account = User(name=p.name, email=data.email.lower(), role='participant', participant_id=p.id,
                   password_hash=hash_password(data.password))
    db.add(account)
    db.flush()
    ledger.audit(db, user, 'Participant login created', account.id, {'participant_id': p.id, 'email': account.email})
    return {'id': account.id, 'email': account.email}


@app.post('/api/v1/ipos/import-preview')
def import_ipo_preview(data: S.IPOImportInput, user=Depends(admin)):
    try:
        return ipo_import.preview(data.url)
    except ipo_import.ImportFailure as exc:
        raise HTTPException(422, str(exc)) from exc


@app.post('/api/v1/ipos', status_code=201)
def add_ipo(data: S.IPOInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    values = data.model_dump(exclude={'price', 'price_low'})
    ipo = IPO(**values, price_paise=ledger.paise(data.price, True), price_low_paise=ledger.paise(data.price_low, True))
    db.add(ipo)
    db.flush()
    ledger.audit(db, user, 'IPO added', ipo.id, data.model_dump())
    return serialize(ipo)


@app.patch('/api/v1/ipos/{ipo_id}')
def edit_ipo(ipo_id: str, data: S.IPOInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    ipo = ledger.get(db, IPO, ipo_id, True)
    existing = db.scalar(select(Application).where(Application.ipo_id == ipo.id))
    if existing and (ipo.lot_size != data.lot_size or ipo.price_paise != ledger.paise(data.price)
                     or ipo.price_low_paise != ledger.paise(data.price_low)):
        ledger.fail('Issue lot size and pricing are frozen once applications exist', 409)
    before = serialize(ipo)
    for k, v in data.model_dump(exclude={'price', 'price_low'}).items():
        setattr(ipo, k, v)
    ipo.price_paise, ipo.price_low_paise = ledger.paise(data.price), ledger.paise(data.price_low)
    ledger.audit(db, user, 'IPO updated', ipo.id, {'before': before, 'after': data.model_dump()})
    return serialize(ipo)


@app.post('/api/v1/applications', status_code=201)
def add_application(data: S.ApplicationInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.application(db, user, data))


@app.post('/api/v1/application-groups/register', status_code=201)
def register_application_group(data: S.ApplicationBatchInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return [serialize(a) for a in application_groups.register(db, user, data)]


@app.post('/api/v1/application-groups/update')
def update_application_group(data: S.ApplicationGroupUpdate, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return [serialize(a) for a in application_groups.update(db, user, data)]


@app.post('/api/v1/applications/{app_id}/review')
def review(app_id: str, data: S.ReviewInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    a = ledger.get(db, Application, app_id, True)
    if a.status != 'Draft':
        ledger.fail('Compliance decisions cannot be changed after submission; retain history and request a reviewed correction', 409)
    a.compliance_status, a.compliance_reference, a.compliance_date = data.status, data.reference, data.date
    ledger.audit(db, user, 'Professional review recorded', a.id, data.model_dump())
    return serialize(a)


@app.post('/api/v1/applications/{app_id}/status')
def update_status(app_id: str, data: S.StateInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    a = ledger.get(db, Application, app_id, True)
    if data.status != 'Not Allotted':
        ledger.eligible(a)
    transitions = {
        'Draft': {'Submitted', 'Block Confirmed', 'Not Allotted', 'Rejected'}, 'Submitted': {'Mandate Pending', 'Block Confirmed', 'Not Allotted', 'Rejected'},
        'Mandate Pending': {'Block Confirmed', 'Not Allotted', 'Rejected'}, 'Block Confirmed': {'Allotment Pending', 'Not Allotted', 'Rejected'},
        'Allotment Pending': {'Not Allotted', 'Rejected'},
    }
    if data.status not in transitions.get(a.status, set()):
        ledger.fail(f'Cannot move from {a.status} to {data.status}', 409)
    if data.status == 'Not Allotted' and date.today() < ledger.get(db, IPO, a.ipo_id).close_date:
        ledger.fail('Record the outcome after the IPO closes')
    before = a.status
    if data.status == 'Block Confirmed':
        block = ledger.paise(data.block_amount, True)
        if block != a.amount_paise:
            ledger.fail('Confirmed block must match the recorded bid amount; resolve discrepancies first')
        a.blocked_paise, a.block_confirmed, a.mandate_status = block, True, 'Confirmed'
    a.status = data.status
    ledger.audit(db, user, 'Application status updated', a.id, {'before': before, **data.model_dump()})
    return serialize(a)


@app.post('/api/v1/applications/{app_id}/unblock')
def unblock(app_id: str, data: S.UnblockInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    a = ledger.get(db, Application, app_id, True)
    if a.unblocked or (a.status in ('Allotted', 'Partially Sold', 'Fully Sold') and not a.block_confirmed):
        ledger.fail('A confirmed, unreleased mandate block is required')
    if a.status not in ('Not Allotted', 'Rejected', 'Allotted', 'Partially Sold', 'Fully Sold'):
        ledger.fail('Record the allotment outcome before confirming unblock')
    if data.date < a.applied_date:
        ledger.fail('Unblock date cannot precede the application')
    a.unblocked, a.unblock_date, a.blocked_paise, a.mandate_status = True, data.date, 0, 'Unblocked'
    ledger.audit(db, user, 'Funds unblock reported', a.id, {**data.model_dump(), 'cash_returned': False})
    return serialize(a)


@app.post('/api/v1/capital', status_code=201)
def add_capital(data: S.CapitalInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.capital(db, user, data))


@app.post('/api/v1/capital/batch', status_code=201)
def add_capital_batch(data: S.CapitalBatchInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return [serialize(j) for j in ledger.capital_batch(db, user, data)]


@app.post('/api/v1/applications/{app_id}/allotment', status_code=201)
def add_allotment(app_id: str, data: S.AllotmentInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.allot(db, user, app_id, data))


@app.post('/api/v1/trades', status_code=201)
def add_sale(data: S.SaleInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.sell(db, user, data))


@app.post('/api/v1/trades/{trade_id}/receipt', status_code=201)
def add_receipt(trade_id: str, data: S.ReceiptInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.sale_receipt(db, user, trade_id, data))


@app.post('/api/v1/investments/{investment_id}/price')
def update_price(investment_id: str, data: S.PriceInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    i = ledger.get(db, Investment, investment_id, True)
    if i.cancelled:
        ledger.fail('This acquisition was reversed', 409)
    before = {'price': i.market_price_paise, 'timestamp': i.price_at}
    from datetime import timezone
    timestamp = data.timestamp.replace(tzinfo=timezone.utc) if data.timestamp.tzinfo is None else data.timestamp
    if timestamp > now().replace(tzinfo=timezone.utc)+timedelta(minutes=5):
        ledger.fail('Price timestamp cannot be in the future')
    i.market_price_paise = ledger.paise(data.price)
    i.price_at = timestamp.astimezone(timezone.utc).replace(tzinfo=None)
    ledger.audit(db, user, 'Manual market price updated', i.id, {'before': before, 'after': data.model_dump()})
    return serialize(i)


@app.post('/api/v1/settlements', status_code=201)
def add_settlement(data: S.SettlementInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.settle(db, user, data))


@app.post('/api/v1/journals/{journal_id}/reverse', status_code=201)
def reverse_journal(journal_id: str, data: S.ReverseInput, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    return serialize(ledger.reverse(db, user, journal_id, data))


@app.post('/api/v1/applications/{app_id}/reconcile')
def reconcile_application(app_id: str, user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    a = ledger.get(db, Application, app_id, True)
    if a.status not in ('Not Allotted', 'Rejected'):
        ledger.eligible(a)
    if a.status not in ('Not Allotted', 'Rejected', 'Fully Sold'):
        ledger.fail('Close the holding or record a final non-allotment outcome first')
    if a.blocked_paise or ledger.balance(db, 'advances', a.participant_id) or ledger.balance(db, 'receivables', application_id=a.id) or ledger.balance(db, 'payable', application_id=a.id):
        ledger.fail('Resolve blocks, participant advances, sale receipts and profit payable before reconciliation')
    a.reconciled, a.status = True, 'Reconciled'
    ledger.audit(db, user, 'Application reconciled', a.id, {'verified': True})
    return serialize(a)


@app.post('/api/v1/applications/{app_id}/attachments', status_code=201)
async def upload_attachment(app_id: str, file: UploadFile = File(...), user=Depends(admin), db: Session = Depends(db_session, scope='function')):
    ledger.get(db, Application, app_id)
    content = await file.read(EVIDENCE_MAX_BYTES + 1)
    if len(content) > EVIDENCE_MAX_BYTES:
        ledger.fail(f'Evidence files must be {EVIDENCE_MAX_BYTES // (1024 * 1024)} MB or smaller')
    valid = ((file.content_type == 'application/pdf' and content.startswith(b'%PDF-')) or
             (file.content_type == 'image/png' and content.startswith(b'\x89PNG\r\n\x1a\n')) or
             (file.content_type == 'image/jpeg' and content.startswith(b'\xff\xd8\xff')))
    if not valid:
        ledger.fail('Upload a valid PDF, PNG or JPEG')
    storage_key = uid()
    target = None
    if EVIDENCE_STORAGE == 'filesystem':
        STORAGE.mkdir(exist_ok=True, parents=True)
        target = STORAGE / storage_key
        target.write_bytes(content)
    attachment = Attachment(application_id=app_id, name=(file.filename or 'Evidence')[:200],
                            content_type=file.content_type, storage_key=storage_key,
                            sha256=hashlib.sha256(content).hexdigest(), created_by=user.id)
    db.add(attachment)
    try:
        db.flush()
        if EVIDENCE_STORAGE == 'database':
            db.add(AttachmentContent(attachment_id=attachment.id, content=content))
            db.flush()
        ledger.audit(db, user, 'Evidence attached', app_id, {'attachment': attachment.id, 'sha256': attachment.sha256})
    except Exception:
        if target:
            target.unlink(missing_ok=True)
        raise
    return serialize(attachment)


@app.get('/api/v1/applications/{app_id}/attachments')
def list_attachments(app_id: str, user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    scoped_application(db, user, app_id)
    return [{k: v for k, v in serialize(a).items() if k != 'storage_key'} for a in db.scalars(select(Attachment).where(Attachment.application_id == app_id))]


@app.get('/api/v1/attachments/{attachment_id}')
def download_attachment(attachment_id: str, user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    attachment = ledger.get(db, Attachment, attachment_id)
    scoped_application(db, user, attachment.application_id)
    stored = db.get(AttachmentContent, attachment.id)
    if stored:
        from urllib.parse import quote
        if os.getenv('VERCEL'):
            return StreamingResponse(iter([stored.content]), media_type=attachment.content_type,
                                     headers={'Content-Disposition': "attachment; filename*=UTF-8''" + quote(attachment.name, safe='')})
        return Response(stored.content, media_type=attachment.content_type,
                        headers={'Content-Disposition': "attachment; filename*=UTF-8''" + quote(attachment.name, safe='')})
    target = STORAGE / attachment.storage_key
    if not target.is_file():
        ledger.fail('Evidence file missing from storage. Restore it from backup.', 404)
    return FileResponse(target, media_type=attachment.content_type, filename=attachment.name)


@app.get('/api/v1/reports/{kind}.{fmt}')
def export(kind: str, fmt: str, start: date | None = None, end: date | None = None,
           participant_id: str | None = None, ipo_id: str | None = None,
           user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    content, media = report(db, user, kind, fmt, start, end, participant_id, ipo_id, DEMO)
    ledger.audit(db, user, 'Report exported', user.id, {'kind': kind, 'format': fmt, 'participant_id': participant_id, 'ipo_id': ipo_id, 'start': start, 'end': end})
    if os.getenv('VERCEL'):
        return StreamingResponse((content[index:index+65536] for index in range(0, len(content), 65536)),
                                 media_type=media, headers={'Content-Disposition': f'attachment; filename="ledger-{kind}.{fmt}"'})
    return Response(content, media_type=media, headers={'Content-Disposition': f'attachment; filename="ledger-{kind}{"-demo" if DEMO else ""}.{fmt}"'})


@app.post('/api/v1/notifications/{notification_id}/read')
def read_notification(notification_id: str, user=Depends(current_user), db: Session = Depends(db_session, scope='function')):
    n = ledger.get(db, Notification, notification_id, True)
    if user.role == 'participant' and n.participant_id != user.participant_id:
        ledger.fail('Notification not found', 404)
    n.read = True
    return {'ok': True}


# Production image serves the compiled web and API from one HTTPS origin.
DIST = Path(__file__).parents[2] / 'dist'
if DIST.is_dir():
    from fastapi.staticfiles import StaticFiles
    app.mount('/', StaticFiles(directory=DIST, html=True), name='web')
