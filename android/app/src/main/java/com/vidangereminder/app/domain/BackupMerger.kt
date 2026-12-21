package com.vidangereminder.app.domain

import com.vidangereminder.app.model.AppState

/** Merge by stable ID, preserving the device version when an ID already exists. */
object BackupMerger {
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
