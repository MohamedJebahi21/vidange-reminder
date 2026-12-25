import Foundation

/// A Gregorian calendar day encoded as YYYY-MM-DD. Reads the older Date encoding too.
@propertyWrapper
struct CalendarDay: Codable, Equatable {
    private var day: String
    var wrappedValue: Date {
        get { Self.date(from: day) ?? Date() }
        set { day = Self.string(from: newValue) }
    }

    init(wrappedValue: Date) { day = Self.string(from: wrappedValue) }

    private static var formatter: DateFormatter {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = .current
        formatter.dateFormat = "yyyy-MM-dd"
        formatter.isLenient = false
        return formatter
    }

    static func string(from date: Date) -> String { formatter.string(from: date) }

    static func date(from text: String) -> Date? {
        guard text.count == 10, let date = formatter.date(from: text),
              formatter.string(from: date) == text else { return nil }
        return date
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if let text = try? container.decode(String.self), let date = Self.date(from: text) {
            day = Self.string(from: date)
        } else {
            day = Self.string(from: try container.decode(Date.self))
        }
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(day)
    }
}

enum InputNumber {
    static func decimal(_ input: String) -> Double? {
        let separators: Set<Character> = [".", ",", "٫", "،"]
        let normalized = input.trimmingCharacters(in: .whitespacesAndNewlines).compactMap { character -> String? in
            if let digit = character.wholeNumberValue, digit < 10 { return String(digit) }
            if separators.contains(character) { return "." }
            return nil
        }.joined()
        guard normalized.count == input.trimmingCharacters(in: .whitespacesAndNewlines).count,
              let value = Double(normalized), value.isFinite else { return nil }
        return value
    }

    static func integer(_ input: String) -> Int? {
        let text = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let digits = text.compactMap { $0.wholeNumberValue }.map { String($0) }.joined()
        guard digits.count == text.count else { return nil }
        return Int(digits)
    }
}

enum FuelType: String, CaseIterable, Codable, Identifiable {
    case petrol = "Petrol"
    case diesel = "Diesel"
    case hybrid = "Hybrid"
    case electric = "Electric"
    case lpg = "LPG"
    var id: String { rawValue }
    func label(in language: AppLanguage) -> String {
        switch self {
        case .petrol: return language.text("Essence", "Petrol", "بنزين")
        case .diesel: return language.text("Diesel", "Diesel", "ديزل")
        case .hybrid: return language.text("Hybride", "Hybrid", "هجين")
        case .electric: return language.text("Électrique", "Electric", "كهربائي")
        case .lpg: return language.text("GPL", "LPG", "غاز بترولي")
        }
    }
    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let value = try container.decode(String.self)
        guard let match = Self.allCases.first(where: { $0.rawValue.lowercased() == value.lowercased() }) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Unknown fuel type")
        }
        self = match
    }
    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(rawValue.uppercased())
    }
}

enum ThemeMode: String, Codable {
    case dark, light, system
    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let value = try container.decode(String.self)
        guard let match = Self(rawValue: value.lowercased()) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Unknown theme")
        }
        self = match
    }
    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(rawValue.uppercased())
    }
}

enum AppLanguage: String, CaseIterable, Codable, Identifiable {
    case fr, en, ar
    var id: String { rawValue }
    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        let value = try container.decode(String.self)
        guard let match = Self(rawValue: value.lowercased()) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "Unknown language")
        }
        self = match
    }
    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(rawValue.uppercased())
    }
    func text(_ fr: String, _ en: String, _ ar: String) -> String {
        switch self {
        case .fr: return fr
        case .en: return en
        case .ar: return ar
        }
    }
    var displayName: String {
        switch self {
        case .fr: return "Français"
        case .en: return "English"
        case .ar: return "العربية"
        }
    }
    var localeIdentifier: String {
        switch self {
        case .fr: return "fr_FR"
        case .en: return "en_GB"
        case .ar: return "ar_TN"
        }
    }
}

enum MaintenanceStatus: Equatable {
    case upToDate, approaching, overdue
}

struct Vehicle: Identifiable, Codable, Equatable {
    var id: String = "veh_\(UUID().uuidString)"
    var name: String
    var brand: String
    var model: String
    var year: String
    var fuel: FuelType = .petrol
    var initialMileage: Int = 0
    var currentMileage: Int = 0
    var registration: String = ""
    var kmInterval: Int = 10000
    var monthInterval: Int = 6
    var oilType: String = ""
    @CalendarDay var createdAt: Date = Date()
}

struct MaintenanceRecord: Identifiable, Codable, Equatable {
    var id: String = "rec_\(UUID().uuidString)"
    var vehicleId: String
    @CalendarDay var date: Date = Date()
    var mileage: Int
    var oilBrand: String = ""
    var oilType: String = ""
    var viscosity: String = ""
    var filterReplaced: Bool = true
    var cost: Double? = nil
    var garage: String = ""
    var notes: String = ""
}

struct ReminderSettings: Codable, Equatable {
    var kmFirst: Int = 1000
    var kmSecond: Int = 500
    var daysBefore: Int = 30
    var localEnabled: Bool = true
    var mileagePrompts: Bool? = nil
}

struct AppState: Codable, Equatable {
    var ownerId: String? = nil
    var vehicles: [Vehicle] = []
    var records: [MaintenanceRecord] = []
    var selectedVehicleId: String? = nil
    var reminders: ReminderSettings = ReminderSettings()
    var theme: ThemeMode = .system
    var language: AppLanguage = .fr
    var currency: String = "TND"
    var onboardingDone: Bool = false
    var disabledReminderVehicleIds: Set<String>? = nil
    var schemaVersion: Int = 3
}

struct MaintenanceSummary {
    let latest: MaintenanceRecord?
    let nextMileage: Int
    let nextDate: Date
    let remainingKm: Int
    let remainingDays: Int
    let progress: Double
    let status: MaintenanceStatus
}
