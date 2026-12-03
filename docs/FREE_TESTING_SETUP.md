# Test on Android with Render and Neon

Use one free Render web service for both the website and API, and a separate
Neon PostgreSQL project. Render supplies an HTTPS `onrender.com` address; a
custom domain is optional. Android connects to the same server and account.

## Create the database

1. Create a new project on [Neon](https://console.neon.tech/) using the Free plan.
2. Use a new, empty database. In **Connect**, copy the direct PostgreSQL
   connection string, including SSL settings. The app accepts `postgresql://`
   and selects the installed psycopg driver. Use a direct connection for the
   startup schema migrations.
3. Keep that URL private. Enter it in Render's environment settings, never Git
   or chat.

## Create the Render service

1. In [Render](https://dashboard.render.com/), create a **Blueprint**, connect
   `aaditya-arya/M_management`, branch `main`, and use the root `render.yaml`.
2. Review the Free web-service plan and enter the prompted values:

   | Setting | Your value |
   | --- | --- |
   | `DATABASE_URL` | Private Neon connection string |
   | `ADMIN_NAME` | Your name |
   | `ADMIN_EMAIL` | Your sign-in email |
   | `ADMIN_PASSWORD` | Your chosen password, 8-200 characters |

3. Deploy. The blueprint configures `DEMO_MODE=false`, secure cookies,
   database-backed evidence, the Docker build and health endpoint. Migrations
   run at startup. The administrator and capital-provider account are created;
   no sample people, IPOs, transactions or balances are seeded.
4. Open Render's HTTPS URL and sign in. The app uses `RENDER_EXTERNAL_URL` for
   its origin. Set `APP_ORIGIN` if you later add a custom domain.

## Install and connect Android

1. Open the deployed website on your phone and choose **Get the Android app**.
   It is available before sign-in, in the header, and in Settings.
2. Download and open the APK. Android may ask you to allow installation from
   the browser. This debug-signed testing build is distributed outside Play.
3. Copy the workspace address shown on the website into **Shared API URL** in
   the app. Do not append `/api/v1`.
4. Sign in with the same email/password. Add opening capital and a participant,
   then check that the entries appear on the website. Use a separate workspace
   for trial financial entries; corrections remain in the audit history.

The APK is published as a GitHub release asset and mirrored to the website's
`/downloads/` path during deployment, so phones download from the website
directly. `public/android-release.json` records its website URL, GitHub source,
version, size, SHA-256 and source commit. The deployment verifies the APK before
serving it. Neither the APK nor signing key is
committed as source. [ANDROID_TESTING.md](ANDROID_TESTING.md) describes the UI
changes and device acceptance scope.

## Verify the deployed service and live synchronization

After deployment, run this from your checkout using the public Render URL:

```powershell
.\.venv\Scripts\python.exe scripts/verify-live.py https://your-workspace.onrender.com
```

It prompts privately for the password, checks the served website/download manifest,
signs in using both web cookies and Android-style bearer tokens, compares their
records, and opens both authenticated event streams. A third sign-in supplies an
audit-only change; both streams must receive its new version. The script then
confirms financial records are unchanged and signs out its temporary sessions.
It creates no people, IPOs, transactions or payments. Run it while the workspace
is idle so another user's simultaneous financial write does not affect comparison.

This verifies the shared service and authentication paths. Installing the APK
on your phone is still needed to check physical Android behavior and background
connectivity. Free hosting can wake slowly after inactivity; changes synchronize
while the server and clients are connected.

## Persistence and free-plan boundaries

[Render Free](https://render.com/docs/free) sleeps after inactivity and its disk
is ephemeral. The first request after sleep can be slow; Android allows extra
startup time. PostgreSQL stores records externally. With
`EVIDENCE_STORAGE=database`, private evidence bytes are saved atomically with
their metadata and audit. The same participant permissions protect downloads,
and uploaded files survive Render restarts and redeploys.

Evidence counts toward [Neon's database quota](https://neon.com/docs/introduction/plans).
Use small files for testing and monitor storage. Larger evidence collections
should use private object storage. Files previously stored in filesystem mode
still require the original disk or backup; this mode does not migrate those
files automatically. Database backups now include database-backed evidence.

Configuration is prepared and locally tested. These source changes do not
create Render/Neon accounts, an external database, public app deployment or
production signing. After deployment, test device login, keyboard/rotation,
web-to-app updates, document picking, evidence upload/download, biometrics,
offline/reconnect and notifications.

## Future Android testing releases

Increment the Android version, run `testDebugUnitTest assembleSideload`, commit
and push Android source, then publish using the new version number:

```powershell
.\.venv\Scripts\python.exe scripts/publish-android-testing.py --version 0.3.3 --apksigner "$env:ANDROID_HOME/build-tools/36.1.0/apksigner.bat"
```

The helper uses Git's existing credential helper or `GITHUB_TOKEN` in memory,
uploads the APK, and writes the public web manifest. It refuses to replace an
existing APK. Validate, commit and push the manifest afterward. Preserve the
signing key for updates. The helper verifies the APK signature, records the
public certificate fingerprint and marks a changed certificate as requiring
a fresh install. Confirm server synchronization before removing an older app;
uninstalling clears saved sessions and offline copies. Use an
owner-managed release key before production distribution.
