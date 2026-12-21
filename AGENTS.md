# AGENTS.md — Vidange Reminder (100% Native Android & iOS)

Before changing code, read `docs/AGENT-GUIDE.md` and `docs/APPLICATION-AUDIT.md` for current architecture, verification limits and known cross-platform issues.

## Project Overview
**Vidange Reminder** (`com.vidangereminder.app`) is a **100% native dual-platform mobile app** for tracking vehicle oil changes, mileage thresholds, service history, and local reminders:

- **Android (`android/`):** **Kotlin + Jetpack Compose + Material 3** (AGP `9.1.1`, Gradle `9.8.2`, `minSdk 26`, `compileSdk 36`, `targetSdk 36`, JDK 21)
- **iOS (`ios/`):** **Swift + SwiftUI** (iOS `16.0+`, iPhone portrait target; requires macOS + Xcode to compile)
- **Database schema (`supabase/schema.sql`):** Optional Supabase cloud sync schema. Deployment of the current migration must be verified separately.
- **Previous Capacitor/React app:** Historical commit `6a6b13a` in the default branch history

---

## Architecture & File Map

### Android (`android/app/src/main/java/com/vidangereminder/app/`)
- `model/Models.kt` — `FuelType`, `ThemeMode`, `AppLanguage`, `Vehicle`, `MaintenanceRecord`, `ReminderSettings`, `AppState`, `MaintenanceStatus`, `MaintenanceSummary`, `PlannedReminder`
- `domain/MaintenanceCalculator.kt` — Pure calendar-month math (month-end clamping), latest record lookup, `getSummary()`
- `domain/ReminderPlanner.kt` — Pure FNV-1a stable IDs, FR/EN/AR messages, km/date/overdue scheduling, 60-alarm cap
- `data/AppRepository.kt` — Offline JSON persistence (`vidange_state_v1.json`) + scheduled alarm ledger (`notification_ledger_v1.json`)
- `notifications/ReminderScheduler.kt` — Native `AlarmManager` (`setAndAllowWhileIdle`, inexact alarms) + `NotificationChannel`
- `notifications/ReminderReceiver.kt` — `NotificationCompat` alert display + tap-to-open `vehicleId` routing
- `notifications/BootReceiver.kt` — Reschedules pending reminders after device reboot
- `ui/theme/Theme.kt` — Dark (`#0D1624` / `#172438` / `#63E3C5`) & Light (`#F1F5FA` / `#FFFFFF` / `#006D70`) palettes
- `ui/i18n/Copy.kt` — French (`fr`, default), English (`en`), Arabic (`ar`) localization
- `ui/MainViewModel.kt` — `StateFlow<AppState>` state management + persistence + alarm reconciliation
- `ui/screens/VidangeApp.kt` — Compose navigation, state collection and sheet routing
- `ui/screens/HomeScreens.kt`, `HistoryScreen.kt`, `SettingsScreens.kt`, `FormSheets.kt` — Native screens and forms
- `ui/screens/BackupControls.kt` — Document export and merge import
- `MainActivity.kt` — Edge-to-edge `ComponentActivity`, system bar theme sync, notification deep link
- `android/app/src/test/.../MaintenanceLogicTest.kt` — JUnit unit tests for date math, status calculation, and reminder planning

### iOS (`ios/VidangeReminder/`)
- `VidangeReminderApp.swift` — SwiftUI `@main` / `App` entry, theme & RTL environment injection
- `Models/Models.swift` — `Codable` domain models matching Android
- `Domain/MaintenanceCalculator.swift` — Calendar-month clamping + maintenance summary logic
- `Data/AppStore.swift` — `@MainActor ObservableObject` with atomic JSON persistence + notification reconciliation
- `Notifications/NotificationManager.swift` — `UNUserNotificationCenter` scheduling & permission flow (60-alarm cap)
- `Theme/Theme.swift` — Matching dark/light color tokens
- `Views/ContentView.swift` — Tab shell and notification routing
- `Views/DashboardViews.swift`, `SettingsViews.swift`, `FormSheets.swift` — Native screens, backup controls and forms
- `Domain/MaintenanceCalculator.swift` — Maintenance summaries, local reminder planning and monthly costs
- `Info.plist` & `Assets.xcassets/` — Bundle metadata (`fr`/`en`/`ar`), icons, and launch config

---

## Commands (Windows / Android)
```powershell
cd "F:\My Own Games\Vidange Reminder\android"
.\gradlew.bat testDebugUnitTest   # Run Kotlin unit tests
.\gradlew.bat assembleDebug       # Build debug APK -> app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat signedReleaseBundle # Signed release AAB (requires keystore.properties or VIDANGE_KEYSTORE_* env vars)
```

### iOS (macOS + Xcode required)
Open the existing `ios/VidangeReminder.xcworkspace` in Xcode and select the shared `VidangeReminder` scheme. The target uses bundle ID `com.vidangereminder.app` and iOS 16.0+. Run `swift test` from `ios/` for the package tests and build the workspace for an iOS simulator to verify the full app. **Never claim iOS compilation or device testing was verified on Windows.**

---

## Engineering & Design Rules
1. **100% Native Only:** Do **not** introduce WebViews, React, Capacitor, or JavaScript UI layers.
2. **Feature Parity:** Keep data models, status rules, reminder thresholds, and FR/EN/AR localization consistent between `android/` and `ios/`.
3. **Pure Domain Logic:** Keep all date math, progress calculation, and reminder scheduling pure and unit-tested.
4. **Permissions & Privacy:** Android uses inexact alarms (`setAndAllowWhileIdle`) intentionally — do **not** add `SCHEDULE_EXACT_ALARM`. Keep `allowBackup="false"`, `usesCleartextTraffic="false"`, and never commit keystores or secrets.
5. **RTL & Accessibility:** Support French, English, and Arabic (`ar` right-to-left). Maintain `48dp` minimum touch targets on Android and standard HIG sizing on iOS.
6. **Verify Android Changes:** Run `.\gradlew.bat testDebugUnitTest assembleDebug` after any Kotlin/Compose change.

---

## Installed Codex Skills
Use when relevant: `adapt`, `layout`, `typeset`, `animate`, `emil-design-eng`, `polish`, `clarify`, `audit`, `optimize`, `review-security`.
