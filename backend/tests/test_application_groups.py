import uuid

import pytest
from sqlalchemy import select, func

from backend.app.models import Application, AuditLog, ProfitAgreement
from backend.tests.test_workflows import env, snap


def registration(e, **changes):
    base = {'ipo_id': e['ipo']['id'], 'applied_date': '2026-01-03', 'lots': 2, 'bid': '100',
            'participant_bps': 4000, 'owner_bps': 6000, 'loss_participant_bps': 0,
            'agreement_reference': 'SIGNED-PROFIT', 'loss_reference': 'SIGNED-LOSS', 'effective_date': '2026-01-01'}
    return {'request_id': str(uuid.uuid4()), 'applications': [
        {**base, 'participant_id': person, 'holder_id': person, 'beneficial_owner_id': person, **changes}
        for person in (e['pid'], e['other'])]}


def update(e, apps, action='not_allotted', **changes):
    return {'request_id': str(uuid.uuid4()), 'ipo_id': e['ipo']['id'],
            'application_ids': [a['id'] for a in apps], 'action': action, 'date': '2026-01-10',
            'confirmed': True, **changes}


def simple_registration(e):
    body = registration(e)
    for item in body['applications']:
        for field in ('participant_bps', 'owner_bps', 'loss_participant_bps', 'agreement_reference', 'loss_reference', 'effective_date'):
            item.pop(field)
    return body


def test_group_registration_generates_references_and_retry_preserves_frozen_agreements(env):
    body = registration(env)
    apps = env['post']('/application-groups/register', body)
    assert len({a['reference'] for a in apps}) == 2
    assert all(a['reference'].startswith('APP-') and a['status'] == 'Draft' for a in apps)
    assert all(a['amount'] == '2000.00' for a in apps)
    before = snap(env)
    assert env['post']('/application-groups/register', body) == apps
    assert snap(env)['activity'] == before['activity']
    with env['factory']() as db:
        agreements = db.scalars(select(ProfitAgreement)).all()
        assert len(agreements) == 2
        assert all(g.reference == 'SIGNED-PROFIT' and g.loss_reference == 'SIGNED-LOSS'
                   and g.participant_bps == 4000 and g.loss_participant_bps == 0 for g in agreements)
    body['applications'][0]['lots'] = 3
    env['post']('/application-groups/register', body, 409)
    env['post']('/application-groups/register', registration(env), 409)


def test_group_registration_rolls_back_every_application_and_audit_on_late_error(env):
    body = registration(env)
    body['applications'][1]['bid'] = '101'
    before = snap(env)
    env['post']('/application-groups/register', body, 422)
    after = snap(env)
    assert after['applications'] == before['applications']
    assert after['activity'] == before['activity']
    with env['factory']() as db:
        assert db.scalar(select(func.count()).select_from(ProfitAgreement)) == 0


def test_zero_results_need_no_agreements_review_or_fictional_bank_history(env):
    apps = env['post']('/application-groups/register', simple_registration(env))
    before = snap(env)
    body = update(env, apps)
    results = env['post']('/application-groups/update', body, 200)
    assert all(a['status'] == 'Not Allotted' and not a['block_confirmed'] and not a['unblocked'] for a in results)
    assert all(a['compliance_status'] == 'Pending' for a in results)
    assert all(a['allotted_qty'] == 0 and a['debit'] == '0.00' for a in results)
    after = snap(env)
    assert after['journals'] == before['journals']
    assert after['agreements'] == before['agreements'] == []
    assert not any(issue['title'] == 'Professional review required' for issue in after['reconciliation']['issues'])
    assert not after['investments']
    assert after['kpis']['cash'] == before['kpis']['cash']
    assert after['kpis']['advances'] == before['kpis']['advances']
    assert env['post']('/application-groups/update', body, 200) == results
    assert snap(env)['activity'] == after['activity']
    env['post'](f"/applications/{apps[1]['id']}/reconcile", {}, 200)


@pytest.mark.parametrize('change', [
    {'confirmed': False}, {'date': '2026-01-02'}, {'date': '2099-01-01'},
    {'application_ids': ['missing']}, {'ipo_id': 'missing'},
])
def test_group_result_rejects_invalid_confirmation_dates_and_scope(env, change):
    apps = [env['app'](), env['app'](person=env['other'])]
    before = snap(env)
    response = env['client'].post('/api/v1/application-groups/update', json=update(env, apps, **change))
    assert response.status_code in (404, 422)
    after = snap(env)
    assert after['applications'] == before['applications'] and after['activity'] == before['activity']


def test_shared_review_is_explicit_and_cannot_rewrite_a_submitted_review(env):
    draft = env['app'](approved=False)
    submitted = env['app'](person=env['other'])
    before = snap(env)
    env['post']('/application-groups/update', update(env, [draft], 'review'), 422)
    env['post']('/application-groups/update', update(env, [draft, submitted], 'review', reference='Reviewed by professional'), 409)
    assert snap(env)['applications'] == before['applications']
    assert snap(env)['activity'] == before['activity']


def test_unblock_is_separate_atomic_and_never_posts_a_return(env):
    apps = [env['app'](), env['app'](person=env['other'])]
    env['post']('/application-groups/update', update(env, apps), 200)
    before = snap(env)
    body = update(env, apps, 'unblock')
    result = env['post']('/application-groups/update', body, 200)
    assert all(a['unblocked'] and a['blocked'] == '0.00' for a in result)
    after = snap(env)
    assert after['kpis']['blocked'] == '0.00'
    assert after['kpis']['cash'] == before['kpis']['cash'] and after['kpis']['advances'] == before['kpis']['advances']
    assert after['journals'] == before['journals']
    assert env['post']('/application-groups/update', body, 200) == result
    env['post']('/application-groups/update', update(env, apps, 'unblock'), 409)


def test_single_application_reference_is_optional_and_explicit_references_still_work(env):
    body = registration(env)['applications'][0]
    result = env['post']('/applications', body)
    assert result['reference'].startswith('APP-')
    result = env['post']('/applications', {**body, 'reference': 'BROKER-REAL-123'})
    assert result['reference'] == 'BROKER-REAL-123'


def test_group_endpoints_are_admin_only(env):
    client = env['client']
    client.post('/api/v1/auth/logout', json={})
    assert client.post('/api/v1/application-groups/register', json=registration(env)).status_code == 401
    client.post('/api/v1/auth/login', json={'email': 'person@test.local', 'password': 'SecureTest!123'})
    assert client.post('/api/v1/application-groups/register', json=registration(env)).status_code == 403
    assert client.post('/api/v1/application-groups/update', json=update(env, [])).status_code == 403
    assert client.post('/api/v1/capital/batch', json={
        'request_id': str(uuid.uuid4()), 'kind': 'Advance to Participant', 'date': '2026-01-10',
        'reference': 'PARTICIPANT-BLOCK', 'confirmed': True, 'items': [{'participant_id': env['pid'], 'amount': '100'}],
    }).status_code == 403


def test_group_registration_can_mark_mandates_blocked_without_moving_cash(env):
    before = snap(env)
    body = simple_registration(env)
    for item in body['applications']:
        item['block_confirmed'] = True
    apps = env['post']('/application-groups/register', body)
    assert all(a['block_confirmed'] and a['blocked'] == '2000.00' and a['mandate_status'] == 'Confirmed' for a in apps)
    assert all(a['status'] == 'Draft' and a['compliance_status'] == 'Pending' for a in apps)
    after = snap(env)
    assert after['kpis']['blocked'] == '4000.00'
    assert after['kpis']['applied_total'] == '4000.00'
    assert all(p['blocked'] == '2000.00' for p in after['people'])
    assert after['kpis']['cash'] == before['kpis']['cash']
    assert after['kpis']['advances'] == before['kpis']['advances']
    assert after['journals'] == before['journals']


def test_group_block_works_on_not_allotted_and_rejects_repeats(env):
    apps = env['post']('/application-groups/register', simple_registration(env))
    env['post']('/application-groups/update', update(env, apps, 'not_allotted'), 200)
    before = snap(env)
    body = update(env, apps, 'block')
    blocked = env['post']('/application-groups/update', body, 200)
    assert all(a['status'] == 'Not Allotted' and a['block_confirmed'] and a['blocked'] == '2000.00' for a in blocked)
    after = snap(env)
    assert after['kpis']['blocked'] == '4000.00'
    assert after['kpis']['cash'] == before['kpis']['cash']
    assert after['kpis']['advances'] == before['kpis']['advances']
    assert after['journals'] == before['journals']
    assert env['post']('/application-groups/update', body, 200) == blocked
    env['post']('/application-groups/update', update(env, apps, 'block'), 409)


def test_unblock_works_on_not_allotted_without_prior_block_and_never_moves_cash(env):
    apps = env['post']('/application-groups/register', simple_registration(env))
    env['post']('/application-groups/update', update(env, apps, 'not_allotted'), 200)
    before = snap(env)
    body = update(env, apps, 'unblock')
    result = env['post']('/application-groups/update', body, 200)
    assert all(a['unblocked'] and a['blocked'] == '0.00' and a['mandate_status'] == 'Unblocked' for a in result)
    after = snap(env)
    assert after['kpis']['blocked'] == '0.00'
    assert after['kpis']['cash'] == before['kpis']['cash']
    assert after['kpis']['advances'] == before['kpis']['advances']
    assert after['journals'] == before['journals']
    assert env['post']('/application-groups/update', body, 200) == result
    env['post']('/application-groups/update', update(env, apps, 'unblock'), 409)


def test_capital_batch_advances_and_returns_are_atomic_and_idempotent(env):
    before = snap(env)
    batch_req = {
        'request_id': str(uuid.uuid4()),
        'kind': 'Advance to Participant',
        'date': '2026-01-10',
        'reference': 'UPI-BATCH-ADV',
        'confirmed': True,
        'items': [
            {'participant_id': env['pid'], 'amount': '1500.00'},
            {'participant_id': env['other'], 'amount': '1500.00'},
        ],
    }
    journals = env['post']('/capital/batch', batch_req, 201)
    assert len(journals) == 2
    assert env['post']('/capital/batch', batch_req, 201) == journals
    after = snap(env)
    assert after['kpis']['cash'] == '2000.00'
    assert after['kpis']['advances'] == '8000.00'
    assert after['reconciliation']['balanced']
    assert len(after['journals']) == len(before['journals']) + 2

    # Unconfirmed batch is rejected.
    env['post']('/capital/batch', {**batch_req, 'request_id': str(uuid.uuid4()), 'confirmed': False}, 422)

    # Atomic rollback if one item exceeds available cash (2000.00 remaining).
    env['post']('/capital/batch', {
        'request_id': str(uuid.uuid4()),
        'kind': 'Advance to Participant',
        'date': '2026-01-10',
        'reference': 'UPI-BATCH-OVER',
        'confirmed': True,
        'items': [
            {'participant_id': env['pid'], 'amount': '1500.00'},
            {'participant_id': env['other'], 'amount': '1000.00'},
        ],
    }, 422)
    assert snap(env)['kpis']['cash'] == '2000.00'
    assert len(snap(env)['journals']) == len(after['journals'])

    # Batch return reduces advances atomically and rejects partial over-return.
    env['post']('/capital/batch', {
        'request_id': str(uuid.uuid4()),
        'kind': 'Unused Funds Returned',
        'date': '2026-01-10',
        'reference': 'UPI-BATCH-RET-OVER',
        'confirmed': True,
        'items': [
            {'participant_id': env['pid'], 'amount': '500.00'},
            {'participant_id': env['other'], 'amount': '2000.00'},
        ],
    }, 422)
    assert snap(env)['kpis']['advances'] == '8000.00'

    env['post']('/capital/batch', {
        'request_id': str(uuid.uuid4()),
        'kind': 'Unused Funds Returned',
        'date': '2026-01-10',
        'reference': 'UPI-BATCH-RET',
        'confirmed': True,
        'items': [
            {'participant_id': env['pid'], 'amount': '1500.00'},
            {'participant_id': env['other'], 'amount': '1500.00'},
        ],
    }, 201)
    final_snap = snap(env)
    assert final_snap['kpis']['cash'] == '5000.00'
    assert final_snap['kpis']['advances'] == '5000.00'
    assert final_snap['reconciliation']['balanced']
