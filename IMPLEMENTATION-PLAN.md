# Implementation checklist

Historical implementation plan. Current work is tracked in [the enhancement checklist](docs/ENHANCEMENT-CHECKLIST.md). Based on [the application audit](docs/APPLICATION-AUDIT.md). Checked items indicate source implementation. iOS changes still require a macOS build and device verification.

## Core fixes

- [x] Correct iOS reminder cycle construction.
- [x] Preserve record ownership when editing across vehicles.
- [x] Route notification taps to the selected dashboard on both platforms.
- [x] Sort iOS reminder candidates globally and align due-day handling.
- [x] Store iOS calendar days as date-only values and read legacy dates.
- [x] Stage iOS local writes before publishing state and reject invalid form values.
- [x] Align iOS validation with Android chronology and limits.
- [x] Localize native form labels, fuel types, reminder text and cloud status messages.
- [x] Preserve decimal costs and normalize localized numeric input.
- [x] Correct Android date-picker UTC conversion.

## Delivery and quality

- [x] Add Android and macOS CI build and test definitions.
- [x] Add regression tests for dates, reminders, backup merging and costs.
- [x] Document production release ownership and steps in [the release guide](docs/RELEASE-GUIDE.md).
- [x] Pin the website APK link to its actual release and link to the latest release separately.
- [x] Expose visible iOS vehicle edit actions.
- [x] Split native UI files by feature.

## Product improvements

- [x] Add local JSON export and merge import on both platforms.
- [x] Add optional weekly mileage prompts.
- [x] Add six-month cost trends.
- [x] Add per-vehicle reminder switches.
- [x] Add a service-priority queue for multiple vehicles.
- [x] Add spending totals by vehicle.
- [x] Refresh native light and dark colors and the responsive website.

## External verification

- [x] Run Android and iOS CI and resolve build setup failures. [Successful native checks](https://github.com/MohamedJebahi21/vidange-reminder/actions/runs/50836643171) cover Android tests, Swift package tests and the iOS simulator build.
- [x] Build the complete iOS app for the simulator on macOS through CI.
- [ ] Run device, RTL, large-text, notification and offline acceptance checks.
- [ ] Verify deployed cloud behavior in a disposable test project.
- [ ] Publish a production-signed Android release using the owner's established distribution process.

Reminder preferences for individual vehicles and weekly prompts now synchronize through cloud settings. iOS uses a repeating weekly notification. Android schedules the next weekly prompt and replenishes it when a reminder is delivered or the app opens. Both platforms enforce the 60-notification limit.
