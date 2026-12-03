"""Vercel FastAPI entrypoint; keep deployment defaults out of browser code."""
import os

if os.getenv('VERCEL'):
    if not os.getenv('DATABASE_URL', '').startswith(('postgres://', 'postgresql://', 'postgresql+psycopg://')):
        raise RuntimeError('Set a Neon PostgreSQL DATABASE_URL in Vercel before deployment')
    os.environ.setdefault('DEMO_MODE', 'false')
    os.environ.setdefault('COOKIE_SECURE', 'true')
    os.environ.setdefault('EVIDENCE_STORAGE', 'database')
    os.environ.setdefault('STORAGE_PATH', '/tmp/ipo-ledger-evidence')

from backend.app.main import app  # noqa: E402,F401
