import Foundation
import Combine
import SwiftUI

// Serializes commits while file I/O runs outside the main actor.
@MainActor
private final class StoreCommitGate {
    private var held = false
    private var waiters: [CheckedContinuation<Void, Never>] = []
    func acquire() async {
        if !held { held = true; return }
        await withCheckedContinuation { waiters.append($0) }
    }
    func release() {
        if waiters.isEmpty { held = false }
        else { waiters.removeFirst().resume() }
    }
}

@MainActor
final class AppStore: ObservableObject {
    @Published private(set) var state: AppState
    @Published private(set) var error: String?
    var cloud: CloudAccountStore!

    private let commits = StoreCommitGate()
    private let fileURL: URL
    private let backupURL: URL
    @Published private(set) var storageUnavailable: Bool

    init() {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try? FileManager.default.setAttributes([.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication], ofItemAtPath: dir.path)
        var protectedDirectory = dir
        var resourceValues = URLResourceValues()
        resourceValues.isExcludedFromBackup = true
        try? protectedDirectory.setResourceValues(resourceValues)
        self.fileURL = dir.appendingPathComponent("vidange_state_v1.json")
        self.backupURL = dir.appendingPathComponent("vidange_state_v1.json.bak")
        var loaded = Self.load(from: fileURL, backup: backupURL)
        if let owner = loaded.state.ownerId, (try? KeychainSessionStorage().load()) == nil {
            do {
                let profile = dir.appendingPathComponent("profile_" + owner.filter { $0.isLetter || $0.isNumber || $0 == "-" } + ".json")
                try JSONEncoder().encode(loaded.state).write(to: profile, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
                let guest = dir.appendingPathComponent("profile_guest.json")
                let guestState = FileManager.default.fileExists(atPath: guest.path)
                    ? try JSONDecoder().decode(AppState.self, from: Data(contentsOf: guest)) : AppState()
                try JSONEncoder().encode(guestState).write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
                loaded = (guestState, false)
            } catch { loaded = (AppState(), true) }
        }
        self.state = loaded.state
        self.storageUnavailable = loaded.unavailable
        self.error = nil
        self.cloud = CloudAccountStore(store: self, directory: dir)
        CloudBackgroundSync.store = self
        NotificationManager.reconcile(state: self.state)
    }

    private static func load(from url: URL, backup: URL) -> (state: AppState, unavailable: Bool) {
        let files = FileManager.default
        let decoder = JSONDecoder()
        func decode(_ data: Data) -> AppState? {
            guard let state = try? decoder.decode(AppState.self, from: data), state.schemaVersion <= 3, validBackup(state) else { return nil }
            return state
        }
        if let data = try? Data(contentsOf: url), let decoded = decode(data) {
            return (decoded, false)
        }
        if !files.fileExists(atPath: url.path) && !files.fileExists(atPath: backup.path) {
            return (AppState(), false)
        }
        if let data = try? Data(contentsOf: backup), let decoded = decode(data) {
            do {
                if files.fileExists(atPath: url.path) {
                    let preserved = url.appendingPathExtension("damaged-\(UUID().uuidString)")
                    try files.copyItem(at: url, to: preserved)
                }
                try data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
                return (decoded, false)
            } catch {
                return (decoded, true)
            }
        }
        return (AppState(), true)
    }

    @discardableResult
    func update(_ change: (inout AppState) -> Void) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        return await updateLocked(change)
    }

    private func updateLocked(_ change: (inout AppState) -> Void) async -> Bool {
        let old = state
        var next = old
        change(&next)
        next.reminders.kmSecond = min(next.reminders.kmFirst, next.reminders.kmSecond)
        guard next != old else { return true }
        do { try await persist(next) } catch { self.error = "save_failed"; return false }
        await cloud?.recordLocalChange(old: old, new: next)
        state = next
        NotificationManager.reconcile(state: next)
        error = nil
        return true
    }

    func binding<Value>(_ path: WritableKeyPath<AppState, Value>) -> Binding<Value> {
        Binding(get: { self.state[keyPath: path] }, set: { value in
            Task { await self.update { $0[keyPath: path] = value } }
        })
    }

    private func persist(_ value: AppState) async throws {
        guard !storageUnavailable else { throw CocoaError(.fileReadCorruptFile) }
        let file = fileURL, backup = backupURL
        try await Task.detached(priority: .utility) {
            var snapshot = value
            snapshot.schemaVersion = 3
            let data = try JSONEncoder().encode(snapshot)
            if FileManager.default.fileExists(atPath: file.path) {
                try? FileManager.default.removeItem(at: backup)
                try FileManager.default.copyItem(at: file, to: backup)
            }
            try data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        }.value
    }

    func applyCloud(_ value: AppState, expected: AppState? = nil, rememberCloud: Bool = false) async throws {
        await commits.acquire()
        defer { commits.release() }
        if let expected, expected != state { throw CloudError.invalid("Local data changed during sync. Please retry.") }
        let vehiclesById = Dictionary(value.vehicles.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        guard vehiclesById.count == value.vehicles.count,
              Set(value.records.map(\.id)).count == value.records.count,
              value.vehicles.allSatisfy({ !$0.id.isEmpty && !$0.name.isEmpty && $0.initialMileage >= 0 && $0.currentMileage >= 0 && $0.currentMileage <= 10_000_000 && $0.kmInterval >= 500 && $0.kmInterval <= 100_000 && $0.monthInterval >= 1 && $0.monthInterval <= 120 }),
              value.records.allSatisfy({ r in vehiclesById[r.vehicleId] != nil && r.mileage >= 0 && r.mileage <= 10_000_000 && (r.cost == nil || (r.cost!.isFinite && r.cost! >= 0 && r.cost! <= 9_999_999.99)) }),
              (0...100_000).contains(value.reminders.kmFirst) && (0...value.reminders.kmFirst).contains(value.reminders.kmSecond) && (0...365).contains(value.reminders.daysBefore),
              ["TND", "EUR", "USD"].contains(value.currency)
        else { throw CloudError.invalid("Invalid cloud data was rejected. Device data is unchanged.") }
        try await persist(value)
        if rememberCloud { try await cloud?.rememberApplied(value) }
        state = value
        NotificationManager.reconcile(state: value)
    }

    func recoveryData(backup: Bool) throws -> Data {
        try Data(contentsOf: backup ? backupURL : fileURL)
    }

    func recoverBackup(_ data: Data) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        guard storageUnavailable, let restored = try? JSONDecoder().decode(AppState.self, from: data),
              restored.schemaVersion <= 3, Self.validBackup(restored) else { return false }
        do {
            let file = fileURL, backup = backupURL
            var snapshot = restored
            snapshot.ownerId = nil
            let value = snapshot
            try await Task.detached(priority: .utility) {
                for url in [file, backup] where FileManager.default.fileExists(atPath: url.path) {
                    try FileManager.default.copyItem(at: url, to: url.appendingPathExtension("preserved-\(UUID().uuidString)"))
                }
                let encoded = try JSONEncoder().encode(value)
                try encoded.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            }.value
            state = snapshot
            storageUnavailable = false
            error = nil
            NotificationManager.reconcile(state: snapshot)
            return true
        } catch { return false }
    }

    func clearError() { error = nil }

    func exportBackup() throws -> Data {
        var snapshot = state
        snapshot.ownerId = nil
        snapshot.schemaVersion = 3
        return try JSONEncoder().encode(snapshot)
    }

    func mergeBackup(_ data: Data) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        guard let imported = try? JSONDecoder().decode(AppState.self, from: data),
              imported.schemaVersion <= 3, Self.validBackup(imported) else { return false }
        var merged = state
        var vehicleIds = Set(merged.vehicles.map(\.id))
        var recordIds = Set(merged.records.map(\.id))
        merged.vehicles += imported.vehicles.filter { vehicleIds.insert($0.id).inserted }
        merged.records += imported.records.filter { recordIds.insert($0.id).inserted }
        merged.onboardingDone = merged.onboardingDone || !merged.vehicles.isEmpty
        guard Self.validBackup(merged) else { return false }
        return await updateLocked { $0 = merged }
    }

    private static func validBackup(_ value: AppState) -> Bool {
        let calendar = MaintenanceCalculator.calendar
        let today = calendar.startOfDay(for: Date())
        let vehiclesById = Dictionary(value.vehicles.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        guard vehiclesById.count == value.vehicles.count,
              Set(value.records.map(\.id)).count == value.records.count,
              value.vehicles.allSatisfy({ v in
                  !v.id.isEmpty && !v.name.isEmpty && !v.brand.isEmpty && !v.model.isEmpty &&
                  (0...10_000_000).contains(v.initialMileage) && (0...10_000_000).contains(v.currentMileage) &&
                  (500...100_000).contains(v.kmInterval) && (1...120).contains(v.monthInterval)
              }),
              (0...100_000).contains(value.reminders.kmFirst),
              (0...value.reminders.kmFirst).contains(value.reminders.kmSecond),
              (0...365).contains(value.reminders.daysBefore),
              ["TND", "EUR", "USD"].contains(value.currency) else { return false }
        guard value.records.allSatisfy({ r in
            !r.id.isEmpty && vehiclesById[r.vehicleId]?.fuel != nil && vehiclesById[r.vehicleId]?.fuel != .electric &&
                (0...10_000_000).contains(r.mileage) && calendar.startOfDay(for: r.date) <= today &&
                (r.cost == nil || (r.cost!.isFinite && (0...9_999_999.999).contains(r.cost!)))
        }) else { return false }
        for records in Dictionary(grouping: value.records, by: \.vehicleId).values {
            let days = Dictionary(grouping: records) { calendar.startOfDay(for: $0.date) }
            var previousMax = -1
            for day in days.keys.sorted() {
                guard let entries = days[day], let minimum = entries.map(\.mileage).min(),
                      let maximum = entries.map(\.mileage).max(), minimum >= previousMax else { return false }
                previousMax = max(previousMax, maximum)
            }
        }
        return true
    }

    func upsertVehicle(_ vehicle: Vehicle, correction: Bool = false) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        guard validateVehicle(vehicle, correction: correction) else { return false }
        let exists = state.vehicles.contains(where: { $0.id == vehicle.id })
        return await updateLocked { next in
            if let idx = next.vehicles.firstIndex(where: { $0.id == vehicle.id }) {
                next.vehicles[idx] = vehicle
            } else { next.vehicles.append(vehicle) }
            next.selectedVehicleId = exists ? (next.selectedVehicleId ?? vehicle.id) : vehicle.id
            next.onboardingDone = true
        }
    }

    func deleteVehicle(id: String) async {
        await update { next in
            next.vehicles.removeAll { $0.id == id }
            next.records.removeAll { $0.vehicleId == id }
            next.disabledReminderVehicleIds?.remove(id)
            if next.selectedVehicleId == id { next.selectedVehicleId = next.vehicles.first?.id }
        }
    }

    func setVehicleReminders(_ id: String, enabled: Bool) async {
        await update { next in
            var ids = next.disabledReminderVehicleIds ?? []
            if enabled { ids.remove(id) } else { ids.insert(id) }
            next.disabledReminderVehicleIds = ids
        }
    }

    func upsertRecord(_ record: MaintenanceRecord) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        guard validateRecord(record) else { return false }
        return await updateLocked { next in
            if let idx = next.records.firstIndex(where: { $0.id == record.id }) {
                next.records[idx] = record
            } else { next.records.append(record) }
            if let idx = next.vehicles.firstIndex(where: { $0.id == record.vehicleId }) {
                next.vehicles[idx].currentMileage = max(next.vehicles[idx].currentMileage, record.mileage)
            }
        }
    }

    func deleteRecord(id: String) async {
        await update { $0.records.removeAll { $0.id == id } }
    }

    func updateMileage(vehicleId: String, mileage: Int, correction: Bool = false) async -> Bool {
        await commits.acquire()
        defer { commits.release() }
        guard let vehicle = state.vehicles.first(where: { $0.id == vehicleId }) else { error = "vehicle"; return false }
        guard correction || mileage >= vehicle.currentMileage else { error = "correction"; return false }
        guard mileage >= 0 && mileage <= 10_000_000 else { error = "mileage"; return false }
        return await updateLocked { next in
            if let idx = next.vehicles.firstIndex(where: { $0.id == vehicleId }) {
                next.vehicles[idx].currentMileage = mileage
            }
        }
    }

    private func validateVehicle(_ vehicle: Vehicle, correction: Bool) -> Bool {
        let current = state.vehicles.first(where: { $0.id == vehicle.id })
        let recordedMileage = state.records.filter { $0.vehicleId == vehicle.id }.map(\.mileage).max() ?? 0
        guard !vehicle.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !vehicle.brand.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !vehicle.model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let year = Int(vehicle.year), year >= 1900 && year <= Calendar.current.component(.year, from: Date()) + 1,
              vehicle.currentMileage >= 0 && vehicle.currentMileage <= 10_000_000,
              (0...10_000_000).contains(vehicle.initialMileage),
              vehicle.name.count <= 120 && vehicle.brand.count <= 80 && vehicle.model.count <= 80 && vehicle.registration.count <= 40,
              correction || vehicle.currentMileage >= recordedMileage,
              vehicle.fuel != .electric || !state.records.contains(where: { $0.vehicleId == vehicle.id }),
              vehicle.kmInterval >= 500 && vehicle.kmInterval <= 100_000,
              vehicle.monthInterval >= 1 && vehicle.monthInterval <= 120,
              correction || current == nil || vehicle.currentMileage >= current!.currentMileage
        else { error = "invalid"; return false }
        error = nil
        return true
    }

    private func validateRecord(_ record: MaintenanceRecord) -> Bool {
        let calendar = MaintenanceCalculator.calendar
        let day = calendar.startOfDay(for: record.date)
        let others = state.records.filter { $0.vehicleId == record.vehicleId && $0.id != record.id }
        guard state.vehicles.contains(where: { $0.id == record.vehicleId && $0.fuel != .electric }),
              record.mileage >= 0 && record.mileage <= 10_000_000,
              record.cost == nil || (record.cost!.isFinite && record.cost! >= 0 && record.cost! <= 9_999_999.999),
              day <= calendar.startOfDay(for: Date()),
              record.notes.count <= 4000 && record.garage.count <= 200 && record.oilBrand.count <= 100 &&
                record.oilType.count <= 100 && record.viscosity.count <= 40,
              !others.contains(where: { calendar.startOfDay(for: $0.date) < day && $0.mileage > record.mileage }),
              !others.contains(where: { calendar.startOfDay(for: $0.date) > day && $0.mileage < record.mileage })
        else { error = "invalid"; return false }
        error = nil
        return true
    }
}
