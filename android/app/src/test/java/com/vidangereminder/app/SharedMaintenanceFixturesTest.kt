package com.vidangereminder.app

import com.vidangereminder.app.domain.MaintenanceCalculator
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.Vehicle
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SharedMaintenanceFixturesTest {
    @Test fun sharedBackupRoundTrips() {
        val json = requireNotNull(javaClass.getResourceAsStream("/shared-backup.json")).bufferedReader().use { it.readText() }
        val repository = com.vidangereminder.app.data.AppRepository(java.io.File("."))
        val state = repository.decode(json)
        assertEquals(1.234, state.records.single().cost!!, 0.0001)
        assertEquals(state, repository.decode(repository.encode(state)))
    }

    @Test fun maintenanceCasesMatchSharedExpectations() {
        val json = requireNotNull(javaClass.getResourceAsStream("/maintenance-cases.json")).bufferedReader().use { it.readText() }
        val cases = JSONArray(json)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val vehicle = Vehicle(id = "v", name = "Car", brand = "A", model = "B", year = "2025",
                createdAt = case.getString("created"), currentMileage = case.getInt("current"),
                monthInterval = case.getInt("months"), kmInterval = case.getInt("interval"))
            val rows = case.getJSONArray("records")
            val records = (0 until rows.length()).map { i ->
                val row = rows.getJSONObject(i)
                MaintenanceRecord(id = row.getString("id"), vehicleId = "v", date = row.getString("date"), mileage = row.getInt("mileage"))
            }
            val summary = MaintenanceCalculator.getSummary(vehicle, records, LocalDate.parse(case.getString("today")))
            val name = case.getString("name")
            assertEquals(name, case.getString("nextDate"), summary.nextDate.toString())
            assertEquals(name, case.getInt("nextMileage"), summary.nextMileage)
            assertEquals(name, case.getString("status"), summary.status.name)
        }
    }
}
