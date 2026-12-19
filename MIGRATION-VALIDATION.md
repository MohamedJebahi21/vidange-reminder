# Native migration validation

Date of validation: December 19, 2026

## Implemented

- Added Capacitor 9.2.0 Android, iOS, and core projects with application ID `com.vidangereminder.app`.
- Kept the existing React, TypeScript, Vite, Tailwind, localStorage, PWA, and optional Supabase frontend.
- Added Capacitor App, Keyboard, Local Notifications, Splash Screen, and Status Bar integrations.
- Added native local notification permission handling, scheduling, updates, cancellation, rescheduling, Android channels, notification tap routing, and a browser foreground fallback.
- Added date approaching, date due, next-day overdue, mileage threshold, mileage due, and mileage overdue planning.
- Added durable reminder cycle identifiers and scheduling reconciliation with retries and queue limits.
- Added Android back handling, keyboard resize and focus scrolling, lifecycle refresh, status bar updates, safe-area CSS, offline bundled assets, and PWA service worker updates.
- Added checked-in Android launcher, monochrome notification, and splash resources. Added checked-in iOS app icon and launch storyboard resources.
- Added Android release signing configuration that reads `android/keystore.properties` or `VIDANGE_KEYSTORE_*` environment variables. No signing secret is stored in the repository.
- Added repeatable build scripts and reminder regression coverage.

## Passed on this Windows host

- `npm run typecheck`
- `npm test` with 20 passing tests
- `npm run build`
- `npx cap sync` for Android and iOS project updates
- Android debug APK build with Gradle 9.8.2 and Android SDK platform 37.0
- Android unsigned release AAB build
- Android signed release AAB validation using a temporary test keystore, followed by JAR signature verification
- Browser smoke check with Microsoft Edge at 360, 390, 430, and 768 pixel widths
- Browser smoke check for onboarding, vehicle creation, oil record creation, mileage validation, persistence, four-tab navigation, reminder settings, French and English switching, Arabic RTL, service worker reload, and offline reload
- XML parsing of the Android manifest, iOS Info.plist, iOS workspace, iOS scheme, and launch storyboard
- Production dependency audit with `npm audit --omit=dev`, which reported zero vulnerabilities

## Artifacts

- Debug APK at `android/app/build/outputs/apk/debug/app-debug.apk`
- Release AAB output path at `android/app/build/outputs/bundle/release/app-release.aab`
- Mobile browser screenshot at `artifacts/mobile-dashboard.png`

## Not run on this host

- Android installation or runtime notification delivery. `adb devices` reported no connected device and no AVD was available.
- Native keyboard, Android back button, status bar, safe area, splash screen, and lifecycle behavior on a physical device. The code and configuration are present, but device execution is required for confirmation.
- iOS simulator compilation, CocoaPods installation, Xcode archive, IPA export, and App Store signing. This host is Windows and does not have macOS, Xcode, or CocoaPods. The iOS project, Podfile, workspace, scheme, iPhone target metadata, icons, and launch resources are checked in for Mac validation.
- Live Supabase authentication and cloud upload. The existing optional Supabase integration remains configuration-dependent.

## Release signing

The normal `npm run android:release` command fails closed when no permanent key is configured. Configure `android/keystore.properties` from the example file or provide the four `VIDANGE_KEYSTORE_*` environment variables before creating a production AAB.

## Notification behavior

Date reminders can be delivered by the operating system while the native app is closed. Mileage reminders depend on a user-entered odometer value and are checked after mileage updates and app resume. There is no background odometer sensor integration. Android notifications use inexact alarms so the app does not request exact-alarm special access.
