package com.vidangereminder.app

import com.vidangereminder.app.data.AppRepository
import com.vidangereminder.app.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalStorageTest {
    @Test fun encryptedFilesReadLegacyAndRejectTampering() {
        val key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val codec = com.vidangereminder.app.data.AesFileCodec { key }
        val original = "{\"vehicles\":[]}"
        val encrypted = codec.encode(original)
        org.junit.Assert.assertFalse(encrypted.contains("vehicles"))
        org.junit.Assert.assertEquals(original, codec.decode(encrypted))
        org.junit.Assert.assertEquals(original, codec.decode(original))
        val bytes = java.util.Base64.getDecoder().decode(encrypted.removePrefix("VR1:"))
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        org.junit.Assert.assertTrue(runCatching { codec.decode("VR1:" + java.util.Base64.getEncoder().encodeToString(bytes)) }.isFailure)
    }
    @get:Rule val folder = TemporaryFolder()

    private fun sample(): AppState {
        val first = Vehicle(id = "v1", name = "Nissan", brand = "Nissan", model = "Micra", year = "2020", currentMileage = 12000)
        val second = Vehicle(id = "v2", name = "Peugeot", brand = "Peugeot", model = "208", year = "2022", currentMileage = 8000, kmInterval = 15000)
        return AppState(
            vehicles = listOf(first, second),
            records = listOf(
                MaintenanceRecord(id = "r1", vehicleId = "v1", date = "2020-01-01", mileage = 10000, notes = "Filter"),
                MaintenanceRecord(id = "r2", vehicleId = "v2", date = "2021-01-01", mileage = 7000, cost = 42.5)
            ),
            selectedVehicleId = "v2", onboardingDone = true, language = AppLanguage.AR
        )
    }

    @Test fun multipleVehiclesAndHistorySurviveReopening() {
        val state = sample()
        AppRepository(folder.root).saveState(state)
        assertEquals(state, AppRepository(folder.root).loadState())
    }

    @Test fun damagedPrimaryRecoversPreviousSnapshot() {
        val repository = AppRepository(folder.root)
        val state = sample()
        repository.saveState(state)
        repository.saveState(state.copy(selectedVehicleId = "v1"))
        folder.root.resolve("vidange_state_v1.json").writeText("damaged")
        val reopened = AppRepository(folder.root)
        assertEquals(state, reopened.loadState())
        assertTrue(reopened.recoveredFromBackup)
    }

    @Test fun unreadableDataCannotBeOverwritten() {
        val file = folder.root.resolve("vidange_state_v1.json")
        file.writeText("unreadable")
        val repository = AppRepository(folder.root)
        repository.loadState()
        assertTrue(repository.storageUnavailable)
        assertTrue(runCatching { repository.saveState(sample()) }.isFailure)
        assertEquals("unreadable", file.readText())
    }

    @Test fun recoveryPreservesDamagedFilesAndValidatesImport() {
        val file = folder.root.resolve("vidange_state_v1.json")
        file.writeText("broken")
        val repository = AppRepository(folder.root)
        repository.loadState()
        assertTrue(runCatching { repository.recoverFromBackup("invalid") }.isFailure)
        val backup = repository.encode(sample())
        assertEquals(sample(), repository.recoverFromBackup(backup))
        assertEquals(sample(), AppRepository(folder.root).loadState())
        assertTrue(folder.root.listFiles()!!.any { it.name.startsWith("recovery_preserved_") && it.readText() == "broken" })
    }

    @Test fun reminderPreferencesAreIncludedInCloudRows() {
        val state = sample().copy(reminders = ReminderSettings(mileagePrompts = true),
            disabledReminderVehicleIds = setOf("v2"))
        val settings = com.vidangereminder.app.data.SyncJournal.buildLocalRows(state, "user")
            .first { it.first == "app_settings" }.third.first.getJSONObject("settings")
        assertTrue(settings.getBoolean("mileagePrompts"))
        assertEquals("v2", settings.getJSONArray("disabledReminderVehicleIds").getString(0))
    }
}
