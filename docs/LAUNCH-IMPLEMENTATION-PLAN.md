# Launch implementation plan

The [production audit](PRODUCTION-READINESS-AUDIT.md) describes the earlier revision. This tracker maps its findings to the current source. A source change does not establish a deployed service or device acceptance.

| Audit | Source work | Remaining verification |
| --- | --- | --- |
| 1 Distribution | Version 1.2.0, build 3, optimized Android build and signed draft workflow | Owner upload key, Play Console, internal track and signed device upgrade |
| 2 Privacy | App links and public privacy page, corrected onboarding | Owner review of policy, publish Pages and complete Play Data safety |
| 3 Deletion | Authenticated deletion function, native confirmation and local cleanup, public request instructions | Deploy and test function, private support verification and cross-device deletion |
| 4 Acceptance | Device checklist and Android emulator interaction/startup workflow | Physical Android and iPhone, accessibility and notification acceptance |
| 5 Cloud | Explicit optional configuration, migration and deployment runbook | Choose release scope and verify hosted project |
| 6 Currency | Three-decimal SQL precision and round-trip test | Reconcile historical rounded values from original records or backups |
| 7 Journal writes | Batch local mutations and revision updates, skip unchanged revisions | Measure real workloads and crash recovery |
| 8 Responsiveness | Separate local commit lock from network synchronization | Measure save latency during slow and interrupted sync |
| 9 Cloud scale | Keyset pagination and batched journal updates | Per-row network writes and full snapshots remain; measure before introducing change feeds |
| 10 Revoked sessions | Switch to guest when session is cleared; retain isolated account recovery data | Test revocation on two devices |
| 11 Local privacy | Android Keystore AES-GCM for managed files; iOS protected files excluded from backup | Test upgrades, lost keys and exports on devices |
| 12 Validation | SQL bounds, chronology and electric guards, migration tests | Review legacy rows and validate constraints after remediation |
| 13 Operations | Local sync health and incident/restore runbook | Configure real monitoring, alerts, backups and support owner |
| 14 Reminders | Show plan coverage and explain mileage updates | Verify actual OS delivery and power restrictions |
| 15 Startup | Validate iOS snapshots before use and preserve damaged files | Exercise corrupt and older snapshots in simulator and devices |
| 16 Parity | Shared calendar/status fixtures run by both platforms | Expand backup, conflict and notification fixtures and test cross-device imports |
| 17 Accessibility | Wrapping settings chips, adaptive actions, semantic status colors and scrollable forms | TalkBack, VoiceOver, large text, RTL and contrast on hardware |
| 18 Quality | Optimized build, emulator test and startup smoke, secret scan and dependency updates | Confirm CI and configure required branch checks and security updates |
| 19 Performance | Existing synthetic fleet tests retained | Measure device frames, memory, saves and hosted load; consider transactional storage if justified |
| 20 Polish | Graphite and blue semantic palettes, system appearance, search, sharing, support and release links | Review rendered screens and release notes with real users |

## Release decision

- [ ] Review native CI results for the exact release commit.
- [ ] Complete [device acceptance](UX-ACCEPTANCE.md) on representative hardware.
- [ ] Choose local-only or cloud-enabled distribution and verify the artifact configuration.
- [ ] Complete [operations](OPERATIONS.md), signing and Play internal testing.
- [ ] Review privacy policy, deletion support and Play declarations.
- [ ] Publish the signed release and verify the public APK link and Play upgrade path.

Keep the release in beta until the applicable gates are evidenced. No production deployment or store submission is implied by this source tree.
