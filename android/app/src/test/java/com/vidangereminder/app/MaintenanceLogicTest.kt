package com.vidangereminder.app

import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.domain.ReminderPlanner
import com.vidangereminder.app.domain.Validation
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.MaintenanceStatus
import com.vidangereminder.app.model.ReminderKind
import com.vidangereminder.app.model.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MaintenanceLogicTest {

    @Test
    fun addCalendarMonths_clampsMonthEnd() {
        val jan31 = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), MaintenanceCalculator.addCalendarMonths(jan31, 1))
        val leapJan31 = LocalDate.of(2028, 1, 31)
        assertEquals(LocalDate.of(2028, 2, 29), MaintenanceCalculator.addCalendarMonths(leapJan31, 1))
    }

    @Test
    fun summary_detectsApproachingAndOverdue() {
        val vehicle = Vehicle(
            id = "v1",
            name = "Clio",
            brand = "Renault",
            model = "Clio 5",
            year = "2023",
            initialMileage = 10000,
            currentMileage = 19200,
            kmInterval = 10000,
            monthInterval = 12,
            createdAt = "2026-01-01",
        )
        val approaching = MaintenanceCalculator.getSummary(vehicle, emptyList(), LocalDate.of(2026, 6, 1))
        assertEquals(MaintenanceStatus.APPROACHING, approaching.status)
        assertEquals(800, approaching.remainingKm)

        val overdue = MaintenanceCalculator.getSummary(vehicle.copy(currentMileage = 20100), emptyList(), LocalDate.of(2026, 6, 1))
        assertEquals(MaintenanceStatus.OVERDUE, overdue.status)
    }

    @Test
    fun planner_generatesStableIdsAndRespectsThresholds() {
        val v = Vehicle(
            id = "v1",
            name = "208",
            brand = "Peugeot",
            model = "208",
            year = "2022",
            initialMileage = 5000,
            currentMileage = 14600,
            kmInterval = 10000,
            monthInterval = 6,
            createdAt = "2026-12-01",
        )
        val rec = MaintenanceRecord(id = "r1", vehicleId = "v1", date = "2026-12-01", mileage = 5000)
        val state = AppState(vehicles = listOf(v), records = listOf(rec), language = AppLanguage.FR)
        val plans = ReminderPlanner.planReminders(state, nowMillis = 1_800_000_000_000L, zone = ZoneId.of("UTC"))
        assertTrue(plans.any { it.kind == ReminderKind.KM_FIRST })
        assertTrue(plans.any { it.kind == ReminderKind.KM_SECOND })
        assertTrue(plans.any { it.kind == ReminderKind.DATE_DUE })
    }

    @Test
    fun planner_skipsDeliveredKeysAndElectricVehicles() {
        val petrol = Vehicle(id = "p", name = "Petrol", brand = "A", model = "B", year = "2024", initialMileage = 0, currentMileage = 9500, createdAt = "2026-01-01")
        val electric = petrol.copy(id = "e", name = "Electric", fuel = com.vidangereminder.app.model.FuelType.ELECTRIC)
        val state = AppState(vehicles = listOf(petrol, electric))
        val plans = ReminderPlanner.planReminders(state, nowMillis = 1_800_000_000_000L, zone = ZoneId.of("UTC"))
        assertTrue(plans.isNotEmpty())
        val delivered = plans.first().key
        val remaining = ReminderPlanner.planReminders(state, nowMillis = 1_800_000_000_000L, zone = ZoneId.of("UTC"), deliveredKeys = setOf(delivered))
        assertFalse(remaining.any { it.key == delivered })
        assertFalse(plans.any { it.vehicleId == "e" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun validation_rejectsMileageRollbackWithoutCorrection() {
        val vehicle = Vehicle(id = "v", name = "Car", brand = "A", model = "B", year = "2024", currentMileage = 1000)
        Validation.vehicle(vehicle.copy(currentMileage = 900), vehicle)
    }
}
