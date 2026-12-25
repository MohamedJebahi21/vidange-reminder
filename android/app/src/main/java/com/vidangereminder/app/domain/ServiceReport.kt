package com.vidangereminder.app.domain

import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.Vehicle

/** A user-initiated, shareable summary that omits registration and private notes. */
object ServiceReport {
    fun text(vehicle: Vehicle, state: AppState): String {
        fun label(fr: String, en: String, ar: String) = when (state.language) {
            AppLanguage.FR -> fr; AppLanguage.EN -> en; AppLanguage.AR -> ar
        }
        return buildString {
            appendLine("${vehicle.name} · ${vehicle.brand} ${vehicle.model} (${vehicle.year})")
            appendLine("${label("Kilométrage", "Mileage", "المسافة")}: ${vehicle.currentMileage} km")
            if (vehicle.fuel != FuelType.ELECTRIC) {
                val summary = MaintenanceCalculator.getSummary(vehicle, state.records, kmFirstThreshold = state.reminders.kmFirst, daysBeforeThreshold = state.reminders.daysBefore)
                appendLine("${label("Prochaine vidange", "Next oil change", "تغيير الزيت القادم")}: ${summary.nextDate} · ${summary.nextMileage} km")
            }
            appendLine(label("Historique", "Service history", "سجل الصيانة"))
            state.records.filter { it.vehicleId == vehicle.id }.sortedByDescending { it.date }.forEach { record ->
                append("${record.date} · ${record.mileage} km")
                if (record.oilType.isNotBlank()) append(" · ${record.oilType}")
                record.cost?.let { append(" · $it ${state.currency}") }
                appendLine()
            }
        }.trimEnd()
    }
}
