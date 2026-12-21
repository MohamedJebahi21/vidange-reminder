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
