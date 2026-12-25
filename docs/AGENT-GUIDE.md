# Agent engineering guide

Read `AGENTS.md` for mandatory project rules, `docs/APPLICATION-AUDIT.md` for the original findings and [the enhancement checklist](ENHANCEMENT-CHECKLIST.md) for current implementation status and verification limits.

For launch decisions, read the [production readiness audit](PRODUCTION-READINESS-AUDIT.md) and verify its findings against the current revision and deployment.

## Product and ownership

Vidange Reminder is a native vehicle maintenance app. Android lives in `android/` and uses Kotlin, Compose and Material 3. iOS lives in `ios/` and uses Swift and SwiftUI. Keep the two implementations behaviorally aligned. The static GitHub Pages site in `docs/` is a separate project website and is never embedded in the mobile apps.

| Area | Android | iOS |
| --- | --- | --- |
| Models | `model/Models.kt` | `Models/Models.swift` |
| Maintenance math | `domain/MaintenanceCalculator.kt` | `Domain/MaintenanceCalculator.swift` |
| Reminder planning | `domain/ReminderPlanner.kt` | `Notifications/NotificationManager.swift` |
| Persistence | `data/AppRepository.kt`, `data/AtomicStore.kt` | `Data/AppStore.swift` |
| UI state | `ui/MainViewModel.kt` | `Data/AppStore.swift` |
| Screens | `ui/screens/VidangeApp.kt`, `HomeScreens.kt`, `HistoryScreen.kt`, `SettingsScreens.kt`, `FormSheets.kt` | `Views/ContentView.swift`, `DashboardViews.swift`, `SettingsViews.swift`, `FormSheets.swift` |
| Cloud UI and sync | `data/CloudRuntime.kt`, `data/CloudSyncEngine.kt`, `data/SyncJournal.kt` | `Data/CloudAccountStore.swift`, `Data/CloudSyncEngine.swift` |
| Localization | `ui/i18n/Copy.kt`, `ui/i18n/CloudMessages.kt` | `AppLanguage.text` in `Models.swift` and localized view labels |
| Tests | `android/app/src/test/` | `ios/Tests/` and `ios/Package.swift` |

Android source paths in the table are relative to `android/app/src/main/java/com/vidangereminder/app/`. iOS paths are relative to `ios/VidangeReminder/`.

## Change workflow

The dashboard service queue orders non-electric vehicles by maintenance status, remaining days, remaining mileage and ID. Statistics group recorded service costs by vehicle. Both calculations live in the platform maintenance calculators and have regression tests.

The native palettes use graphite surfaces, blue actions and labeled green, amber and red status colors. Keep semantic light and dark tokens aligned across platforms. Review `docs/site.css` for the public site palette when changing brand colors.

1. Identify the user flow and its equivalent on the other platform. Check the audit for known differences.
2. Keep date math and reminder decisions deterministic. Use explicit dates and time zones in tests. Cover month ends, leap years, due days, multiple vehicles and disabled reminders.
3. Preserve stable record IDs and vehicle ownership. Exercise edits, deletion, mileage correction and offline persistence.
4. Update French, English and Arabic copy together. Check RTL, screen readers, large text and platform touch targets.
   Use [native interaction acceptance](UX-ACCEPTANCE.md) for keyboard, scrolling and navigation checks.
5. Run the relevant tests below and record actual results. Keep source review, compilation and device verification separate.
6. Update the audit or release notes when a finding changes. Never mark iOS verified based on an Android build or a Swift package test alone.

## Android verification

From `android/` on Windows

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

The project targets Android 8.0 and later. Local SDK paths and optional cloud configuration are machine-specific. Test reminders on real devices as well as the JVM suite. Android uses inexact alarms and may delay delivery under system restrictions.

The GitHub Actions workflow `native-checks.yml` runs Android and iOS builds and tests. Review its actual results after pushing changes.

## iOS verification

On macOS with Xcode, from `ios/`

```sh
swift test
xcodebuild -workspace VidangeReminder.xcworkspace -scheme VidangeReminder -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```

The package tests cover the listed package sources only. The workspace build also compiles the app UI, store and notifications. Use an iPhone simulator and a physical iPhone for notification permissions, background execution, links, RTL and accessibility. The project targets iOS 16 and later on iPhone.

## Cloud and local state

Cloud sync is optional. Local data is the primary offline experience. Configuration examples are in `android/supabase.properties.example` and `ios/Config/Supabase.xcconfig.example`. The SQL migration is in `supabase/migrations/` and the schema mirror is `supabase/schema.sql`. A checked-in migration does not prove it has been deployed. Use a disposable test project for end-to-end account, migration, conflict and reconnect tests. Document the tested environment and result without including account credentials.

The account deletion function is in `supabase/functions/delete-account/`. Follow the [operations runbook](OPERATIONS.md) for deployment and recovery. Shared calendar cases live in `ios/Tests/Fixtures/` and are consumed by both test suites. Android managed state uses a device-bound AES-GCM key and iOS uses protected files excluded from backup. Exports remain user-controlled.

## Website and releases

GitHub Pages serves `docs/` from `main`. The site links to GitHub Releases. The current Android download is a test-signed, local-only preview. Production release signing remains outstanding. The pinned download URL includes a release tag and asset filename, so update it when publishing a new version. See `docs/RELEASE-GUIDE.md`.

Before a production release, verify both platform builds, complete device acceptance, establish the production signing process, increment version metadata and attach the intended Android APK to a versioned GitHub release. Verify the public download and Pages deployment. iOS distribution requires the appropriate Apple distribution workflow on macOS.

## Handoff

Record the changed files, test commands and results, unverified platform checks, and any remaining release blockers. Use [the enhancement checklist](ENHANCEMENT-CHECKLIST.md) for current status. The audit and migration notes retain historical context.

Reminder planning prioritizes the next request per vehicle within the 60-request cap. Weekly prompts and per-vehicle reminder settings synchronize with cloud settings. Android alarms are inexact and iOS delivery is controlled by the system.

Routine local commits are serialized and saved off the UI thread before publishing state. Android shares the cloud mutex with local commits. iOS uses a commit gate and checks the expected state before applying a cloud result. Initial storage loading remains synchronous. Preserve these ordering and recovery guarantees when changing persistence.
