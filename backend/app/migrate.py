from pathlib import Path
from alembic.config import Config
from alembic import command
from sqlalchemy import inspect
from .models import engine, Base
import os


def migrate():
    config = Config(str(Path(__file__).parents[1] / 'alembic.ini'))
    inspector = inspect(engine)
    existing = set(inspector.get_table_names())
    if 'users' in existing and 'alembic_version' not in existing:
        if os.getenv('DEMO_MODE', 'true').lower() != 'true':
            raise RuntimeError('Unversioned production database. Review and migrate it explicitly before startup.')
        for table in Base.metadata.sorted_tables:
            if table.name not in existing or {c.name for c in table.columns} != {c['name'] for c in inspector.get_columns(table.name)}:
                raise RuntimeError('Unversioned demo schema differs; use a new demo DATABASE_URL.')
        command.stamp(config, '0001')
    command.upgrade(config, 'head')


if __name__ == '__main__':
    migrate()
