# Delivery status — 5 December 2026

## Simple applicants, results and later profit sharing

- Applicant setup now asks only for people, lots and the prefilled price. Removed profit/loss percentages, agreement references, effective dates and the ownership/agreement confirmation. References remain automatic; dates and account exceptions are expandable.
- Nobody allotted saves the verified result directly without an agreement or review, creates no holding/profit/cash movement and does not generate irrelevant review reminders. Approval is never fabricated. Actual share purchases and sales retain their professional-review gates, and bank releases remain separate from money returned.
- When the first actual share sale has no saved split, it asks for the agreed profit and loss shares. Optional document references and an effective date are expandable. The split and sale save atomically before entitlement is calculated; existing agreements, original references and historical allocations cannot be overwritten.
- Reduced the administrator guide from nine steps to four, with explicit instructions to skip shares/profit when nobody received shares. Existing financial records and the native Android implementation are unchanged.
- Validation: production TypeScript/Vite build; backend **90 passed / 2 PostgreSQL-only skipped**; **32 browser scenarios passed across runs**. The final targeted checks passed all four applicant/result/sale scenarios and five import/form regressions. Coverage includes no-agreement setup and zero outcomes, exact first-sale allocation, immutable existing terms, resetting confirmation when inputs/applicants change, phone layouts, navigation and financial posting failures. Screenshots were inspected using fictional local demo data.

## Edge-to-edge web workspace

- Removed the outer workspace margin, border, shadow and rounded corners at every breakpoint. The authenticated web app fills the browser viewport while retaining independent record/navigation scrolling.
- Removed the focus rectangle from the programmatically focused page title; keyboard focus indicators on interactive controls remain visible.
- Validation: production TypeScript/Vite build and **12 browser checks passed**, including exact viewport coverage on desktop, short screens with enlarged text and phone; navigation across eleven screens at eight viewport sizes; sidebar shortcuts, logo navigation and form controls. Desktop and phone screenshots were inspected. Web-only change.

## Web frame and navigation cleanup

- Initially kept a rounded workspace frame inside the viewport (superseded by the edge-to-edge correction above), with independent content/navigation scrolling and reachable account controls on short screens. Fixed hidden metric help text contributing to horizontal overflow at larger text sizes.
- Made the Ledger logo a keyboard-accessible Overview link. Ctrl+B / Command+B toggles the sidebar, with the preference retained after refresh and a reopen control on narrow screens.
- Replaced marketing headings with screen names, shortened dashboard/ledger labels, removed repeated captions, and kept financial definitions available on demand. Search shows the appropriate keyboard hint for the platform.
- Validation: production TypeScript/Vite build; **37 browser scenarios passed across runs** (33 in the final full-suite run, plus all four workflow checks after correcting their test authentication setup). Navigation-focused tests reuse demo sessions to respect the unchanged sign-in limit. Desktop, phone, landscape, short-height and enlarged-text layouts were checked. Changes are limited to web code, tests and documentation; no API, accounting or Android implementation changed.

## IPO setup from a source link

- Added an administrator-only, read-only IPOji preview endpoint and a link-first IPO form. Imported company/category, dates, exact price-band amounts, shares per lot and registrar remain editable; the source URL and fetch timestamp are preserved on save. Missing fields stay blank. Unsupported/unavailable pages keep manual entry available.
- IPO setup no longer asks for an exchange symbol. The API generates a short display label when omitted or blank, and existing labels remain compatible. IPO dates support direct DD/MM/YYYY typing and a calendar mode, without defaulting unknown dates to today.
- Fetching is limited to canonical HTTPS IPOji detail pages, with no redirects or forwarded session credentials, bounded response size/time, and explicit source review before persistence. Accounting and application-review gates are unchanged.
- Validation: production build; backend suite **74 passed, 2 PostgreSQL-only skipped**; **8 browser checks passed** covering imports, missing/error states, date edits, symbol-free save and existing button/menu interactions. The actual Matangi Rubber link filled the local demo form without saving, and a second live SME detail page also parsed successfully. This update changes the website and shared API; the native Android package remains 0.3.3.

## Workflow navigation update

- Added a nine-step administrator workflow guide and a separate three-step read-only participant guide, with source-screen links, Previous/Next controls and retained step selection when returning from a screen.
- Added a labelled mobile page selector, visible help entry points, addressable screen URLs, browser Back/Forward support and heading focus after navigation.
- Validation: production TypeScript/Vite build; six existing exact-paise unit checks; four workflow browser scenarios; two existing button/menu interaction scenarios; responsive traversal of eleven screens at eight viewport sizes. The combined browser run timed out taking the final dashboard screenshot; the responsive test passed in isolation on rerun. No accounting operations or native Android code changed in this update.

This is a runnable implementation with a tested accounting backend, an interactive web application and a compiled native Android companion. It is ready for local evaluation with labelled demo data. It has not been represented as a production-certified financial platform.

## Implemented

- React/TypeScript web application with all requested main destinations, responsive layouts, light/dark appearance, source-record drawers, typed entry forms, search, filters, explicit loading/empty/error states and accessible navigation/dialogs.
- Exact integer-paise double-entry accounting, Decimal calculations, transactional writes, journal reconciliation, source references, duplicate protection and protected audit history.
- Distinct capital provider, applicant, securities holder and beneficial owner; a recorded professional review gates operational application transitions.
- IPO and participant management; immutable per-application profit/loss agreements; mandate/block/unblock states; verified allotment debits; partial/full sales; independent proceeds receipts; profit allocations; partial settlements; ledger-backed balances and exports.
- Coordinated correction/reversal of contributions, advances, returns, charges, suspense, acquisition debits, trades, sale receipts and settlements. Dependency checks prevent undoing acquisitions with active sales or trades with active receipts/overpaid entitlement. Original journals, trades and payments remain in history; acquisition materialization changes retain before/after audit facts.
- Normalized SQLAlchemy schema and three Alembic migrations; PostgreSQL deferred journal-balance triggers and SQLite/PostgreSQL append-only audit/journal/agreement/allocation protection.
- Scrypt passwords, hashed opaque access/refresh tokens, refresh rotation, HttpOnly/SameSite web cookies, CSRF request/origin checks, login rate limiting, admin/participant enforcement and participant-level read/export/evidence isolation.
- PDF/PNG/JPEG evidence uploads with size/type/signature checks, SHA256 records and protected downloads; durable filesystem storage configuration.
- CSV/XLSX/PDF statements, participant/IPO/date filters, actual journal lines and derived summaries; exports are audited and demo-labelled.
- Authenticated event streams for changes from either client, with permission-checked snapshot refresh; a separate API write was observed updating the open browser without an explicit refresh.
- Native Kotlin/Compose Android Home/IPOs/Applications/People/More, record details, entry workflows, search/status filters, capital/holdings/trade/settlement/history/reconciliation views, authenticated report downloads, evidence upload, encrypted recent snapshot, offline indicator, Keystore session storage, biometric unlock, light/dark appearance and opt-in local reminders.
- Gradle wrapper, debug APK, signed-release instructions, API documentation, deployment configuration, user guide and backup/restore instructions.
- Cloud Compose configuration with private PostgreSQL/application services, persistent receipt storage and a Caddy HTTPS proxy; domain/server setup guide and same-origin API documentation links. Source and subsequent validated changes are pushed to the configured GitHub repository.

## Verification

The dashboard design update is documented in [DESIGN.md](DESIGN.md): both clients
now expose ledger search, account/person/IPO/date filters, expanded source entries
and cash-direction summaries. Its additional checks are six web presentation
tests, 16 browser tests and 16 Android tests (eight calculation/formatting and
eight local Compose UI tests), plus both builds. Adaptive layout coverage is
documented in [ADAPTIVE_UI.md](ADAPTIVE_UI.md).

The automated suite covers zero/one/multiple/partial allotment, partial/final exits, profit/loss/charges, independent profit/loss shares, several participants on one IPO, advances/unblocks/actual returns, partial/over settlements, duplicate requests, invalid references/quantities, participant access, database failure rollback, mobile bearer/web cookie access to the same state, rotating refresh tokens, ledger/holding reconciliation, correction dependencies and corrected re-entry. PostgreSQL-specific checks exercise deferred rejection of unbalanced journals and concurrent oversell prevention. Migration tests verify creation and immutable audits. Browser checks cover navigation, source details, real capital entry/reversal, exports, theme, mobile layout and external-change refresh. Android unit tests verify Indian currency formatting.

Original backend acceptance: 36 PostgreSQL tests passed; 34 SQLite tests passed with the two PostgreSQL-only cases skipped. Current UI checks: 16 browser end-to-end tests, six web exact-paise presentation tests and 16 Android tests (including eight Robolectric Compose UI tests) passed; web production build and Android debug assembly passed. Screenshots and the packaged debug APK are in `artifacts/`. The temporary PostgreSQL server was stopped; its ignored test files remain under `artifacts/pg-test/` because automatic approval blocked recursive cleanup. Backend tests use isolated databases; browser contribution tests post a compensating reversal so they do not change the demo capital balance.

## Remaining verification and operational boundaries

- No Android device or emulator was connected/configured. The APK compiles, calculation tests pass, and Robolectric SDK 35 tests render and interact with phone/tablet/landscape/large-text Compose layouts, ledger sources and restored forms. Device-level sign-in, biometric hardware, Android file picking, notifications, real keyboard/system bars, rotation and offline/reconnect still require the manual checks below. Simulated UI and API checks do not substitute for device acceptance.
- No public deployment or organization-owned release signing was performed. Docker configuration and HTTPS deployment instructions are provided; the Docker image itself has not been built here because Docker Engine was unavailable. PostgreSQL was tested with a checksum-verified temporary portable PostgreSQL 17.12 runtime, independent of the stopped Docker installation.
- Legal, tax and accounting approval of the funding/ownership arrangement must come from the user's professional. Software review fields do not supply that approval. All charges/taxes and market estimates are manually entered; no live IPO/pricing/registrar feed is claimed.
- No dedicated password-reset, session/device-revocation or backup-scheduler UI is included. Those operations currently require the controlled operational procedures in OPERATIONS.md. Evidence is private filesystem storage, not a cloud object-storage integration. Alarms must be rescheduled after reboot. Notifications are reminders, not confirmation records.
- Backdated financial posting is allowed for recordkeeping. A filtered report shows period movements, not a reconstructed historical holdings/market-price snapshot. Current unrealized estimates are labelled as export-time estimates.
- Legacy receipt journals without a unique source match are not automatically reversed. They remain visible for reviewed reconciliation rather than guessing at a linked trade.
- The small-workspace login rate limiter is in process memory. The documented deployment uses one worker; production scaling needs a shared/proxy rate limiter. The event stream checks for committed changes every second; it does not promise zero-latency delivery.

## Android acceptance checks

1. On Android 9+ and a current Android release, install the debug APK and connect to the shared API; verify demo labelling and participant restrictions.
2. Register a draft, record its review, progress the mandate and allotment, enter a partial sale, confirm proceeds and settle profit. Verify each change appears on the web and that web writes appear on Android.
3. Upload a real PDF/photo receipt and save each report format through Android's document picker. Check denied permissions and network failures.
4. Enable biometrics on supported hardware, background/reopen the app, cancel authentication, retry, then sign out. Confirm cached data is cleared.
5. Disable connectivity, view the last encrypted snapshot, verify the offline timestamp and disabled writes, reconnect and confirm refresh.
6. Schedule notifications with granted/denied permission, verify reminder wording and issue dates, and check application closing/allotment/listing reminders on a real device.
7. Repeat in light/dark mode, larger system font sizes, portrait/landscape and a tablet. Review a production restore drill and obtain professional sign-off before real record entry.

## Android-first testing update

See [ANDROID_TESTING.md](ANDROID_TESTING.md) and [FREE_TESTING_SETUP.md](FREE_TESTING_SETUP.md).
The installable 0.2.0 debug APK is a GitHub release asset with a public download
manifest. Login, header and Settings expose Android installation instructions.
The Android dock, form placeholders, verification/validation feedback and panel
depth have been refreshed; web motion respects reduced-motion preferences.

Render configuration starts an empty workspace and uses external PostgreSQL.
Migration 0004 adds private database evidence storage for ephemeral hosts;
metadata, bytes and audit commit atomically. Prior filesystem evidence still
requires its original volume/backup. No hosted application or cloud database
has been provisioned; user-owned Render/Neon project setup is still required.

Final verification for this update: 40 PostgreSQL backend tests passed, including
clean-workspace bootstrap, migration 0004, durable evidence access/isolation and
rollback. Six web calculation tests and 16 Android tests passed. Web browser
coverage includes responsive sizing, install access before/after login, reduced
motion and pending/failed submission behavior. Both client builds passed; the
public APK was downloaded and its size and SHA-256 matched the manifest. The
Docker image itself remains unbuilt locally because Docker Engine is unavailable.

Successful API responses now wait for database commit before reaching either
client. A regression test observes the ASGI response boundary to verify that
commit completes first, preventing immediate post-login/read-after-save races.

## Raised glass field update (Android 0.2.1)

Android and web inputs/buttons now use a rounded silver surface, opposing soft
shadows and a reflective rim inspired by the supplied visual reference. Input
labels remain visible. The standalone payment verification checkbox is removed
from both clients; the adjacent confirmation text and explicit Confirm and save
action convey the same meaning and supply the API confirmation flag. Backend
payment validation and accounting behavior are unchanged. Sixteen Android tests,
sixteen browser tests and both builds passed, including state restoration, no
verification checkbox in the form, real confirmed capital entry/reversal, dark
landscape and large-text layouts. The current testing APK is linked from the web
release manifest.

## Ledger branding and interaction update (December 3)

Product branding, browser metadata, exported report titles and report filenames
now use Ledger. Financial issue labels, stable API headers, package IDs and
encrypted-storage identifiers remain compatible. Web primary actions have a
lime accent with consistent hover/press/focus feedback. Menus dismiss outside
or with Escape; refresh exposes a pending state and blocks repeated clicks;
failed sign-out shows its error without discarding the current workspace.
Dialog borders no longer dismiss forms, eight-character participant passwords
match the server policy, and dark-mode detail text inherits the correct color.

Verification: web production build, six exact-paise unit checks, five download
integrity checks and 51 backend tests passed (two PostgreSQL-specific tests
skipped). All 25 browser scenarios have passing results across the runs,
including the final isolated all-screen-size check after native compilation
finished. Five Android updater JUnit tests passed
using the production helper declarations compiled separately from the Compose
sheet. The full Robolectric UI run did not finish because its 165 MB native
runtime dependency stalled, and a separate fetch was rate-limited. Physical
device installation and behavior still require acceptance on an Android 9+
phone.

Ledger 0.3.3 assembled successfully as a non-debuggable sideload APK, with
Android 9 minimum and the live workspace address embedded. Android build tools
verified its signing certificate and 16 KB ZIP alignment; its label and version
were checked from the packaged manifest. The website's release metadata records
the new testing certificate and explains the fresh-install requirement for
older 0.3.1 testing installs. The old GitHub release is retained.
