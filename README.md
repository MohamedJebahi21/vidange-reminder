# Vidange Reminder (Native Android & iOS)

[Project website](https://mohamedjebahi21.github.io/vidange-reminder/) · [All releases](https://github.com/MohamedJebahi21/vidange-reminder/releases) · [Android preview APK](https://github.com/MohamedJebahi21/vidange-reminder/releases/download/v1.0.0-preview.1/Vidange-Reminder-1.0.0-Android-preview.apk)

100% native vehicle oil-change & maintenance reminder app:

- **Android (`android/`):** Kotlin + Jetpack Compose + Material 3 (`com.vidangereminder.app`, `minSdk 26`, `targetSdk 36`)
- **iOS (`ios/`):** Swift + SwiftUI (`com.vidangereminder.app`, iOS `16.0+`)
- **Languages:** French (`fr`), English (`en`), Arabic (`ar` with RTL)
- **Themes:** Dark (`#0C1110` / `#A8DDA9`) & Light (`#F4F7F2` / `#306A3D`)
- **Backup:** Previous Capacitor/React version is preserved on git branch `backup/capacitor-web`.

## Android Build & Test
```powershell
cd android
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
Debug APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

For Play Store release signing, copy `android/keystore.properties.example` to `android/keystore.properties` (or set `VIDANGE_KEYSTORE_*` environment variables) and run `.\gradlew.bat signedReleaseBundle`.

## iOS Build (macOS + Xcode)
The native app project and workspace are already in `ios/`. On macOS, open `ios/VidangeReminder.xcworkspace` in Xcode and select the `VidangeReminder` scheme. The app targets iOS 16.0+ with bundle identifier `com.vidangereminder.app`.

To build for the simulator and run the shared Swift package tests from the repository root

```sh
cd ios
xcodebuild -workspace VidangeReminder.xcworkspace -scheme VidangeReminder -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
swift test
```

The package tests cover the shared domain and cloud model logic. The Xcode build is still needed to verify the complete SwiftUI app. Windows cannot run either iOS verification step.

## Branding
`assets/logo.png` is the source artwork. Android launcher resources live in `android/app/src/main/res/mipmap-*` and use the emblem for adaptive icons. The iOS icon lives in `ios/VidangeReminder/Assets.xcassets/AppIcon.appiconset/`.

## Engineering documentation

- [Application audit](docs/APPLICATION-AUDIT.md) — findings, verification status and improvement roadmap.
- [Agent engineering guide](docs/AGENT-GUIDE.md) — architecture, platform checks and release workflow.
- [Implementation checklist](IMPLEMENTATION-PLAN.md) — completed source changes and remaining verification.
- [Release guide](docs/RELEASE-GUIDE.md) — versioning and distribution steps.
- [AGENTS.md](AGENTS.md) — project rules and native architecture.
