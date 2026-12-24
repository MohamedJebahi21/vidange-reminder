package com.vidangereminder.app

import com.vidangereminder.app.domain.ServiceReport
import com.vidangereminder.app.model.*
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceReportTest {
    @Test fun reportIncludesServiceDetailsWithoutPrivateFields() {
        val vehicle = Vehicle(id = "v", name = "Car", brand = "Brand", model = "Model", year = "2024",
            registration = "PRIVATE-PLATE", createdAt = "2025-01-01")
        val record = MaintenanceRecord(id = "r", vehicleId = "v", date = "2025-04-01", mileage = 1000,
            oilType = "5W-30", cost = 1.234, notes = "PRIVATE-NOTE")
        val report = ServiceReport.text(vehicle, AppState(vehicles = listOf(vehicle), records = listOf(record), language = AppLanguage.EN))
        assertTrue(report.contains("5W-30") && report.contains("1.234 TND") && report.contains("Next oil change"))
        assertFalse(report.contains("PRIVATE-PLATE") || report.contains("PRIVATE-NOTE"))
    }
}
