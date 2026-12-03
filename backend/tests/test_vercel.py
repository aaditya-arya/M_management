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
           'ADMIN_EMAIL': 'deployment@test.local', 'ADMIN_NAME': 'Owner', 'ADMIN_PASSWORD': 'orbit246'}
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


def test_deployment_password_recovery_applies_only_once(tmp_path):
    from backend.app.security import verify_password
    url = 'sqlite:///' + (tmp_path/'recovery.db').as_posix()
    env = {**os.environ,'DATABASE_URL':url,'DEMO_MODE':'false','ADMIN_EMAIL':'recovery@test.local',
           'ADMIN_NAME':'Owner','ADMIN_PASSWORD':'OriginalPassword!123'}
    env.pop('VERCEL',None)
    env.pop('ADMIN_PASSWORD_RESET_ID',None)
    def prepare():
        run = subprocess.run([sys.executable,'-m','backend.app.prepare'],env=env,capture_output=True,text=True)
        assert run.returncode == 0,run.stderr
        return run.stdout
    prepare()
    env.update(ADMIN_PASSWORD='orbit246',ADMIN_PASSWORD_RESET_ID='build-recovery-1')
    first=prepare()
    env['ADMIN_PASSWORD']='MustNotOverwrite!456'
    second=prepare()
    engine=create_engine(url)
    with engine.connect() as connection:
        stored=connection.scalar(text('SELECT password_hash FROM users'))
        assert verify_password('orbit246',stored)
        assert not verify_password('MustNotOverwrite!456',stored)
        assert connection.scalar(text("SELECT COUNT(*) FROM audit_logs WHERE action='Administrator password reset'"))==1
        assert connection.scalar(text('SELECT COUNT(*) FROM journals'))==0
    assert 'applied' in first and 'already applied' in second
    assert env['ADMIN_PASSWORD'] not in first + second
    # A fresh identifier must apply a later password change, even when the first
    # recovery was already consumed by a previous deployment.
    env.update(ADMIN_PASSWORD='comet357',ADMIN_PASSWORD_RESET_ID='build-recovery-2')
    third=prepare()
    with engine.connect() as connection:
        stored=connection.scalar(text('SELECT password_hash FROM users'))
        assert verify_password('comet357',stored)
        assert not verify_password('orbit246',stored)
        assert connection.scalar(text("SELECT COUNT(*) FROM audit_logs WHERE action='Administrator password reset'"))==2
        assert connection.scalar(text('SELECT COUNT(*) FROM journals'))==0
    assert 'previous sessions revoked' in third and env['ADMIN_PASSWORD'] not in third
    engine.dispose()
