# Use IPO Ledger from any device or location

The repository stores the source code. The running application needs a server and
a durable database; a GitHub push by itself does not host the application.

## Recommended setup for this personal workspace

Use one always-on Linux VPS with Docker Engine and Docker Compose, a domain or
subdomain, and an off-server backup destination. The included cloud configuration
runs the application, PostgreSQL 17 and Caddy on that server. PostgreSQL holds
people, applications, accounting entries, sessions and audits. A separate Docker
volume holds uploaded receipts. Caddy provides the public HTTPS endpoint.

```mermaid
flowchart LR
    Browser[Web browser] -->|HTTPS| Proxy[Caddy on your domain]
    Android[Native Android app] -->|HTTPS| Proxy
    Proxy --> App[IPO Ledger web and API]
    App --> DB[(PostgreSQL)]
    App --> Files[(Private receipt volume)]
    DB -. scheduled backup .-> Backup[Encrypted off-server backups]
    Files -. scheduled backup .-> Backup
```

This is a deployment design, not a benchmark: start evaluation with approximately
2 vCPUs, 4 GB RAM and 30+ GB SSD, then measure usage. Application builds also need
memory; build elsewhere or add capacity if the server cannot build the image.
The hosting bill and domain depend on the provider you select. There is no need
to leave your laptop on once the server is running.

If you prefer managed services, use an always-on Docker application service,
managed PostgreSQL and a persistent mounted disk for `/data/evidence`. Set a TLS
PostgreSQL connection string such as
`postgresql+psycopg://USER:PASSWORD@HOST:5432/DATABASE?sslmode=require` according to
that provider's instructions. The current receipt backend uses a private
filesystem, so choose hosting with a persistent disk. S3/Supabase Storage would
require an additional storage adapter; a database subscription alone does not
host the app or persist its uploaded files.

## Configure the server

1. Provision the server, install Docker Engine with Compose, and configure SSH
   access. Allow inbound TCP ports 80 and 443 plus restricted SSH. Do not publish
   PostgreSQL port 5432 or the API's internal port 8010.
2. Point a DNS A record, for example `ledger.yourdomain.com`, to the server's public
   IPv4 address. Only add an AAAA record if IPv6 is correctly routed to this server.
3. Clone the source on the server:

   ```sh
   git clone https://github.com/aaditya-arya/M_management.git
   cd M_management
   cp .env.example .env
   chmod 600 .env
   ```

4. Edit `.env` on the server. Set `LEDGER_DOMAIN` to just your hostname (no scheme
   or slash), your administrator email/name, a unique administrator password, and
   a separate random hexadecimal `DB_PASSWORD`. For example, `openssl rand -hex
   24` generates a URL-safe database password. Keep these values out of GitHub,
   chat messages and command arguments. Set `DEMO_MODE=false` and
   `COOKIE_SECURE=true`. The cloud Compose file derives `DATABASE_URL`,
   `APP_ORIGIN` and `STORAGE_PATH` from this configuration; its database host is
   the internal `db` service.
5. Validate and launch from the repository root:

   ```sh
   docker compose --env-file .env -f deploy/compose.cloud.yaml config --quiet
   docker compose --env-file .env -f deploy/compose.cloud.yaml up --build -d
   docker compose --env-file .env -f deploy/compose.cloud.yaml ps
   ```

The app waits for PostgreSQL, applies migrations and creates the initial admin
only if no user exists. It starts with **empty production records**, not demo
records. Caddy waits for the app's health check and requests the HTTPS certificate
once DNS and ports are reachable. Initial startup may take several minutes.
Inspect errors with `docker compose --env-file .env -f deploy/compose.cloud.yaml
logs --tail=100 app proxy`.

The Compose file publishes only the proxy. Forwarded client headers are trusted
inside that private Compose network; do not publish the app port while retaining
its `--forwarded-allow-ips '*'` setting. Do not attach untrusted workloads to that
network. The service uses one API worker, matching its current in-memory login
rate limiter.

## Connect every device

- **Web:** open `https://ledger.yourdomain.com` in a browser and use your production
  administrator account.
- **Android:** install the native APK, enter the same
  `https://ledger.yourdomain.com` in its Shared API URL field, and sign in. Enter
  the origin only; the app appends `/api/v1` itself.
- **Participant access:** create each optional participant login from Settings.
  Their account can only read that participant's records. The app supports
  administrator and participant roles; optional logins are not required for the
  administrator to record a person's applications.

The native app is for Android. Other devices, including iPhone/iPad, can use the
responsive browser application. Internet access is needed to synchronize and
write records; Android can display its explicitly labelled last cached snapshot
offline. Server events refresh connected clients after committed changes.

## Keep it running and update it

The Compose services restart after failures/server reboot when Docker starts.
Database data, receipts and HTTPS certificates use named volumes. Do not delete
those volumes during an update. A container restart does not itself erase them.

After a new source commit has been pushed, take a verified database/evidence
backup and then update the server:

```sh
git pull --ff-only
docker compose --env-file .env -f deploy/compose.cloud.yaml up --build -d
docker compose --env-file .env -f deploy/compose.cloud.yaml ps
```

Pushing source does **not** automatically deploy it: this update command remains
manual until a deployment pipeline with server credentials is explicitly set up.
The Android APK must also be rebuilt and distributed when native code changes;
use your own signing key for a release build.

Enable server snapshots and schedule encrypted, off-server PostgreSQL and receipt
backups. Test a restore before entering real records. See
[OPERATIONS.md](OPERATIONS.md) for backup/restore procedures and
[STATUS.md](STATUS.md) for remaining device/production verification. A persistent
volume is not a backup, and a code push does not contain financial records.

The configuration has been prepared for deployment; no VPS, database service,
domain, certificate or live production instance is purchased/provisioned by this
guide. Local Docker Engine was unavailable during delivery, so full container
startup and certificate issuance still need verification on the selected host.

Official references: [Caddy automatic HTTPS](https://caddyserver.com/docs/automatic-https),
[Caddy reverse proxy and streaming](https://caddyserver.com/docs/caddyfile/directives/reverse_proxy),
[PostgreSQL backup methods](https://www.postgresql.org/docs/17/backup.html).
