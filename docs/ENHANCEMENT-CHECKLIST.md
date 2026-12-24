# Enhancement checklist

This checklist tracks the 20 findings from the [application audit](APPLICATION-AUDIT.md). Checked entries have source changes and automated coverage where applicable. Device and deployment acceptance remain separate.

## Priority 1

- [x] 1. Resolve the edited record’s own vehicle in Android history.
- [x] 2. Synchronize weekly prompts and disabled vehicle reminders with backward-compatible defaults.
- [x] 3. Hide oil-change actions for electric vehicles.
- [x] 4. Fix Android lint errors and run lint in CI.
- [x] 5. Add guided recovery with raw file export, validated restore and preservation of damaged files.

## Priority 2

- [x] 6. Track consumed iOS one-shot requests, including dismissed notifications. Delivery remains subject to iOS behavior.
- [x] 7. Align weekly planning, prioritize each vehicle’s next reminder within the 60-request cap and explain the limit in settings.
- [x] 8. Show notification permission status and provide system settings recovery.
- [x] 9. Warn before changing the currency used to display historical amounts.
- [x] 10. Provide targeted validation messages and focus invalid form fields.
- [ ] 11. Move all snapshot and journal disk work off the UI thread. Reminder planning and Android reconciliation run in the background. Snapshot saves still precede state publication on the UI thread to preserve durability.
- [x] 12. Index records for fleet calculations and validation, and add representative and large-fleet timing tests. See [fleet measurements](FLEET-MEASUREMENTS.md). A database migration is deferred pending device measurements.
- [x] 13. Preview added and retained IDs before merging a backup.
- [ ] 14. Verify the deployed Supabase migration and authenticated multi-device sync in a disposable project. Local SQL tests do not cover deployment.
- [x] 15. Run Android lint and local PostgreSQL migration tests in CI.

## Priority 3

- [x] 16. Align semantic color tokens across platforms.
- [ ] 17. Review long names, Arabic RTL, large text, screen readers and keyboard focus on physical devices. History rows now wrap more naturally.
- [x] 18. Expose monthly chart values and distinguish missing cost data from zero.
- [x] 19. Remove unused splash resources and add a monochrome launcher icon.
- [ ] 20. Verify and publish a production-signed release on a device. A manual draft-release workflow is ready for the owner’s signing credentials. Review Gradle deprecations before upgrading to Gradle 10.

Use [native acceptance](UX-ACCEPTANCE.md) and the [release guide](RELEASE-GUIDE.md) for the remaining checks.
