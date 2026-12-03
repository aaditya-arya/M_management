
CREATE TABLE ipos (
	id VARCHAR(36) NOT NULL,
	company VARCHAR(150) NOT NULL,
	category VARCHAR(20) NOT NULL,
	symbol VARCHAR(12),
	open_date DATE NOT NULL,
	close_date DATE NOT NULL,
	allotment_date DATE NOT NULL,
	listing_date DATE NOT NULL,
	price_paise BIGINT NOT NULL,
	price_low_paise BIGINT NOT NULL,
	lot_size INTEGER NOT NULL,
	status VARCHAR(30) NOT NULL,
	registrar VARCHAR(150),
	official_url VARCHAR(2048),
	notes TEXT,
	PRIMARY KEY (id),
	CHECK (lot_size > 0),
	CHECK (price_paise > 0),
	CHECK (close_date >= open_date)
)

;


CREATE TABLE ledger_accounts (
	code VARCHAR(30) NOT NULL,
	name VARCHAR(100) NOT NULL,
	category VARCHAR(20) NOT NULL,
	lock_version INTEGER NOT NULL,
	PRIMARY KEY (code)
)

;


CREATE TABLE participants (
	id VARCHAR(36) NOT NULL,
	name VARCHAR(100) NOT NULL,
	phone VARCHAR(30),
	status VARCHAR(20) NOT NULL,
	notes TEXT,
	created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	PRIMARY KEY (id)
)

;


CREATE TABLE users (
	id VARCHAR(36) NOT NULL,
	email VARCHAR(254) NOT NULL,
	name VARCHAR(100) NOT NULL,
	password_hash TEXT NOT NULL,
	role VARCHAR(20) NOT NULL,
	participant_id VARCHAR(36),
	PRIMARY KEY (id),
	CHECK (role in ('admin','participant')),
	CHECK (role = 'admin' or participant_id is not null),
	UNIQUE (email),
	FOREIGN KEY(participant_id) REFERENCES participants (id)
)

;


CREATE TABLE applications (
	id VARCHAR(36) NOT NULL,
	ipo_id VARCHAR(36) NOT NULL,
	participant_id VARCHAR(36) NOT NULL,
	holder_id VARCHAR(36) NOT NULL,
	beneficial_owner_id VARCHAR(36) NOT NULL,
	capital_provider_id VARCHAR(36) NOT NULL,
	reference VARCHAR(100) NOT NULL,
	applied_date DATE NOT NULL,
	category VARCHAR(40),
	lots INTEGER NOT NULL,
	bid_paise BIGINT NOT NULL,
	amount_paise BIGINT NOT NULL,
	status VARCHAR(30) NOT NULL,
	mandate_status VARCHAR(30),
	blocked_paise BIGINT NOT NULL,
	block_confirmed BOOLEAN NOT NULL,
	unblocked BOOLEAN NOT NULL,
	unblock_date DATE,
	compliance_status VARCHAR(25) NOT NULL,
	compliance_reference VARCHAR(250),
	compliance_date DATE,
	allotted_qty INTEGER NOT NULL,
	debit_paise BIGINT NOT NULL,
	reconciled BOOLEAN NOT NULL,
	notes TEXT,
	created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	PRIMARY KEY (id),
	UNIQUE (ipo_id, reference),
	CHECK (lots > 0),
	CHECK (allotted_qty >= 0),
	CHECK (amount_paise > 0),
	FOREIGN KEY(ipo_id) REFERENCES ipos (id),
	FOREIGN KEY(participant_id) REFERENCES participants (id),
	FOREIGN KEY(holder_id) REFERENCES participants (id),
	FOREIGN KEY(beneficial_owner_id) REFERENCES participants (id),
	FOREIGN KEY(capital_provider_id) REFERENCES users (id)
)

;


CREATE TABLE audit_logs (
	id VARCHAR(36) NOT NULL,
	user_id VARCHAR(36) NOT NULL,
	action VARCHAR(100) NOT NULL,
	entity_id VARCHAR(36) NOT NULL,
	detail TEXT NOT NULL,
	created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	PRIMARY KEY (id),
	FOREIGN KEY(user_id) REFERENCES users (id)
)

;


CREATE TABLE capital_accounts (
	id VARCHAR(36) NOT NULL,
	label VARCHAR(100) NOT NULL,
	owner_user_id VARCHAR(36),
	participant_id VARCHAR(36),
	currency VARCHAR(3) NOT NULL,
	PRIMARY KEY (id),
	FOREIGN KEY(owner_user_id) REFERENCES users (id),
	FOREIGN KEY(participant_id) REFERENCES participants (id)
)

;


CREATE TABLE sessions (
	id VARCHAR(36) NOT NULL,
	user_id VARCHAR(36) NOT NULL,
	token_hash VARCHAR(64) NOT NULL,
	refresh_hash VARCHAR(64) NOT NULL,
	expires_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	refresh_expires_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	created_at TIMESTAMP WITHOUT TIME ZONE,
	PRIMARY KEY (id),
	FOREIGN KEY(user_id) REFERENCES users (id),
	UNIQUE (token_hash),
	UNIQUE (refresh_hash)
)

;


CREATE TABLE attachments (
	id VARCHAR(36) NOT NULL,
	application_id VARCHAR(36) NOT NULL,
	name VARCHAR(200) NOT NULL,
	content_type VARCHAR(100) NOT NULL,
	storage_key VARCHAR(80) NOT NULL,
	sha256 VARCHAR(64) NOT NULL,
	created_by VARCHAR(36) NOT NULL,
	created_at TIMESTAMP WITHOUT TIME ZONE,
	PRIMARY KEY (id),
	FOREIGN KEY(application_id) REFERENCES applications (id),
	UNIQUE (storage_key),
	FOREIGN KEY(created_by) REFERENCES users (id)
)

;


CREATE TABLE investments (
	id VARCHAR(36) NOT NULL,
	application_id VARCHAR(36) NOT NULL,
	quantity INTEGER NOT NULL,
	remaining_qty INTEGER NOT NULL,
	cost_paise BIGINT NOT NULL,
	remaining_cost_paise BIGINT NOT NULL,
	market_price_paise BIGINT,
	price_at TIMESTAMP WITHOUT TIME ZONE,
	allotment_date DATE NOT NULL,
	PRIMARY KEY (id),
	CHECK (quantity > 0),
	CHECK (remaining_qty between 0 and quantity),
	CHECK (remaining_cost_paise >= 0),
	UNIQUE (application_id),
	FOREIGN KEY(application_id) REFERENCES applications (id)
)

;


CREATE TABLE journals (
	id VARCHAR(36) NOT NULL,
	kind VARCHAR(50) NOT NULL,
	date DATE NOT NULL,
	participant_id VARCHAR(36),
	application_id VARCHAR(36),
	reference VARCHAR(250) NOT NULL,
	idempotency_key VARCHAR(100) NOT NULL,
	reversal_of VARCHAR(36),
	created_by VARCHAR(36) NOT NULL,
	created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
	PRIMARY KEY (id),
	FOREIGN KEY(participant_id) REFERENCES participants (id),
	FOREIGN KEY(application_id) REFERENCES applications (id),
	UNIQUE (idempotency_key),
	UNIQUE (reversal_of),
	FOREIGN KEY(reversal_of) REFERENCES journals (id),
	FOREIGN KEY(created_by) REFERENCES users (id)
)

;


CREATE TABLE notifications (
	id VARCHAR(36) NOT NULL,
	participant_id VARCHAR(36),
	title VARCHAR(200) NOT NULL,
	due_date DATE NOT NULL,
	application_id VARCHAR(36),
	read BOOLEAN,
	PRIMARY KEY (id),
	FOREIGN KEY(participant_id) REFERENCES participants (id),
	FOREIGN KEY(application_id) REFERENCES applications (id)
)

;


CREATE TABLE profit_agreements (
	id VARCHAR(36) NOT NULL,
	application_id VARCHAR(36) NOT NULL,
	participant_bps INTEGER NOT NULL,
	owner_bps INTEGER NOT NULL,
	loss_participant_bps INTEGER NOT NULL,
	effective_date DATE NOT NULL,
	reference VARCHAR(250) NOT NULL,
	loss_reference VARCHAR(250) NOT NULL,
	PRIMARY KEY (id),
	CHECK (participant_bps + owner_bps = 10000),
	CHECK (participant_bps between 0 and 10000),
	CHECK (loss_participant_bps between 0 and 10000),
	UNIQUE (application_id),
	FOREIGN KEY(application_id) REFERENCES applications (id)
)

;


CREATE TABLE settlements (
	id VARCHAR(36) NOT NULL,
	participant_id VARCHAR(36) NOT NULL,
	application_id VARCHAR(36) NOT NULL,
	amount_paise BIGINT NOT NULL,
	date DATE NOT NULL,
	reference VARCHAR(100) NOT NULL,
	confirmed BOOLEAN NOT NULL,
	PRIMARY KEY (id),
	CHECK (amount_paise > 0),
	FOREIGN KEY(participant_id) REFERENCES participants (id),
	FOREIGN KEY(application_id) REFERENCES applications (id),
	UNIQUE (reference)
)

;


CREATE TABLE ledger_entries (
	id VARCHAR(36) NOT NULL,
	journal_id VARCHAR(36) NOT NULL,
	account_code VARCHAR(30) NOT NULL,
	signed_paise BIGINT NOT NULL,
	PRIMARY KEY (id),
	CHECK (signed_paise != 0),
	FOREIGN KEY(journal_id) REFERENCES journals (id),
	FOREIGN KEY(account_code) REFERENCES ledger_accounts (code)
)

;


CREATE TABLE trades (
	id VARCHAR(36) NOT NULL,
	investment_id VARCHAR(36) NOT NULL,
	application_id VARCHAR(36) NOT NULL,
	quantity INTEGER NOT NULL,
	price_paise BIGINT NOT NULL,
	gross_paise BIGINT NOT NULL,
	charges_paise BIGINT NOT NULL,
	net_paise BIGINT NOT NULL,
	cost_paise BIGINT NOT NULL,
	pnl_paise BIGINT NOT NULL,
	date DATE NOT NULL,
	reference VARCHAR(100) NOT NULL,
	received BOOLEAN NOT NULL,
	PRIMARY KEY (id),
	CHECK (quantity > 0),
	CHECK (charges_paise >= 0),
	FOREIGN KEY(investment_id) REFERENCES investments (id),
	FOREIGN KEY(application_id) REFERENCES applications (id),
	UNIQUE (reference)
)

;


CREATE TABLE profit_allocations (
	id VARCHAR(36) NOT NULL,
	trade_id VARCHAR(36) NOT NULL,
	agreement_id VARCHAR(36) NOT NULL,
	participant_id VARCHAR(36) NOT NULL,
	participant_paise BIGINT NOT NULL,
	owner_paise BIGINT NOT NULL,
	PRIMARY KEY (id),
	UNIQUE (trade_id),
	FOREIGN KEY(trade_id) REFERENCES trades (id),
	FOREIGN KEY(agreement_id) REFERENCES profit_agreements (id),
	FOREIGN KEY(participant_id) REFERENCES participants (id)
)

;

CREATE INDEX ix_applications_participant_id ON applications (participant_id);
CREATE INDEX ix_applications_ipo_id ON applications (ipo_id);
CREATE INDEX ix_audit_logs_created_at ON audit_logs (created_at);
CREATE INDEX ix_audit_logs_entity_id ON audit_logs (entity_id);
CREATE INDEX ix_sessions_user_id ON sessions (user_id);
CREATE INDEX ix_attachments_application_id ON attachments (application_id);
CREATE INDEX ix_journals_application_id ON journals (application_id);
CREATE INDEX ix_journals_date ON journals (date);
CREATE INDEX ix_journals_participant_id ON journals (participant_id);
CREATE INDEX ix_notifications_participant_id ON notifications (participant_id);
CREATE INDEX ix_settlements_participant_id ON settlements (participant_id);
CREATE INDEX ix_settlements_application_id ON settlements (application_id);
CREATE INDEX ix_ledger_entries_journal_id ON ledger_entries (journal_id);
CREATE INDEX ix_ledger_entries_account_code ON ledger_entries (account_code);
CREATE INDEX ix_trades_application_id ON trades (application_id);
CREATE INDEX ix_trades_investment_id ON trades (investment_id);
CREATE INDEX ix_profit_allocations_participant_id ON profit_allocations (participant_id);
