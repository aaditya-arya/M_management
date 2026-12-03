"""Store private evidence in PostgreSQL on hosts with ephemeral filesystems."""
from alembic import op
import sqlalchemy as sa

revision = '0004'
down_revision = '0003'
branch_labels = None
depends_on = None


def upgrade():
    op.create_table('attachment_contents',
                    sa.Column('attachment_id', sa.String(36), sa.ForeignKey('attachments.id'), primary_key=True),
                    sa.Column('content', sa.LargeBinary(), nullable=False))


def downgrade():
    raise RuntimeError('Restore a verified backup instead of deleting evidence storage')
