import json
from datetime import date

import httpx
import pytest

from backend.app import ipo_import
from backend.tests.test_workflows import env


URL = 'https://www.ipoji.com/ipo/matangi-rubber-ipo'


def source_html(**changes):
    properties = {'Price band': '₹163-₹172', 'Lot size': '87', 'IPO open date': '2026-12-01',
                  'IPO close date': '2026-12-03', 'IPO allotment date': '2026-12-04', 'IPO listing date': '2026-12-08'}
    properties.update(changes)
    product = {'@type': 'FinancialProduct', 'url': URL, 'name': 'Matangi Rubber IPO', 'category': 'Mainboard IPO',
               'additionalProperty': [{'name': key, 'value': value} for key, value in properties.items() if value is not None]}
    return '<script type="application/ld+json">' + json.dumps({'@graph': [product]}) + '</script><dl><dt>Registrar</dt><dd>Bigshare Services Pvt.Ltd.</dd></dl>'


def test_complete_preview_preserves_exact_prices_and_calendar_dates():
    result = ipo_import.parse_page(source_html(), URL, date(2026, 12, 2))
    assert result['fields'] == {'company': 'Matangi Rubber', 'category': 'Mainboard', 'price_low': '163.00', 'price': '172.00',
                                'lot_size': 87, 'open_date': '2026-12-01', 'close_date': '2026-12-03',
                                'allotment_date': '2026-12-04', 'listing_date': '2026-12-08', 'registrar': 'Bigshare Services Pvt.Ltd.', 'status': 'Open'}
    assert not result['missing_fields']
    assert result['source_url'] == URL


def test_missing_or_invalid_fields_remain_missing_instead_of_being_invented():
    result = ipo_import.parse_page(source_html(**{'IPO allotment date': None, 'IPO listing date': '2026-02-30', 'Price band': 'GMP ₹200', 'Lot size': 'unknown'}), URL)
    assert {'allotment_date', 'listing_date', 'price_low', 'price', 'lot_size'} <= set(result['missing_fields'])
    assert 'listing_date' not in result['fields']


def test_fixed_price_and_paise_are_supported():
    result = ipo_import.parse_page(source_html(**{'Price band': '₹123.45'}), URL, date(2026, 12, 9))
    assert result['fields']['price'] == result['fields']['price_low'] == '123.45'
    assert result['fields']['status'] == 'Listed'


@pytest.mark.parametrize('band,lot', [('₹1,,23-₹200', '1,,000'), ('unknown', '9' * 5000)])
def test_malformed_numbers_are_not_silently_repaired(band, lot):
    result = ipo_import.parse_page(source_html(**{'Price band': band, 'Lot size': lot}), URL)
    assert {'price_low', 'price', 'lot_size'} <= set(result['missing_fields'])


@pytest.mark.parametrize('url', ['http://www.ipoji.com/ipo/test-ipo', 'https://localhost/ipo/test-ipo',
    'https://127.0.0.1/ipo/test-ipo', 'https://www.ipoji.com.evil.test/ipo/test-ipo',
    'https://www.ipoji.com@localhost/ipo/test-ipo', 'https://user:pass@www.ipoji.com/ipo/test-ipo',
    'https://www.ipoji.com:444/ipo/test-ipo', 'https://www.ipoji.com/ipo/../admin',
    'https://www.ipoji.com/ipo/%2e%2e', 'https://www.ipoji.com/blog/test', 'https://www.ipoji.com:bad/ipo/test-ipo'])
def test_untrusted_urls_never_reach_the_network(monkeypatch, url):
    def forbidden(*args, **kwargs):
        pytest.fail('Invalid URL reached the network')
    monkeypatch.setattr(ipo_import.httpx, 'Client', forbidden)
    with pytest.raises(ipo_import.ImportFailure):
        ipo_import.fetch_page(url)


def test_tracking_parameters_are_removed_and_host_is_canonical():
    assert ipo_import.source_url('https://ipoji.com/ipo/matangi-rubber-ipo/?utm_source=share#details') == URL


@pytest.mark.parametrize('scenario', ['redirect', 'timeout', 'oversize', 'not_html'])
def test_network_failures_have_a_manual_entry_fallback(monkeypatch, scenario):
    seen = []
    def serve(request):
        seen.append(str(request.url))
        if scenario == 'timeout':
            raise httpx.ReadTimeout('slow', request=request)
        if scenario == 'redirect':
            return httpx.Response(302, headers={'Location': 'http://127.0.0.1/private'})
        if scenario == 'not_html':
            return httpx.Response(200, headers={'Content-Type': 'application/json'}, text='{}')
        return httpx.Response(200, headers={'Content-Type': 'text/html'}, text='x' * 2_000_001)
    real_client = httpx.Client
    monkeypatch.setattr(ipo_import.httpx, 'Client', lambda **kwargs: real_client(transport=httpx.MockTransport(serve), **kwargs))
    with pytest.raises(ipo_import.ImportFailure):
        ipo_import.fetch_page(URL)
    assert seen == [URL]


def test_unsupported_pages_do_not_produce_plausible_fake_values():
    with pytest.raises(ipo_import.ImportFailure):
        ipo_import.parse_page('<html>Please sign in</html>', URL)


def test_preview_is_admin_only_read_only_and_save_does_not_require_a_symbol(env, monkeypatch):
    client = env['client']
    monkeypatch.setattr(ipo_import, 'fetch_page', lambda url: source_html())
    before = client.get('/api/v1/snapshot').json()
    preview = client.post('/api/v1/ipos/import-preview', json={'url': URL})
    assert preview.status_code == 200, preview.text
    after = client.get('/api/v1/snapshot').json()
    assert after['ipos'] == before['ipos']
    assert after['activity'] == before['activity']
    fields = preview.json()['fields']
    saved = client.post('/api/v1/ipos', json=fields)
    assert saved.status_code == 201, saved.text
    assert saved.json()['symbol'] == 'MATANGI'
    fields['symbol'] = ''
    assert client.post('/api/v1/ipos', json=fields).status_code == 201
    fields['company'] = 'ß' * 15
    label = client.post('/api/v1/ipos', json=fields)
    assert label.status_code == 201, label.text
    assert len(label.json()['symbol']) == 12
    client.post('/api/v1/auth/logout', json={})
    assert client.post('/api/v1/ipos/import-preview', json={'url': URL}).status_code == 401
    client.post('/api/v1/auth/login', json={'email': 'person@test.local', 'password': 'SecureTest!123'})
    assert client.post('/api/v1/ipos/import-preview', json={'url': URL}).status_code == 403
