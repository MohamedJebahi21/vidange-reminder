# Vidange Reminder

Existing React + TypeScript + Vite application, now packaged as permanent Capacitor Android and iPhone projects. App ID: com.vidangereminder.app. Name: Vidange Reminder. The React UI, local records, optional Supabase integration and browser/PWA build remain shared.

## Requirements and versions

Node 24 or newer; npm ci uses the committed lockfile. Capacitor core/CLI/Android/iOS 9.2.0, App 9.0.2, Keyboard 9.0.0, Local Notifications 9.0.1, Splash Screen/Status Bar 9.0.2. Versions were checked against npm on December 19, 2026 and pinned together.

Android: JDK 21, Android SDK 37 (SDK Manager package platforms;android-37.0), build tools 37.0.0. Use the committed Gradle wrapper. Set ANDROID_HOME or create ignored android/local.properties with sdk.dir using forward slashes.

iOS: macOS, compatible Xcode, CocoaPods, iPhone simulator. iPhone-only target, minimum iOS 16. Android minimum API 26. iOS cannot be compiled on Windows.

## Web development and validation

    npm ci
    npm run dev
    npm run typecheck
    npm test
    npm run build

Tests exercise maintenance date arithmetic, mileage thresholds, record edits, stable identifiers, scheduling, cancellation, retries, duplicate prevention and queue limits. There was no existing test suite before migration.

## Native builds

    npm run native:sync
    npm run android:debug

Debug APK: android/app/build/outputs/apk/debug/app-debug.apk. The debug build uses the Android debug signing key and is installable with adb install -r on a connected Android device. Native projects are source files; do not run cap add again. Sync after every web/config/plugin change. The native app loads bundled dist assets and does not require a web server.

### Android release

Copy android/keystore.properties.example to android/keystore.properties and fill it with your permanent upload keystore path, alias and passwords. Alternatively set VIDANGE_KEYSTORE_PATH, VIDANGE_KEYSTORE_PASSWORD, VIDANGE_KEY_ALIAS, VIDANGE_KEY_PASSWORD in your CI secret store. All four values are required. Never commit keys or passwords.

    npm run android:release

This calls signedReleaseBundle, verifies signing is configured and refuses to silently produce an unsigned release. Gradle validates the key/passwords while signing. AAB output: android/app/build/outputs/bundle/release/app-release.aab. Use and back up your own permanent upload key for Play Console; no production signing key is included.

For build validation without credentials only:

    npm run android:bundle:unsigned

An unsigned AAB is not ready for Play submission. Release enables shrinking; native plugin rules are retained by the generated Capacitor ProGuard configuration. Increase versionCode and versionName before later uploads.

### iPhone and App Store

On a Mac:

    npm ci
    npm run ios:sync
    npm run ios:simulator
    npx cap open ios

Sync runs pod install on macOS. Open ios/App/App.xcworkspace (not only the xcodeproj). Use scheme App. In Xcode Signing & Capabilities select your Apple Developer team and register com.vidangereminder.app. Automatic signing is configured without embedding a team or certificates. Set the marketing version/build, choose Any iOS Device, and use Product > Archive, then Distribute App > App Store Connect. If the identifier is already registered by someone else, change it consistently before the first published release.

No iOS simulator build, archive, IPA, or App Store signing has been verified on this Windows host. The generated Xcode project, Podfile, iPhone metadata, launcher assets and launch storyboard are included. Commit Podfile.lock after the first successful pod install on macOS. Windows sync skips pod installation and is not an iOS build.

## Reminders and platform behavior

Native Local Notifications request permission from the Reminders screen and schedule date-approaching, due and next-day-overdue alarms. A system notification tap selects its vehicle. Changes to records, vehicles, intervals, thresholds and notification preferences reconcile the native queue, cancelling obsolete alarms. Resume and foreground checks refresh the dashboard and reconcile again. Turning off native reminders cancels pending alarms.

Odometers are entered manually. The 1,000 km and 500 km thresholds (customizable), mileage due and mileage overdue alerts are evaluated when mileage changes or the app is active/resumes. There is no background odometer measurement. Do not expect new mileage alerts while the app is closed without entering updated mileage. A mileage-due alert also schedules an overdue follow-up for the next morning, cancelled when service is logged.

Date alarms are scheduled with the OS and can fire while the app is closed. Android uses inexact alarms intentionally: maintenance does not require exact-alarm special access. Battery restrictions, force-stop, notification settings and OS scheduling can delay or suppress delivery. No remote push backend is configured. The app does not claim guaranteed delivery at an exact second.

A durable local notification ledger avoids repeating dismissed alerts across app restarts. A successful schedule whose deadline has passed is treated as delivered, since dismissed OS notifications cannot always be queried. Failed schedules are not acknowledged and can retry. The earliest 60 pending alarms are retained; additional alarms are queued on subsequent app use as slots free up. Very large fleets require reopening the app to refill the queue.

Browser/PWA notifications are a separate foreground-only fallback, using the service worker notification API when supported and allowed. Browsers without notification support retain the in-app maintenance dashboard. PWA notifications are not a substitute for native scheduled notifications. There is no browser background scheduling service.

## Mobile integration and offline data

Native keyboard events keep bottom navigation out of the keyboard area and scroll focused inputs into view. Android back closes the keyboard/dialog, returns through app views, then minimizes at Home. CSS safe-area insets support notches and home indicators; status bar foreground follows dark/light theme. Native lifecycle events refresh reminders and pause/resume Supabase token refresh.

Vehicles, records and preferences remain in the existing localStorage key; no user data is discarded by migration. Native packaged assets work offline. Browser service worker caching is retained and is disabled inside native builds to avoid stale native assets. Network fonts have system font fallbacks. Auth and cloud upload need connectivity.

The pre-existing optional Supabase email/password authentication and manual upload remain. Set VITE_SUPABASE_URL and VITE_SUPABASE_ANON_KEY from .env.example, then run supabase/schema.sql in your own Supabase project. Only publishable/anon credentials belong in a frontend build; never a service-role key. Native and browser storage are separate installations; this migration does not automatically transfer a browser's local records to the phone, add cloud restore, or change the existing account-isolation model. Live Supabase validation requires your project configuration.

For vehicles without a recorded service, the creation date and captured initial odometer provide a stable provisional baseline. Existing local vehicles capture their current odometer on first migration. Enter the actual last oil change for an accurate service deadline. Calendar months clamp at month-end (January 31 plus one month becomes February 28/29).

## Repository contents

src/ contains the original frontend plus native adapters and pure reminder planning/reconciliation. android/ and ios/ are permanent native source projects. assets/ contains icon/splash input images; platform resources are checked in. tests/ contains notification/business-logic regression tests. scripts/ contains repeatable build entry points. supabase/ preserves the existing schema.

Build outputs, node_modules, dist, Pods, machine-specific SDK files, environment secrets and signing credentials are ignored. Run npm ci and native:sync after cloning to regenerate copied web assets and plugin manifests.

An optional browser smoke script lives at tests/mobile-smoke.mjs. It uses Playwright supplied through the VIDANGE_PLAYWRIGHT_MODULE environment variable and installed Microsoft Edge. This validation tool is intentionally kept outside the application dependencies.

See MIGRATION-VALIDATION.md for the exact build and runtime checks performed for this migration.
