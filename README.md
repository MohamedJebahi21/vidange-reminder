# Vidange Reminder

A native Android and iOS companion for tracking vehicle oil changes, mileage and maintenance reminders.

[Website](https://mohamedjebahi21.github.io/vidange-reminder/) · [Releases](https://github.com/MohamedJebahi21/vidange-reminder/releases) · [Android 1.1.0 preview](https://github.com/MohamedJebahi21/vidange-reminder/releases/tag/v1.1.0-preview.1)

## Features

- Vehicle profiles, mileage updates and service history
- Service priorities, date and mileage reminders, and optional weekly mileage prompts
- Spending by vehicle and six-month trends
- Offline backup export and merge import
- Optional cloud sync
- French, English and Arabic with right-to-left support
- Adaptive navy, teal and blue light and dark themes
- Native keyboard navigation, scrollable forms and accessible controls

## Platforms

| Platform | Technology | Minimum |
| --- | --- | --- |
| Android | Kotlin, Jetpack Compose, Material 3 | Android 8.0 |
| iOS | Swift, SwiftUI | iOS 16 |

Both apps use the bundle/application identifier `com.vidangereminder.app`. The previous Capacitor version is preserved in commit [6a6b13a](https://github.com/MohamedJebahi21/vidange-reminder/tree/6a6b13a1425cbefd1752e207a556b966cd86c43e).

## Android

From `android/` on Windows

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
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

The Android preview is a debug build intended for evaluation. Download the APK from the [1.1.0 preview release](https://github.com/MohamedJebahi21/vidange-reminder/releases/tag/v1.1.0-preview.1). Production Android and iOS distribution require the owner's established signing and distribution accounts.

## Documentation

- [Agent engineering guide](docs/AGENT-GUIDE.md)
- [Application audit](docs/APPLICATION-AUDIT.md)
- [Implementation checklist](IMPLEMENTATION-PLAN.md)
- [UX acceptance checklist](docs/UX-ACCEPTANCE.md)
- [Release guide](docs/RELEASE-GUIDE.md)
- [Project rules](AGENTS.md)

GitHub Actions runs Android and iOS checks. Review the [workflow results](https://github.com/MohamedJebahi21/vidange-reminder/actions/workflows/native-checks.yml) for the current commit.
