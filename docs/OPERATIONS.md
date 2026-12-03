# Deployment and financial-data operations

For a complete domain + HTTPS + PostgreSQL deployment on an always-on server,
start with [CLOUD_SETUP.md](CLOUD_SETUP.md) and `deploy/compose.cloud.yaml`.
The localhost-bound Compose example below is the lower-level alternative.

## Production setup

Use a new PostgreSQL database, a persistent evidence volume and one HTTPS origin for web/API. The schema includes normalized entities, explicit foreign keys, unique source/idempotency references, indexes and exact paise amounts. Alembic migrations run on startup. The frozen initial SQL supports SQLite/PostgreSQL; the history-protection migration protects journal entries, journals, agreements, allocations and audits against update/delete. PostgreSQL additionally defers journal-balance checks until commit. SQLite validates journal balance in the transactional service, with append-only protection in the migrated database.

Copy `.env.example` to `.env`, set `DEMO_MODE=false`, a new `DATABASE_URL`, strong initial admin credentials, `COOKIE_SECURE=true`, the real `APP_ORIGIN`, and durable `STORAGE_PATH`. The initial administrator is created only when the database contains no users. Do not keep bootstrap credentials in shell history. `.env` is gitignored. Avoid special URL characters in the compose database password or percent-encode them in a manually supplied DATABASE_URL.

Build the web, install the backend dependencies and start from the repository root:

```powershell
npm ci
npm run build
.\.venv\Scripts\python.exe -m pip install -r backend/requirements.lock.txt
.\.venv\Scripts\python.exe -m uvicorn backend.app.main:app --env-file .env --host 127.0.0.1 --port 8010 --workers 1
```

FastAPI serves `dist/` and the API from one origin. Terminate TLS with a reverse proxy/load balancer and set `APP_ORIGIN` to exactly that HTTPS origin. Forward only from trusted infrastructure. Do not expose the development Vite server publicly. Restrict direct database access and evidence filesystem permissions. Use encrypted disks and encrypted backups. Evidence is filesystem-backed in this version, not an S3 integration. The application does not store bank credentials.

Alternatively, with Docker Engine running, a populated `.env`, and `DB_PASSWORD` in the environment:

```powershell
docker compose --env-file .env -f deploy/compose.yaml up --build -d
```

`deploy/Dockerfile` produces a non-root image. `deploy/compose.yaml` persists PostgreSQL and evidence and only binds the app on localhost. Configure your HTTPS reverse proxy to localhost port 8010. Deployment has not been performed automatically; no hosting account, domain or signing credential is assumed.

The linked-corrections migration retains reversal flags and source links without deleting original trades or settlements.

Use one API worker: the local login rate limiter is in process memory (10 attempts/IP/minute). Add a trusted reverse-proxy rate limiter before scaling to multiple workers. Configure the proxy to cap request size at 11 MB, strip untrusted forwarding headers, set a suitable request timeout and serve only through TLS. Financial operations use database locking and remain transactional across web/Android. Authenticated server-sent events invalidate client snapshots after committed changes, with a 1-second database check. Web additionally polls every 30 seconds as a fallback; Android reconnects its stream after a failure. Disable reverse-proxy buffering for `/api/v1/events` and allow long-lived event streams. Invalidation messages contain version markers only; snapshots remain permission-checked.

## Migrations and audit protection

Run `python -m backend.app.migrate` from the root before a controlled deployment if you want to separate migration execution from startup. Startup also applies pending migrations. Run a single migration process. Destructive downgrades are intentionally disabled. Before changing the schema, take and verify a backup. New migrations must be reviewed; the initial SQL files are frozen snapshots and should not be regenerated after deployment.

Financial changes go through typed API endpoints with reference/idempotency checks. Each operation commits journals, linked state and audit together. Database roles used outside the application should have read-only access for reporting. Do not grant an analyst ownership of production tables or permission to disable triggers. Application credentials are necessarily trusted to write; a compromised server/database owner is outside these controls.

## Backup

Back up both the database and evidence volume. PostgreSQL example (use your secret manager/PGPASSFILE rather than putting passwords on the command line):

```text
pg_dump --format=custom --file=ipo-ledger-YYYYMMDD.dump <database-name>
```

Take a consistent filesystem snapshot of evidence with restricted access and encrypt it. Record schema revision, application version, UTC backup time, DB/evidence checksums and file counts. Prefer nightly backups plus pre-deployment backups, an off-device copy and a retention policy appropriate to your records. Database snapshots alone do not contain PDF/image evidence. Use maintenance mode/stop writes when a point-in-time-consistent pair of database and file backups is required. Monitor backups for success; periodically restore them.

For SQLite demo backups, use Python's `sqlite3.Connection.backup()` API while running, or stop the API before copying the database and evidence directory. Do not copy only the `.db` file while WAL writes are active.

## Restore verification

Restore into an empty, isolated database first using `pg_restore --dbname=<new-database> <backup.dump>`. Restore the matching evidence snapshot to a separate directory, set its DATABASE_URL/STORAGE_PATH, and start the matching application version. Check `/api/v1/health`, sign-in, complete journal balance, investment-cost reconciliation, participant access and evidence checksums/downloads. Compare capital/cash/advances/payables and row counts to the backup manifest. Only switch the HTTPS origin after those checks pass. Retain the old database untouched during a rollback window.

For a lost Android device, revoke all relevant session rows through an administrator-controlled database procedure, rotate the user's password, and remove the device's access at the identity/network layer as appropriate. A dedicated device/session-management UI is not included yet. Password changes/session revocation should be handled as an audited operational procedure until that UI exists.

An owner-controlled administrator recovery is available through deployment
environment settings; see [Vercel password recovery](VERCEL_SETUP.md#recover-an-existing-administrator-password).
It resets the selected administrator once per request identifier, revokes their
existing sessions and appends an audit without changing ledger entries.
