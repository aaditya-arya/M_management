import os
import subprocess
import sys
from pathlib import Path
from sqlalchemy import create_engine, text, inspect
import pytest


def test_fresh_database_migration_and_history_protection(tmp_path):
    url = 'sqlite:///' + (tmp_path/'migrated.db').as_posix()
    env = {**os.environ, 'DATABASE_URL': url, 'DEMO_MODE': 'true'}
    run = subprocess.run([sys.executable, '-m', 'backend.app.migrate'], env=env, capture_output=True, text=True)
    assert run.returncode == 0, run.stderr
    engine = create_engine(url)
    assert 'profit_agreements' in inspect(engine).get_table_names()
    with engine.begin() as db:
        assert db.scalar(text('SELECT version_num FROM alembic_version')) == '0004'
        db.execute(text("INSERT INTO participants (id,name,status,created_at) VALUES ('p','Test','Active','2026-01-01')"))
        db.execute(text("INSERT INTO users (id,email,name,password_hash,role) VALUES ('u','test@test','Admin','hash','admin')"))
        db.execute(text("INSERT INTO audit_logs (id,user_id,action,entity_id,detail,created_at) VALUES ('a','u','Test','p','{}','2026-01-01')"))
    with pytest.raises(Exception, match='immutable'):
        with engine.begin() as db:
            db.execute(text("UPDATE audit_logs SET detail='overwritten' WHERE id='a'"))
    again = subprocess.run([sys.executable, '-m', 'backend.app.migrate'], env=env, capture_output=True, text=True)
    assert again.returncode == 0, again.stderr
    engine.dispose()


def test_new_personal_workspace_has_no_demo_financial_records(tmp_path):
    url = 'sqlite:///' + (tmp_path/'personal.db').as_posix()
    env = {**os.environ, 'DATABASE_URL': url, 'DEMO_MODE':'false', 'COOKIE_SECURE':'false',
           'ADMIN_EMAIL':' Owner@Test.Local ', 'ADMIN_NAME':'Workspace owner', 'ADMIN_PASSWORD':'FreshWorkspace!123',
           'STORAGE_PATH':str(tmp_path/'receipts'), 'EVIDENCE_STORAGE':'database'}
    script = """
from backend.app.main import app
from fastapi.testclient import TestClient
with TestClient(app) as client:
    client.headers['X-Requested-With']='IPO-Ledger'
    login=client.post('/api/v1/auth/login',json={'email':'owner@test.local','password':'FreshWorkspace!123'})
    assert login.status_code==200, login.text
    data=client.get('/api/v1/snapshot').json()
    assert data['demo'] is False
    assert all(data[key]==[] for key in ('people','ipos','applications','journals','trades','settlements'))
    assert data['kpis']['capital']=='0.00' and data['kpis']['cash']=='0.00'
"""
    result=subprocess.run([sys.executable,'-c',script],env=env,capture_output=True,text=True)
    assert result.returncode==0,result.stderr
