# Android testing build 0.2.1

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

The app starts with an empty server-address field. Paste the HTTPS address of
your deployed workspace, then use your own administrator account. Demo login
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
