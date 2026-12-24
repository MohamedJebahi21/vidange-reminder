# Application audit

This report preserves the original source-review findings. For current implementation and verification status, see [enhancement checklist](ENHANCEMENT-CHECKLIST.md) and [fleet measurements](FLEET-MEASUREMENTS.md).

## Scope and outcome

Source review of the native Android and iOS applications, local persistence, optional Supabase sync, notification planning, settings, visual hierarchy and delivery workflow. The phone was disconnected during this review. Device behavior and visual performance were not measured.

The core maintenance calculations and offline-first structure are well separated. The highest-priority work is correcting multi-vehicle context, preserving reminder preferences through sync, and closing Android lint errors before release.

## Original verification

| Check | Result |
| --- | --- |
| Android unit tests and debug APK | Passed with `testDebugUnitTest assembleDebug` on Windows |
| Android lint | Failed with 3 errors and 45 warnings in this environment |
| PostgreSQL migration harness | 23 checks passed; migration applied twice in local PGlite |
| Android and iOS CI | [Native checks for cc415aa](https://github.com/MohamedJebahi21/vidange-reminder/actions/runs/51451329615) passed |
| Website CI | [Pages deployment](https://github.com/MohamedJebahi21/vidange-reminder/actions/runs/51451327329) passed |
| Physical devices | Not tested in this review |
| Live Supabase | Not tested; local SQL checks do not establish deployment or end-to-end sync |

The iOS CI result covers package tests and a simulator build. It does not establish iPhone notification delivery or interaction quality.

## Priority findings

### P1 — Address before a production release

1. **Android history editing can show the wrong vehicle.** `ui/screens/VidangeApp.kt` passes the currently selected vehicle into the form even when editing a record from another vehicle. `FormSheets.kt` retains the record's original ID, so the displayed name can disagree with the record being saved. Resolve the vehicle from the edited record's ID, as iOS already does. Test editing vehicle B while A is selected.
2. **Cloud settings omit reminder preferences.** Android `data/SyncJournal.kt` and `CloudSyncEngine.kt`, and iOS `Data/CloudModels.swift`, omit per-vehicle disabled reminders and weekly mileage prompts from the synchronized settings. iOS explicitly retains the local prompt value. Add backward-compatible fields and test round trips and conflicts on two devices. Decide whether the active vehicle should be device-local.
3. **Electric vehicles expose an oil-change action that cannot be saved.** Both dashboards offer the action while validation rejects records for electric vehicles. Hide or replace the action and show a suitable explanation. Also review history add actions and service status for electric vehicles.
4. **Android lint fails.** `notifications/ReminderReceiver.kt:40` reports MissingPermission despite the earlier helper check. Explicitly handle the notification permission at the call and a permission change during delivery. `data/SupabaseDataApi.kt:52` uses an API 33 URL encoder overload with minSdk 26. Use an API 26-compatible overload and test on the minimum supported OS. The third error is a local.properties escaping warning elevated to an error on this Windows machine; correct the local SDK path without committing the file.
5. **Recovery has no guided path when both local files are unreadable.** `AppRepository.kt` and `AppStore.swift` preserve files and block writes, but the recovery screen only suggests reopening. Add a safe recovery flow with a file export and validated backup restore, preserving the original files. Test corrupt primary, corrupt backup, failed writes and older schemas.

### P2 — Improve reliability and usability

6. **iOS may repeat dismissed notifications.** `Notifications/NotificationManager.swift` records delivered IDs from notifications still present when reconciliation runs. A notification dismissed before reconciliation may be absent. Define an achievable deduplication strategy for iOS delivery limits and test dismissal, relaunch and rescheduling.
7. **Reminder capacity and delivery differ.** Android plans four weekly mileage prompts; iOS uses one repeating request. Both cap plans at 60, which can starve later vehicles or events. Display scheduling coverage, test large fleets and prioritization, and document platform limits. Android alarms are intentionally inexact.
8. **Notification settings need clearer permission recovery.** Android checks runtime permission but a channel can also be blocked; repeated permission requests may not resolve that. iOS offers a permission button without showing authorization status. Show permission and channel status and link to system settings when appropriate.
9. **Currency changes relabel existing amounts.** A single currency setting formats all historical costs. Changing it does not convert or preserve the original currency. Warn before changing it, or store currency per record and define aggregation rules.
10. **Validation feedback is too general.** Forms often report only “check the fields.” Show field-specific errors for dates, mileage chronology, interval bounds and cost, and focus the first invalid field. iOS date entry should prevent future service dates.
11. **Local storage work runs on UI paths.** Android state updates save JSON and reconcile reminders synchronously; iOS `@MainActor` updates write full snapshots. Measure with large histories, then move disk work off the UI thread while preserving ordered, atomic saves and failure feedback.
12. **Local JSON limits scaling.** Calculators repeatedly filter records per vehicle and full snapshots are rewritten on edits. Benchmark realistic and large fleets. Introduce indexes or a local database only if measurements justify the migration.
13. **Backup merges skip existing IDs.** Import keeps existing items and adds missing ones. Explain skipped and conflicting items in a preview, including counts, so users can understand why an edited backup did not replace a record.
14. **Cloud deployment is unverified.** The migration and schema mirror exist and local tests pass. Verify migration version, authenticated multi-device sync, offline reconnect and conflict resolution in a disposable Supabase project.
15. **CI omits database tests and lint.** `native-checks.yml` runs builds and unit tests. Add the local PostgreSQL harness and lint after addressing current errors. Keep the live cloud test separate from pull-request checks.

### P3 — Visual and delivery refinements

16. **Design tokens drift.** Android uses light muted `#4D6566`; iOS uses `#50647A`. Align semantic tokens and document the intended differences. Keep the teal action color and distinct text labels for warning and overdue states.
17. **Hierarchy and accessibility need device validation.** Review long names, Arabic RTL, maximum text size, screen readers and keyboard focus. Check the dashboard selector, status card, navigation labels and form actions. Keep 48dp Android targets and standard iOS sizing.
18. **Improve chart readability.** Provide accessible monthly values and distinguish missing costs from zero costs in both statistics views. iOS currently displays a zero average when no costs exist.
19. **Clean up Android resources.** Lint reports legacy splash variants, duplicate assets and missing monochrome adaptive icons. Confirm references before removing assets and add a themed launcher icon.
20. **Reduce release friction.** Establish signed production builds, versioned APK distribution and real-device acceptance. The public APK is a debug preview. Review Gradle deprecation warnings and update dependencies in tested increments.

## Design assessment

Source-only assessment using the audit skill's 0–4 scale. Scores are directional and do not certify accessibility or performance.

| Dimension | Score | Evidence |
| --- | --- | --- |
| Accessibility | 3/4 | Labels, native controls and localization exist; screen reader and large-text behavior need device verification |
| Performance | 2/4 | Lazy Android lists help; full-state writes and repeated filtering need measurement |
| Responsive layout | 2/4 | Adaptive form pairs exist on Android; small screens, large text and iOS layouts need acceptance |
| Theming | 3/4 | Shared semantic palettes cover light and dark modes; some token drift remains |
| Visual consistency | 3/4 | Restrained surfaces and labeled status colors support hierarchy; menus and native system controls need continued review |
| **Total** | **13/20** | **Acceptable, with targeted improvements** |

Selected sRGB contrast calculations, using opaque token pairs

| Pair | Ratio |
| --- | --- |
| Dark muted text on panel | 7.93:1 |
| Dark primary text on panel | 13.60:1 |
| Dark action text on accent | 8.91:1 |
| Light muted text on panel | 6.11:1 |
| Light primary text on panel | 13.99:1 |
| Light action text on accent | 6.47:1 |

These samples do not cover composited surfaces, focus indicators or all native control states. The dark track and light border are low-contrast against adjacent surfaces. Verify that progress and interactive boundaries remain identifiable with text and shape cues.

## Architecture and data

- **Android** uses Compose screens, a StateFlow ViewModel, pure maintenance and reminder logic, JSON snapshots with a previous backup, and inexact AlarmManager alarms. Boot and time-change broadcasts trigger reconciliation.
- **iOS** uses SwiftUI, a main-actor store, Codable snapshots and local notification requests. Swift package tests cover shared models and logic; app compilation requires Xcode.
- **Local data** includes vehicles, records, settings, selection and reminder preferences. Updates are persisted before publishing state. Removing a vehicle also removes its history after confirmation. Export backups before uninstalling or clearing app storage.
- **Cloud data** uses Supabase tables for vehicles, maintenance records and settings, with revisions and soft deletion. The migration includes ownership policies and linked-record constraints. The local harness checks ownership, revision behavior, deletion and migration reruns. Verify actual deployed schema separately.
- **Synchronization** has platform-specific journals and conflict handling. Test interrupted writes, account switching, concurrent edits and deletion with pending child changes on both platforms.

## Logic and feature coverage

- Calendar-month clamping, due-day status and latest-record selection are implemented on both platforms. Extend shared fixtures for leap years, time zones, same-day records, corrections and extreme valid intervals.
- Vehicle-specific history and service priorities are present. Verify all add/edit/delete flows with at least two vehicles, including switching selection during navigation.
- Statistics aggregate costs by vehicle and month. Test missing versus zero cost and currency changes.
- French, English and Arabic copy and RTL support are present. Review truncation, number entry and notification text with native speakers.
- Offline backup export and merge import are available. Exercise restoration with older files and conflicting IDs.

## Recommended order

1. Correct P1 issues and add regression tests.
2. Add lint and database checks to CI.
3. Run [native acceptance](UX-ACCEPTANCE.md) on Android and iPhone, including permission denial, reboot, time-zone changes, RTL and accessibility.
4. Measure long-history performance and improve recovery and backup previews.
5. Verify live cloud sync in a test project, then prepare signed distribution.

The original audit made no application changes. Subsequent fixes and remaining external checks are tracked in the enhancement checklist.
