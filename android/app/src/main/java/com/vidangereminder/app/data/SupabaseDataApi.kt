package com.vidangereminder.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant

class SupabaseDataApi(private val transport: SupabaseTransport) {
    suspend fun fetchAll(table: String, token: String): List<JSONObject> {
        val identity = if (table == "app_settings") "user_id" else "id"
        val rows = mutableListOf<JSONObject>()
        var cursor: String? = null
        while (true) {
            val after = cursor?.let { "&$identity=gt.${enc(it)}" }.orEmpty()
            val result = transport.request("GET", "/rest/v1/$table?select=*&order=$identity.asc&limit=500$after", token)
            val array = JSONArray(result)
            rows += (0 until array.length()).map { array.getJSONObject(it) }
            if (array.length() < 500) break
            val next = array.getJSONObject(array.length() - 1).optString(identity)
            check(next.isNotBlank() && next != cursor) { "Cloud pagination did not advance" }
            cursor = next
        }
        return rows
    }
    suspend fun insertIfMissing(mutation: SyncMutation, token: String): JSONObject? {
        val row = JSONObject(mutation.row.toString())
        if (mutation.deleted) row.put("deleted_at", Instant.now().toString())
        val identity = if (mutation.entity == "app_settings") "user_id" else "id,user_id"
        val body = transport.request("POST", "/rest/v1/${mutation.entity}?on_conflict=$identity", token, row.toString(), "resolution=ignore-duplicates,return=representation")
        return JSONArray(body).let { if (it.length() > 0) it.getJSONObject(0) else null }
    }
    suspend fun updateAtRevision(mutation: SyncMutation, token: String): JSONObject? {
        val row = JSONObject(mutation.row.toString())
        if (mutation.deleted) row.put("deleted_at", Instant.now().toString())
        val identity = if (mutation.entity == "app_settings") "user_id" else "id"
        val base = mutation.baseRevision ?: return null
        val query = "$identity=eq.${enc(mutation.id)}&revision=eq.$base"
        val body = transport.request("PATCH", "/rest/v1/${mutation.entity}?$query", token, row.toString(), "return=representation")
        return JSONArray(body).let { if (it.length() > 0) it.getJSONObject(0) else null }
    }
    suspend fun fetchOne(entity: String, id: String, token: String): JSONObject? {
        val identity = if (entity == "app_settings") "user_id" else "id"
        val array = JSONArray(transport.request("GET", "/rest/v1/$entity?select=*&$identity=eq.${enc(id)}", token))
        return if (array.length() == 0) null else array.getJSONObject(0)
    }
    suspend fun snapshot(token: String): Map<String, Map<String, JSONObject>> {
        val output = mutableMapOf<String, Map<String, JSONObject>>()
        listOf("vehicles", "maintenance_records", "app_settings").forEach { entity ->
            val identity = if (entity == "app_settings") "user_id" else "id"
            output[entity] = fetchAll(entity, token).associateBy { it.optString(identity) }
        }
        return output
    }
    private fun enc(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}

object SyncConflictPolicy {
    fun canApply(baseRevision: Long?, remoteRevision: Long?): Boolean = when {
        baseRevision == null -> remoteRevision == null
        else -> baseRevision == remoteRevision
    }
}
