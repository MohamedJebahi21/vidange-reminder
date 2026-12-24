package com.vidangereminder.app.domain

import com.vidangereminder.app.model.*
import java.time.LocalDate

object Validation {
    const val MAX_MILEAGE = 10_000_000
    fun vehicle(v: Vehicle, previous: Vehicle? = null, records: List<MaintenanceRecord> = emptyList(), correction: Boolean = false) {
        require(v.name.isNotBlank() && v.brand.isNotBlank() && v.model.isNotBlank()) { "required" }
        require(v.name.length <= 120 && v.brand.length <= 80 && v.model.length <= 80 && v.registration.length <= 40) { "length" }
        require(v.year.toIntOrNull() in 1900..LocalDate.now().year + 1) { "year" }
        require(v.currentMileage in 0..MAX_MILEAGE && v.initialMileage in 0..MAX_MILEAGE) { "mileage" }
        require(v.kmInterval in 500..100_000 && v.monthInterval in 1..120) { "interval" }
        require(correction || previous == null || v.currentMileage >= previous.currentMileage) { "correction" }
        require(correction || v.currentMileage >= (records.filter { it.vehicleId == v.id }.maxOfOrNull { it.mileage } ?: 0)) { "recordMileage" }
        date(v.createdAt)
    }
    fun date(value: String): LocalDate {
        require(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))) { "date" }
        val parsed = runCatching { LocalDate.parse(value) }.getOrElse { throw IllegalArgumentException("date") }
        require(!parsed.isAfter(LocalDate.now())) { "future" }
        return parsed
    }
    fun record(r: MaintenanceRecord, state: AppState) {
        require(state.vehicles.any { it.id == r.vehicleId && it.fuel != FuelType.ELECTRIC }) { "vehicle" }
        val date = recordFields(r)
        val others = state.records.filter { it.vehicleId == r.vehicleId && it.id != r.id }
        require(others.none { LocalDate.parse(it.date).isBefore(date) && it.mileage > r.mileage } &&
            others.none { LocalDate.parse(it.date).isAfter(date) && it.mileage < r.mileage }) { "chronology" }
    }
    private fun recordFields(r: MaintenanceRecord): LocalDate {
        val date = date(r.date)
        require(r.mileage in 0..MAX_MILEAGE) { "mileage" }
        require(r.cost == null || (r.cost.isFinite() && r.cost in 0.0..9_999_999.999)) { "cost" }
        require(r.notes.length <= 4000 && r.garage.length <= 200 && r.oilBrand.length <= 100 && r.oilType.length <= 100 && r.viscosity.length <= 40) { "length" }
        return date
    }
    fun reminders(r: ReminderSettings) {
        require(r.kmFirst in 0..100_000 && r.kmSecond in 0..r.kmFirst && r.daysBefore in 0..365) { "thresholds" }
    }
    fun state(s: AppState) {
        require(s.schemaVersion <= CURRENT_SCHEMA_VERSION) { "version" }
        require(s.vehicles.map { it.id }.distinct().size == s.vehicles.size && s.records.map { it.id }.distinct().size == s.records.size) { "duplicate" }
        require(s.vehicles.all { it.id.isNotBlank() } && s.records.all { it.id.isNotBlank() }) { "required" }
        s.vehicles.forEach { vehicle(it) }
        val vehicles = s.vehicles.associateBy { it.id }
        s.records.forEach { r ->
            val vehicle = vehicles[r.vehicleId]
            require(vehicle != null && vehicle.fuel != FuelType.ELECTRIC) { "vehicle" }
            recordFields(r)
        }
        s.records.groupBy { it.vehicleId }.values.forEach { records ->
            var previousMax = -1
            records.groupBy { it.date }.toSortedMap().values.forEach { day ->
                require(day.minOf { it.mileage } >= previousMax) { "chronology" }
                previousMax = maxOf(previousMax, day.maxOf { it.mileage })
            }
        }
        reminders(s.reminders)
        require(s.currency in listOf("TND", "EUR", "USD")) { "currency" }
    }
    fun decimal(value: String): Double? {
        val normalized = value.trim().replace('،', '.').replace('٫', '.').replace(',', '.')
            .map { if (it.isDigit()) Character.getNumericValue(it).digitToChar() else it }.joinToString("")
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}

