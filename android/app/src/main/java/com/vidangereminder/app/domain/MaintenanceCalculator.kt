package com.vidangereminder.app.domain

import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.MaintenanceStatus
import com.vidangereminder.app.model.MaintenanceSummary
import com.vidangereminder.app.model.Vehicle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

object MaintenanceCalculator {
    data class Forecast(val vehicle: Vehicle, val summary: MaintenanceSummary)
    data class VehicleCosts(val vehicle: Vehicle, val services: Int, val total: Double)

    fun serviceQueue(state: com.vidangereminder.app.model.AppState, today: LocalDate = LocalDate.now()): List<Forecast> =
        state.records.groupBy { it.vehicleId }.let { recordsByVehicle ->
            state.vehicles.filter { it.fuel != com.vidangereminder.app.model.FuelType.ELECTRIC }
            .map { Forecast(it, getSummary(it, recordsByVehicle[it.id].orEmpty(), today, state.reminders.kmFirst, state.reminders.daysBefore)) }
        }
            .sortedWith(compareBy<Forecast> {
                when (it.summary.status) {
                    MaintenanceStatus.OVERDUE -> 0
                    MaintenanceStatus.APPROACHING -> 1
                    MaintenanceStatus.UP_TO_DATE -> 2
                }
            }.thenBy { it.summary.remainingDays }.thenBy { it.summary.remainingKm }.thenBy { it.vehicle.id })

    fun vehicleCosts(state: com.vidangereminder.app.model.AppState): List<VehicleCosts> =
        state.records.groupBy { it.vehicleId }.let { recordsByVehicle ->
        state.vehicles.mapNotNull { vehicle ->
            val records = recordsByVehicle[vehicle.id].orEmpty()
            if (records.isEmpty()) null else VehicleCosts(vehicle, records.size, records.sumOf { it.cost ?: 0.0 })
        }.sortedWith(compareByDescending<VehicleCosts> { it.total }.thenBy { it.vehicle.id })
        }

    data class MonthlyCost(val month: LocalDate, val amount: Double)

    fun monthlyCosts(records: List<MaintenanceRecord>, today: LocalDate = LocalDate.now()): List<MonthlyCost> {
        val current = today.withDayOfMonth(1)
        val totals = records.filter { it.cost != null }.groupBy { LocalDate.parse(it.date).withDayOfMonth(1) }
        return (5 downTo 0).map { offset ->
            val month = current.minusMonths(offset.toLong())
            MonthlyCost(month, totals[month].orEmpty().sumOf { it.cost ?: 0.0 })
        }
    }

    fun parseLocalDate(value: String): LocalDate {
        return LocalDate.parse(value)
    }

    /**
     * Adds calendar months while clamping at month-end (e.g., Jan 31 + 1 month = Feb 28/29).
     */
    fun addCalendarMonths(date: LocalDate, months: Int): LocalDate {
        return date.plusMonths(months.toLong())
    }

    fun getLatestRecord(vehicleId: String, records: List<MaintenanceRecord>): MaintenanceRecord? {
        return records
            .filter { it.vehicleId == vehicleId }
            .maxWithOrNull(compareBy<MaintenanceRecord> { parseLocalDate(it.date) }.thenBy { it.mileage }.thenBy { it.id })
    }

    fun getSummary(
        vehicle: Vehicle,
        records: List<MaintenanceRecord>,
        today: LocalDate = LocalDate.now(),
        kmFirstThreshold: Int = 1000,
        daysBeforeThreshold: Int = 30,
    ): MaintenanceSummary {
        val latest = getLatestRecord(vehicle.id, records)
        val baselineDate = parseLocalDate(latest?.date ?: vehicle.createdAt)
        val baselineMileage = latest?.mileage ?: vehicle.initialMileage
        val nextMileage = baselineMileage + vehicle.kmInterval
        val nextDate = addCalendarMonths(baselineDate, vehicle.monthInterval)

        val remainingKm = nextMileage - vehicle.currentMileage
        val remainingDays = ChronoUnit.DAYS.between(today, nextDate)

        val kmProgress = if (vehicle.kmInterval > 0) {
            1f - (remainingKm.toFloat() / vehicle.kmInterval.toFloat())
        } else {
            1f
        }
        val totalDays = ChronoUnit.DAYS.between(baselineDate, nextDate).toFloat()
        val timeProgress = if (totalDays > 0f) {
            ChronoUnit.DAYS.between(baselineDate, today).toFloat() / totalDays
        } else {
            1f
        }
        val progress = min(1f, max(0f, max(kmProgress, timeProgress)))

        val overdue = remainingKm <= 0 || !nextDate.isAfter(today)
        val approaching = !overdue && (remainingKm <= kmFirstThreshold || remainingDays <= daysBeforeThreshold)
        val status = when {
            overdue -> MaintenanceStatus.OVERDUE
            approaching -> MaintenanceStatus.APPROACHING
            else -> MaintenanceStatus.UP_TO_DATE
        }

        return MaintenanceSummary(
            latest = latest,
            nextMileage = nextMileage,
            nextDate = nextDate,
            remainingKm = remainingKm,
            remainingDays = remainingDays,
            progress = progress,
            status = status,
        )
    }
}
