package com.vidangereminder.app.data

import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.Vehicle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SyncMutation(val entity: String, val id: String, val deleted: Boolean, val row: JSONObject, val baseRevision: Long?, val operationId: String = java.util.UUID.randomUUID().toString())
data class SyncConflict(val entity: String, val id: String, val local: JSONObject, val remote: JSONObject, val remoteRevision: Long)

/** Durable per-account journal. Guest data is never uploaded until import is explicitly chosen. */
class SyncJournal(directory: File, private val codec: LocalFileCodec = PlainFileCodec) {
    private val file = File(directory, "supabase_sync_v1.json")
    private val lock = Any()
    private var batchDepth = 0
    var recoveryError: String? = null; private set
    private var root = readRoot()

    fun isInitialized(userId: String): Boolean = synchronized(lock) { scope(userId).optBoolean("initialized", false) }
    fun markInitialized(userId: String) = synchronized(lock) { scope(userId).put("initialized", true); persist() }
    fun pending(userId: String): List<SyncMutation> = synchronized(lock) {
        val entries = scope(userId).optJSONObject("pending") ?: return@synchronized emptyList()
        entries.keys().asSequence().mapNotNull { key -> entries.optJSONObject(key)?.let(::decodeMutation) }.toList()
    }
    fun conflicts(userId: String): List<SyncConflict> = synchronized(lock) {
        val entries = scope(userId).optJSONObject("conflicts") ?: return@synchronized emptyList()
        entries.keys().asSequence().mapNotNull { key -> entries.optJSONObject(key)?.let(::decodeConflict) }.toList()
    }
    fun knownRevision(userId: String, entity: String, id: String): Long? = synchronized(lock) {
        scope(userId).optJSONObject("known")?.optLong(key(entity, id))?.takeIf { it > 0 }
    }
    fun recordStateChanges(userId: String, before: AppState, after: AppState) = batch {
        if (!scope(userId).optBoolean("initialized", false)) return@batch
        val oldRows = buildLocalRows(before, userId).associateBy { key(it.first, it.second) }
        val newRows = buildLocalRows(after, userId).associateBy { key(it.first, it.second) }
        (oldRows.keys + newRows.keys).forEach { k ->
            val old = oldRows[k]
            val current = newRows[k]
            val entity = current?.first ?: old!!.first
            val id = current?.second ?: old!!.second
            val oldPayload = old?.third?.first
            val newPayload = current?.third?.first
            val deleted = current == null
            if (deleted || oldPayload == null || newPayload == null || !sameData(entity, oldPayload, newPayload)) {
                val row = newPayload ?: oldPayload ?: JSONObject()
                enqueue(userId, entity, id, row, deleted)
            }
        }
        rememberLocalSnapshot(userId, after)
    }
    fun recoverUnqueuedChanges(userId: String, state: AppState) = batch {
        val saved = scope(userId).optJSONArray("lastLocalRows") ?: return@batch
        val old = (0 until saved.length()).map { saved.getJSONObject(it) }.associateBy { it.getString("key") }
        val current = buildLocalRows(state, userId).associateBy { key(it.first, it.second) }
        (old.keys + current.keys).forEach { k ->
            val previous = old[k]
            val next = current[k]
            val entity = next?.first ?: previous!!.getString("entity")
            val id = next?.second ?: previous!!.getString("id")
            val previousRow = previous?.getJSONObject("row")
            val nextRow = next?.third?.first
            if (next == null || previousRow == null || !sameData(entity, previousRow, nextRow!!)) {
                enqueue(userId, entity, id, nextRow ?: previousRow!!, next == null)
            }
        }
        rememberLocalSnapshot(userId, state)
    }
    fun lastSyncMillis(userId: String): Long? = synchronized(lock) { scope(userId).optLong("lastSyncMillis").takeIf { it > 0 } }
    fun rememberLocalSnapshot(userId: String, state: AppState, syncCompleted: Boolean = false) = synchronized(lock) {
        if (syncCompleted) scope(userId).put("lastSyncMillis", System.currentTimeMillis())
        scope(userId).put("lastLocalRows", JSONArray().apply {
            buildLocalRows(state, userId).forEach { (entity, id, data) -> put(JSONObject().put("key", key(entity, id)).put("entity", entity).put("id", id).put("row", data.first)) }
        })
        persist()
    }
    fun enqueue(userId: String, entity: String, id: String, row: JSONObject, deleted: Boolean) = synchronized(lock) {
        val s = scope(userId)
        val pending = s.optJSONObject("pending") ?: JSONObject().also { s.put("pending", it) }
        val k = key(entity, id)
        val previous = pending.optJSONObject(k)
        val base = if (previous != null && !previous.isNull("baseRevision")) previous.optLong("baseRevision") else knownRevisionLocked(s, entity, id)
        val payload = JSONObject(row.toString()).put("deleted_at", if (deleted) java.time.Instant.now().toString() else JSONObject.NULL)
        pending.put(k, encodeMutation(SyncMutation(entity, id, deleted, payload, base)))
        s.optJSONObject("conflicts")?.optJSONObject(k)?.put("local", payload)
        persist()
    }
    fun acknowledge(userId: String, mutation: SyncMutation, revision: Long) = synchronized(lock) {
        val s = scope(userId)
        val k = key(mutation.entity, mutation.id)
        val pending = s.optJSONObject("pending")
        val latest = pending?.optJSONObject(k)?.let(::decodeMutation)
        if (latest?.operationId == mutation.operationId) pending.remove(k)
        else if (latest != null) pending.put(k, encodeMutation(latest.copy(baseRevision = revision)))
        s.optJSONObject("conflicts")?.remove(key(mutation.entity, mutation.id))
        (s.optJSONObject("known") ?: JSONObject().also { s.put("known", it) }).put(key(mutation.entity, mutation.id), revision)
        persist()
    }
    fun remember(userId: String, entity: String, id: String, revision: Long) = synchronized(lock) {
        (scope(userId).optJSONObject("known") ?: JSONObject().also { scope(userId).put("known", it) }).put(key(entity, id), revision)
        persist()
    }

    /** Persist a complete revision update once, even for large cloud snapshots. */
    fun rememberAll(userId: String, revisions: Map<String, Long>) = synchronized(lock) {
        val known = scope(userId).optJSONObject("known") ?: JSONObject().also { scope(userId).put("known", it) }
        var changed = false
        revisions.forEach { (key, revision) ->
            if (known.optLong(key, -1) != revision) { known.put(key, revision); changed = true }
        }
        if (changed) persist()
    }
    fun addConflict(userId: String, conflict: SyncConflict) = synchronized(lock) {
        val s = scope(userId)
        (s.optJSONObject("conflicts") ?: JSONObject().also { s.put("conflicts", it) })
            .put(key(conflict.entity, conflict.id), encodeConflict(conflict))
        persist()
    }
    fun resolveUsingLocal(userId: String, conflict: SyncConflict) = synchronized(lock) {
        val s = scope(userId)
        val pending = s.optJSONObject("pending") ?: JSONObject().also { s.put("pending", it) }
        archiveConflict(s, conflict, "local")
        pending.put(key(conflict.entity, conflict.id), encodeMutation(SyncMutation(conflict.entity, conflict.id, !conflict.local.isNull("deleted_at"), JSONObject(conflict.local.toString()), conflict.remoteRevision.takeIf { it > 0 })))
        s.optJSONObject("conflicts")?.remove(key(conflict.entity, conflict.id))
        persist()
    }
    fun resolveUsingRemote(userId: String, conflict: SyncConflict) = synchronized(lock) {
        val s = scope(userId)
        archiveConflict(s, conflict, "remote")
        s.optJSONObject("pending")?.remove(key(conflict.entity, conflict.id))
        s.optJSONObject("conflicts")?.remove(key(conflict.entity, conflict.id))
        (s.optJSONObject("known") ?: JSONObject().also { s.put("known", it) }).put(key(conflict.entity, conflict.id), conflict.remoteRevision)
        persist()
    }

    /** Starts the explicit guest-to-account merge. Same-ID differences become conflicts. */
    fun importLocal(userId: String, local: AppState, remoteRows: Map<String, Map<String, JSONObject>>) = batch {
        val s = scope(userId)
        s.put("initialized", true)
        val known = s.optJSONObject("known") ?: JSONObject().also { s.put("known", it) }
        val pending = s.optJSONObject("pending") ?: JSONObject().also { s.put("pending", it) }
        val conflicts = s.optJSONObject("conflicts") ?: JSONObject().also { s.put("conflicts", it) }
        buildLocalRows(local, userId).forEach { (entity, id, payload) ->
            val (row, deleted) = payload
            val remote = remoteRows[entity]?.get(id)
            val remoteRevision = remote?.optLong("revision") ?: 0L
            val k = key(entity, id)
            if (remote == null) pending.put(k, encodeMutation(SyncMutation(entity, id, deleted, row, null)))
            else if (!sameData(entity, row, remote)) conflicts.put(k, encodeConflict(SyncConflict(entity, id, row, remote, remoteRevision)))
            else known.put(k, remoteRevision)
        }
        rememberLocalSnapshot(userId, local)
    }
    fun resetToRemote(userId: String) = synchronized(lock) {
        scope(userId).put("initialized", true).put("pending", JSONObject()).put("conflicts", JSONObject())
        persist()
    }

    fun removeAccount(userId: String) = batch {
        root.optJSONObject("scopes")?.remove(userId)
        // The previous backup also contains the removed account.
        persist()
    }.also {
        val backup = File(file.path + ".bak")
        if (backup.exists()) check(backup.delete()) { "Could not remove the cloud queue backup" }
    }
    fun acceptVehicleDeletion(userId: String, vehicleId: String) = synchronized(lock) {
        val s = scope(userId)
        pending(userId).filter { it.entity == "maintenance_records" && it.row.optString("vehicle_id") == vehicleId }.forEach { m ->
            archiveConflict(s, SyncConflict(m.entity, m.id, m.row, JSONObject(), m.baseRevision ?: 0), "remote-parent-deletion")
            s.optJSONObject("pending")?.remove(key(m.entity, m.id))
        }
        conflicts(userId).filter { it.entity == "maintenance_records" && it.local.optString("vehicle_id") == vehicleId }.forEach { c ->
            archiveConflict(s, c, "remote-parent-deletion")
            s.optJSONObject("conflicts")?.remove(key(c.entity, c.id))
        }
        persist()
    }

    private fun knownRevisionLocked(s: JSONObject, entity: String, id: String): Long? = s.optJSONObject("known")?.optLong(key(entity, id))?.takeIf { it > 0 }
    private fun archiveConflict(s: JSONObject, conflict: SyncConflict, choice: String) {
        val archive = s.optJSONArray("resolvedConflicts") ?: JSONArray().also { s.put("resolvedConflicts", it) }
        archive.put(encodeConflict(conflict).put("choice", choice).put("resolvedAt", java.time.Instant.now().toString()))
    }
    private fun scope(userId: String): JSONObject {
        val scopes = root.optJSONObject("scopes") ?: JSONObject().also { root.put("scopes", it) }
        return scopes.optJSONObject(userId) ?: JSONObject().also { scopes.put(userId, it) }
    }
    private fun persist() {
        if (batchDepth > 0) return
        check(recoveryError == null) { recoveryError ?: "Unreadable cloud queue" }
        AtomicStore(file, codec).write(root.toString())
    }

    private fun <T> batch(action: () -> T): T = synchronized(lock) {
        val previous = root.toString()
        batchDepth++
        try {
            val result = action()
            batchDepth--
            try { if (batchDepth == 0 && root.toString() != previous) persist() } catch (error: Exception) {
                root = JSONObject(previous)
                throw error
            }
            result
        } catch (error: Exception) {
            if (batchDepth > 0) batchDepth--
            root = JSONObject(previous)
            throw error
        }
    }
    private fun readRoot(): JSONObject {
        if (!file.exists() && !File(file.path + ".bak").exists()) return JSONObject().put("version", 1).put("scopes", JSONObject())
        return runCatching {
            val raw = file.readText()
            JSONObject(codec.decode(raw)).also { if (!codec.isEncoded(raw)) AtomicStore(file, codec).write(it.toString()) }
        }.getOrElse {
            runCatching { JSONObject(codec.decode(File(file.path + ".bak").readText())) }.getOrElse {
                recoveryError = "Cloud queue and backup are unreadable. Local use continues; preserve these files for recovery."
                JSONObject().put("version", 1).put("scopes", JSONObject())
            }
        }
    }
    private fun key(entity: String, id: String) = "$entity:$id"
    private fun encodeMutation(m: SyncMutation) = JSONObject().put("entity", m.entity).put("id", m.id).put("deleted", m.deleted)
        .put("row", m.row).put("baseRevision", m.baseRevision ?: JSONObject.NULL).put("operationId", m.operationId)
    private fun decodeMutation(j: JSONObject) = SyncMutation(j.getString("entity"), j.getString("id"), j.optBoolean("deleted"),
        j.optJSONObject("row") ?: JSONObject(), j.optLong("baseRevision").takeIf { !j.isNull("baseRevision") }, j.optString("operationId"))
    private fun encodeConflict(c: SyncConflict) = JSONObject().put("entity", c.entity).put("id", c.id).put("local", c.local)
        .put("remote", c.remote).put("remoteRevision", c.remoteRevision)
    private fun decodeConflict(j: JSONObject) = SyncConflict(j.getString("entity"), j.getString("id"), j.optJSONObject("local") ?: JSONObject(),
        j.optJSONObject("remote") ?: JSONObject(), j.optLong("remoteRevision"))

    companion object {
        fun buildLocalRows(state: AppState, userId: String): List<Triple<String, String, Pair<JSONObject, Boolean>>> {
            val rows = mutableListOf<Triple<String, String, Pair<JSONObject, Boolean>>>()
            state.vehicles.forEach { rows += Triple("vehicles", it.id, vehicleRow(it, userId) to false) }
            state.records.forEach { rows += Triple("maintenance_records", it.id, recordRow(it, userId) to false) }
            val settings = JSONObject().put("user_id", userId).put("settings", JSONObject()
                .put("selectedVehicleId", state.selectedVehicleId ?: JSONObject.NULL).put("kmFirst", state.reminders.kmFirst)
                .put("kmSecond", state.reminders.kmSecond).put("daysBefore", state.reminders.daysBefore)
                .put("localEnabled", state.reminders.localEnabled).put("mileagePrompts", state.reminders.mileagePrompts)
                .put("disabledReminderVehicleIds", JSONArray(state.disabledReminderVehicleIds.sorted())).put("theme", state.theme.name.lowercase())
                .put("language", state.language.code).put("currency", state.currency).put("onboardingDone", state.onboardingDone))
            rows += Triple("app_settings", userId, settings to false)
            return rows
        }
        fun vehicleRow(v: Vehicle, userId: String) = JSONObject().put("id", v.id).put("user_id", userId).put("name", v.name)
            .put("brand", v.brand).put("model", v.model).put("year", v.year).put("fuel", v.fuel.label)
            .put("initial_mileage", v.initialMileage).put("current_mileage", v.currentMileage).put("registration", v.registration)
            .put("km_interval", v.kmInterval).put("month_interval", v.monthInterval).put("oil_type", v.oilType)
            .put("created_at", v.createdAt + "T00:00:00Z")
        fun recordRow(r: MaintenanceRecord, userId: String) = JSONObject().put("id", r.id).put("user_id", userId).put("vehicle_id", r.vehicleId)
            .put("date", r.date).put("mileage", r.mileage).put("oil_brand", r.oilBrand).put("oil_type", r.oilType).put("viscosity", r.viscosity)
            .put("filter_replaced", r.filterReplaced).put("cost", r.cost ?: JSONObject.NULL).put("garage", r.garage).put("notes", r.notes)
        fun sameData(entity: String, local: JSONObject, remote: JSONObject): Boolean {
            val fields = when (entity) {
                "vehicles" -> listOf("name", "brand", "model", "year", "fuel", "initial_mileage", "current_mileage", "registration", "km_interval", "month_interval", "oil_type", "created_at")
                "maintenance_records" -> listOf("vehicle_id", "date", "mileage", "oil_brand", "oil_type", "viscosity", "filter_replaced", "cost", "garage", "notes")
                else -> listOf("settings")
            }
            if (local.live() != remote.live()) return false
            return fields.all { field ->
                val a = local.opt(field).let { if (it == JSONObject.NULL) null else it }
                val b = remote.opt(field).let { if (it == JSONObject.NULL) null else it }
                if (field == "created_at") a.toString().take(10) == b.toString().take(10)
                else if (a is JSONObject && b is JSONObject) canonical(a) == canonical(b)
                else if (a is Number && b is Number) a.toDouble() == b.toDouble()
                else a == b || (a == null && b == "") || (b == null && a == "")
            }
        }
        fun JSONObject.live(): Boolean = isNull("deleted_at") || optString("deleted_at").isBlank() || optString("deleted_at") == "null"
        private fun canonical(j: JSONObject): String = j.keys().asSequence().sorted().joinToString("|") { k -> k + ":" + (j.opt(k)?.toString() ?: "null") }
    }
}
