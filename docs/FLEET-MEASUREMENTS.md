# Fleet measurements

The Android JVM test `FleetScaleTest` and Swift test `testRepresentativeAndLargeFleetPlanning` generate 10, 100 and 1,000 vehicles with 10 service records each. They exercise service queues, cost aggregation and reminder planning. Android also validates the full state and measures two atomic snapshot saves. Swift also measures JSON encoding and an atomic file write. Timing output is informational and has no machine-dependent pass threshold.

On the Windows development host, the Android debug JVM run took 44 ms, 45 ms and 217 ms respectively for planning and validation. Two snapshot saves took 24 ms, 66 ms and 358 ms respectively. These are combined operations in one run, with JVM warm-up. They do not measure phone frame timing or notification delivery.

Run `testDebugUnitTest` in `android/` or `swift test` in `ios/` to reproduce the checks. For release acceptance, measure snapshot encoding and writes, frame timing and input latency on representative devices using the procedure in [native acceptance](UX-ACCEPTANCE.md). Consider a transactional database if measured latency or dataset size warrants migration.
