import XCTest
@testable import VidangeCloudCore

final class MaintenanceCalculatorTests: XCTestCase {
    private func day(_ year: Int, _ month: Int, _ day: Int, hour: Int = 0) -> Date {
        MaintenanceCalculator.calendar.date(from: DateComponents(
            year: year, month: month, day: day, hour: hour
        ))!
    }

    func testMonthEndClampsInLeapYear() {
        let result = MaintenanceCalculator.addCalendarMonths(to: day(2028, 1, 31), months: 1)
        XCTAssertEqual(result, day(2028, 2, 29))
    }

    func testLatestRecordUsesMileageForSameCalendarDay() {
        let records = [
            MaintenanceRecord(id: "a", vehicleId: "v", date: day(2026, 1, 1, hour: 18), mileage: 100),
            MaintenanceRecord(id: "b", vehicleId: "v", date: day(2026, 1, 1, hour: 8), mileage: 200)
        ]
        XCTAssertEqual(MaintenanceCalculator.latestRecord(for: "v", in: records)?.id, "b")
    }

    func testDueDayIsOverdueThroughoutTheDay() {
        let vehicle = Vehicle(id: "v", name: "Car", brand: "A", model: "B",
                              year: "2026", initialMileage: 0, currentMileage: 0,
                              kmInterval: 10000, monthInterval: 1, createdAt: day(2026, 1, 31, hour: 15))
        let summary = MaintenanceCalculator.summary(for: vehicle, records: [], now: day(2026, 2, 28, hour: 8))
        XCTAssertEqual(summary.status, .overdue)
        XCTAssertEqual(summary.remainingDays, 0)
        XCTAssertEqual(summary.progress, 1, accuracy: 0.0001)
    }
}
