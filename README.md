# IPO Ledger

A personal IPO capital desk: responsive React web application, native Kotlin/Jetpack Compose Android companion, and one FastAPI accounting service. Fictional demo data is clearly labelled. The system records financial operations; it does not submit applications, operate mandates, transfer funds or trade.

[![Deploy to Render](https://render.com/images/deploy-to-render-button.svg)](https://render.com/deploy?repo=https%3A%2F%2Fgithub.com%2Faaditya-arya%2FM_management)

Use the [Render + Neon setup guide](docs/FREE_TESTING_SETUP.md) for the private
database and initial administrator settings. Both clients connect to the same
HTTPS workspace and receive live change events.

For Vercel hosting, follow the [Vercel + Neon deployment steps](docs/VERCEL_SETUP.md).

## Run the local demo

Requirements: Node 22+, Python 3.14 (the tested environment), Java 17 for Android. From this directory in PowerShell:

```powershell
.\scripts\start.ps1
```

Open **http://127.0.0.1:5180**. Choose **Open demo workspace**, or sign in:

| Role | Email | Password |
|---|---|---|
| Administrator | admin@ipoledger.demo | LedgerDemo!2026 |
| Read-only participant | priya@ipoledger.demo | Participant!2026 |

The startup script installs the locked dependencies and runs both services. After the first install use `./scripts/start.ps1 -SkipInstall`. Stop with Ctrl+C. If script execution is restricted, run the two commands below in separate terminals after installing requirements and running `npm ci`:

```powershell
.\.venv\Scripts\python.exe -m uvicorn backend.app.main:app --host 127.0.0.1 --port 8010
npm run dev
```

The API is at `http://127.0.0.1:8010/api/v1`; interactive OpenAPI documentation is at `http://127.0.0.1:8010/docs`. The local demo database is `ipo-ledger-demo.db`; evidence is in `storage/`. These and generated artifacts are gitignored. Never use this database for real records. Production mode refuses a database containing the demo account, and demo mode refuses a production database.

## Android

Open `android/` in Android Studio, or build with the included Gradle wrapper:

```powershell
.\android\gradlew.bat -p android assembleDebug testDebugUnitTest
```

The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`. A convenient copy is also delivered as `artifacts/IPO-Ledger-debug.apk`. Minimum Android version is 9 (API 28), target/compile SDK 36. The debug emulator connects to **http://10.0.2.2:8010**. Enter that shared API URL on the sign-in screen. On a USB-connected development device, use `adb reverse tcp:8010 tcp:8010` and `http://127.0.0.1:8010`, or use the deployed HTTPS URL. The debug APK allows local HTTP; the release manifest prohibits it.

The app uses native Compose screens, AES-GCM storage backed by Android Keystore, rotating opaque sessions, biometric workspace lock, encrypted recent-snapshot viewing, document attachment, authenticated CSV/XLSX/PDF download through Android's file picker, and opt-in local reminders. An authenticated server event stream refreshes the active workspace after changes from either client (normally within a few seconds); writes require a successful online synchronization. Offline records are explicitly marked with their synchronization time. Sign-out clears the local snapshot and tokens; uninstall clears the app-specific key and storage. Local alarm reminders need notification permission on Android 13+, and must be scheduled again after reboot. Notification text never confirms an allotment or payment.

For a signed release, use Android Studio **Build → Generate Signed App Bundle or APK**, create/select your own keystore outside the repository, select the release variant, and retain the signing key in your organization's secret store. No signing key is committed. Configure the HTTPS API URL at sign-in. See [delivery status](docs/STATUS.md) for verification boundaries.

## Development and checks

```powershell
.\.venv\Scripts\python.exe -m pytest backend/tests -q
npm run build
npm run test:e2e
.\android\gradlew.bat -p android assembleDebug testDebugUnitTest
```

Browser tests expect the local API and Vite server to be running. Set `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH` to an existing Chromium binary, or install Playwright Chromium using `npx playwright install chromium`. Screenshots are generated under `artifacts/`. SQLite tests use isolated in-memory databases, and migration tests use temporary files. To exercise PostgreSQL migrations, deferred balance triggers and workflows, set `TEST_DATABASE_URL` to a **dedicated test database**. Each test creates and removes a unique `test_<uuid>` schema; it never removes an existing application schema.

## Documents

- [Cloud setup: use from any device or location](docs/CLOUD_SETUP.md)
- [Architecture, ER design, screen plan, accounting rules and milestones](docs/PLAN.md)
- [User guide](docs/USER_GUIDE.md)
- [Deployment, backups and restoration](docs/OPERATIONS.md)
- [Delivered features and verification limits](docs/STATUS.md)

Financial amounts are decimal strings at API boundaries and exact integer paise in storage. There is no float-based financial calculation. See the accounting specification for rounding, average cost, realized entitlements and separate loss allocation.

## Dashboard and interactive ledger

The overview uses light layered surfaces, lime accents and compact widgets for
capital position, returns, application progress, people, deadlines and pending
work. Click a capital balance or allocation segment to open the matching ledger
account. Switch between cash-movement and realized-return charts, and use
**Customize view** to save your supporting-widget preferences in that browser.

The overview's live ledger and the Transactions destination share search,
person/IPO/account/type/date filters, cash-in/out/noncash views and expandable
debit/credit entries. Transaction value and actual administrator cash movement
are labelled separately. Running cash uses the complete posting-date order,
including corrections, rather than restarting at the current filter. Participant
accounts do not display the administrator's running cash balance. Workspace
search (Ctrl/Cmd+K) opens a person, IPO, application or source journal directly.

Financial highlights and the live ledger sit immediately below the primary
capital overview, ahead of the optional supporting analysis widgets. The native
home screen likewise places its ledger directly after balances and quick actions.

Run `npm run test:unit` for exact-paise ledger view calculations and filtering;
browser interaction checks remain under `npm run test:e2e`.

The native Android Home and Transactions screens use the same visual priorities:
lime capital summary, compact balances, application/participant context, period
returns, and an expandable ledger with matching filters. See the
[shared design and interaction guide](docs/DESIGN.md) for both clients.

The website is responsive and the Android app uses adaptive navigation,
large-text layouts, keyboard insets and saved form state. See the
[screen-size checks and device acceptance scope](docs/ADAPTIVE_UI.md).

Start an empty shared workspace using the [free Render + Neon setup](docs/FREE_TESTING_SETUP.md).
The web app includes Android download and connection instructions.
[Android testing build 0.2.1](https://github.com/aaditya-arya/M_management/releases/tag/android-v0.2.1-testing)
adds a floating dock, glass-like panel/button depth, contextual placeholders and
save feedback. Fictional fixtures remain confined to explicit demo mode.
