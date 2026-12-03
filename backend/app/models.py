"""Normalized storage. Money is exact integer paise; percentages are basis points."""
import os
import uuid
from datetime import datetime, timezone

from sqlalchemy import (BigInteger, Boolean, CheckConstraint, Column, Date, DateTime,
                        ForeignKey, Index, Integer, LargeBinary, String, Text, UniqueConstraint,
                        create_engine, event)
from sqlalchemy.orm import declarative_base, sessionmaker


def uid():
    return str(uuid.uuid4())


def now():
    return datetime.now(timezone.utc).replace(tzinfo=None)


Base = declarative_base()


class Participant(Base):
    __tablename__ = 'participants'
    id = Column(String(36), primary_key=True, default=uid)
    name = Column(String(100), nullable=False)
    phone = Column(String(30), default='')
    status = Column(String(20), default='Active', nullable=False)
    notes = Column(Text, default='')
    created_at = Column(DateTime, default=now, nullable=False)


class User(Base):
    __tablename__ = 'users'
    id = Column(String(36), primary_key=True, default=uid)
    email = Column(String(254), unique=True, nullable=False)
    name = Column(String(100), nullable=False)
    password_hash = Column(Text, nullable=False)
    role = Column(String(20), nullable=False)
    participant_id = Column(String(36), ForeignKey('participants.id'), nullable=True)
    __table_args__ = (CheckConstraint("role in ('admin','participant')"),
                     CheckConstraint("role = 'admin' or participant_id is not null"))


class SessionToken(Base):
    __tablename__ = 'sessions'
    id = Column(String(36), primary_key=True, default=uid)
    user_id = Column(String(36), ForeignKey('users.id'), nullable=False, index=True)
    token_hash = Column(String(64), unique=True, nullable=False)
    refresh_hash = Column(String(64), unique=True, nullable=False)
    expires_at = Column(DateTime, nullable=False)
    refresh_expires_at = Column(DateTime, nullable=False)
    created_at = Column(DateTime, default=now)


class CapitalAccount(Base):
    __tablename__ = 'capital_accounts'
    id = Column(String(36), primary_key=True, default=uid)
    label = Column(String(100), nullable=False)
    owner_user_id = Column(String(36), ForeignKey('users.id'))
    participant_id = Column(String(36), ForeignKey('participants.id'))
    currency = Column(String(3), default='INR', nullable=False)


class IPO(Base):
    __tablename__ = 'ipos'
    id = Column(String(36), primary_key=True, default=uid)
    company = Column(String(150), nullable=False)
    category = Column(String(20), nullable=False, default='Mainboard')
    symbol = Column(String(12), default='IPO')
    open_date = Column(Date, nullable=False)
    close_date = Column(Date, nullable=False)
    allotment_date = Column(Date, nullable=False)
    listing_date = Column(Date, nullable=False)
    price_paise = Column(BigInteger, nullable=False)
    price_low_paise = Column(BigInteger, nullable=False)
    lot_size = Column(Integer, nullable=False)
    status = Column(String(30), nullable=False)
    registrar = Column(String(150), default='')
    official_url = Column(String(2048), default='')
    notes = Column(Text, default='')
    __table_args__ = (CheckConstraint('lot_size > 0'), CheckConstraint('price_paise > 0'),
                     CheckConstraint('close_date >= open_date'),)


class Application(Base):
    __tablename__ = 'applications'
    id = Column(String(36), primary_key=True, default=uid)
    ipo_id = Column(String(36), ForeignKey('ipos.id'), nullable=False, index=True)
    participant_id = Column(String(36), ForeignKey('participants.id'), nullable=False, index=True)
    holder_id = Column(String(36), ForeignKey('participants.id'), nullable=False)
    beneficial_owner_id = Column(String(36), ForeignKey('participants.id'), nullable=False)
    capital_provider_id = Column(String(36), ForeignKey('users.id'), nullable=False)
    reference = Column(String(100), nullable=False)
    applied_date = Column(Date, nullable=False)
    category = Column(String(40), default='Retail')
    lots = Column(Integer, nullable=False)
    bid_paise = Column(BigInteger, nullable=False)
    amount_paise = Column(BigInteger, nullable=False)
    status = Column(String(30), default='Draft', nullable=False)
    mandate_status = Column(String(30), default='Pending')
    blocked_paise = Column(BigInteger, default=0, nullable=False)
    block_confirmed = Column(Boolean, default=False, nullable=False)
    unblocked = Column(Boolean, default=False, nullable=False)
    unblock_date = Column(Date, nullable=True)
    compliance_status = Column(String(25), default='Pending', nullable=False)
    compliance_reference = Column(String(250), default='')
    compliance_date = Column(Date, nullable=True)
    allotted_qty = Column(Integer, default=0, nullable=False)
    debit_paise = Column(BigInteger, default=0, nullable=False)
    reconciled = Column(Boolean, default=False, nullable=False)
    notes = Column(Text, default='')
    created_at = Column(DateTime, default=now, nullable=False)
    __table_args__ = (UniqueConstraint('ipo_id', 'reference'), CheckConstraint('lots > 0'),
                     CheckConstraint('allotted_qty >= 0'), CheckConstraint('amount_paise > 0'),)


class ProfitAgreement(Base):
    __tablename__ = 'profit_agreements'
    id = Column(String(36), primary_key=True, default=uid)
    application_id = Column(String(36), ForeignKey('applications.id'), unique=True, nullable=False)
    participant_bps = Column(Integer, nullable=False)
    owner_bps = Column(Integer, nullable=False)
    loss_participant_bps = Column(Integer, nullable=False)
    effective_date = Column(Date, nullable=False)
    reference = Column(String(250), nullable=False)
    loss_reference = Column(String(250), nullable=False)
    __table_args__ = (CheckConstraint('participant_bps + owner_bps = 10000'),
                     CheckConstraint('participant_bps between 0 and 10000'),
                     CheckConstraint('loss_participant_bps between 0 and 10000'))


class Investment(Base):
    __tablename__ = 'investments'
    id = Column(String(36), primary_key=True, default=uid)
    application_id = Column(String(36), ForeignKey('applications.id'), unique=True, nullable=False)
    quantity = Column(Integer, nullable=False)
    remaining_qty = Column(Integer, nullable=False)
    cost_paise = Column(BigInteger, nullable=False)
    remaining_cost_paise = Column(BigInteger, nullable=False)
    market_price_paise = Column(BigInteger, nullable=True)
    price_at = Column(DateTime, nullable=True)
    allotment_date = Column(Date, nullable=False)
    cancelled = Column(Boolean, nullable=False, default=False)
    __table_args__ = (CheckConstraint('quantity > 0'), CheckConstraint('remaining_qty between 0 and quantity'),
                     CheckConstraint('remaining_cost_paise >= 0'),)


class Trade(Base):
    __tablename__ = 'trades'
    id = Column(String(36), primary_key=True, default=uid)
    investment_id = Column(String(36), ForeignKey('investments.id'), nullable=False, index=True)
    application_id = Column(String(36), ForeignKey('applications.id'), nullable=False, index=True)
    quantity = Column(Integer, nullable=False)
    price_paise = Column(BigInteger, nullable=False)
    gross_paise = Column(BigInteger, nullable=False)
    charges_paise = Column(BigInteger, nullable=False)
    net_paise = Column(BigInteger, nullable=False)
    cost_paise = Column(BigInteger, nullable=False)
    pnl_paise = Column(BigInteger, nullable=False)
    date = Column(Date, nullable=False)
    reference = Column(String(100), unique=True, nullable=False)
    received = Column(Boolean, default=False, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)
    __table_args__ = (CheckConstraint('quantity > 0'), CheckConstraint('charges_paise >= 0'),)


class ProfitAllocation(Base):
    __tablename__ = 'profit_allocations'
    id = Column(String(36), primary_key=True, default=uid)
    trade_id = Column(String(36), ForeignKey('trades.id'), unique=True, nullable=False)
    agreement_id = Column(String(36), ForeignKey('profit_agreements.id'), nullable=False)
    participant_id = Column(String(36), ForeignKey('participants.id'), nullable=False, index=True)
    participant_paise = Column(BigInteger, nullable=False)
    owner_paise = Column(BigInteger, nullable=False)


class Settlement(Base):
    __tablename__ = 'settlements'
    id = Column(String(36), primary_key=True, default=uid)
    participant_id = Column(String(36), ForeignKey('participants.id'), nullable=False, index=True)
    application_id = Column(String(36), ForeignKey('applications.id'), nullable=False, index=True)
    amount_paise = Column(BigInteger, nullable=False)
    date = Column(Date, nullable=False)
    reference = Column(String(100), unique=True, nullable=False)
    confirmed = Column(Boolean, nullable=False)
    reversed = Column(Boolean, default=False, nullable=False)
    __table_args__ = (CheckConstraint('amount_paise > 0'),)


class LedgerAccount(Base):
    __tablename__ = 'ledger_accounts'
    code = Column(String(30), primary_key=True)
    name = Column(String(100), nullable=False)
    category = Column(String(20), nullable=False)
    lock_version = Column(Integer, default=0, nullable=False)


class Journal(Base):
    __tablename__ = 'journals'
    id = Column(String(36), primary_key=True, default=uid)
    kind = Column(String(50), nullable=False)
    date = Column(Date, nullable=False, index=True)
    participant_id = Column(String(36), ForeignKey('participants.id'), index=True)
    application_id = Column(String(36), ForeignKey('applications.id'), index=True)
    reference = Column(String(250), nullable=False)
    idempotency_key = Column(String(100), unique=True, nullable=False)
    reversal_of = Column(String(36), ForeignKey('journals.id'), unique=True)
    source_type = Column(String(30), nullable=True)
    source_record_id = Column(String(36), nullable=True, index=True)
    created_by = Column(String(36), ForeignKey('users.id'), nullable=False)
    created_at = Column(DateTime, default=now, nullable=False)


class LedgerEntry(Base):
    __tablename__ = 'ledger_entries'
    id = Column(String(36), primary_key=True, default=uid)
    journal_id = Column(String(36), ForeignKey('journals.id'), nullable=False, index=True)
    account_code = Column(String(30), ForeignKey('ledger_accounts.code'), nullable=False, index=True)
    signed_paise = Column(BigInteger, nullable=False)
    __table_args__ = (CheckConstraint('signed_paise != 0'),)


class Attachment(Base):
    __tablename__ = 'attachments'
    id = Column(String(36), primary_key=True, default=uid)
    application_id = Column(String(36), ForeignKey('applications.id'), nullable=False, index=True)
    name = Column(String(200), nullable=False)
    content_type = Column(String(100), nullable=False)
    storage_key = Column(String(80), unique=True, nullable=False)
    sha256 = Column(String(64), nullable=False)
    created_by = Column(String(36), ForeignKey('users.id'), nullable=False)
    created_at = Column(DateTime, default=now)


class AttachmentContent(Base):
    """Private evidence bytes for hosts without persistent disks; never serialized."""
    __tablename__ = 'attachment_contents'
    attachment_id = Column(String(36), ForeignKey('attachments.id'), primary_key=True)
    content = Column(LargeBinary, nullable=False)


class Notification(Base):
    __tablename__ = 'notifications'
    id = Column(String(36), primary_key=True, default=uid)
    participant_id = Column(String(36), ForeignKey('participants.id'), index=True)
    title = Column(String(200), nullable=False)
    due_date = Column(Date, nullable=False)
    application_id = Column(String(36), ForeignKey('applications.id'))
    read = Column(Boolean, default=False)


class AuditLog(Base):
    __tablename__ = 'audit_logs'
    id = Column(String(36), primary_key=True, default=uid)
    user_id = Column(String(36), ForeignKey('users.id'), nullable=False)
    action = Column(String(100), nullable=False)
    entity_id = Column(String(36), nullable=False, index=True)
    detail = Column(Text, nullable=False)
    created_at = Column(DateTime, default=now, nullable=False, index=True)


URL = os.getenv('DATABASE_URL', 'sqlite:///./ipo-ledger-demo.db')
if URL.startswith(('postgres://', 'postgresql://')):
    URL = 'postgresql+psycopg://' + URL.split('://', 1)[1]
engine = create_engine(URL, connect_args={'check_same_thread': False, 'timeout': 30} if URL.startswith('sqlite') else {}, pool_pre_ping=True)
SessionLocal = sessionmaker(bind=engine, expire_on_commit=False)


@event.listens_for(engine, 'connect')
def sqlite_foreign_keys(connection, _):
    if URL.startswith('sqlite'):
        connection.execute('PRAGMA foreign_keys=ON')
        connection.execute('PRAGMA journal_mode=WAL')


ACCOUNTS = {
    'bank': ('Administrator cash / bank', 'asset'),
    'capital': ('Capital contributions', 'equity'),
    'advances': ('Advances to participants', 'asset'),
    'investments': ('IPO investments', 'asset'),
    'receivables': ('Sale receivables', 'asset'),
    'gains': ('Realized gains / losses', 'income'),
    'charges': ('Transaction charges', 'expense'),
    'payable': ('Participant profit payables', 'liability'),
    'distributions': ('Profit distributions / allocations', 'equity'),
    'suspense': ('Suspense / reconciliation', 'asset'),
}


def initialize():
    Base.metadata.create_all(engine)
    with SessionLocal.begin() as db:
        for code, (name, category) in ACCOUNTS.items():
            if not db.get(LedgerAccount, code):
                db.add(LedgerAccount(code=code, name=name, category=category))
