from sqlalchemy import select, func

from backend.app.models import ProfitAgreement
from backend.tests.test_workflows import env, snap, allot, sell
from backend.tests.test_application_groups import simple_registration


def simple_app(e):
    return e['post']('/applications', simple_registration(e)['applications'][0])


def holding(e):
    app = simple_app(e)
    e['post'](f"/applications/{app['id']}/review", {'status': 'Approved', 'reference': 'Actual funding and ownership review', 'date': '2026-01-02'}, 200)
    e['post'](f"/applications/{app['id']}/status", {'status': 'Submitted', 'reference': 'SUBMITTED'}, 200)
    e['post'](f"/applications/{app['id']}/status", {'status': 'Block Confirmed', 'block_amount': '2000', 'reference': 'BANK-BLOCK'}, 200)
    allot(e, app, 10)
    return app


def terms(**changes):
    return {'participant_bps': 2500, 'owner_bps': 7500, 'loss_participant_bps': 5000,
            'effective_date': '2026-01-10', 'confirmed': True, **changes}


def test_tracking_has_no_invented_percentages_and_financial_review_still_applies(env):
    app = simple_app(env)
    snapshot = snap(env)
    assert not snapshot['agreements']
    log = next(a for a in snapshot['activity'] if a['action'] == 'Application registered')
    assert 'participant_bps' not in log['detail']
    env['post'](f"/applications/{app['id']}/status", {'status': 'Submitted', 'reference': 'REAL-SUBMISSION'}, 409)
    env['post'](f"/applications/{app['id']}/allotment", env['f'](quantity=10, actual_debit='1000', confirmed=True), 409)
    env['post'](f"/applications/{app['id']}/status", {'status': 'Not Allotted', 'reference': 'REGISTRAR-NIL'}, 200)
    assert snap(env)['applications'][0]['compliance_status'] == 'Pending'


def test_first_sale_requires_an_explicit_split_and_reuses_it_without_overwriting_history(env):
    app = holding(env)
    before = snap(env)
    env['post']('/trades', env['f'](application_id=app['id'], quantity=5, price='150', charges='1.01'), 409)
    assert snap(env)['journals'] == before['journals']
    assert not snap(env)['agreements']
    trade = env['post']('/trades', env['f'](application_id=app['id'], quantity=5, price='150', charges='1.01', agreement=terms()))
    assert trade['pnl'] == '248.99'
    after = snap(env)
    assert after['kpis']['entitlement'] == '62.25'
    assert after['agreements'][0]['reference'].startswith('Ledger profit split APP-')
    assert after['agreements'][0]['loss_reference'].startswith('Ledger loss split APP-')
    assert after['agreements'][0]['effective_date'] == '2026-01-10'
    assert after['reconciliation']['balanced'] and after['reconciliation']['holdings_match']
    env['post']('/trades', env['f'](application_id=app['id'], quantity=1, price='150', agreement=terms(participant_bps=5000, owner_bps=5000)), 409)
    assert snap(env)['agreements'] == after['agreements']
    sell(env, app, 5)
    assert snap(env)['agreements'] == after['agreements']
    assert len(snap(env)['trades']) == 2


def test_invalid_first_sale_or_unconfirmed_split_leaves_no_agreement_or_audit(env):
    app = holding(env)
    before = snap(env)
    for agreement in [terms(confirmed=False), terms(effective_date='2026-01-11'), terms(participant_bps=2499)]:
        env['post']('/trades', env['f'](application_id=app['id'], quantity=5, price='150', agreement=agreement), 422)
        assert snap(env)['activity'] == before['activity']
        assert snap(env)['investments'] == before['investments']
    with env['factory']() as db:
        assert db.scalar(select(func.count()).select_from(ProfitAgreement)) == 0


def test_legacy_split_and_separate_loss_reference_remain_unchanged(env):
    app = env['app'](loss=3000)
    allot(env, app, 10)
    before = snap(env)['agreements']
    env['post']('/trades', env['f'](application_id=app['id'], quantity=5, price='80', agreement=terms()), 409)
    trade = sell(env, app, 5, price='80')
    assert trade['pnl'] == '-100.00'
    assert snap(env)['kpis']['entitlement'] == '-30.00'
    assert snap(env)['agreements'] == before
