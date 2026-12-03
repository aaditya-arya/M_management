"""Frozen initial schema, exact minor-unit money and indexed relationships."""
from pathlib import Path
from alembic import op

revision = '0001'
down_revision = None
branch_labels = None
depends_on = None


def upgrade():
    dialect = op.get_bind().dialect.name
    if dialect not in ('postgresql', 'sqlite'):
        raise RuntimeError('Supported databases: PostgreSQL and SQLite')
    sql = (Path(__file__).parents[1] / f'0001_{dialect}.sql').read_text(encoding='utf-8')
    for statement in sql.split(';'):
        if statement.strip():
            op.execute(statement)


def downgrade():
    # Downgrades destroy financial history; backup/restore is the supported recovery path.
    raise RuntimeError('Destructive financial-schema downgrade is disabled. Restore a verified backup instead.')
