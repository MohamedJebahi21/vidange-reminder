import XCTest
@testable import VidangeCloudCore

final class LocalStorageTests: XCTestCase {
    func testMultipleVehiclesAndHistoryRoundTrip() throws {
        let first = Vehicle(id: "v1", name: "Nissan", brand: "Nissan", model: "Micra", year: "2020")
        let second = Vehicle(id: "v2", name: "Peugeot", brand: "Peugeot", model: "208", year: "2022", kmInterval: 15000)
        var state = AppState()
        state.vehicles = [first, second]
        state.records = [
            MaintenanceRecord(id: "r1", vehicleId: "v1", mileage: 10000),
            MaintenanceRecord(id: "r2", vehicleId: "v2", mileage: 7000, cost: 42.5)
        ]
        state.selectedVehicleId = "v2"
        state.onboardingDone = true
        let data = try JSONEncoder().encode(state)
        XCTAssertEqual(try JSONDecoder().decode(AppState.self, from: data), state)
    }
}
