"""Initialize the external database during a deployment build, before traffic."""
import os
from sqlalchemy import text
from .models import engine, initialize
from .migrate import migrate
from .seed import bootstrap


def prepare():
    if os.getenv('VERCEL') and not os.getenv('DATABASE_URL', '').startswith(('postgres://', 'postgresql://', 'postgresql+psycopg://')):
        raise RuntimeError('Set DATABASE_URL to a direct Neon PostgreSQL connection string')
    # Serialize concurrent deployment builds. The lock is released even on failure.
    with engine.connect() as connection:
        postgres = engine.dialect.name == 'postgresql'
        if postgres:
            connection.execute(text('SELECT pg_advisory_lock(827041230)'))
        try:
            migrate()
            initialize()
            bootstrap(os.getenv('DEMO_MODE', 'false' if os.getenv('VERCEL') else 'true').lower() == 'true')
            from .reset_admin_password import apply_requested_password_reset
            apply_requested_password_reset()
        finally:
            if postgres:
                connection.execute(text('SELECT pg_advisory_unlock(827041230)'))


if __name__ == '__main__':
    prepare()
