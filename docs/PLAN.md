# IPO Ledger implementation plan

## Architecture proposal

An empty Windows workspace has Node 22, Python 3.14, Java 17 and an Android SDK. Use a React/TypeScript/Vite web client, FastAPI/SQLAlchemy REST service, PostgreSQL in production and SQLite for a zero-configuration local demo. Kotlin/Jetpack Compose gives Android native navigation, biometric authentication and Android Keystore access without a WebView. Both clients use the same `/api/v1` service; OpenAPI is available at `/docs`.

Deploy the backend and web behind one HTTPS origin. Cookie sessions are HttpOnly/SameSite for web; Android receives opaque bearer access and rotating refresh tokens. Passwords use scrypt. Tokens are stored hashed in the database. Read and write permissions are enforced server-side. Participant accounts can read their own records only. No bank, mandate, application or trading integrations are implemented.

Money enters the API as decimal strings, is calculated with Python Decimal, and is stored as integer paise (exact fixed scale 2, bounded to 999,999,999.99 INR). Prices have scale 2. Percentages are integer basis points, summing to 10,000. This deliberately avoids SQLite's floating-point NUMERIC affinity; PostgreSQL uses exact BIGINT minor units too. No money uses floating-point arithmetic. Charts may convert already computed values for rendering only.

## Entity relationship design

```mermaid
erDiagram
    PARTICIPANT ||--o{ USER : optional_login
    USER ||--o{ SESSION : authenticates
    PARTICIPANT ||--o{ CAPITAL_ACCOUNT : owns
    IPO ||--o{ APPLICATION : receives
    PARTICIPANT ||--o{ APPLICATION : applicant
    PARTICIPANT ||--o{ APPLICATION : securities_holder
    PARTICIPANT ||--o{ APPLICATION : beneficial_owner
    USER ||--o{ APPLICATION : capital_provider
    APPLICATION ||--|| PROFIT_AGREEMENT : freezes
    APPLICATION ||--o| INVESTMENT : creates
    INVESTMENT ||--o{ TRADE : exits
    TRADE ||--o{ PROFIT_ALLOCATION : allocates
    APPLICATION ||--o{ SETTLEMENT : pays
    JOURNAL ||--|{ LEDGER_ENTRY : balances
    LEDGER_ACCOUNT ||--o{ LEDGER_ENTRY : receives
    APPLICATION ||--o{ JOURNAL : traces
    PARTICIPANT ||--o{ JOURNAL : attributes
    APPLICATION ||--o{ ATTACHMENT : evidence
    USER ||--o{ AUDIT_LOG : changes
    PARTICIPANT ||--o{ NOTIFICATION : reminds
```

UUID primary keys, foreign keys, indexed participant/application/date references, unique application references per IPO, unique idempotency keys per journal, one materialized investment/agreement per application, positive quantities and amounts, and explicit status validation protect integrity. Sessions, attachments, notifications and audits are separate entities. Ledger records are append-only; corrections use linked inverse journals. Trade/payment sources remain as reversed records; holding state is materialized from acquisitions and corrections, with prior and corrected acquisition facts retained in immutable audits. Application roles are distinct even if a given record selects the same person.

## Main screen plan

Desktop: collapsible navy sidebar, restrained white surfaces, compact top bar, 10 defined KPI tiles, monthly performance and allocation charts, deadline cards, action queue, participant overview and filtered activity. Main destinations: Overview, People, IPOs, Applications, Capital, Investments, Profit & Loss, Settlements, Transactions, Reports and Settings. Context drawers expose actual source records and forms; reconciliation is reachable from Capital and the dashboard. All screens have loading, empty and error states. Search, filters, date ranges, CSV/XLSX/PDF exports and a persisted light/dark theme work across the web client.

Android: native Compose Home, IPOs, Applications, People and More destinations. Shared API-backed record lists, detailed profiles and quick entry workflows; encrypted recent snapshot, explicit offline status, refresh, biometric session unlock, document upload and locally scheduled reminder notifications. Financial writes require connectivity. No offline write queue.

## Accounting and calculation specification

Use debit-positive signed journal lines; each journal sums to zero. Positive account balance means debit. Capital contribution: Dr bank / Cr contributions. Advance: Dr participant advance / Cr bank. Mandate block and unblock: metadata only, never a journal. Allotment confirmed debit: Dr investment / Cr participant advance. Unallotted applications do not create investments. Returned advance: Dr bank / Cr advance, only on independent receipt confirmation.

Trade: Dr sale receivable (net), Dr charges, Cr investment (allocated cost), Cr realized gains (gross less cost; debit on loss). Net realized P&L is net proceeds minus cost. Sale receipt: Dr bank / Cr sale receivable, only when separately confirmed. Profit accrual: Dr profit distributions / Cr participant payable. Settlement: Dr payable / Cr bank. Sale receipt never creates a second profit. Returned principal is never profit.

Average acquisition cost includes acquisition charges. For each partial exit, round remaining cost times sold quantity / remaining quantity to paise using ROUND_HALF_UP; a final exit consumes all residual cost, ensuring no stranded paise. Market value and unrealized P&L use only remaining shares and a manually entered, timestamped price. Missing prices remain unknown rather than zero-valued gains/losses. Participant entitlement is rounded to paise; the owner receives the residual. Profit agreement percentage, effective date and reference become immutable once an application is created. Loss allocation is independently agreed (owner-only or custom basis points), never copied from the profit percentage. A loss reduces existing entitlement; settlement cannot exceed current positive payable. Negative entitlement is disclosed, not paid out.

Writes lock relevant records, check version/idempotency and commit state, journals and audits in one transaction. Read dashboards/reports derive cash, contribution, advance, investment, receivable, charges and payable totals from journal lines. Block totals derive from reported application states and are explicitly separate from balances. Reconciliation tests compare holdings to the investment ledger and every journal's signed lines to zero.

## Required human review

This is recordkeeping software. No representation of legal eligibility is made. A professional must review funding source, applicant, securities holder, beneficial owner, profit/loss agreement, tax and reporting treatment. A dated professional reference is required for an application to leave Draft. Approval records are evidence of review, not automated legal advice. The product does not determine eligibility from a family relationship. Taxes/charges are entered from actual contract notes; no invented tax computation or live IPO feed.

## Implementation milestones

1. Schema, migrations, exact money and balanced ledger; failure/rollback tests.
2. Authentication, isolated reads, reviewed applications, allotments, trades, receipts and settlements.
3. Premium responsive web with functional record entry, profiles, reconciliation and exports.
4. Native Compose client against the same API, secure sessions and cached viewing.
5. Integration/browser tests, Android build, deployment/backup/user documentation; list any verification limits explicitly.

References consulted for architecture: [FastAPI relational databases](https://fastapi.tiangolo.com/tutorial/sql-databases/), [Android Compose BOM](https://developer.android.com/develop/ui/compose/bom), [Android Keystore](https://developer.android.com/privacy-and-security/keystore).
