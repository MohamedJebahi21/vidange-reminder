import Foundation

enum CloudValue: Codable, Equatable {
    case string(String), number(Double), bool(Bool), object([String: CloudValue]), array([CloudValue]), null
    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null }
        else if let v = try? c.decode(Bool.self) { self = .bool(v) }
        else if let v = try? c.decode(Double.self) { self = .number(v) }
        else if let v = try? c.decode(String.self) { self = .string(v) }
        else if let v = try? c.decode([String: CloudValue].self) { self = .object(v) }
        else { self = .array(try c.decode([CloudValue].self)) }
    }
    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .string(let v): try c.encode(v)
        case .number(let v): try c.encode(v)
        case .bool(let v): try c.encode(v)
        case .object(let v): try c.encode(v)
        case .array(let v): try c.encode(v)
        case .null: try c.encodeNil()
        }
    }
    var text: String? { if case .string(let v) = self { return v }; return nil }
    var number: Double? { if case .number(let v) = self { return v }; return nil }
    var flag: Bool? { if case .bool(let v) = self { return v }; return nil }
    var object: [String: CloudValue]? { if case .object(let v) = self { return v }; return nil }
}

typealias CloudRow = [String: CloudValue]
extension Dictionary where Key == String, Value == CloudValue {
    func text(_ key: String, _ fallback: String = "") -> String { self[key]?.text ?? fallback }
    func integer(_ key: String, _ fallback: Int = 0) -> Int { self[key]?.number.flatMap { $0.isFinite && $0 >= Double(Int.min) && $0 < Double(Int.max) ? Int($0) : nil } ?? fallback }
    func flag(_ key: String, _ fallback: Bool = false) -> Bool { self[key]?.flag ?? fallback }
    var isLive: Bool { self["deleted_at"] == nil || self["deleted_at"] == .null || text("deleted_at").isEmpty }
}

struct CloudSession: Codable, Equatable {
    var userId: String
    var email: String
    var accessToken: String
    var refreshToken: String
    var expiresAt: TimeInterval
    var recovery: Bool = false
}
struct CloudAuthProof: Codable {
    var verifier: String
    var recovery: Bool
    var createdAt: TimeInterval
}

struct CloudMutation: Codable, Identifiable, Equatable {
    var entity: String
    var id: String
    var row: CloudRow
    var baseRevision: Int?
    var operationId = UUID().uuidString
    var deleted: Bool { !row.isLive }
    var key: String { entity + ":" + id }
}

struct CloudConflict: Codable, Identifiable, Equatable {
    var entity: String
    var recordId: String
    var local: CloudRow
    var remote: CloudRow
    var remoteRevision: Int
    var id: String { entity + ":" + recordId }
}

enum CloudMapping {
    static func day(_ date: Date) -> String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: date)
    }
    static func parseDay(_ text: String) throws -> Date {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd HH:mm"
        guard let date = f.date(from: String(text.prefix(10)) + " 12:00") else { throw CloudError.invalid("Invalid calendar date received from cloud") }
        return date
    }
    static func rows(_ state: AppState, userId: String) -> [String: CloudMutation] {
        var rows: [String: CloudMutation] = [:]
        for v in state.vehicles {
            let row: CloudRow = ["id": .string(v.id), "user_id": .string(userId), "name": .string(v.name), "brand": .string(v.brand),
                "model": .string(v.model), "year": .string(v.year), "fuel": .string(v.fuel.rawValue), "initial_mileage": .number(Double(v.initialMileage)),
                "current_mileage": .number(Double(v.currentMileage)), "registration": .string(v.registration), "km_interval": .number(Double(v.kmInterval)),
                "month_interval": .number(Double(v.monthInterval)), "oil_type": .string(v.oilType), "created_at": .string(day(v.createdAt) + "T00:00:00Z"), "deleted_at": .null]
            let m = CloudMutation(entity: "vehicles", id: v.id, row: row)
            rows[m.key] = m
        }
        for r in state.records {
            let row: CloudRow = ["id": .string(r.id), "user_id": .string(userId), "vehicle_id": .string(r.vehicleId), "date": .string(day(r.date)),
                "mileage": .number(Double(r.mileage)), "oil_brand": .string(r.oilBrand), "oil_type": .string(r.oilType), "viscosity": .string(r.viscosity),
                "filter_replaced": .bool(r.filterReplaced), "cost": r.cost.map { .number($0) } ?? .null, "garage": .string(r.garage), "notes": .string(r.notes), "deleted_at": .null]
            let m = CloudMutation(entity: "maintenance_records", id: r.id, row: row)
            rows[m.key] = m
        }
        let settings: CloudRow = ["selectedVehicleId": state.selectedVehicleId.map { .string($0) } ?? .null, "kmFirst": .number(Double(state.reminders.kmFirst)),
            "kmSecond": .number(Double(state.reminders.kmSecond)), "daysBefore": .number(Double(state.reminders.daysBefore)), "localEnabled": .bool(state.reminders.localEnabled),
            "mileagePrompts": .bool(state.reminders.mileagePrompts ?? false),
            "disabledReminderVehicleIds": .array((state.disabledReminderVehicleIds ?? []).sorted().map { .string($0) }),
            "theme": .string(state.theme.rawValue), "language": .string(state.language.rawValue), "currency": .string(state.currency), "onboardingDone": .bool(state.onboardingDone)]
        let m = CloudMutation(entity: "app_settings", id: userId, row: ["user_id": .string(userId), "settings": .object(settings), "deleted_at": .null])
        rows[m.key] = m
        return rows
    }
    static func same(_ entity: String, _ a: CloudRow, _ b: CloudRow) -> Bool {
        guard a.isLive == b.isLive else { return false }
        let fields: [String]
        switch entity {
        case "vehicles": fields = ["name", "brand", "model", "year", "fuel", "initial_mileage", "current_mileage", "registration", "km_interval", "month_interval", "oil_type", "created_at"]
        case "maintenance_records": fields = ["vehicle_id", "date", "mileage", "oil_brand", "oil_type", "viscosity", "filter_replaced", "cost", "garage", "notes"]
        default: fields = ["settings"]
        }
        return fields.allSatisfy { key in
            if key == "created_at" { return String(a.text(key).prefix(10)) == String(b.text(key).prefix(10)) }
            let x = a[key] ?? .null, y = b[key] ?? .null
            return x == y || (x == .null && y == .string("")) || (y == .null && x == .string(""))
        }
    }
    static func state(_ rows: [String: CloudMutation], fallback: AppState) throws -> AppState {
        var state = fallback
        state.vehicles = try rows.values.filter { $0.entity == "vehicles" && $0.row.isLive }.map { m in
            let j = m.row
            guard let fuel = FuelType(rawValue: j.text("fuel")), !m.id.isEmpty else { throw CloudError.invalid("Invalid vehicle received from cloud") }
            return Vehicle(id: m.id, name: j.text("name"), brand: j.text("brand"), model: j.text("model"), year: j.text("year"), fuel: fuel,
                initialMileage: j.integer("initial_mileage"), currentMileage: j.integer("current_mileage"), registration: j.text("registration"),
                kmInterval: j.integer("km_interval", 10000), monthInterval: j.integer("month_interval", 6), oilType: j.text("oil_type"), createdAt: try parseDay(j.text("created_at")))
        }.sorted { $0.id < $1.id }
        state.records = try rows.values.filter { $0.entity == "maintenance_records" && $0.row.isLive }.map { m in
            let j = m.row
            return MaintenanceRecord(id: m.id, vehicleId: j.text("vehicle_id"), date: try parseDay(j.text("date")), mileage: j.integer("mileage"),
                oilBrand: j.text("oil_brand"), oilType: j.text("oil_type"), viscosity: j.text("viscosity"), filterReplaced: j.flag("filter_replaced", true),
                cost: j["cost"]?.number, garage: j.text("garage"), notes: j.text("notes"))
        }.sorted { $0.id < $1.id }
        state.records = state.records.filter { record in state.vehicles.contains { $0.id == record.vehicleId } }
        if let s = rows.values.first(where: { $0.entity == "app_settings" && $0.row.isLive })?.row["settings"]?.object {
            state.selectedVehicleId = s["selectedVehicleId"]?.text
            state.reminders = ReminderSettings(kmFirst: s.integer("kmFirst", 1000), kmSecond: s.integer("kmSecond", 500), daysBefore: s.integer("daysBefore", 30), localEnabled: s.flag("localEnabled", true))
            state.reminders.mileagePrompts = s["mileagePrompts"]?.flag ?? fallback.reminders.mileagePrompts
            if case .array(let ids)? = s["disabledReminderVehicleIds"] {
                state.disabledReminderVehicleIds = Set(ids.compactMap(\.text).filter { id in state.vehicles.contains { $0.id == id } })
            }
            state.theme = ThemeMode(rawValue: s.text("theme")) ?? fallback.theme
            state.language = AppLanguage(rawValue: s.text("language")) ?? fallback.language
            state.currency = s.text("currency", fallback.currency)
            state.onboardingDone = s.flag("onboardingDone", fallback.onboardingDone)
        }
        return state
    }
}

enum CloudError: LocalizedError {
    case http(Int, String), invalid(String)
    var errorDescription: String? { switch self { case .http(_, let m), .invalid(let m): return m } }
}
