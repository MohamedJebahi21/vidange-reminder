package com.vidangereminder.app

import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.domain.ReminderPlanner
import com.vidangereminder.app.domain.Validation
import com.vidangereminder.app.domain.BackupMerger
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
    fun serviceQueue_ordersByUrgencyAndExcludesElectric() {
        val base = Vehicle(id = "a", name = "A", brand = "A", model = "B", year = "2024",
            createdAt = "2026-01-01", initialMileage = 0, currentMileage = 0, kmInterval = 10000, monthInterval = 12)
        val state = AppState(vehicles = listOf(base, base.copy(id = "b", currentMileage = 11000),
            base.copy(id = "c", fuel = com.vidangereminder.app.model.FuelType.ELECTRIC)))
        assertEquals(listOf("b", "a"), MaintenanceCalculator.serviceQueue(state, LocalDate.of(2026, 2, 1)).map { it.vehicle.id })
    }

    @Test
    fun vehicleCosts_groupsAndSortsRecordedSpending() {
        val a = Vehicle(id = "a", name = "A", brand = "A", model = "B", year = "2024")
        val b = a.copy(id = "b")
        val records = listOf(
            MaintenanceRecord(id = "1", vehicleId = "a", date = "2026-01-01", mileage = 10, cost = 10.0),
            MaintenanceRecord(id = "2", vehicleId = "b", date = "2026-01-02", mileage = 20, cost = 30.0),
            MaintenanceRecord(id = "3", vehicleId = "b", date = "2026-01-03", mileage = 30, cost = null)
        )
        val costs = MaintenanceCalculator.vehicleCosts(AppState(vehicles = listOf(a, b), records = records))
        assertEquals(listOf("b", "a"), costs.map { it.vehicle.id })
        assertEquals(2, costs.first().services)
        assertEquals(30.0, costs.first().total, 0.001)
    }

    @Test
    fun planner_respectsVehiclePreferencesAndWeeklyPrompts() {
        val vehicle = Vehicle(id = "v", name = "Car", brand = "A", model = "B", year = "2024", createdAt = "2026-01-01")
        val state = AppState(vehicles = listOf(vehicle),
            reminders = com.vidangereminder.app.model.ReminderSettings(mileagePrompts = true))
        val now = java.time.Instant.parse("2026-01-05T08:00:00Z").toEpochMilli()
        val plans = ReminderPlanner.planReminders(state, now, ZoneId.of("UTC"))
        assertEquals(1, plans.count { it.kind == ReminderKind.MILEAGE_CHECK })
        assertTrue(ReminderPlanner.planReminders(state.copy(disabledReminderVehicleIds = setOf("v")), now, ZoneId.of("UTC")).isEmpty())
    }

    @Test
    fun monthlyCosts_includesEmptyMonths() {
        val record = MaintenanceRecord(id = "r", vehicleId = "v", date = "2026-01-05", mileage = 100, cost = 12.5)
        val months = MaintenanceCalculator.monthlyCosts(listOf(record), LocalDate.of(2026, 1, 8))
        assertEquals(6, months.size)
        assertEquals(12.5, months.last().amount, 0.001)
        assertEquals(0.0, months.first().amount, 0.001)
    }

    @Test
    fun decimal_acceptsLocalSeparatorsAndRejectsInvalidValues() {
        assertEquals(12.5, Validation.decimal("12,5")!!, 0.001)
        assertEquals(12.5, Validation.decimal("١٢٫٥")!!, 0.001)
        assertEquals(null, Validation.decimal("12x"))
    }

    @Test
    fun backupPreview_countsDifferentVersions() {
        val a = Vehicle(id = "a", name = "Local", brand = "A", model = "B", year = "2024")
        val b = a.copy(id = "b")
        val record = MaintenanceRecord(id = "r", vehicleId = "a", mileage = 100)
        val local = AppState(vehicles = listOf(a, b), records = listOf(record))
        val incoming = local.copy(vehicles = listOf(a.copy(name = "Imported"), b, a.copy(id = "c")))
        val preview = BackupMerger.preview(local, incoming)
        assertEquals(1, preview.newVehicles)
        assertEquals(0, preview.newRecords)
        assertEquals(3, preview.retained)
        assertEquals(1, preview.differing)
    }

    @Test
    fun backupMerge_keepsLocalVersionsAndAddsNewVehicles() {
        val vehicle = Vehicle(id = "v1", name = "Local", brand = "A", model = "B", year = "2024")
        val local = AppState(vehicles = listOf(vehicle))
        val imported = AppState(vehicles = listOf(vehicle.copy(name = "Imported"), vehicle.copy(id = "v2")))
        val merged = BackupMerger.merge(local, imported)
        assertEquals(listOf("Local", "Local"), merged.vehicles.map { it.name })
        assertEquals(listOf("v1", "v2"), merged.vehicles.map { it.id })
    }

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

    @Test fun plannerReservesNextReminderForEachVehicleWhenCapped() {
        val vehicles = (1..30).map { Vehicle(id = "v$it", name = "Car $it", brand = "A", model = "B",
            year = "2024", createdAt = "2026-01-01") }
        val now = java.time.Instant.parse("2026-01-05T08:00:00Z").toEpochMilli()
        val plans = ReminderPlanner.planReminders(AppState(vehicles = vehicles), now, ZoneId.of("UTC"))
        assertEquals(60, plans.size)
        assertEquals(30, plans.map { it.vehicleId }.distinct().size)
    }
}
