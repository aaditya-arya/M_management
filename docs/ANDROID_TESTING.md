# Android testing builds

## Ledger 0.3.3

The current app opens `https://m-management-eta.vercel.app` by default and
accepts the website's verified `/downloads/` APK links when checking for
updates. Product branding is Ledger. The package ID stays `com.ipoledger.app`.

The earlier 0.3.1 public APK used a testing key unavailable on this computer.
Version 0.3.3 uses this computer's retained Android testing key. Its public
certificate fingerprint is recorded in `public/android-release.json`, and the
website explains the fresh-install requirement for older testing builds.
Confirm records are synchronized before removing an older app; uninstalling
clears its saved session and offline copies. No private signing key is committed.

Sideload builds keep resource/code optimization enabled by default. On a
memory-constrained development computer, `-PledgerOptimizeSideload=false`
builds the same non-debuggable testing variant without R8 optimization. The
published 0.3.3 testing APK uses this option; it is larger, and avoids requiring
the optimizer to finish on this computer. HTTPS-only release behavior remains.

## Earlier visual changes (0.2.1)

The Android client now uses a floating navigation dock, selected destination
animation, layered panel highlights, button depth and spring press feedback.
Large text gets a full-width destination label rather than cramped labels under
every icon. Tablets retain their side navigation.

Forms retain visible labels and add contextual placeholders. Tapping the body of
a choice field opens its menu. Fields keep their saved values during rotation;
empty required fields show an animated error. Save buttons show activity while
the request runs, and successful server writes trigger confirmation and haptic
feedback. A failed write does not show success. System animator settings govern
native Compose animations.

The app now starts with the deployed Ledger address. To use another workspace,
open Connection settings and enter its HTTPS address, then use your own account. Demo login
credentials and emulator instructions are no longer presented in the login UI.
An empty workspace offers opening-capital and participant entry. No sample
participants, IPOs or transactions are created when `DEMO_MODE=false`.

This is a debug-signed testing APK, not a Google Play or production-signed
release. The signing key is never committed. Future production distribution
needs an owner-controlled release signing key and device acceptance.

Validation: 16 Android tests, including eight Compose UI tests under Robolectric
SDK 35, plus debug APK assembly. The additional tests exercise real dropdown
taps, placeholders, required-field validation and first entry in a clean
workspace. Existing phone/tablet/landscape/large-text, ledger and restoration
checks remain in place. Physical-device sign-in, keyboard/system bars, biometric
hardware, uploads and notifications still need testing after deployment.

The 0.2.1 visual update uses rounded silver fields and buttons, opposing soft
shadows and a fine reflective rim. Input labels stay visible, without rectangular
outline borders. The separate verification checkbox is removed. Payment, receipt,
allotment and settlement forms instead show their confirmation meaning next to
**Confirm and save**; that deliberate action supplies the API confirmation flag.
Other forms continue to use **Save record**. Server validation is unchanged.

Android 0.3.1 defaults to the deployed HTTPS workspace at
`https://m-management-rbox.vercel.app`. Ordinary sign-in shows email/password;
server configuration is under Connection settings. An existing saved workspace
is preserved to keep its tokens bound to the original server. The live server
address is public configuration; credentials remain private and are entered by
the user.
