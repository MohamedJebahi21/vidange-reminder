import Foundation
import XCTest
@testable import VidangeCloudCore

final class SharedMaintenanceFixturesTests: XCTestCase {
    func testSharedBackupRoundTrips() throws {
        let url = try XCTUnwrap(Bundle.module.url(forResource: "shared-backup", withExtension: "json", subdirectory: "Fixtures"))
        let state = try JSONDecoder().decode(AppState.self, from: Data(contentsOf: url))
        XCTAssertEqual(state.records.first?.cost ?? 0, 1.234, accuracy: 0.0001)
        XCTAssertEqual(try JSONDecoder().decode(AppState.self, from: JSONEncoder().encode(state)), state)
    }

    private struct Record: Decodable { let id: String; let date: String; let mileage: Int }
    private struct Fixture: Decodable {
        let name: String
        let created: String
        let today: String
        let current: Int
        let months: Int
        let interval: Int
        let records: [Record]
        let nextDate: String
        let nextMileage: Int
        let status: String
    }

    func testMaintenanceCasesMatchSharedExpectations() throws {
        let url = try XCTUnwrap(Bundle.module.url(forResource: "maintenance-cases", withExtension: "json", subdirectory: "Fixtures"))
        let cases = try JSONDecoder().decode([Fixture].self, from: Data(contentsOf: url))
        for item in cases {
            let vehicle = Vehicle(id: "v", name: "Car", brand: "A", model: "B", year: "2025",
                currentMileage: item.current, kmInterval: item.interval, monthInterval: item.months,
                createdAt: try CloudMapping.parseDay(item.created))
            let records = try item.records.map {
                MaintenanceRecord(id: $0.id, vehicleId: "v", date: try CloudMapping.parseDay($0.date), mileage: $0.mileage)
            }
            let result = MaintenanceCalculator.summary(for: vehicle, records: records, now: try CloudMapping.parseDay(item.today))
            let status: String
            switch result.status {
            case .upToDate: status = "UP_TO_DATE"
            case .approaching: status = "APPROACHING"
            case .overdue: status = "OVERDUE"
            }
            XCTAssertEqual(CalendarDay.string(from: result.nextDate), item.nextDate, item.name)
            XCTAssertEqual(result.nextMileage, item.nextMileage, item.name)
            XCTAssertEqual(status, item.status, item.name)
        }
    }
}
