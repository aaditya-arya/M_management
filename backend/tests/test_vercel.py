import json
import os
from pathlib import Path
import subprocess
import sys

from sqlalchemy import create_engine, text


def test_vercel_entrypoint_requires_external_database():
    env = {**os.environ, 'VERCEL': '1'}
    env.pop('DATABASE_URL', None)
    run = subprocess.run([sys.executable, '-c', 'import app'], env=env, capture_output=True, text=True)
    assert run.returncode != 0
    assert 'Neon PostgreSQL DATABASE_URL' in run.stderr


def test_vercel_entrypoint_uses_private_storage_and_upload_cap():
    env = {**os.environ, 'VERCEL': '1', 'DATABASE_URL': 'postgresql://example:example@127.0.0.1:1/example'}
    for name in ('DEMO_MODE', 'COOKIE_SECURE', 'EVIDENCE_STORAGE', 'STORAGE_PATH'):
        env.pop(name, None)
    script = """
import json
import app
from backend.app import main
assert main.DEMO is False and main.SECURE is True
assert main.EVIDENCE_STORAGE == 'database'
assert main.STORAGE.as_posix().endswith('/tmp/ipo-ledger-evidence')
assert main.EVIDENCE_MAX_BYTES == 4 * 1024 * 1024
print('Vercel defaults checked without connecting to a database')
"""
    run = subprocess.run([sys.executable, '-c', script], env=env, capture_output=True, text=True)
    assert run.returncode == 0, run.stderr


def test_deployment_prepare_is_idempotent_and_starts_empty(tmp_path):
    database = tmp_path / 'prepared.db'
    env = {**os.environ, 'DATABASE_URL': 'sqlite:///' + database.as_posix(), 'DEMO_MODE': 'false',
           'ADMIN_EMAIL': 'deployment@test.local', 'ADMIN_NAME': 'Owner', 'ADMIN_PASSWORD': 'PrepareWorkspace!123'}
    env.pop('VERCEL', None)
    for _ in range(2):
        run = subprocess.run([sys.executable, '-m', 'backend.app.prepare'], env=env, capture_output=True, text=True)
        assert run.returncode == 0, run.stderr
    engine = create_engine(env['DATABASE_URL'])
    with engine.connect() as connection:
        assert connection.scalar(text('SELECT COUNT(*) FROM users')) == 1
        assert connection.scalar(text('SELECT COUNT(*) FROM journals')) == 0
        assert connection.scalar(text('SELECT COUNT(*) FROM participants')) == 0
        assert connection.scalar(text('SELECT version_num FROM alembic_version')) == '0004'
    engine.dispose()
