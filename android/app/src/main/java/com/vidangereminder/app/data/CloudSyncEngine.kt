package com.vidangereminder.app.data

import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.FuelType
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.ReminderSettings
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.model.Vehicle
import org.json.JSONObject

data class CloudPreview(val vehicles: Int, val records: Int, val hasSettings: Boolean, internal val rows: Map<String, Map<String, JSONObject>>)
data class SyncResult(val state: AppState, val conflictCount: Int, val synchronizedCount: Int)

class CloudSyncEngine(private val api: SupabaseDataApi, private val journal: SyncJournal) {
    suspend fun preview(token: String): CloudPreview {
        val rows = api.snapshot(token)
        return CloudPreview(rows["vehicles"].orEmpty().values.count { it.isLive() },
            rows["maintenance_records"].orEmpty().values.count { it.isLive() }, rows["app_settings"].orEmpty().isNotEmpty(), rows)
    }
    fun acceptCloud(userId: String, preview: CloudPreview): SyncResult {
        validateOwnership(userId, preview.rows)
        val state = stateFrom(preview.rows, AppState())
        com.vidangereminder.app.domain.Validation.state(state)
        journal.resetToRemote(userId)
        journal.rememberAll(userId, buildMap {
            preview.rows.forEach { (entity, rows) -> rows.forEach { (id, row) -> put("$entity:$id", row.optLong("revision")) } }
        })
        journal.rememberLocalSnapshot(userId, state)
        return SyncResult(state, 0, 0)
    }
    suspend fun mergeLocal(userId: String, token: String, local: AppState, preview: CloudPreview): SyncResult {
        journal.importLocal(userId, local, preview.rows)
        return synchronize(userId, token, local)
    }
    suspend fun synchronize(userId: String, token: String, local: AppState): SyncResult {
        if (!journal.isInitialized(userId)) throw IllegalStateException("Choose how to combine this device and cloud data first")
        var remote = api.snapshot(token)
        var synced = 0
        validateOwnership(userId, remote)
        journal.pending(userId).sortedWith(compareBy<SyncMutation> {
            if (it.deleted) { if (it.entity == "maintenance_records") 0 else 1 }
            else if (it.entity == "vehicles") 2 else if (it.entity == "maintenance_records") 3 else 4
        }.thenBy { it.id }).forEach { original ->
            val mutation = journal.pending(userId).firstOrNull { it.entity == original.entity && it.id == original.id } ?: return@forEach
            if (journal.conflicts(userId).any { it.entity == mutation.entity && it.id == mutation.id }) return@forEach
            if (mutation.entity == "maintenance_records" && !mutation.deleted) {
                val parentId = mutation.row.optString("vehicle_id")
                val parent = remote["vehicles"]?.get(parentId)
                if (parent == null || !parent.isLive()) {
                    local.vehicles.firstOrNull { it.id == parentId }?.let { v ->
                        journal.addConflict(userId, SyncConflict("vehicles", parentId, SyncJournal.vehicleRow(v, userId), parent ?: JSONObject(), parent?.optLong("revision") ?: 0))
                    }
                    return@forEach
                }
            }
            val remoteRow = remote[mutation.entity]?.get(mutation.id)
            val remoteRevision = remoteRow?.optLong("revision")?.takeIf { it > 0 }
            if (!SyncConflictPolicy.canApply(mutation.baseRevision, remoteRevision)) {
                if (remoteRow != null && SyncJournal.sameData(mutation.entity, mutation.row, remoteRow)) {
                    journal.acknowledge(userId, mutation, remoteRevision ?: 1)
                    synced++
                } else journal.addConflict(userId, SyncConflict(mutation.entity, mutation.id, mutation.row, remoteRow ?: JSONObject(), remoteRevision ?: 0))
                return@forEach
            }
            if (mutation.deleted && remoteRow == null) { journal.acknowledge(userId, mutation, 0); return@forEach }
            val returned = if (remoteRow == null) api.insertIfMissing(mutation, token) else api.updateAtRevision(mutation, token)
            val actual = returned ?: api.fetchOne(mutation.entity, mutation.id, token)
            if (actual == null) {
                if (mutation.deleted) { journal.acknowledge(userId, mutation, 0); synced++ }
                else journal.addConflict(userId, SyncConflict(mutation.entity, mutation.id, mutation.row, JSONObject(), 0))
            } else if (returned == null && !SyncJournal.sameData(mutation.entity, mutation.row, actual)) {
                journal.addConflict(userId, SyncConflict(mutation.entity, mutation.id, mutation.row, actual, actual.optLong("revision")))
            } else {
                journal.acknowledge(userId, mutation, actual.optLong("revision", 1))
                remote = withRow(remote, mutation.entity, mutation.id, actual)
                synced++
            }
        }
        remote = api.snapshot(token)
        validateOwnership(userId, remote)
        // A deleted parent can hide unchanged local history. Preserve those versions
        // alongside the parent conflict until the user accepts deletion or restores them.
        journal.conflicts(userId).filter { it.entity == "vehicles" && it.local.isLive() && (it.remote.length() == 0 || !it.remote.isLive()) }.forEach { parent ->
            local.records.filter { it.vehicleId == parent.id }.forEach { record ->
                if (journal.conflicts(userId).none { it.entity == "maintenance_records" && it.id == record.id }) {
                    val row = remote["maintenance_records"]?.get(record.id) ?: JSONObject()
                    journal.addConflict(userId, SyncConflict("maintenance_records", record.id, SyncJournal.recordRow(record, userId), row, row.optLong("revision")))
                }
            }
        }
        val pendingKeys = journal.pending(userId).map { "${it.entity}:${it.id}" }.toSet()
        val conflictKeys = journal.conflicts(userId).map { "${it.entity}:${it.id}" }.toSet()
        journal.rememberAll(userId, buildMap {
            remote.forEach { (entity, rows) -> rows.forEach { (id, row) ->
                val key = "$entity:$id"
                if (row.optLong("revision") > 0 && key !in pendingKeys && key !in conflictKeys) put(key, row.optLong("revision"))
            } }
        })
        return SyncResult(overlayLocalPending(stateFrom(remote, local), userId), journal.conflicts(userId).size, synced)
    }
    suspend fun chooseLocal(userId: String, token: String, conflict: SyncConflict, local: AppState): SyncResult {
        if (conflict.entity == "maintenance_records") {
            val parent = journal.conflicts(userId).firstOrNull { it.entity == "vehicles" && it.id == conflict.local.optString("vehicle_id") }
            require(parent == null) { "Resolve the vehicle conflict before choosing its history" }
        }
        journal.resolveUsingLocal(userId, conflict)
        return synchronize(userId, token, local)
    }
    suspend fun chooseRemote(userId: String, token: String, conflict: SyncConflict, local: AppState): SyncResult {
        if (conflict.entity == "vehicles" && (conflict.remote.length() == 0 || !conflict.remote.isLive())) journal.acceptVehicleDeletion(userId, conflict.id)
        journal.resolveUsingRemote(userId, conflict)
        return synchronize(userId, token, local)
    }

    private fun overlayLocalPending(state: AppState, userId: String): AppState {
        var result = state
        val overlay = journal.pending(userId).toMutableList()
        journal.conflicts(userId).forEach { c -> overlay += SyncMutation(c.entity, c.id, !c.local.isLive(), c.local, c.remoteRevision) }
        overlay.forEach { mutation ->
            when (mutation.entity) {
                "vehicles" -> vehicleFrom(mutation.row)?.let { v -> result = result.copy(vehicles = if (mutation.deleted) result.vehicles.filterNot { it.id == v.id } else result.vehicles.filterNot { it.id == v.id } + v) }
                "maintenance_records" -> recordFrom(mutation.row)?.let { r -> result = result.copy(records = if (mutation.deleted) result.records.filterNot { it.id == r.id } else result.records.filterNot { it.id == r.id } + r) }
                "app_settings" -> result = applySettings(result, mutation.row.optJSONObject("settings"))
            }
        }
        return result.copy(records = result.records.filter { r -> result.vehicles.any { it.id == r.vehicleId } })
    }
    private fun stateFrom(rows: Map<String, Map<String, JSONObject>>, fallback: AppState): AppState {
        val vehicles = rows["vehicles"].orEmpty().values.filter { it.isLive() }.mapNotNull(::vehicleFrom)
        val records = rows["maintenance_records"].orEmpty().values.filter { it.isLive() }.mapNotNull(::recordFrom).filter { r -> vehicles.any { it.id == r.vehicleId } }
        val base = fallback.copy(vehicles = vehicles, records = records)
        return applySettings(base, rows["app_settings"].orEmpty().values.firstOrNull { it.isLive() }?.optJSONObject("settings"))
    }
    private fun applySettings(fallback: AppState, settings: JSONObject?): AppState {
        if (settings == null) return fallback
        val lang = AppLanguage.entries.firstOrNull { it.code == settings.optString("language") } ?: fallback.language
        val theme = runCatching { ThemeMode.valueOf(settings.optString("theme", fallback.theme.name.lowercase()).uppercase()) }.getOrDefault(fallback.theme)
        return fallback.copy(
            selectedVehicleId = settings.optString("selectedVehicleId").takeIf { it.isNotBlank() && it != "null" },
            reminders = fallback.reminders.copy(kmFirst = settings.optInt("kmFirst", fallback.reminders.kmFirst), kmSecond = settings.optInt("kmSecond", fallback.reminders.kmSecond), daysBefore = settings.optInt("daysBefore", fallback.reminders.daysBefore), localEnabled = settings.optBoolean("localEnabled", fallback.reminders.localEnabled),
                mileagePrompts = settings.optBoolean("mileagePrompts", fallback.reminders.mileagePrompts)),
            disabledReminderVehicleIds = settings.optJSONArray("disabledReminderVehicleIds")?.let { ids ->
                (0 until ids.length()).map { ids.optString(it) }.filter { id -> fallback.vehicles.any { it.id == id } }.toSet()
            } ?: fallback.disabledReminderVehicleIds,
            theme = theme, language = lang, currency = settings.optString("currency", fallback.currency),
            onboardingDone = settings.optBoolean("onboardingDone", fallback.onboardingDone),
        )
    }
    private fun vehicleFrom(j: JSONObject): Vehicle? = runCatching {
        Vehicle(id = j.getString("id"), name = j.optString("name"), brand = j.optString("brand"), model = j.optString("model"), year = j.optString("year"),
            fuel = FuelType.entries.firstOrNull { it.label == j.optString("fuel") } ?: FuelType.PETROL,
            initialMileage = j.optInt("initial_mileage"), currentMileage = j.optInt("current_mileage"), registration = j.optString("registration"),
            kmInterval = j.optInt("km_interval", 10000), monthInterval = j.optInt("month_interval", 6), oilType = j.optString("oil_type"),
            createdAt = j.optString("created_at").take(10).ifBlank { "1970-01-01" })
    }.getOrNull()
    private fun recordFrom(j: JSONObject): MaintenanceRecord? = runCatching {
        MaintenanceRecord(id = j.getString("id"), vehicleId = j.getString("vehicle_id"), date = j.optString("date"), mileage = j.optInt("mileage"),
            oilBrand = j.optString("oil_brand"), oilType = j.optString("oil_type"), viscosity = j.optString("viscosity"),
            filterReplaced = j.optBoolean("filter_replaced", true), cost = if (j.isNull("cost")) null else j.optDouble("cost"), garage = j.optString("garage"), notes = j.optString("notes"))
    }.getOrNull()
    private fun JSONObject.isLive() = isNull("deleted_at") || optString("deleted_at").isBlank() || optString("deleted_at") == "null"
    private fun validateOwnership(userId: String, rows: Map<String, Map<String, JSONObject>>) {
        rows.values.forEach { table -> table.values.forEach { row ->
            require(row.optString("user_id").equals(userId, ignoreCase = true) && row.optLong("revision") > 0) { "Cloud ownership or schema is invalid. Apply the SQL migration." }
        } }
    }
    private fun withRow(rows: Map<String, Map<String, JSONObject>>, entity: String, id: String, row: JSONObject) = rows + (entity to (rows[entity].orEmpty() + (id to row)))
}
