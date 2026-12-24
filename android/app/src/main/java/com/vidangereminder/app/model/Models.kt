package com.vidangereminder.app.model

import java.time.LocalDate
import java.util.UUID

enum class FuelType(val label: String) {
    PETROL("Petrol"),
    DIESEL("Diesel"),
    HYBRID("Hybrid"),
    ELECTRIC("Electric"),
    LPG("LPG"),
}

enum class ThemeMode { DARK, LIGHT, SYSTEM }

enum class AppLanguage(val code: String, val displayName: String) {
    FR("fr", "Français"),
    EN("en", "English"),
    AR("ar", "العربية"),
}

fun FuelType.localizedLabel(language: AppLanguage): String = when (language) {
    AppLanguage.EN -> label
    AppLanguage.FR -> when (this) {
        FuelType.PETROL -> "Essence"
        FuelType.DIESEL -> "Diesel"
        FuelType.HYBRID -> "Hybride"
        FuelType.ELECTRIC -> "Électrique"
        FuelType.LPG -> "GPL"
    }
    AppLanguage.AR -> when (this) {
        FuelType.PETROL -> "بنزين"
        FuelType.DIESEL -> "ديزل"
        FuelType.HYBRID -> "هجين"
        FuelType.ELECTRIC -> "كهربائي"
        FuelType.LPG -> "غاز بترولي"
    }
}

enum class MaintenanceStatus { UP_TO_DATE, APPROACHING, OVERDUE }

enum class ReminderKind {
    KM_FIRST, KM_SECOND, KM_DUE, DATE_APPROACHING, DATE_DUE, OVERDUE, MILEAGE_CHECK
}

data class Vehicle(
    val id: String = uid("veh"),
    val name: String,
    val brand: String,
    val model: String,
    val year: String,
    val fuel: FuelType = FuelType.PETROL,
    val initialMileage: Int = 0,
    val currentMileage: Int = 0,
    val registration: String = "",
    val kmInterval: Int = 10000,
    val monthInterval: Int = 6,
    val oilType: String = "",
    val createdAt: String = LocalDate.now().toString(),
)

data class MaintenanceRecord(
    val id: String = uid("rec"),
    val vehicleId: String,
    val date: String = LocalDate.now().toString(),
    val mileage: Int,
    val oilBrand: String = "",
    val oilType: String = "",
    val viscosity: String = "",
    val filterReplaced: Boolean = true,
    val cost: Double? = null,
    val garage: String = "",
    val notes: String = "",
)

data class ReminderSettings(
    val kmFirst: Int = 1000,
    val kmSecond: Int = 500,
    val daysBefore: Int = 30,
    val localEnabled: Boolean = true,
    val mileagePrompts: Boolean = false,
)

data class AppState(
    val vehicles: List<Vehicle> = emptyList(),
    val records: List<MaintenanceRecord> = emptyList(),
    val selectedVehicleId: String? = null,
    val reminders: ReminderSettings = ReminderSettings(),
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.FR,
    val currency: String = "TND",
    val onboardingDone: Boolean = false,
    val disabledReminderVehicleIds: Set<String> = emptySet(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
)

data class MaintenanceSummary(
    val latest: MaintenanceRecord?,
    val nextMileage: Int,
    val nextDate: LocalDate,
    val remainingKm: Int,
    val remainingDays: Long,
    val progress: Float,
    val status: MaintenanceStatus,
)

data class PlannedReminder(
    val id: Int,
    val key: String,
    val title: String,
    val body: String,
    val triggerAtMillis: Long,
    val vehicleId: String,
    val cycle: String,
    val kind: ReminderKind,
)

const val CURRENT_SCHEMA_VERSION = 3

fun uid(prefix: String): String = "${prefix}_${UUID.randomUUID()}"
