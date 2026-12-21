import Foundation

enum FuelType: String, CaseIterable, Codable, Identifiable {
    case petrol = "Petrol"
    case diesel = "Diesel"
    case hybrid = "Hybrid"
    case electric = "Electric"
    case lpg = "LPG"
    var id: String { rawValue }
}

enum ThemeMode: String, Codable {
    case dark, light
}

enum AppLanguage: String, CaseIterable, Codable, Identifiable {
    case fr, en, ar
    var id: String { rawValue }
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
    var createdAt: Date = Date()
}

struct MaintenanceRecord: Identifiable, Codable, Equatable {
    var id: String = "rec_\(UUID().uuidString)"
    var vehicleId: String
    var date: Date = Date()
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
}

struct AppState: Codable, Equatable {
    var ownerId: String? = nil
    var vehicles: [Vehicle] = []
    var records: [MaintenanceRecord] = []
    var selectedVehicleId: String? = nil
    var reminders: ReminderSettings = ReminderSettings()
    var theme: ThemeMode = .dark
    var language: AppLanguage = .fr
    var currency: String = "TND"
    var onboardingDone: Bool = false
    var schemaVersion: Int = 2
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
