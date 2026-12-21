# Application audit

This report records the original source review. See [the implementation checklist](../IMPLEMENTATION-PLAN.md) for subsequent changes and remaining verification.

## Scope and outcome

Reviewed the native Android and iOS app source, shared domain behavior, local persistence, notifications, cloud integration flow, project configuration, tests, documentation, GitHub Pages and the published Android preview workflow. This is a functional and maintainability audit. A security assessment, live cloud deployment validation, device testing and visual accessibility certification were not performed.

Android unit tests and the debug build passed on Windows. An optimized Android preview was previously built and published with debug signing. The iOS source is present, but the full Xcode app has not been compiled or run in this environment. Cross-platform production readiness remains unverified.

## Verification evidence

| Check | Result | Evidence |
| --- | --- | --- |
| Android JVM tests | Passed | `android/gradlew.bat testDebugUnitTest`, 30 tests, 0 failures or errors |
| Android debug APK | Passed | `android/gradlew.bat assembleDebug` |
| Android optimized preview | Built previously | Release variant, debug-signed APK on GitHub Releases |
| iOS Swift package tests | Not run | Windows environment has no Swift toolchain or Xcode |
| iOS simulator build and device run | Not run | Requires macOS and Xcode |
| Android/iOS device interaction | Not run | No device connected or configured emulator listed |
| Cloud deployment and live sync | Not verified | Local code and migrations exist, deployed project state unknown |
| GitHub Pages | Previously verified | Public site returned HTTP 200 after deployment |
| Automated CI | Absent | No checked-in GitHub Actions workflows found |

Gradle reported deprecated features that will need investigation before a Gradle 10 upgrade. Passing JVM tests does not establish notification delivery or UI behavior on devices.

## Prioritized findings

### P0 — release blocker

- **Probable iOS compile error.** `ios/VidangeReminder/Notifications/NotificationManager.swift:68` coalesces an optional string ID with a numeric timestamp in the cycle key. Swift requires compatible operands. Convert the fallback to a string and build the complete workspace on macOS. This is a source finding until Xcode confirms it.
- **No verified iOS release build.** The Swift package excludes the app views, notification manager, store and app entry point. Run the workspace simulator build and exercise the app on a device before claiming iOS support. The existing package tests alone cannot cover these files.

### P1 — major

- **Editing a record can change its vehicle on iOS.** `ContentView.swift:54–55,441` passes the selected vehicle to the edit sheet and saves its ID. History lists records across vehicles. Resolve the vehicle from the existing record when editing, and test editing a record belonging to a different vehicle.
- **Notification taps lack iOS navigation.** `NotificationManager.swift:12` posts a notification, but no Swift view subscribes to it. Route the vehicle ID to the dashboard, including cold launches. Android selects the vehicle in `MainActivity.kt` but does not explicitly switch an already-open screen to Home. Test taps from every tab and from a terminated app.
- **iOS reminder selection differs from Android.** `NotificationManager.swift:65–90` fills the 60-slot limit in vehicle order. Android `ReminderPlanner.kt` sorts all candidates by time before limiting them. Extract a pure iOS planner, sort globally and test more than 60 candidates, ties and due-day transitions. iOS also truncates notification dates to minutes, so near-immediate triggers need device verification.
- **Localization is incomplete on iOS.** `ContentView.swift:91,308–315,356–375,421–429` contains English or French literals without Arabic variants. Labels, errors and confirmation buttons need shared localized copy. Test all three languages, RTL layout and larger text on both platforms.
- **Input can silently change meaning.** iOS `ContentView.swift:375–385,441–446` substitutes zero/default intervals or vehicle mileage for invalid input and parses cost using `Double`. Android `VidangeApp.kt:1271–1280` also falls back on invalid mileage and uses locale-independent cost parsing. Reject invalid input with field-level messages and support decimal separators for the chosen locale.
- **Local save failure handling differs.** iOS `AppStore.swift:7–12,45–49` changes published state before persistence and proceeds to record cloud changes even if saving fails. Stage and persist mutations before publishing, surface failure consistently, and test disk-write failure and recovery.
- **Release process lacks a repeatable production path.** The published Android asset is debug-signed and users may need to uninstall it before installing a production-signed build. No checked-in CI runs Android and iOS builds or generates release assets. Establish production signing ownership and a documented versioned release process before broad distribution.

### P2 — moderate

- **Date-only values can shift on iOS.** `Models.swift` stores `Date` values, while cloud mapping in `CloudModels.swift:73–88` uses the current timezone. Travel can change the calendar day represented by a stored instant. Introduce an explicit date-only representation with migration tests covering timezone changes and daylight saving transitions.
- **Android date picker uses local timezone for UTC picker values.** `VidangeApp.kt:1230–1233,1294–1297` converts picker timestamps using `ZoneId.systemDefault()`. Material date picker values represent UTC days. Verify dates in negative and positive offsets and normalize consistently.
- **iOS validation has fewer rules.** `AppStore.swift:126–150` does not match Android `Validation.kt` for record chronology, text limits and correction against recorded mileage. Share test fixtures and align accepted values, including reminder threshold ordering.
- **iOS history cost display drops decimals.** `ContentView.swift:264` converts cost to `Int`. Use locale-aware currency formatting with the required currency precision.
- **Android date and notification UI need device checks.** Notification permission is requested from the reminders screen and scheduling is inexact. Verify denial, permission changes, reboot and battery restrictions on supported OS versions.
- **Cloud workflow messages are uneven.** Android `MainViewModel.kt` exposes several English status and error strings. Translate user-facing messages and test offline, reconnect, conflict and interrupted migration flows with a disposable test project.
- **Large UI files impede changes.** Android `VidangeApp.kt` contains navigation, screens and forms in one file. iOS `ContentView.swift` combines similar concerns. Split by feature while keeping behavior unchanged and add UI tests around navigation.
- **Website download link depends on one asset filename.** `docs/index.html` uses a latest-release download URL with the preview filename. A future release with a different filename will break the button. Update the website and release metadata together or generate links from release data.

### P3 — polish

- The site uses an illustrative phone graphic. Replace it with current, permission-cleared native screenshots after device validation and provide localized store-facing copy.
- iOS uses a long-press context menu for vehicle editing. Add a discoverable visible edit action and verify VoiceOver labels on icon-only controls.

## Design and accessibility review

Static review only. Scores are provisional source-based estimates on a 0–4 scale and do not establish WCAG or platform conformance.

| Dimension | Score | Evidence |
| --- | --- | --- |
| Accessibility | 2 | Native controls and some Android icon descriptions exist, but iOS icon-only actions and untranslated labels need review |
| Performance | 2 | Android uses lazy lists, while full-state validation and repeated iOS state writes need profiling with larger datasets |
| Responsive design | 2 | Native scrolling and responsive website breakpoints exist, but large text, compact screens and RTL need device checks |
| Theming | 3 | Both platforms use dark and light palettes, with some local color choices |
| Anti-patterns | 2 | Repeated cards and the illustrative website phone warrant a visual review, while native screen consistency remains unverified |

**Indicative total 11/20.** Anti-pattern verdict remains provisional. Repeated cards and a stylized website phone illustration warrant a visual pass. No contrast ratios, touch-target measurements or runtime accessibility results were collected.

## Strengths

- Native Kotlin/Compose and Swift/SwiftUI implementations preserve platform conventions.
- Domain calculation is separated from most UI code. Android tests cover calendar math, reminders and cloud behavior.
- Both apps model offline state and optional cloud synchronization, with explicit conflict and migration flows in source.
- Android reminder reconciliation accounts for delivery history and reboot events.
- The public website links to release assets and release notes.

## Improvement roadmap

1. **Release gate** — compile the iOS workspace, fix the cycle-key expression and record editing, and verify notification routing on both platforms.
2. **Parity** — use shared date-only and reminder test vectors, unify validation and translations, and test locale-aware input.
3. **Delivery** — add CI for Android tests/build and macOS Swift tests/simulator builds. Publish production-signed, versioned APKs through a documented release process.
4. **Quality** — add UI automation for onboarding, two-vehicle editing, reminders, permission denial, offline recovery, RTL and large text. Profile persistence with large histories.
5. **Product** — consider export/import, mileage entry reminders, service cost trends and per-vehicle notification preferences after the core flows are reliable.

## Manual acceptance checklist

- Create two vehicles, select one, edit the other vehicle’s historical service, and confirm ownership remains unchanged.
- Check a month-end service, leap year, due day and a timezone change against the same expected results on both platforms.
- Grant and deny notifications, tap a reminder while the app is closed and while another screen is open, and confirm the correct vehicle opens.
- Change language to French, English and Arabic, then test large text, screen readers and RTL navigation.
- Exercise offline edits, reconnect, account migration and conflict resolution with a test account in a verified test environment.
- Install the intended release APK on a physical Android device and test the iOS build on a simulator and physical iPhone.
