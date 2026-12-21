import Foundation
import Combine

@MainActor
final class AppStore: ObservableObject {
    @Published var state: AppState {
        didSet {
            if !applyingCloud {
                save()
                cloud?.recordLocalChange(old: oldValue, new: state)
            }
            NotificationManager.reconcile(state: state)
        }
    }
    @Published private(set) var error: String?
    private var applyingCloud = false
    var cloud: CloudAccountStore!

    private let fileURL: URL
    private let backupURL: URL

    init() {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        self.fileURL = dir.appendingPathComponent("vidange_state_v1.json")
        self.backupURL = dir.appendingPathComponent("vidange_state_v1.json.bak")
        self.state = Self.load(from: fileURL, backup: backupURL)
        self.error = nil
        self.cloud = CloudAccountStore(store: self, directory: dir)
        CloudBackgroundSync.store = self
        NotificationManager.reconcile(state: self.state)
    }

    private static func load(from url: URL, backup: URL) -> AppState {
        let decoder = JSONDecoder()
        if let data = try? Data(contentsOf: url), let decoded = try? decoder.decode(AppState.self, from: data), decoded.schemaVersion <= 2 {
            return decoded
        }
        if let data = try? Data(contentsOf: backup), let decoded = try? decoder.decode(AppState.self, from: data), decoded.schemaVersion <= 2 {
            return decoded
        }
        return AppState()
    }

    private func save() {
        do { try persist(state) } catch { self.error = "save_failed" }
    }

    private func persist(_ value: AppState) throws {
        var snapshot = value
        snapshot.schemaVersion = 2
        let data = try JSONEncoder().encode(snapshot)
            if FileManager.default.fileExists(atPath: fileURL.path) {
                try? FileManager.default.removeItem(at: backupURL)
                try FileManager.default.copyItem(at: fileURL, to: backupURL)
            }
        try data.write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    func applyCloud(_ value: AppState) throws {
        guard Set(value.vehicles.map(\.id)).count == value.vehicles.count,
              Set(value.records.map(\.id)).count == value.records.count,
              value.vehicles.allSatisfy({ !$0.id.isEmpty && !$0.name.isEmpty && $0.initialMileage >= 0 && $0.currentMileage >= 0 && $0.currentMileage <= 10_000_000 && $0.kmInterval >= 500 && $0.kmInterval <= 100_000 && $0.monthInterval >= 1 && $0.monthInterval <= 120 }),
              value.records.allSatisfy({ r in value.vehicles.contains(where: { $0.id == r.vehicleId }) && r.mileage >= 0 && r.mileage <= 10_000_000 && (r.cost == nil || (r.cost!.isFinite && r.cost! >= 0 && r.cost! <= 9_999_999.99)) }),
              (0...100_000).contains(value.reminders.kmFirst) && (0...value.reminders.kmFirst).contains(value.reminders.kmSecond) && (0...365).contains(value.reminders.daysBefore),
              ["TND", "EUR", "USD"].contains(value.currency)
        else { throw CloudError.invalid("Invalid cloud data was rejected. Device data is unchanged.") }
        try persist(value)
        applyingCloud = true
        state = value
        applyingCloud = false
    }

    func clearError() { error = nil }

    func upsertVehicle(_ vehicle: Vehicle, correction: Bool = false) -> Bool {
        guard validateVehicle(vehicle, correction: correction) else { return false }
        if let idx = state.vehicles.firstIndex(where: { $0.id == vehicle.id }) {
            state.vehicles[idx] = vehicle
        } else {
            state.vehicles.append(vehicle)
        }
        state.selectedVehicleId = state.selectedVehicleId ?? vehicle.id
        state.onboardingDone = true
        error = nil
        return true
    }

    func deleteVehicle(id: String) {
        state.vehicles.removeAll { $0.id == id }
        state.records.removeAll { $0.vehicleId == id }
        if state.selectedVehicleId == id {
            state.selectedVehicleId = state.vehicles.first?.id
        }
    }

    func upsertRecord(_ record: MaintenanceRecord) -> Bool {
        guard validateRecord(record) else { return false }
        if let idx = state.records.firstIndex(where: { $0.id == record.id }) {
            state.records[idx] = record
        } else {
            state.records.append(record)
        }
        if let vIdx = state.vehicles.firstIndex(where: { $0.id == record.vehicleId }) {
            state.vehicles[vIdx].currentMileage = max(state.vehicles[vIdx].currentMileage, record.mileage)
        }
        error = nil
        return true
    }

    func deleteRecord(id: String) {
        state.records.removeAll { $0.id == id }
    }

    func updateMileage(vehicleId: String, mileage: Int, correction: Bool = false) -> Bool {
        guard let vehicle = state.vehicles.first(where: { $0.id == vehicleId }) else { error = "vehicle"; return false }
        guard correction || mileage >= vehicle.currentMileage else { error = "correction"; return false }
        guard mileage >= 0 && mileage <= 10_000_000 else { error = "mileage"; return false }
        if let idx = state.vehicles.firstIndex(where: { $0.id == vehicleId }) {
            state.vehicles[idx].currentMileage = mileage
        }
        error = nil
        return true
    }

    private func validateVehicle(_ vehicle: Vehicle, correction: Bool) -> Bool {
        let current = state.vehicles.first(where: { $0.id == vehicle.id })
        guard !vehicle.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !vehicle.brand.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !vehicle.model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let year = Int(vehicle.year), year >= 1900 && year <= Calendar.current.component(.year, from: Date()) + 1,
              vehicle.currentMileage >= 0 && vehicle.currentMileage <= 10_000_000,
              vehicle.kmInterval >= 500 && vehicle.kmInterval <= 100_000,
              vehicle.monthInterval >= 1 && vehicle.monthInterval <= 120,
              correction || current == nil || vehicle.currentMileage >= current!.currentMileage
        else { error = "invalid"; return false }
        error = nil
        return true
    }

    private func validateRecord(_ record: MaintenanceRecord) -> Bool {
        guard state.vehicles.contains(where: { $0.id == record.vehicleId && $0.fuel != .electric }),
              record.mileage >= 0 && record.mileage <= 10_000_000,
              record.cost == nil || (record.cost!.isFinite && record.cost! >= 0 && record.cost! <= 9_999_999.999),
              record.date <= Date()
        else { error = "invalid"; return false }
        error = nil
        return true
    }
}
