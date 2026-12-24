import XCTest
@testable import VidangeCloudCore

final class CalendarAndReminderTests: XCTestCase {
    func testServiceReportOmitsPrivateFields() throws {
        let vehicle = Vehicle(id: "v", name: "Car", brand: "Brand", model: "Model", year: "2024", registration: "PRIVATE-PLATE")
        let record = MaintenanceRecord(id: "r", vehicleId: "v", date: try CloudMapping.parseDay("2025-04-01"), mileage: 1000,
            oilType: "5W-30", cost: 1.234, notes: "PRIVATE-NOTE")
        var state = AppState()
        state.vehicles = [vehicle]; state.records = [record]; state.language = .en
        let report = MaintenanceCalculator.serviceReport(vehicle: vehicle, state: state)
        XCTAssertTrue(report.contains("5W-30") && report.contains("Next oil change"))
        XCTAssertFalse(report.contains("PRIVATE-PLATE") || report.contains("PRIVATE-NOTE"))
    }
    func testServiceQueueOrdersByUrgency() {
        let now = MaintenanceCalculator.calendar.date(from: DateComponents(year: 2026, month: 2, day: 1))!
        let created = MaintenanceCalculator.calendar.date(from: DateComponents(year: 2026, month: 1, day: 1))!
        let vehicles = [
            Vehicle(id: "a", name: "A", brand: "A", model: "B", year: "2024", initialMileage: 0, currentMileage: 0, createdAt: created),
            Vehicle(id: "b", name: "B", brand: "A", model: "B", year: "2024", initialMileage: 0, currentMileage: 100_000, createdAt: created),
            Vehicle(id: "c", name: "C", brand: "A", model: "B", year: "2024", fuel: .electric, createdAt: created)
        ]
        XCTAssertEqual(MaintenanceCalculator.serviceQueue(state: AppState(vehicles: vehicles), now: now).map { $0.vehicle.id }, ["b", "a"])
    }

    func testCalendarDayReadsLegacyDateAndWritesDay() throws {
        let encoder = JSONEncoder()
        let decoder = JSONDecoder()
        let legacy = Date(timeIntervalSinceReferenceDate: 700_000_000)
        let day = try decoder.decode(CalendarDay.self, from: encoder.encode(legacy))
        let encoded = try encoder.encode(day)
        let text = try decoder.decode(String.self, from: encoded)
        XCTAssertEqual(text.count, 10)
        XCTAssertEqual(try decoder.decode(CalendarDay.self, from: encoded), day)
    }

    func testLocalizedNumbers() {
        XCTAssertEqual(InputNumber.decimal("١٢٫٥"), 12.5)
        XCTAssertEqual(InputNumber.decimal("12,5"), 12.5)
        XCTAssertNil(InputNumber.decimal("12x"))
        XCTAssertNil(InputNumber.integer(""))
    }

    func testPlannerCapsAndSortsAcrossVehicles() {
        let now = MaintenanceCalculator.calendar.date(from: DateComponents(year: 2026, month: 1, day: 1))!
        let vehicles = (0..<25).map { index in
            Vehicle(id: "v\(index)", name: "Car", brand: "A", model: "B", year: "2024",
                    initialMileage: 0, currentMileage: 9500, createdAt: now)
        }
        let plans = LocalReminderPlanner.plan(state: AppState(vehicles: vehicles), now: now)
        XCTAssertEqual(plans.count, 60)
        XCTAssertEqual(plans.map(\.fireDate), plans.map(\.fireDate).sorted())
        let remaining = LocalReminderPlanner.plan(state: AppState(vehicles: vehicles), now: now, delivered: [plans[0].key])
        XCTAssertFalse(remaining.contains { $0.key == plans[0].key })
    }

    func testAndroidEnumEncoding() throws {
        let encoder = JSONEncoder()
        let decoder = JSONDecoder()
        XCTAssertEqual(String(decoding: try encoder.encode(FuelType.petrol), as: UTF8.self), "\"PETROL\"")
        XCTAssertEqual(try decoder.decode(AppLanguage.self, from: Data("\"FR\"".utf8)), .fr)
    }

    func testVehiclePreferencesAndWeeklyPrompts() {
        let now = MaintenanceCalculator.calendar.date(from: DateComponents(year: 2026, month: 1, day: 5, hour: 8))!
        let vehicle = Vehicle(id: "v", name: "Car", brand: "A", model: "B", year: "2024", createdAt: now)
        var state = AppState(vehicles: [vehicle])
        state.reminders.mileagePrompts = true
        XCTAssertEqual(LocalReminderPlanner.plan(state: state, now: now).filter { $0.kind == .mileageCheck }.count, 1)
        state.disabledReminderVehicleIds = ["v"]
        XCTAssertTrue(LocalReminderPlanner.plan(state: state, now: now).isEmpty)
    }

    func testPlannerReservesNextReminderForEachVehicleWhenCapped() throws {
        var state = AppState()
        let now = try CloudMapping.parseDay("2026-01-05")
        state.vehicles = (1...30).map { index in
            Vehicle(id: "v\(index)", name: "Car \(index)", brand: "A", model: "B",
                    year: "2024", createdAt: now)
        }
        let plans = LocalReminderPlanner.plan(state: state, now: now)
        XCTAssertEqual(plans.count, 60)
        XCTAssertEqual(Set(plans.map(\.vehicleId)).count, 30)
    }
    func testRepresentativeAndLargeFleetPlanning() throws {
        let now = try CloudMapping.parseDay("2026-01-01")
        let created = try CloudMapping.parseDay("2024-01-01")
        for count in [10, 100, 1000] {
            var state = AppState()
            state.vehicles = (0..<count).map { index in
                Vehicle(id: "v\(index)", name: "Car \(index)", brand: "A", model: "B",
                        year: "2024", createdAt: created)
            }
            state.records = state.vehicles.flatMap { vehicle in
                (0..<10).map { index in
                    MaintenanceRecord(id: "\(vehicle.id)-r\(index)", vehicleId: vehicle.id,
                        date: MaintenanceCalculator.calendar.date(byAdding: .day, value: index, to: created)!,
                        mileage: index * 1000, cost: 10)
                }
            }
            let start = Date()
            XCTAssertEqual(MaintenanceCalculator.serviceQueue(state: state, now: now).count, count)
            XCTAssertEqual(MaintenanceCalculator.vehicleCosts(state: state).count, count)
            XCTAssertLessThanOrEqual(LocalReminderPlanner.plan(state: state, now: now).count, 60)
            let planningSeconds = Date().timeIntervalSince(start)
            let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            defer { try? FileManager.default.removeItem(at: directory) }
            let file = directory.appendingPathComponent("state.json")
            let saveStart = Date()
            try JSONEncoder().encode(state).write(to: file, options: .atomic)
            let saveSeconds = Date().timeIntervalSince(saveStart)
            XCTAssertEqual(try JSONDecoder().decode(AppState.self, from: Data(contentsOf: file)), state)
            print("Fleet scale: \(count) vehicles, \(state.records.count) records, \(planningSeconds) s planning, \(saveSeconds) s JSON write")
        }
    }

}
