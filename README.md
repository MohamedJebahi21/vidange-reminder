# Vidange Reminder

[![Native app checks](https://github.com/MohamedJebahi21/vidange-reminder/actions/workflows/native-checks.yml/badge.svg)](https://github.com/MohamedJebahi21/vidange-reminder/actions/workflows/native-checks.yml)

A native Android and iOS companion for tracking vehicle oil changes, mileage and maintenance reminders.

[Website](https://mohamedjebahi21.github.io/vidange-reminder/) · [Releases](https://github.com/MohamedJebahi21/vidange-reminder/releases) · [Android 1.2.0 preview](https://github.com/MohamedJebahi21/vidange-reminder/releases/tag/v1.2.0-preview.1)

## Features

- Vehicle profiles, mileage updates and service history
- Service priorities, date and mileage reminders, and optional weekly mileage prompts
- Spending by vehicle and six-month trends
- Offline backup export and merge import
- Searchable service history and shareable service summaries
- Optional cloud sync
- French, English and Arabic with right-to-left support
- Adaptive graphite and blue palettes with system, light and dark appearance
- Native keyboard navigation, scrollable forms and accessible controls

## Vehicles and saved data

Add vehicles from the dashboard vehicle selector or the Vehicles tab. Each vehicle has its own configuration, mileage and service history. The dashboard switches to a newly added vehicle automatically.

Changes are saved locally and remain available after closing or updating the app. Use Settings to export a backup and merge it on another device. Removing the app or clearing its data can remove local records. Export a backup beforehand. Deleting a vehicle also deletes its associated service history after confirmation.

If the primary local file cannot be read, the app attempts to recover its previous backup. If recovery fails, the app preserves the existing files and prevents new writes.

## Design references

The native interface follows the color roles and accessibility guidance in [Material Design 3](https://m3.material.io/styles/color/the-color-system/) and [Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/color/). The palette uses blue for actions and labeled status colors for maintenance alerts.

## Platforms

| Platform | Technology | Minimum |
| --- | --- | --- |
| Android | Kotlin, Jetpack Compose, Material 3 | Android 8.0 |
| iOS | Swift, SwiftUI | iOS 16 |

Both apps use the bundle/application identifier `com.vidangereminder.app`. The previous Capacitor version is preserved in commit [6a6b13a](https://github.com/MohamedJebahi21/vidange-reminder/tree/6a6b13a1425cbefd1752e207a556b966cd86c43e).

## Android

From `android/` on Windows

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Production distribution requires the owner's release signing configuration. See the [release guide](docs/RELEASE-GUIDE.md).

## iOS

On macOS with Xcode, from `ios/`

```sh
swift test
xcodebuild -workspace VidangeReminder.xcworkspace -scheme VidangeReminder -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```

The Swift package tests cover shared domain and cloud model logic. The workspace build also compiles the app. Device testing and Apple distribution remain separate steps.

## Downloads

The Android preview is an optimized, test-signed local-only build intended for evaluation. Cloud sync is disabled. Download the APK from the [1.2.0 preview release](https://github.com/MohamedJebahi21/vidange-reminder/releases/tag/v1.2.0-preview.1). Production Android and iOS distribution require the owner's established signing and distribution accounts.

## Documentation

- [Agent engineering guide](docs/AGENT-GUIDE.md)
- [Application audit](docs/APPLICATION-AUDIT.md)
- [Production readiness audit and Google Play launch plan](docs/PRODUCTION-READINESS-AUDIT.md)
- [Launch implementation tracker](docs/LAUNCH-IMPLEMENTATION-PLAN.md)
- [Operations and deployment runbook](docs/OPERATIONS.md)
- [Unreleased 1.2.0 notes](docs/RELEASE-NOTES-1.2.0.md)
- [Privacy policy](docs/privacy.html) · [Account deletion](docs/delete-account.html)
- [Current enhancement checklist](docs/ENHANCEMENT-CHECKLIST.md)
- [Historical implementation plan](IMPLEMENTATION-PLAN.md)
- [UX acceptance checklist](docs/UX-ACCEPTANCE.md)
- [Release guide](docs/RELEASE-GUIDE.md)
- [Project rules](AGENTS.md)

GitHub Actions runs Android and iOS checks. Review the [workflow results](https://github.com/MohamedJebahi21/vidange-reminder/actions/workflows/native-checks.yml) for the current commit.

## License

Copyright (c) 2026 Mohamed Jebahi. All rights reserved. The code is public to read, but you may not copy, modify or republish the app without written permission. You may install the builds from [Releases](https://github.com/MohamedJebahi21/vidange-reminder/releases) for personal use. See [LICENSE](LICENSE).
