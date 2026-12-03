"""Retain original trades and payments while materializing compensating corrections."""
from alembic import op
import sqlalchemy as sa

revision = '0003'
down_revision = '0002'
branch_labels = None
depends_on = None


def upgrade():
    op.add_column('investments', sa.Column('cancelled', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('trades', sa.Column('reversed', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('settlements', sa.Column('reversed', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('journals', sa.Column('source_type', sa.String(30), nullable=True))
    op.add_column('journals', sa.Column('source_record_id', sa.String(36), nullable=True))
    op.create_index('ix_journals_source_record_id', 'journals', ['source_record_id'])


def downgrade():
    raise RuntimeError('Restore a verified backup to recover a previous schema')
