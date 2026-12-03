"""Protect posted accounting history and enforce deferred PostgreSQL journal balance."""
from alembic import op

revision = '0002'
down_revision = '0001'
branch_labels = None
depends_on = None
TABLES = ('journals', 'ledger_entries', 'profit_agreements', 'profit_allocations', 'audit_logs')


def upgrade():
    if op.get_bind().dialect.name == 'sqlite':
        for table in TABLES:
            for action in ('UPDATE', 'DELETE'):
                op.execute(f"CREATE TRIGGER immutable_{table}_{action.lower()} BEFORE {action} ON {table} BEGIN SELECT RAISE(ABORT, 'Posted financial history is immutable'); END")
    else:
        op.execute("""CREATE FUNCTION reject_history_mutation() RETURNS trigger AS $$
        BEGIN RAISE EXCEPTION 'Posted financial history is immutable'; END; $$ LANGUAGE plpgsql""")
        for table in TABLES:
            op.execute(f'CREATE TRIGGER immutable_{table} BEFORE UPDATE OR DELETE ON {table} FOR EACH ROW EXECUTE FUNCTION reject_history_mutation()')
        op.execute("""CREATE FUNCTION assert_journal_balanced() RETURNS trigger AS $$
        DECLARE total BIGINT; line_count INTEGER;
        BEGIN
          SELECT COALESCE(SUM(signed_paise),0), COUNT(*) INTO total,line_count FROM ledger_entries WHERE journal_id=NEW.id;
          IF total <> 0 OR line_count < 2 THEN RAISE EXCEPTION 'Journal must contain balanced nonzero lines'; END IF;
          RETURN NEW;
        END; $$ LANGUAGE plpgsql""")
        op.execute('CREATE CONSTRAINT TRIGGER balanced_journal AFTER INSERT ON journals DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION assert_journal_balanced()')
        op.execute("""CREATE FUNCTION assert_entry_journal_balanced() RETURNS trigger AS $$
        DECLARE total BIGINT;
        BEGIN SELECT COALESCE(SUM(signed_paise),0) INTO total FROM ledger_entries WHERE journal_id=NEW.journal_id;
        IF total <> 0 THEN RAISE EXCEPTION 'Additional journal lines must preserve balance'; END IF;
        RETURN NEW; END; $$ LANGUAGE plpgsql""")
        op.execute('CREATE CONSTRAINT TRIGGER balanced_entry AFTER INSERT ON ledger_entries DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION assert_entry_journal_balanced()')


def downgrade():
    raise RuntimeError('History protection cannot be removed by automatic downgrade')
