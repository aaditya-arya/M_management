# Responsive web and adaptive Android UI

The website uses responsive layouts. Android uses **adaptive layouts**: the app
changes its arrangement for the current window, orientation and text size.
Android also uses the term responsive for layouts that resize within a window.
See [Android's adaptive layout guidance](https://developer.android.com/develop/adaptive-apps/guides/support-different-display-sizes).

## Behavior

- Web cards reflow, ledger controls wrap, and wide journal tables scroll within
  their container. Mobile dialog actions follow the visible viewport when the
  keyboard reduces it. Touch controls have larger targets and mobile form text
  avoids automatic input zoom.
- Android uses a floating navigation dock on narrow portrait windows, and uses a side
  rail at 600dp or wider, or in short landscape windows at least 480dp wide.
  Navigation uses the available window rather than a device model or orientation
  lock. Compact headers leave more room for records on short/narrow windows.
  The dock shows the selected destination inline at normal text sizes and on
  its own line at enlarged sizes; all five icons retain accessibility names.
- Monetary summary pairs stack with enlarged text on narrow Android windows.
  Amount sizing recalculates when window width or font scale changes; unusually
  long amounts can wrap so digits remain available.
- Android login respects system bars and keyboard insets. Record headings,
  search, filters and records scroll together. Entry sheets open expanded with
  scrollable fields and a visible save action. Financial entry uses an explicit Confirm and save action.
- Navigation, filters, selected records, entry values
  and duplicate-prevention keys survive saved-state restoration. Passwords are
  excluded. Rotation does not trigger the background biometric lock.

## Automated validation

Web: 16 browser tests plus six exact-paise presentation tests and a production
build. The responsive sweep visits all 11 main destinations at each size below,
checking page overflow and card containment. Additional cases cover enlarged
text, dark landscape dialogs, expanded ledger entries, touch target dimensions
and a simulated reduced visual viewport. Keyboard simulation verifies geometry;
it does not reproduce every browser's keyboard implementation.

| Web viewport | Dimensions in CSS pixels |
| --- | --- |
| Small phone | 320 × 568 |
| Phone | 390 × 844 |
| Large phone | 430 × 932 |
| Phone landscape | 844 × 390 |
| Small tablet | 600 × 960 |
| Tablet | 768 × 1024 |
| Tablet landscape | 1024 × 768 |
| Desktop | 1440 × 900 |

Android: eight existing JVM calculation/formatting tests plus eight Compose UI
tests using Robolectric SDK 35 with native graphics. These execute the actual
composables with fictional balanced records, without API calls or financial
writes. Coverage includes 320dp login/forms, 390dp primary destinations and
reports, 800dp tablet navigation and ledger expansion/source details, 800 × 360dp
dark landscape entry, 1.8× text search/navigation, and saved-state restoration of
capital form values and confirmation text. First-use checks cover dropdowns,
placeholders, validation and a clean workspace. Debug APK assembly is checked separately.

Generated screenshots are ignored under `artifacts/responsive-*.png` and
`artifacts/android-ui/`. Android screenshots come from simulated native windows,
including modal windows; they are not physical-device captures.

```powershell
# Start the local API and Vite server before browser checks.
npm run test:unit
npm run test:e2e
npm run build
.\android\gradlew.bat -p android testDebugUnitTest assembleDebug
```

## Device acceptance remaining

No physical Android device or emulator is configured in this workspace. Repeat
the UI checks on hardware, including real keyboard animation, gesture/three-button
navigation, display cutouts, split screen, rotation, largest system text/display
settings and TalkBack. Local SDK 35 tests do not verify Android 16 behavior on a
device. Biometric hardware, notifications, document picking, network sign-in and
offline/reconnect remain the device acceptance checks in [STATUS.md](STATUS.md).
