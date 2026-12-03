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
        assert db.scalar(text('SELECT version_num FROM alembic_version')) == '0003'
        db.execute(text("INSERT INTO participants (id,name,status,created_at) VALUES ('p','Test','Active','2026-01-01')"))
        db.execute(text("INSERT INTO users (id,email,name,password_hash,role) VALUES ('u','test@test','Admin','hash','admin')"))
        db.execute(text("INSERT INTO audit_logs (id,user_id,action,entity_id,detail,created_at) VALUES ('a','u','Test','p','{}','2026-01-01')"))
    with pytest.raises(Exception, match='immutable'):
        with engine.begin() as db:
            db.execute(text("UPDATE audit_logs SET detail='overwritten' WHERE id='a'"))
    again = subprocess.run([sys.executable, '-m', 'backend.app.migrate'], env=env, capture_output=True, text=True)
    assert again.returncode == 0, again.stderr
    engine.dispose()
