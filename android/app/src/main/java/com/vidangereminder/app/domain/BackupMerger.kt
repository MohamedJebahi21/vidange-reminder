package com.vidangereminder.app.domain

import com.vidangereminder.app.model.AppState

/** Merge by stable ID, preserving the device version when an ID already exists. */
object BackupMerger {
    data class Preview(val newVehicles: Int, val newRecords: Int, val retained: Int, val differing: Int)

    fun preview(local: AppState, imported: AppState): Preview {
        Validation.state(imported)
        val vehicles = local.vehicles.associateBy { it.id }
        val records = local.records.associateBy { it.id }
        val retainedVehicles = imported.vehicles.filter { it.id in vehicles }
        val retainedRecords = imported.records.filter { it.id in records }
        return Preview(
            imported.vehicles.size - retainedVehicles.size,
            imported.records.size - retainedRecords.size,
            retainedVehicles.size + retainedRecords.size,
            retainedVehicles.count { vehicles[it.id] != it } + retainedRecords.count { records[it.id] != it },
        )
    }

    fun merge(local: AppState, imported: AppState): AppState {
        Validation.state(imported)
        val vehicleIds = local.vehicles.mapTo(mutableSetOf()) { it.id }
        val recordIds = local.records.mapTo(mutableSetOf()) { it.id }
        val merged = local.copy(
            vehicles = local.vehicles + imported.vehicles.filter { vehicleIds.add(it.id) },
            records = local.records + imported.records.filter { recordIds.add(it.id) },
            onboardingDone = local.onboardingDone || imported.vehicles.isNotEmpty(),
        )
        Validation.state(merged)
        return merged
    }
}
