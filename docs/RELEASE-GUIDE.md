# Release guide

Current public preview [1.2.0](https://github.com/MohamedJebahi21/vidange-reminder/releases/tag/v1.2.0-preview.1) includes an optimized, test-signed local-only Android APK. See [release notes](RELEASE-NOTES-1.2.0.md). iOS has no public installable distribution.

## Verification

1. Run `testDebugUnitTest assembleDebug lintDebug` from `android/` using the Gradle wrapper.
2. On macOS, run `swift test` from `ios/`, then build the `VidangeReminder` workspace for an iOS simulator.
3. Review the native checks workflow in `.github/workflows/native-checks.yml`. It builds Android and iOS on GitHub runners.
4. Run `npm ci && npm test` from `supabase/tests/` for the local migration harness.
5. Exercise onboarding, multi-vehicle edits, backup import, notification taps, permissions, offline changes, language switching and large text on devices.
6. Follow the [launch tracker](LAUNCH-IMPLEMENTATION-PLAN.md) and [operations runbook](OPERATIONS.md) for cloud deployment, privacy, signing, Play internal testing and rollout.

## Android distribution

The current public APK is a test-signed preview. Production distribution requires the project owner's established signing identity. A production build signed with a different identity cannot update the preview in place.

Increment the version in `android/app/build.gradle.kts`. With the owner's release configuration available locally, build the intended release APK using `assembleRelease` and the Play Store bundle using `signedReleaseBundle`. Confirm that the APK is signed and installs on a physical device before attaching it to a versioned GitHub release. Keep signing material outside the repository.

The manual workflow `android-release.yml` runs debug unit tests, verifies signing configuration and builds a draft release with the APK and AAB. An unsigned optimized build can be checked locally with `assembleRelease` without publishing it. Set repository secrets `VIDANGE_KEYSTORE_BASE64`, `VIDANGE_KEYSTORE_PASSWORD`, `VIDANGE_KEY_ALIAS` and `VIDANGE_KEY_PASSWORD` using the established signing identity. Optional cloud builds use repository variables `SUPABASE_URL` and `SUPABASE_ANON_KEY`. Run the workflow with a tag matching `versionName` after incrementing the version and version code. Verify the draft artifacts and install on a device before publishing. Never commit signing material.

Publish the release notes and APK together. Update the pinned download and release card in `docs/index.html`, then verify the GitHub Pages deployment and download on a smartphone. Preview releases are marked as prereleases. The website links directly to the current preview and to the full release list.

## iOS distribution

Build and archive the workspace on macOS using the owner's Apple distribution account. Verify the intended version and test the resulting build through the appropriate Apple distribution channel.

## Cloud and backups

Cloud sync is optional. A migration in the repository does not establish deployment. Verify the intended environment separately before distributing a cloud-enabled build.

Backup export contains vehicle and service information. Users choose the destination. Import merges records by stable ID and retains existing local versions on collisions. Reminder preferences for individual vehicles and weekly prompts are included in cloud settings. Older cloud settings retain local defaults for missing fields.

## Build warnings

Gradle 9.8.2 reports deprecated configuration visibility and project dependency notation from the Android Gradle plugin. Recheck these warnings when upgrading the plugin. The project currently builds and tests with the pinned versions.
