# Operations and launch runbook

## Ownership and environment

Assign a release owner, a privacy/support owner and a backup owner before launch. Keep production and staging Supabase projects separate. Record project identifiers and access procedures in the team's private operations system. Never put service-role keys, signing keys, tokens or user records in source control or public issues.

## Cloud deployment

1. Back up the target database and test restore in an isolated project. Review the migration history and existing data before applying changes.
2. Link the Supabase CLI to the intended project. Review the pending migrations with `supabase db push --dry-run`, then apply with `supabase db push`. The production safety migration keeps legacy rows and installs checks for new writes.
3. Inspect legacy violations before validating the new constraints. Use the constraint expressions in `supabase/migrations/202612240001_production_safety.sql` to locate affected rows. Resolve them with the data owner, then run `ALTER TABLE public.vehicles VALIDATE CONSTRAINT vehicle_input_bounds`, `ALTER TABLE public.maintenance_records VALIDATE CONSTRAINT record_input_bounds` and `ALTER TABLE public.app_settings VALIDATE CONSTRAINT settings_size_bound`. Review chronology and electric history separately.
4. Deploy `supabase functions deploy delete-account`. Its gateway JWT verification is disabled in `supabase/config.toml` because the handler verifies the caller through Auth before using the server-only admin credential. Confirm the function environment includes the Supabase URL and service-role key. Never put the service-role key in an app.
5. Configure Auth confirmation and recovery redirects for `vidangereminder://auth` using the exact callback configured by the clients. Verify email delivery, rate limits and recovery on a disposable account.
6. Supply only the project URL and publishable/anonymous key to the native builds. Verify two separate accounts cannot read or modify each other's data. Test offline edits, retries, concurrent changes, conflicts, revocation and deletion across two devices. Verify a deleted account cannot recreate records.
7. Confirm the policy and public deletion page are reachable. Establish a private support channel and an identity-verification process for web requests before offering cloud accounts. Never request passwords, tokens or private vehicle information in a public issue. Verify identity privately before using the admin console to remove an account.

## Monitoring and incidents

Review Play Android vitals for crashes and ANRs, and Supabase logs for authentication, function and database errors. Use aggregate counts and timings. Do not log tokens, registrations, notes or full payloads. The apps show pending changes and the last completed sync in account settings. Configure owner alerts and quota/budget thresholds in the hosted services before launch. Review errors and pending queue age during a staged rollout.

For a regression, pause the Play rollout, identify the affected build and environment, preserve user data and collect minimal reproduction steps. Disable cloud configuration for a future build only after assessing existing users and their local recovery path. Restore a database backup to an isolated project first. Reconcile writes since the backup before any production restore. Record incident timing, impact and remediation privately.

## Data retention and recovery

Local profiles and conflict archives remain on the device until removed or app storage is cleared. Account deletion removes the server account and cascaded rows and attempts to remove that account's managed copies on the current device. Exports and copies on other devices remain user-controlled. Review retention of database backups and tombstones with the owner. Do not prune tombstones until offline clients and recovery requirements are accounted for.

## Release acceptance

Run the native checks for the exact commit. Android CI includes an emulator history interaction test and a debug-signed smoke launch of the optimized release. This does not replace a signed Play install. Follow the [release guide](RELEASE-GUIDE.md) and [device checklist](UX-ACCEPTANCE.md). Test fresh install, upgrade, long histories, multiple vehicles, backup round trips, account transitions, blocked notifications, reboot, time-zone changes, large text and Arabic RTL. Test iOS separately with Xcode and a physical iPhone.

Measure save time, frame timing and memory for 10, 100 and 1,000 vehicles on representative devices. Exercise concurrent cloud workloads in staging and record request counts and latency. Set budgets using those measurements. Review full-snapshot storage and sequential writes if the budgets are exceeded.
