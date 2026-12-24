package com.vidangereminder.app

import com.vidangereminder.app.data.AppRepository
import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.domain.ReminderPlanner
import com.vidangereminder.app.domain.Validation
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId
import kotlin.system.measureTimeMillis

/** Reports host JVM timings without imposing machine-dependent CI thresholds. */
class FleetScaleTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun representativeAndLargeFleets() {
        for (count in listOf(10, 100, 1000)) {
            val vehicles = (0 until count).map { index ->
                Vehicle(id = "v$index", name = "Car $index", brand = "A", model = "B",
                    year = "2024", currentMileage = 10_000, createdAt = "2024-01-01")
            }
            val records = vehicles.flatMap { vehicle ->
                (0 until 10).map { index ->
                    MaintenanceRecord(id = "${vehicle.id}-r$index", vehicleId = vehicle.id,
                        date = LocalDate.of(2024, 1, 1).plusDays(index.toLong()).toString(),
                        mileage = index * 1000, cost = 10.0)
                }
            }
            val state = AppState(vehicles = vehicles, records = records)
            val elapsed = measureTimeMillis {
                Validation.state(state)
                assertEquals(count, MaintenanceCalculator.serviceQueue(state, LocalDate.of(2026, 1, 1)).size)
                assertEquals(count, MaintenanceCalculator.vehicleCosts(state).size)
                assertTrue(ReminderPlanner.planReminders(state, 1767225600000L, ZoneId.of("UTC")).size <= 60)
            }
            val repository = AppRepository(folder.newFolder("fleet-$count"))
            val saveMillis = measureTimeMillis {
                repository.saveState(state)
                repository.saveState(state)
            }
            assertEquals(state, repository.loadState())
            println("Fleet scale: $count vehicles, ${records.size} records, $elapsed ms planning, $saveMillis ms for two saves")
        }
    }
}
