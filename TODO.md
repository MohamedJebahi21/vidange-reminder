# Vidange Reminder production hardening

Historical migration checklist. For current findings and priorities, see [Application audit](docs/APPLICATION-AUDIT.md).

This is an archived migration checklist. Some items and verification notes describe the original Windows review. Use [the current implementation checklist](IMPLEMENTATION-PLAN.md) and [native CI results](https://github.com/MohamedJebahi21/vidange-reminder/actions/workflows/native-checks.yml) for current status.

## P0 — must fix

- [x] Create and check in ios/VidangeReminder.xcodeproj/project.pbxproj, a shared scheme, and workspace metadata. iOS compilation remains unverified because this workstation is Windows without Xcode.
- [x] Make Android reminder scheduling idempotent across launches, resumes, reboots, time changes, and state changes.
- [x] Handle Android notification permission state, stable reminder keys, taps, and overdue scheduling. iOS delegate, foreground presentation, tap routing notification, and deduplication source code are implemented; iOS runtime validation is pending macOS/Xcode.
- [x] Add versioned atomic persistence with backup recovery on Android and iOS.
- [x] Validate vehicle, mileage, date, interval, and cost input with an explicit mileage correction path.
- [x] Add email/password Supabase sign-in, sign-up confirmation, PKCE password recovery, secure Android Keystore/iOS Keychain sessions, logout, and persistent refresh.
- [x] Add bidirectional offline-first sync for vehicles, maintenance history, reminder settings, app settings, stable IDs, pagination, retries, background replay, duplicate prevention, tombstones, and revision conflicts.
- [x] Add safe guest-to-account migration with local/cloud preview, explicit merge or cloud choice, local archives, per-account device profiles, and conflict review.
- [x] Add exact rerunnable migration at supabase/migrations/202612190001_cloud_sync.sql and mirror it in supabase/schema.sql. The configured project has not had this SQL applied yet.
- [x] Add local Android auth/sync tests and a Swift Package iOS test target. Android tests run on Windows; iOS tests require macOS/Xcode.
- [x] Enforce tenant-safe vehicle/maintenance relationships, non-negative costs, timestamps, indexes, and rerunnable policies in supabase/schema.sql.

## P1 — high impact

- [x] Bring iOS closer to Android parity: edit flows, complete vehicle/record fields, statistics, RTL locale injection, and local reminders are present. iOS delete confirmation and full translated copy still need a macOS pass.
- [ ] Replace all iOS Date persistence with a date-only representation and explicit Gregorian timezone handling. Android already uses ISO LocalDate.
- [x] Align iOS maintenance status and progress with Android's calendar-day rules, including same-day record ordering. Added Swift package tests for month-end clamping, record ordering, and due-day status.
- [ ] Run `swift test` and build the `VidangeReminder` workspace for an iOS simulator on macOS to verify the new domain tests and app compilation.
- [ ] Verify iOS reminder ordering at the 60-notification limit and compare scheduled local times with Android on a device.
- [x] Add Android back navigation, time/timezone rescheduling, notification permission denial handling, and empty/error states.
- [x] Add Android reminder, electric-vehicle, validation, and persistence behavior tests.
- [x] Add an iOS unit-test target under ios/Tests and ios/Package.swift; running it remains blocked on this Windows workstation.
- [x] Add Android delete confirmations, save errors, and actionable empty states.
- [x] Define electric vehicles as oil-reminder-exempt on both native planners.

## P2 — nice to have

- [ ] Run the iOS visual polish pass against the Android automotive design system.
- [ ] Add cost, service-frequency, and mileage charts beyond the summary metrics.
- [ ] Add export/import and optional encrypted local storage.
- [ ] Add accessibility and RTL screenshot checks on both platforms.
- [x] Remove the project compiler deprecations fixed in this pass; Gradle itself still reports upstream deprecation warnings that should be revisited during the next toolchain upgrade.
