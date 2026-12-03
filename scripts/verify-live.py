"""Verify one deployed workspace, cookie/bearer access and both live event streams.

Credentials come from a password prompt or process environment, never CLI args.
Only sign-in/sign-out audit activity is created; financial records are read-only.
"""
import argparse
import getpass
import json
import os
import queue
import threading
import time
from urllib.parse import urlsplit

import httpx


def workspace_url(value, allow_local=False):
    parsed = urlsplit(value)
    local = allow_local and parsed.hostname in ('127.0.0.1', 'localhost', '::1')
    if (parsed.scheme != 'https' and not (local and parsed.scheme == 'http')) or not parsed.hostname:
        raise ValueError('Use an HTTPS workspace URL. --allow-local permits loopback HTTP for development.')
    if parsed.username or parsed.password or parsed.query or parsed.fragment or parsed.path not in ('', '/'):
        raise ValueError('Use only the workspace origin, without credentials, query strings or /api/v1.')
    return value.rstrip('/')


def json_response(response):
    if not response.is_success:
        raise RuntimeError('Server returned HTTP ' + str(response.status_code))
    return response.json()


def snapshot_records(snapshot):
    # as_of and authentication audit timestamps legitimately change between calls.
    return {key: snapshot[key] for key in (
        'kpis', 'people', 'ipos', 'applications', 'agreements', 'investments',
        'trades', 'allocations', 'settlements', 'journals')}


def stream_events(client, markers, stop):
    try:
        with client.stream('GET', '/api/v1/events', timeout=httpx.Timeout(90, read=15)) as response:
            if response.status_code != 200 or 'text/event-stream' not in response.headers.get('content-type', ''):
                raise RuntimeError('Authenticated event stream did not open')
            for line in response.iter_lines():
                if stop.is_set():
                    return
                if line.startswith('data:'):
                    markers.put(line[5:].strip())
    except Exception as error:
        if not stop.is_set():
            markers.put(error)


def next_marker(markers, previous=None, timeout=15):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            marker = markers.get(timeout=max(.01, deadline - time.monotonic()))
        except queue.Empty:
            break
        if isinstance(marker, Exception):
            raise RuntimeError('The live stream disconnected') from marker
        if marker != previous:
            return marker
    raise RuntimeError('No live change event arrived within the verification window')


def verify(origin, email, password, allow_demo=False):
    options = dict(base_url=origin, timeout=httpx.Timeout(90), follow_redirects=False,
                   headers={'X-Requested-With': 'IPO-Ledger'})
    clients = [httpx.Client(**options) for _ in range(3)]
    web, mobile, trigger = clients
    authenticated = []
    workers = []
    stop = threading.Event()
    try:
        health = json_response(web.get('/api/v1/health'))
        if health.get('status') != 'ok' or (health.get('demo') and not allow_demo):
            raise RuntimeError('Expected a healthy workspace with demo mode disabled')
        page = web.get('/')
        if page.status_code != 200 or 'text/html' not in page.headers.get('content-type', ''):
            raise RuntimeError('The website is not being served by this workspace')
        release = json_response(web.get('/android-release.json'))
        import re
        if not re.fullmatch(r'/downloads/Ledger-\d+\.\d+\.\d+-testing\.apk', release.get('url', '')):
            raise RuntimeError('Android download manifest is missing or invalid')
        with web.stream('GET', release['url']) as apk:
            if apk.status_code != 200 or 'application/vnd.android.package-archive' not in apk.headers.get('content-type', ''):
                raise RuntimeError('Same-origin Android APK download is unavailable')
            import hashlib
            digest, size = hashlib.sha256(), 0
            for chunk in apk.iter_bytes():
                digest.update(chunk)
                size += len(chunk)
            if size != release['sizeBytes'] or digest.hexdigest() != release['sha256']:
                raise RuntimeError('Downloaded Android APK does not match its manifest')
        json_response(web.post('/api/v1/auth/login', json={'email': email, 'password': password}))
        authenticated.append(web)
        if not web.cookies.get('ipo_session'):
            raise RuntimeError('Web sign-in did not establish a session cookie')
        session = json_response(mobile.post('/api/v1/auth/login', json={'email': email, 'password': password, 'mobile': True}))
        mobile.headers['Authorization'] = 'Bearer ' + session['access_token']
        authenticated.append(mobile)
        first = json_response(web.get('/api/v1/snapshot'))
        second = json_response(mobile.get('/api/v1/snapshot'))
        if first['user']['id'] != second['user']['id'] or snapshot_records(first) != snapshot_records(second):
            raise RuntimeError('Web and Android-style sessions do not see the same records')
        if first['reconciliation'].get('balanced') is not True:
            raise RuntimeError('The workspace reports an unbalanced ledger')

        channels = [queue.Queue(), queue.Queue()]
        for client, channel in zip((web, mobile), channels):
            worker = threading.Thread(target=stream_events, args=(client, channel, stop), daemon=True)
            worker.start()
            workers.append(worker)
        baseline = [next_marker(channel) for channel in channels]
        started = time.monotonic()
        # This audit-only change exercises both delivery paths without adding sample data.
        probe = json_response(trigger.post('/api/v1/auth/login', json={'email': email, 'password': password, 'mobile': True}))
        trigger.headers['Authorization'] = 'Bearer ' + probe['access_token']
        authenticated.append(trigger)
        changed = [next_marker(channel, previous) for channel, previous in zip(channels, baseline)]
        if changed[0] != changed[1]:
            raise RuntimeError('The two clients observed different change versions')
        after_web = json_response(web.get('/api/v1/snapshot'))
        after_mobile = json_response(mobile.get('/api/v1/snapshot'))
        if snapshot_records(first) != snapshot_records(after_web) or snapshot_records(after_web) != snapshot_records(after_mobile):
            raise RuntimeError('Financial records changed during audit-only verification; rerun when the workspace is idle')
        return {'website': 'ok', 'authentication': 'cookie and bearer verified',
                'shared_records': 'match', 'ledger': 'balanced', 'live_events': 'received by both sessions',
                'observed_seconds': round(time.monotonic() - started, 2), 'android_version': release['version'],
                'financial_writes': 0}
    finally:
        stop.set()
        for worker in workers:
            worker.join(timeout=3)
        for client in reversed(authenticated):
            try:
                client.post('/api/v1/auth/logout', json={})
            except Exception:
                pass
        for client in clients:
            client.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('url', help='HTTPS workspace origin, without /api/v1')
    parser.add_argument('--allow-local', action='store_true', help='Allow loopback HTTP and demo data for local verification')
    args = parser.parse_args()
    origin = workspace_url(args.url, args.allow_local)
    email = os.environ.get('LEDGER_VERIFY_EMAIL') or input('Workspace email: ').strip()
    password = os.environ.get('LEDGER_VERIFY_PASSWORD') or getpass.getpass('Workspace password: ')
    try:
        result = verify(origin, email, password, allow_demo=args.allow_local)
    except (RuntimeError, httpx.HTTPError) as error:
        raise SystemExit('Verification failed: ' + (str(error) if isinstance(error, RuntimeError) else type(error).__name__))
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    main()
