"""Read-only IPOji previews. Imported values are never persisted automatically."""
import json
import re
import time
from datetime import date, datetime
from decimal import Decimal, InvalidOperation
from html.parser import HTMLParser
from urllib.parse import urlsplit
from zoneinfo import ZoneInfo

import httpx


class ImportFailure(ValueError):
    pass


INTEGER = r'(?:\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3}|\d{1,9})'


def source_url(value: str) -> str:
    try:
        url = urlsplit(value.strip())
        valid = (url.scheme == 'https' and url.hostname in {'ipoji.com', 'www.ipoji.com'}
                 and not url.username and not url.password and url.port in (None, 443)
                 and re.fullmatch(r'/ipo/[a-z0-9]+(?:-[a-z0-9]+)*/?', url.path))
    except ValueError:
        valid = False
    if not valid:
        raise ImportFailure('Paste an HTTPS IPO detail link from ipoji.com, such as https://www.ipoji.com/ipo/company-ipo.')
    return 'https://www.ipoji.com' + url.path.rstrip('/')


def fetch_page(url: str) -> str:
    """Only fetch canonical, allowlisted URLs; never follow an external redirect."""
    url = source_url(url)
    started = time.monotonic()
    try:
        with httpx.Client(timeout=httpx.Timeout(8, connect=5), follow_redirects=False, trust_env=False) as client:
            with client.stream('GET', url, headers={'User-Agent': 'Ledger/1.0 IPO details preview', 'Accept': 'text/html'}) as response:
                if response.status_code != 200:
                    raise ImportFailure('IPOji could not provide this page. Check the link or enter the details manually.')
                if 'text/html' not in response.headers.get('content-type', '').lower():
                    raise ImportFailure('The link did not return an IPO detail page.')
                content = bytearray()
                for chunk in response.iter_bytes(chunk_size=8192):
                    content.extend(chunk)
                    if len(content) > 2_000_000 or time.monotonic() - started > 15:
                        raise ImportFailure('The IPOji page took too long or was too large. Please enter the details manually.')
                return content.decode('utf-8', errors='replace')
    except httpx.HTTPError as exc:
        raise ImportFailure('Could not reach IPOji. Try again shortly, or enter the details manually.') from exc


class PageData(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.scripts = []
        self.script = None
        self.tag = None
        self.text = []
        self.label = ''
        self.facts = {}
        self.summary = {}

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if attrs.get('data-testid') == 'ipo-summary-card':
            self.summary = attrs
        if tag == 'script' and attrs.get('type') == 'application/ld+json':
            self.script = []
        if tag in ('dt', 'dd'):
            self.tag, self.text = tag, []

    def handle_data(self, data):
        if self.script is not None:
            self.script.append(data)
        elif self.tag:
            self.text.append(data)

    def handle_endtag(self, tag):
        if tag == 'script' and self.script is not None:
            try:
                # Decimal prevents a JSON numeric price from becoming a float.
                self.scripts.append(json.loads(''.join(self.script), parse_float=Decimal))
            except (ValueError, RecursionError):
                pass
            self.script = None
        if tag == self.tag:
            text = ' '.join(''.join(self.text).split())
            if tag == 'dt':
                self.label = text.lower()
            elif self.label:
                self.facts[self.label] = text
            self.tag = None


def documents(value):
    if isinstance(value, list):
        for item in value:
            yield from documents(item)
    elif isinstance(value, dict):
        yield value
        # JSON-LD can wrap the same objects in @graph.
        yield from documents(value.get('@graph', []))


def parse_page(html: str, url: str, as_of: date | None = None) -> dict:
    url = source_url(url)
    page = PageData()
    try:
        page.feed(html)
        docs = list(documents(page.scripts))
    except (ValueError, RecursionError) as exc:
        raise ImportFailure('Could not read the IPO page. Please enter its details manually.') from exc
    product = next((item for item in docs if item.get('@type') == 'FinancialProduct' and item.get('url') in (url, url + '/')), None)
    if not product:
        raise ImportFailure('This page does not contain supported IPO details. You can still enter them manually.')
    properties = {item['name'].lower(): item.get('value') for item in (product.get('additionalProperty') or []) if isinstance(item, dict) and isinstance(item.get('name'), str)}
    provider = product.get('provider', {})
    issuer = next((item for item in docs if item.get('@id') == provider.get('@id')), {}) if isinstance(provider, dict) else {}
    fields = {}
    name = product.get('name') if isinstance(product.get('name'), str) else ''
    company = issuer.get('name') or page.summary.get('data-ipo-name') or re.sub(r'\s+IPO$', '', name, flags=re.I)
    if isinstance(company, str) and 2 <= len(company.strip()) <= 150:
        fields['company'] = company.strip()
    category = product.get('category') or page.summary.get('data-ipo-board', '')
    if category in ('Mainboard', 'Mainboard IPO', 'SME', 'SME IPO'):
        fields['category'] = 'SME' if category.startswith('SME') else 'Mainboard'
    for key, prop in [('open_date', 'IPO open date'), ('close_date', 'IPO close date'), ('allotment_date', 'IPO allotment date'), ('listing_date', 'IPO listing date')]:
        try:
            fields[key] = date.fromisoformat(str(properties.get(prop.lower(), ''))).isoformat()
        except ValueError:
            pass
    # Parse the explicit price band only, never GMP, face value or a market quote.
    band = properties.get('price band') or page.facts.get('issue price', '')
    band = str(band) if len(str(band)) < 200 else ''
    match = re.fullmatch(rf'\s*₹?\s*({INTEGER}(?:\.\d{{1,2}})?)\s*(?:[-–—]|to)\s*₹?\s*({INTEGER}(?:\.\d{{1,2}})?)(?:\s+per (?:equity )?share)?\s*', band, re.I)
    fixed = re.fullmatch(rf'\s*₹?\s*({INTEGER}(?:\.\d{{1,2}})?)(?:\s+per (?:equity )?share)?\s*', band, re.I)
    if match or fixed:
        try:
            low = Decimal((match or fixed).group(1).replace(',', ''))
            high = Decimal(match.group(2).replace(',', '')) if match else low
            if 0 < low <= high < Decimal('1000000000'):
                fields.update(price_low=f'{low:.2f}', price=f'{high:.2f}')
        except InvalidOperation:
            pass
    lot_text = str(properties.get('lot size') or page.facts.get('lot size', '')).strip()
    lot = re.fullmatch(rf'({INTEGER})(?:\s+shares)?', lot_text, re.I) if len(lot_text) < 40 else None
    if lot and 0 < int(lot.group(1).replace(',', '')) <= 100000000:
        fields['lot_size'] = int(lot.group(1).replace(',', ''))
    registrar = page.facts.get('registrar', '')
    if registrar and len(registrar) <= 150:
        fields['registrar'] = registrar
    # Issue-level dates suggest a status; no participant application is changed.
    today = (as_of or datetime.now(ZoneInfo('Asia/Kolkata')).date()).isoformat()
    if 'open_date' in fields and 'close_date' in fields:
        fields['status'] = ('Upcoming' if today < fields['open_date'] else 'Open' if today <= fields['close_date'] else 'Allotment Pending')
        if fields.get('listing_date') and today >= fields['listing_date']:
            fields['status'] = 'Listed'
    required = ['company', 'category', 'open_date', 'close_date', 'allotment_date', 'listing_date', 'price_low', 'price', 'lot_size']
    missing = [key for key in required if key not in fields]
    if not fields.get('company'):
        raise ImportFailure('The IPO name could not be read. Please enter the details manually.')
    return {'fields': fields, 'source_url': url, 'fetched_at': datetime.now(ZoneInfo('Asia/Kolkata')).isoformat(),
            'missing_fields': missing, 'warnings': ['Review the imported details before saving. Issue status is suggested from the dates; confirm it against the source.']}


def preview(url: str) -> dict:
    url = source_url(url)
    return parse_page(fetch_page(url), url)
