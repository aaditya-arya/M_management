import io
import os
import uuid
from pathlib import Path
from datetime import date
from decimal import Decimal
import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine, select, func, event, text
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from backend.app import main, ledger
from backend.app.models import (Base, ACCOUNTS, LedgerAccount, User, Participant, Journal,
                               LedgerEntry, Investment, AuditLog, Trade, Settlement)
from backend.app.security import hash_password


@pytest.fixture
def env():
    postgres = os.getenv('TEST_DATABASE_URL')
    schema = 'test_' + uuid.uuid4().hex
    if postgres:
        root_engine = create_engine(postgres)
        with root_engine.begin() as root:
            root.execute(text(f'CREATE SCHEMA {schema}'))
        engine = create_engine(postgres, connect_args={'options': f'-csearch_path={schema}'})
        from alembic import command
        from alembic.config import Config
        config = Config(str(Path(__file__).parents[1] / 'alembic.ini'))
        with engine.begin() as connection:
            config.attributes['connection'] = connection
            command.upgrade(config, 'head')
    else:
        engine = create_engine('sqlite://', connect_args={'check_same_thread': False}, poolclass=StaticPool)
        @event.listens_for(engine, 'connect')
        def foreign_keys(conn, _):
            conn.execute('PRAGMA foreign_keys=ON')
        Base.metadata.create_all(engine)
    factory = sessionmaker(bind=engine, expire_on_commit=False)
    with factory.begin() as db:
        db.add_all([LedgerAccount(code=c, name=n, category=k) for c, (n, k) in ACCOUNTS.items()])
        a=User(email='admin@test.local',name='Admin',role='admin',password_hash=hash_password('SecureTest!123'))
        p=Participant(name='Test Person')
        other=Participant(name='Other Person')
        db.add_all([a,p,other]);db.flush()
        db.add(User(email='person@test.local',name=p.name,role='participant',participant_id=p.id,password_hash=hash_password('SecureTest!123')))
        pid,other_id=p.id,other.id
    def override():
        with factory() as db:
            try:
                with db.begin():yield db
            except main.IntegrityError:
                raise main.HTTPException(409,'Duplicate record')
    main.app.dependency_overrides[main.db_session]=override
    main.attempts.clear()
    c=TestClient(main.app,raise_server_exceptions=False)
    c.headers['X-Requested-With']='IPO-Ledger'
    assert c.post('/api/v1/auth/login',json={'email':'admin@test.local','password':'SecureTest!123'}).status_code==200
    counter=iter(range(100000))
    def post(path,body,expected=201):
        response=c.post('/api/v1'+path,json=body)
        assert response.status_code==expected, response.text
        return response.json()
    def financial(**kw):
        n=next(counter)
        return {'date':'2026-01-10','reference':f'TEST-{n:05}','idempotency_key':f'idempotency-{n:05}',**kw}
    post('/capital',financial(kind='Opening Capital',amount='10000'))
    post('/capital',financial(kind='Advance to Participant',amount='5000',participant_id=pid))
    ipo=post('/ipos',{'company':'Test IPO','symbol':'TEST','category':'Mainboard','open_date':'2026-01-01','close_date':'2026-01-04',
        'allotment_date':'2026-01-06','listing_date':'2026-01-09','price':'100','price_low':'90','lot_size':10,'status':'Listed'})
    def application(person=pid,share=4000,loss=0,lots=3,approved=True):
        a=post('/applications',{'ipo_id':ipo['id'],'participant_id':person,'holder_id':person,'beneficial_owner_id':person,
             'reference':f'APP-{next(counter):05}','applied_date':'2026-01-03','lots':lots,'bid':'100',
             'participant_bps':share,'owner_bps':10000-share,'loss_participant_bps':loss,'agreement_reference':'PROFIT-AGREEMENT',
             'loss_reference':'SEPARATE-LOSS-AGREEMENT','effective_date':'2026-01-01'})
        if approved:
            post(f"/applications/{a['id']}/review",{'status':'Approved','reference':'PROFESSIONAL-REVIEW','date':'2026-01-02'},200)
            post(f"/applications/{a['id']}/status",{'status':'Submitted','reference':'SUBMITTED'},200)
            post(f"/applications/{a['id']}/status",{'status':'Block Confirmed','block_amount':str(lots*1000),'reference':'BANK-BLOCK'},200)
        return a
    yield {'client':c,'post':post,'f':financial,'app':application,'pid':pid,'other':other_id,'ipo':ipo,'factory':factory}
    main.app.dependency_overrides.clear()
    c.close();engine.dispose()
    if postgres:
        with root_engine.begin() as root:
            root.execute(text(f'DROP SCHEMA {schema} CASCADE'))
        root_engine.dispose()


def snap(e):return e['client'].get('/api/v1/snapshot').json()
def allot(e,a,qty):return e['post'](f"/applications/{a['id']}/allotment",e['f'](quantity=qty,actual_debit=str(qty*100),confirmed=True))
def sell(e,a,qty,price='150',charges='0'):
    return e['post']('/trades',e['f'](application_id=a['id'],quantity=qty,price=price,charges=charges))


def test_no_allotment_and_unblock_do_not_return_capital(env):
    a=env['app']();before=snap(env)['kpis']
    env['post'](f"/applications/{a['id']}/status",{'status':'Not Allotted','reference':'REGISTRAR-NIL'},200)
    env['post'](f"/applications/{a['id']}/unblock",{'date':'2026-01-10','reference':'BANK-UNBLOCK'},200)
    after=snap(env)
    assert after['kpis']['cash']==before['cash']=='5000.00'
    assert after['kpis']['advances']=='5000.00'
    assert after['kpis']['blocked']=='0.00'
    assert after['kpis']['realized']=='0.00' and not after['investments']


@pytest.mark.parametrize('qty',[10,20,5,15,30])
def test_one_multiple_partial_lot_allotments(env,qty):
    a=env['app']();allot(env,a,qty);s=snap(env)
    assert s['kpis']['invested']==f'{qty*100}.00'
    assert s['kpis']['advances']==f'{5000-qty*100}.00'
    assert s['investments'][0]['remaining_qty']==qty
    assert s['reconciliation']['balanced'] and s['reconciliation']['holdings_match']


@pytest.mark.parametrize('price,charges,expected,entitlement',[('150','15','485.00','194.00'),('80','20','-220.00','0.00'),('100','0','0.00','0.00')])
def test_full_sale_profit_loss_and_actual_charges(env,price,charges,expected,entitlement):
    a=env['app']();allot(env,a,10);t=sell(env,a,10,price,charges);s=snap(env)
    assert t['pnl']==expected
    assert s['kpis']['realized']==expected and s['kpis']['payable']==entitlement
    assert s['kpis']['invested']=='0.00' and s['investments'][0]['remaining_qty']==0
    assert s['investments'][0]['remaining_cost']=='0.00'
    assert s['kpis']['cash']=='5000.00' # Trade is not a bank receipt.


def test_partial_sales_consume_all_cost_and_allocate_each_exit(env):
    a=env['app']();allot(env,a,3)
    sell(env,a,1,'120','0.01');s=snap(env)
    assert s['investments'][0]['remaining_cost']=='200.00'
    assert s['kpis']['realized']=='19.99' and s['kpis']['payable']=='8.00'
    sell(env,a,2,'130','0.01');s=snap(env)
    assert s['kpis']['realized']=='79.98' and s['kpis']['payable']=='32.00'
    assert s['investments'][0]['remaining_cost']=='0.00'
    assert s['applications'][0]['status']=='Fully Sold'


def test_rounding_remainder_never_strands_paise(env):
    a=env['app']()
    env['post'](f"/applications/{a['id']}/allotment",env['f'](quantity=3,actual_debit='300',purchase_charges='0.01',confirmed=True))
    costs=[sell(env,a,1,'150')['cost'] for _ in range(3)]
    assert sum(map(Decimal,costs))==Decimal('300.01')
    assert snap(env)['kpis']['invested']=='0.00'


@pytest.mark.parametrize('share,loss,price,payable',[(2500,0,'150','125.00'),(6000,0,'150','300.00'),(9000,2000,'80','-40.00')])
def test_profit_and_loss_agreements_are_separate(env,share,loss,price,payable):
    a=env['app'](share=share,loss=loss);allot(env,a,10);sell(env,a,10,price)
    assert snap(env)['kpis']['payable']==payable


def test_multiple_participants_same_ipo_are_independent(env):
    a=env['app']();b=env['app'](person=env['other'])
    assert a['id']!=b['id'] and a['ipo_id']==b['ipo_id']
    allot(env,a,10)
    assert len(snap(env)['investments'])==1


def test_capital_return_requires_actual_receipt(env):
    before=snap(env)['kpis']
    r=env['client'].post('/api/v1/capital',json=env['f'](kind='Unused Funds Returned',amount='1000',participant_id=env['pid'],confirmed=False))
    assert r.status_code==422 and snap(env)['kpis']==before
    env['post']('/capital',env['f'](kind='Unused Funds Returned',amount='1000',participant_id=env['pid']))
    assert snap(env)['kpis']['cash']=='6000.00' and snap(env)['kpis']['advances']=='4000.00'


def test_partial_settlement_and_overpayment_rejected(env):
    a=env['app']();allot(env,a,10);sell(env,a,10)
    env['post']('/settlements',env['f'](application_id=a['id'],amount='80',confirmed=True))
    s=snap(env);assert s['kpis']['payable']=='120.00' and s['kpis']['settled']=='80.00'
    response=env['client'].post('/api/v1/settlements',json=env['f'](application_id=a['id'],amount='121',confirmed=True))
    assert response.status_code==422 and snap(env)['kpis']['payable']=='120.00'


def test_receipt_does_not_duplicate_profit(env):
    a=env['app']();allot(env,a,10);t=sell(env,a,10)
    env['post'](f"/trades/{t['id']}/receipt",env['f'](confirmed=True))
    s=snap(env);assert s['kpis']['cash']=='6500.00' and s['kpis']['realized']=='500.00' and s['kpis']['receivables']=='0.00'
    r=env['client'].post(f"/api/v1/trades/{t['id']}/receipt",json=env['f'](confirmed=True))
    assert r.status_code==409


def test_duplicate_idempotency_key_is_rejected(env):
    body=env['f'](kind='Additional Capital',amount='123.45')
    env['post']('/capital',body)
    r=env['client'].post('/api/v1/capital',json=body)
    assert r.status_code==409 and snap(env)['kpis']['capital']=='10123.45'


def test_participant_read_write_export_and_attachment_isolation(env):
    own=env['app']();other=env['app'](person=env['other'])
    c=TestClient(main.app);c.headers['X-Requested-With']='IPO-Ledger'
    c.post('/api/v1/auth/login',json={'email':'person@test.local','password':'SecureTest!123'})
    s=c.get('/api/v1/snapshot').json()
    assert len(s['people'])==1 and len(s['applications'])==1 and s['kpis']['capital'] is None
    assert c.get(f"/api/v1/people/{env['other']}").status_code==404
    assert c.get(f"/api/v1/applications/{other['id']}/attachments").status_code==404
    assert c.post('/api/v1/capital',json=env['f'](kind='Additional Capital',amount='100')).status_code==403
    assert c.get(f"/api/v1/reports/ledger.csv?participant_id={env['other']}").status_code==403
    assert c.get('/api/v1/reports/participant.csv').status_code==200


def test_invalid_profit_share_total_and_unknown_references(env):
    a=env['app']()
    body={'ipo_id':a['ipo_id'],'participant_id':env['pid'],'holder_id':env['pid'],'beneficial_owner_id':env['pid'],
        'reference':'INVALID-SPLIT','applied_date':'2026-01-03','lots':1,'bid':'100','participant_bps':4000,'owner_bps':7000,
        'agreement_reference':'AGREEMENT','loss_reference':'LOSS-AGREEMENT','effective_date':'2026-01-01'}
    assert env['client'].post('/api/v1/applications',json=body).status_code==422
    body.update(participant_bps=3000,participant_id='unknown-person')
    assert env['client'].post('/api/v1/applications',json=body).status_code==404
    assert env['client'].post('/api/v1/trades',json=env['f'](application_id='unknown',quantity=1,price='100')).status_code==404


def test_failed_database_write_rolls_back_financial_operation(env,monkeypatch):
    before=snap(env)
    def failing_audit(db,*args,**kwargs):
        # Fail a real constraint after journal state has been flushed.
        db.add(LedgerEntry(journal_id='missing-journal',account_code='bank',signed_paise=1));db.flush()
    monkeypatch.setattr(ledger,'audit',failing_audit)
    r=env['client'].post('/api/v1/capital',json=env['f'](kind='Additional Capital',amount='999'))
    assert r.status_code==409
    after=snap(env)
    assert after['kpis']==before['kpis'] and len(after['journals'])==len(before['journals'])


def test_mobile_and_web_use_same_source_and_rotate_refresh(env):
    c=TestClient(main.app)
    login=c.post('/api/v1/auth/login',json={'email':'admin@test.local','password':'SecureTest!123','mobile':True}).json()
    c.headers['Authorization']='Bearer '+login['access_token']
    env['post']('/capital',env['f'](kind='Additional Capital',amount='777'))
    assert c.get('/api/v1/snapshot').json()['kpis']['capital']=='10777.00'
    result=c.post('/api/v1/auth/refresh',headers={'X-Refresh-Token':login['refresh_token']})
    assert result.status_code==200
    assert c.get('/api/v1/snapshot').status_code==401
    c.headers['Authorization']='Bearer '+result.json()['access_token']
    assert c.get('/api/v1/snapshot').status_code==200
    assert c.post('/api/v1/auth/refresh',headers={'X-Refresh-Token':login['refresh_token']}).status_code==401


def test_every_journal_and_holdings_reconcile(env):
    a=env['app']();allot(env,a,20);t=sell(env,a,7,'123.45','9.87')
    env['post'](f"/trades/{t['id']}/receipt",env['f'](confirmed=True))
    env['post']('/settlements',env['f'](application_id=a['id'],amount='20',confirmed=True))
    with env['factory']() as db:
        for j in db.scalars(select(Journal)):
            assert db.scalar(select(func.sum(LedgerEntry.signed_paise)).where(LedgerEntry.journal_id==j.id))==0
        assert ledger.balance(db,'investments')==sum(i.remaining_cost_paise for i in db.scalars(select(Investment)))
        assert ledger.balance(db,'bank')+ledger.balance(db,'advances')+ledger.balance(db,'investments')+ledger.balance(db,'receivables')==1000000+int(Decimal(t['pnl'])*100)-2000


def test_validation_oversell_negative_allotment_and_review_gate(env):
    a=env['app'](approved=False)
    r=env['client'].post(f"/api/v1/applications/{a['id']}/status",json={'status':'Submitted','reference':'ATTEMPT'})
    assert r.status_code==409
    a=env['app']()
    assert env['client'].post(f"/api/v1/applications/{a['id']}/allotment",json=env['f'](quantity=-1,actual_debit='100',confirmed=True)).status_code==422
    allot(env,a,10)
    assert env['client'].post('/api/v1/trades',json=env['f'](application_id=a['id'],quantity=11,price='150')).status_code==422


@pytest.mark.parametrize('fmt,signature',[('csv',b'\xef\xbb\xbf'),('xlsx',b'PK'),('pdf',b'%PDF')])
def test_real_export_formats(env,fmt,signature):
    r=env['client'].get(f'/api/v1/reports/ledger.{fmt}')
    assert r.status_code==200 and r.content.startswith(signature)
    if fmt=='xlsx':
        from openpyxl import load_workbook
        assert load_workbook(io.BytesIO(r.content)).active.max_row>2


def test_correction_preserves_original_and_rejects_repeated_reversal(env):
    j=env['post']('/capital',env['f'](kind='Additional Capital',amount='100'))
    body=env['f'](reason='Duplicate contribution entered in error')
    env['post'](f"/journals/{j['id']}/reverse",body)
    assert snap(env)['kpis']['capital']=='10000.00'
    assert any(x['id']==j['id'] for x in snap(env)['journals'])
    assert env['client'].post(f"/api/v1/journals/{j['id']}/reverse",json=env['f'](reason='Another correction attempt')).status_code==409


def test_evidence_is_validated_and_downloadable(env):
    a=env['app']();c=env['client']
    bad=c.post(f"/api/v1/applications/{a['id']}/attachments",files={'file':('bad.pdf',b'not a pdf','application/pdf')})
    assert bad.status_code==422
    good=c.post(f"/api/v1/applications/{a['id']}/attachments",files={'file':('receipt.pdf',b'%PDF-1.7\nfixture','application/pdf')})
    assert good.status_code==201
    assert c.get('/api/v1/attachments/'+good.json()['id']).content.startswith(b'%PDF')


def test_csrf_rejects_cookie_write_without_custom_header(env):
    env['client'].headers.pop('X-Requested-With')
    assert env['client'].post('/api/v1/people',json={'name':'CSRF'}).status_code==403


def test_linked_corrections_reverse_dependencies_and_preserve_history(env):
    a=env['app']();allot(env,a,10);t=sell(env,a,4,'150','1')
    env['post'](f"/trades/{t['id']}/receipt",env['f'](confirmed=True))
    env['post']('/settlements',env['f'](application_id=a['id'],amount='50',confirmed=True))
    journals=snap(env)['journals']
    sale=next(j for j in journals if j['kind']=='Shares sold')
    receipt=next(j for j in journals if j['kind']=='Sale proceeds received')
    settlement=next(j for j in journals if j['kind']=='Profit settlement recorded')
    acquisition=next(j for j in journals if j['kind']=='Allotment debit confirmed')
    def reverse(j,expected=201):
        return env['post'](f"/journals/{j['id']}/reverse",env['f'](reason='Verified correction to original source record'),expected)
    reverse(sale,409) # Receipt must be undone first.
    reverse(receipt)
    reverse(sale,409) # Payment must be undone before entitlement.
    reverse(settlement)
    reverse(sale)
    s=snap(env)
    assert s['investments'][0]['remaining_qty']==10 and s['investments'][0]['remaining_cost']=='1000.00'
    assert s['kpis']['payable']=='0.00' and s['kpis']['realized']=='0.00'
    assert not s['trades'] and not s['settlements']
    reverse(acquisition)
    s=snap(env)
    assert s['kpis']['advances']=='5000.00' and s['kpis']['invested']=='0.00'
    assert not s['investments']
    # Corrected re-entry keeps every original journal and source record.
    allot(env,a,5)
    s=snap(env)
    assert s['investments'][0]['quantity']==5 and s['kpis']['invested']=='500.00'
    assert s['reconciliation']['balanced'] and s['reconciliation']['holdings_match']
    assert all(any(j['id']==original['id'] for j in s['journals']) for original in journals)
    with env['factory']() as db:
        assert db.get(Trade,t['id']).reversed
        assert db.scalar(select(func.count()).select_from(Settlement))==1


def test_acquisition_correction_rejects_unsafely_linked_trades(env):
    a=env['app']();allot(env,a,10);sell(env,a,1)
    j=next(j for j in snap(env)['journals'] if j['kind']=='Allotment debit confirmed')
    r=env['client'].post(f"/api/v1/journals/{j['id']}/reverse",json=env['f'](reason='Correcting an acquisition with open dependent trades'))
    assert r.status_code==409
    assert snap(env)['investments'][0]['remaining_qty']==9


@pytest.mark.skipif(not os.getenv('TEST_DATABASE_URL'),reason='PostgreSQL deferred-constraint integration test')
def test_postgresql_rejects_unbalanced_journal_at_commit(env):
    before=snap(env)['kpis']
    with pytest.raises(Exception,match='balanced'):
        with env['factory'].begin() as db:
            admin=db.scalar(select(User).where(User.role=='admin'))
            j=Journal(kind='Other Adjustment',date=date(2026,1,10),reference='INVALID-DIRECT-WRITE',
                      idempotency_key='invalid-direct-write',created_by=admin.id)
            db.add(j);db.flush()
            db.add_all([LedgerEntry(journal_id=j.id,account_code='bank',signed_paise=100),
                        LedgerEntry(journal_id=j.id,account_code='capital',signed_paise=-99)])
    assert snap(env)['kpis']==before


@pytest.mark.skipif(not os.getenv('TEST_DATABASE_URL'),reason='Concurrent financial-write integration test uses real PostgreSQL connections')
def test_concurrent_sales_cannot_oversell(env):
    from concurrent.futures import ThreadPoolExecutor
    a=env['app']();allot(env,a,10)
    login=env['client'].post('/api/v1/auth/login',json={'email':'admin@test.local','password':'SecureTest!123','mobile':True}).json()
    bodies=[env['f'](application_id=a['id'],quantity=7,price='150') for _ in range(2)]
    # Do not start application lifespan against the real workspace in the test client.
    def isolated_submit(body):
        c=TestClient(main.app)
        try:return c.post('/api/v1/trades',json=body,headers={'Authorization':'Bearer '+login['access_token']}).status_code
        finally:c.close()
    with ThreadPoolExecutor(max_workers=2) as pool:
        results=list(pool.map(isolated_submit,bodies))
    assert sorted(results)==[201,422]
    s=snap(env)
    assert s['investments'][0]['remaining_qty']==3 and s['kpis']['invested']=='300.00'
    assert s['reconciliation']['balanced'] and s['reconciliation']['holdings_match']


def test_database_evidence_survives_filesystem_loss_and_is_private(env, monkeypatch, tmp_path):
    from backend.app.models import AttachmentContent
    monkeypatch.setattr(main, 'EVIDENCE_STORAGE', 'database')
    monkeypatch.setattr(main, 'STORAGE', tmp_path / 'unused')
    own, other = env['app'](), env['app'](person=env['other'])
    client = env['client']
    raw = b'%PDF-1.7\nprivate-durable-evidence'
    def upload(app):
        response = client.post(f"/api/v1/applications/{app['id']}/attachments", files={'file':('receipt.pdf', raw, 'application/pdf')})
        assert response.status_code == 201, response.text
        return response.json()['id']
    own_id, other_id = upload(own), upload(other)
    assert not main.STORAGE.exists()
    assert client.get('/api/v1/attachments/' + own_id).content == raw
    with env['factory']() as db:
        assert db.get(AttachmentContent, own_id).content == raw
    participant = TestClient(main.app)
    participant.headers['X-Requested-With'] = 'IPO-Ledger'
    participant.post('/api/v1/auth/login', json={'email':'person@test.local','password':'SecureTest!123'})
    assert participant.get('/api/v1/attachments/' + own_id).content == raw
    assert participant.get('/api/v1/attachments/' + other_id).status_code == 404
    participant.close()


def test_database_evidence_and_metadata_roll_back_together(env, monkeypatch):
    from backend.app.models import Attachment, AttachmentContent
    monkeypatch.setattr(main, 'EVIDENCE_STORAGE', 'database')
    app = env['app']()
    def fail_audit(*args, **kwargs):
        raise RuntimeError('Simulated failed audit')
    monkeypatch.setattr(ledger, 'audit', fail_audit)
    response = env['client'].post(f"/api/v1/applications/{app['id']}/attachments", files={'file':('receipt.pdf', b'%PDF-1.7\nrollback', 'application/pdf')})
    assert response.status_code == 500
    with env['factory']() as db:
        assert db.scalar(select(func.count()).select_from(Attachment)) == 0
        assert db.scalar(select(func.count()).select_from(AttachmentContent)) == 0


def test_commit_finishes_before_success_response_is_sent(env):
    events = []
    def transaction():
        with env['factory']() as db:
            with db.begin():
                yield db
            events.append('committed')
    main.app.dependency_overrides[main.db_session] = transaction
    class ObserveResponse:
        async def __call__(self, scope, receive, send):
            async def observe(message):
                if message['type'] == 'http.response.start':
                    events.append('response')
                    assert 'committed' in events, 'Success must wait for the transaction commit'
                await send(message)
            await main.app(scope, receive, observe)
    client = TestClient(ObserveResponse(), raise_server_exceptions=False)
    client.cookies.update(env['client'].cookies)
    client.headers['X-Requested-With'] = 'IPO-Ledger'
    response = client.post('/api/v1/people', json={'name':'Commit ordering check'})
    assert response.status_code == 201, response.text
    assert events == ['committed', 'response']
    with env['factory']() as db:
        assert db.scalar(select(Participant).where(Participant.id == response.json()['id'])).name == 'Commit ordering check'
    client.close()


def test_vercel_evidence_cap_and_streamed_downloads(env, monkeypatch):
    monkeypatch.setenv('VERCEL', '1')
    monkeypatch.setattr(main, 'EVIDENCE_STORAGE', 'database')
    monkeypatch.setattr(main, 'EVIDENCE_MAX_BYTES', 4 * 1024 * 1024)
    app = env['app']()
    client = env['client']
    too_large = client.post(f"/api/v1/applications/{app['id']}/attachments",
                           files={'file':('large.pdf', b'%PDF-' + b'x' * (4 * 1024 * 1024), 'application/pdf')})
    assert too_large.status_code == 422 and '4 MB' in too_large.json()['detail']
    good = client.post(f"/api/v1/applications/{app['id']}/attachments",
                       files={'file':('small.pdf', b'%PDF-1.7\nstreamed', 'application/pdf')})
    assert good.status_code == 201
    download = client.get('/api/v1/attachments/' + good.json()['id'])
    assert download.status_code == 200 and download.content == b'%PDF-1.7\nstreamed'
    assert 'content-length' not in download.headers
    report = client.get('/api/v1/reports/ledger.pdf')
    assert report.status_code == 200 and report.content.startswith(b'%PDF')
    assert 'content-length' not in report.headers


def test_vercel_live_stream_finishes_before_function_deadline(env, monkeypatch):
    import asyncio
    from types import SimpleNamespace
    monkeypatch.setenv('VERCEL', '1')
    monkeypatch.setattr(main, 'SessionLocal', env['factory'])
    clock = iter([0, 241])
    monkeypatch.setattr(main, 'time', SimpleNamespace(monotonic=lambda:next(clock)))
    class Request:
        headers = {}
        cookies = {'ipo_session':env['client'].cookies.get('ipo_session')}
        async def is_disconnected(self):
            return False
    response = main.events(Request())
    async def consume():
        return [chunk async for chunk in response.body_iterator]
    assert asyncio.run(consume()) == []


def test_admin_password_reset_revokes_sessions_and_preserves_ledger(env):
    from backend.app.reset_admin_password import reset_admin_password, ACTION
    from backend.app.models import SessionToken
    before = snap(env)
    password = 'orbit246'
    assert reset_admin_password(' ADMIN@TEST.LOCAL ', password, 'test-recovery-1', env['factory']) is True
    assert env['client'].get('/api/v1/snapshot').status_code == 401
    assert env['client'].post('/api/v1/auth/login', json={'email':'admin@test.local','password':'SecureTest!123'}).status_code == 401
    assert env['client'].post('/api/v1/auth/login', json={'email':'admin@test.local','password':password}).status_code == 200
    after = snap(env)
    assert before['journals'] == after['journals'] and before['kpis'] == after['kpis']
    with env['factory']() as db:
        event = db.scalar(select(AuditLog).where(AuditLog.action == ACTION))
        assert event is not None and password not in event.detail and 'scrypt' not in event.detail
    # Repeated builds must not change the password or revoke the newly created session.
    assert reset_admin_password('admin@test.local', 'DifferentPassword!456', 'test-recovery-1', env['factory']) is False
    assert env['client'].get('/api/v1/snapshot').status_code == 200
    assert env['client'].post('/api/v1/auth/login', json={'email':'admin@test.local','password':password}).status_code == 200


def test_admin_recovery_cannot_reset_participant_or_unknown_account(env):
    from backend.app.reset_admin_password import reset_admin_password
    for email in ('person@test.local', 'missing@test.local'):
        with pytest.raises(ValueError, match='No unique administrator'):
            reset_admin_password(email, 'RecoveryPassword!123', 'test-recovery-2', env['factory'])
    assert env['client'].get('/api/v1/snapshot').status_code == 200


@pytest.mark.parametrize('password', ['short12', 'x' * 201])
def test_admin_recovery_rejects_out_of_range_password_without_changing_account(env, password):
    from backend.app.reset_admin_password import reset_admin_password
    with pytest.raises(ValueError, match='between 8 and 200'):
        reset_admin_password('admin@test.local', password, 'invalid-length-1', env['factory'])
    assert env['client'].get('/api/v1/snapshot').status_code == 200
    assert env['client'].post('/api/v1/auth/login',json={'email':'admin@test.local','password':'SecureTest!123'}).status_code == 200


def test_participant_can_sign_in_with_simple_eight_character_password(env):
    body = {'participant_id':env['other'], 'email':'new-person@test.local', 'password':'short12'}
    assert env['client'].post('/api/v1/participant-accounts',json=body).status_code == 422
    body['password'] = 'orbit246'
    assert env['client'].post('/api/v1/participant-accounts',json=body).status_code == 201
    assert env['client'].post('/api/v1/auth/login',json={'email':body['email'],'password':body['password']}).status_code == 200
    assert env['client'].get('/api/v1/snapshot').json()['user']['role'] == 'participant'


def test_admin_recovery_rolls_back_password_and_session_changes_on_audit_failure(env, monkeypatch):
    from backend.app import reset_admin_password as recovery
    def fail_audit(*args, **kwargs):
        raise RuntimeError('Simulated recovery audit failure')
    monkeypatch.setattr(recovery, 'audit', fail_audit)
    with pytest.raises(RuntimeError):
        recovery.reset_admin_password('admin@test.local', 'RecoveryPassword!123', 'test-recovery-3', env['factory'])
    assert env['client'].get('/api/v1/snapshot').status_code == 200
    assert env['client'].post('/api/v1/auth/login',json={'email':'admin@test.local','password':'SecureTest!123'}).status_code == 200


def test_password_whitespace_is_not_silently_changed_at_sign_in(env):
    password = '  ExactPassword!123  '
    with env['factory'].begin() as db:
        admin = db.scalar(select(User).where(User.role == 'admin'))
        admin.password_hash = hash_password(password)
    assert env['client'].post('/api/v1/auth/login',json={'email':'admin@test.local','password':password}).status_code == 200
    assert env['client'].post('/api/v1/auth/login',json={'email':'admin@test.local','password':password.strip()}).status_code == 401
