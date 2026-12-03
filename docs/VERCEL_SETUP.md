# Publish Ledger on Vercel + Neon

One Vercel project serves the website and FastAPI API at the same HTTPS origin.
Neon stores the database and private evidence. Android uses that same origin;
no Render service is needed for this deployment path.

## 1. Create a new Neon database

Open https://console.neon.tech and create an empty Free project. Choose a region
near the Vercel function's region. Click **Connect**, disable connection pooling,
and copy the direct `postgresql://` connection string, including SSL parameters.
Keep it private. Do not put it into Git, the Android app, or a `VITE_` variable.

## 2. Import the GitHub repository into Vercel

Open https://vercel.com/new, choose **Import Git Repository**, and select
`aaditya-arya/M_management`, branch `main`. Keep the root directory at the
repository root. Use the **FastAPI** framework preset; do not configure this as
a static-only Vite project. The root `vercel.json` supplies the build command,
Python function duration and file exclusions. Python dependencies are declared
in `pyproject.toml`; `.python-version` selects Python 3.14. Its exact pins mirror
the self-contained root `requirements.txt` and `backend/requirements.lock.txt`.
Keep all three lists aligned when dependencies change; do not replace the root list with an `-r`
include, which failed Vercel's dependency discovery in this deployment.

Add these environment variables to **Production** before clicking Deploy:

| Variable | Value |
| --- | --- |
| `DATABASE_URL` | Private direct Neon connection string |
| `ADMIN_EMAIL` | Your desired Ledger sign-in email |
| `ADMIN_NAME` | Your name |
| `ADMIN_PASSWORD` | Your chosen password, 8-200 characters; no symbols or mixed case required |
| `DEMO_MODE` | `false` |
| `COOKIE_SECURE` | `true` |
| `EVIDENCE_STORAGE` | `database` |

Do not enable Preview deployments against the live database. A preview needs
its own isolated database and credentials. With no database configuration it
fails rather than creating demo data on temporary storage.

## 3. Deploy and verify

Click **Deploy**. The build installs frontend dependencies, compiles the website,
then runs database migrations and initial account creation. An advisory lock
serializes concurrent PostgreSQL preparation. Runtime cold starts check the
prepared schema and do not run migrations or seed records.

After deployment:

1. Open the public `https://...vercel.app` production URL and sign in.
2. If Vercel Deployment Protection requires a Vercel login, configure the
   production deployment's audience for public network access so Android can
   reach the API. Ledger's own authentication still protects the records.
3. Set `APP_ORIGIN` to the final HTTPS origin and redeploy, especially when using
   a custom domain. Do not append `/api/v1`.
4. Verify `/api/v1/health` reports `status: ok` and `demo: false`.
5. Verify `/android-release.json`, website sign-in and the APK download.
6. Run the live-sync checker from the checkout:

```powershell
.\.venv\Scripts\python.exe scripts/verify-live.py https://your-project.vercel.app
```

It prompts for credentials privately, compares cookie/bearer sessions, and
checks authenticated changes on both streams without posting financial entries.

## 4. Configure Android

### Direct website downloads

The download button uses `/downloads/Ledger-<version>-testing.apk` on this
website. During deployment, `scripts/stage-android-download.py` downloads the
pinned public GitHub asset, verifies its exact size, SHA-256 and APK archive,
then places it in `public/downloads/` before Vite builds. Vercel serves this
public file from its CDN, with APK content type and attachment headers. Phones
do not need access to GitHub; the original GitHub download remains a fallback.
A failed verification stops the deployment instead of serving a broken APK.
No new storage service, credentials or paid dependency is needed. Generated
APKs remain gitignored, and the database is not used to serve application files.

`pyproject.toml` explicitly enables CDN promotion of the public `dist/` mount,
including when API security middleware is present. The build flag in
`vercel.json` enables Vercel's FastAPI static collector. Without this setting,
the middleware keeps static files on the Python function and overrides their
cache headers. API routes precede the static mount and retain authentication;
private evidence and reports are never written into these public directories.

For local download verification, run `python scripts/stage-android-download.py`
before `npm run dev` or `npm run build`. Use `--apk <path>` for an existing copy
that matches the manifest. New releases must use a new versioned filename.

Android 0.3.3 defaults to `https://m-management-eta.vercel.app`.
The old 0.3.1 build defaults to `https://m-management-rbox.vercel.app`, which
returned 404 during the December 3 download investigation.
Install the latest APK from the website and sign in with the same Ledger
account. Open **Connection settings** on the sign-in screen and set Shared API
URL to the address shown by the website's installation dialog (currently
`https://m-management-eta.vercel.app`). For testing certificate changes, read
the installation note on the website before replacing an existing app.

## Recover an existing administrator password

`ADMIN_PASSWORD` creates the initial account only. Editing it alone does not
replace an existing database password. To perform an owner-controlled reset:

1. In Vercel, open the project's **Settings → Environment Variables**.
2. For **Production**, verify `ADMIN_EMAIL` matches the existing administrator.
   Set `ADMIN_PASSWORD` to your new private password (8-200 characters).
3. Add `ADMIN_PASSWORD_RESET_ID` with a new identifier, such as
   `recover-login-20261203-1`. This identifier is not a password.
4. Deploy the latest `main` commit with these updated environment settings.
   The build's database preparation resets only the matching administrator,
   revokes that account's previous sessions, and records an immutable audit.
5. After successfully signing in with the new password, remove
   `ADMIN_PASSWORD_RESET_ID` from Vercel. Leave no reset request active.

Each identifier runs once per administrator. Rebuilding with the same identifier
does not overwrite the password or revoke new sessions again. Use a fresh
identifier if another recovery is needed. No public reset endpoint is exposed,
no password/hash is added to the audit record, and financial history is unchanged.
The new password belongs in Vercel's private settings, never Git or chat.

If sign-in still fails, check the build logs. `Administrator password reset was
already applied` means this identifier has been used: changing `ADMIN_PASSWORD`
with the same identifier does not apply another reset. Set a fresh identifier,
such as `recover-login-20261203-2`, and redeploy the latest `main` commit to
Production. Look for `Administrator password reset applied; previous sessions
revoked.` before trying the new password. A failed build leaves the previous
deployment active; fix its reported error first.

## Vercel-specific behavior

- Event streams end cleanly after four minutes, within the configured five-minute
  function duration. Both existing clients reconnect and reload the snapshot.
- Evidence uploads are capped at **4 MiB** to leave room for multipart overhead
  under the default 4.5 MB request limit. An older client may still display a
  10 MB upload hint; keep uploads below 4 MiB on this host. Large direct uploads
  need a private object-storage flow or a different hosting plan.
- Reports and database evidence downloads use streaming responses, including
  older evidence that exceeds the normal buffered-response limit.
- Financial records and evidence persist in PostgreSQL. Local function storage
  is temporary. In-memory sign-in rate limits are per instance; broader public
  use needs a shared limiter or platform firewall rules.
- No free provider guarantees perpetual availability or unlimited usage. Monitor
  database/function quotas and maintain database backups.

The configuration has local checks. A successful Vercel build, database access,
CDN routing, public authentication and device synchronization must still be
verified on the actual deployment.

References: [Vercel FastAPI](https://vercel.com/docs/frameworks/backend/fastapi),
[Python runtime](https://vercel.com/docs/functions/runtimes/python),
[Function limits](https://vercel.com/docs/functions/limitations).
