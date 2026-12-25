package com.vidangereminder.app

import com.vidangereminder.app.data.*
import com.vidangereminder.app.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CloudSyncTest {
    @get:Rule val temp = TemporaryFolder()
    private val user = "11111111-1111-4111-8111-111111111111"
    private fun vehicle(mileage: Int = 100) = Vehicle(id = "v1", name = "Car", brand = "A", model = "B", year = "2025", currentMileage = mileage, createdAt = "2026-01-01")
    private fun state(mileage: Int = 100) = AppState(vehicles = listOf(vehicle(mileage)), onboardingDone = true)
    private fun session(expiry: Long = Long.MAX_VALUE) = AuthSession(user, "driver@example.test", "access", "refresh", expiry)
    private class MemorySession(var value: AuthSession? = null) : SecureSessionStore {
        var proof: AuthProof? = null
        override fun load() = value
        override fun save(session: AuthSession) { value = session }
        override fun clear() { value = null }
        override fun loadProof() = proof
        override fun saveProof(proof: AuthProof) { this.proof = proof }
        override fun clearProof() { proof = null }
    }
    private class FakeTransport : SupabaseTransport {
        val rows = mutableMapOf<String, MutableMap<String, JSONObject>>()
        val calls = mutableListOf<String>()
        var online = true
        var failAfterWrite = false
        var afterWrite: (() -> Unit)? = null
        var beforePatch: (() -> Unit)? = null
        var authReply = "{}"
        var authFailure: Exception? = null
        var lastBody: JSONObject? = null
        override suspend fun request(method: String, path: String, accessToken: String?, body: String?, prefer: String?): String {
            calls += "$method $path"
            lastBody = body?.let(::JSONObject)
            if (!online) throw IOException("offline")
            if (path.startsWith("/auth/")) { authFailure?.let { throw it }; return authReply }
            val table = path.substringAfter("/rest/v1/").substringBefore('?')
            val data = rows.getOrPut(table) { linkedMapOf() }
            val query = path.substringAfter('?', "").split('&').map { it.split('=', limit = 2) }.filter { it.size == 2 }.associate { it[0] to java.net.URLDecoder.decode(it[1], "UTF-8") }
            val identity = if (table == "app_settings") "user_id" else "id"
            if (method == "GET") {
                val cursor = query[identity]?.takeIf { it.startsWith("gt.") }?.removePrefix("gt.")
                if (cursor != null || query["order"] != null) {
                    val limit = query["limit"]?.toIntOrNull() ?: 500
                    val page = data.values.sortedBy { it.optString(identity) }.filter { cursor == null || it.optString(identity) > cursor }.take(limit)
                    return JSONArray(page).toString()
                }
                val id = query[identity]?.removePrefix("eq.")
                val found = if (id == null) data.values.toList() else listOfNotNull(data[id])
                val offset = query["offset"]?.toIntOrNull() ?: 0
                val limit = query["limit"]?.toIntOrNull() ?: 500
                return JSONArray(found.drop(offset).take(limit)).toString()
            }
            val payload = JSONObject(body!!)
            val id = payload.optString(identity)
            if (method == "POST" && data.containsKey(id)) return "[]"
            if (method == "PATCH") {
                beforePatch?.also { beforePatch = null }?.invoke()
                val existing = data[id] ?: return "[]"
                if (existing.optLong("revision") != query["revision"]?.removePrefix("eq.")?.toLongOrNull()) return "[]"
            }
            payload.put("revision", (data[id]?.optLong("revision") ?: 0) + 1)
            data[id] = payload
            afterWrite?.also { afterWrite = null }?.invoke()
            if (failAfterWrite) { failAfterWrite = false; throw IOException("reply lost after commit") }
            return JSONArray().put(payload).toString()
        }
    }
    private fun authReply() = JSONObject().put("access_token", "new-access").put("refresh_token", "new-refresh").put("expires_in", 3600)
        .put("user", JSONObject().put("id", user).put("email", "driver@example.test")).toString()

    @Test fun signInPersistsSessionAndRefreshRotatesTokens() = runBlocking {
        val transport = FakeTransport().apply { authReply = authReply() }
        val store = MemorySession()
        val auth = SupabaseAuth(true, transport, store)
        auth.signIn("driver@example.test", "password")
        assertEquals(user, store.value?.userId)
        assertEquals("new-refresh", store.value?.refreshToken)
        store.value = session(0)
        assertEquals("new-access", auth.validSession()?.accessToken)
        assertTrue(transport.calls.last().contains("grant_type=refresh_token"))
    }
    @Test fun confirmationSignupDoesNotInventSession() = runBlocking {
        val transport = FakeTransport().apply { authReply = JSONObject().put("user", JSONObject().put("id", user)).toString() }
        val store = MemorySession()
        assertNull(SupabaseAuth(true, transport, store).signUp("driver@example.test", "password"))
        assertNull(store.value)
    }
    @Test fun invalidLoginAndUnconfiguredAuthDoNotCreateSession() = runBlocking {
        val transport = FakeTransport().apply { authFailure = SupabaseException(400, "Invalid credentials") }
        val store = MemorySession()
        assertTrue(runCatching { SupabaseAuth(true, transport, store).signIn("a@b.test", "password") }.exceptionOrNull() is SupabaseException)
        assertNull(store.value)
        val count = transport.calls.size
        assertTrue(runCatching { SupabaseAuth(false, transport, store).signIn("a@b.test", "password") }.isFailure)
        assertEquals(count, transport.calls.size)
    }
    @Test fun refreshRateLimitKeepsSessionButRevokedTokenClearsIt() = runBlocking {
        val transport = FakeTransport().apply { authFailure = SupabaseException(429, "Slow down") }
        val store = MemorySession(session(0))
        val auth = SupabaseAuth(true, transport, store)
        assertTrue(runCatching { auth.validSession() }.isFailure)
        assertNotNull(store.value)
        transport.authFailure = SupabaseException(400, "Invalid refresh token")
        assertTrue(runCatching { auth.validSession() }.isFailure)
        assertNull(store.value)
    }
    @Test fun logoutWorksOffline() = runBlocking {
        val store = MemorySession(session())
        SupabaseAuth(true, FakeTransport().apply { online = false }, store).signOut()
        assertNull(store.value)
    }
    @Test fun passwordRecoveryVerifiesUserAndUpdatesPassword() = runBlocking {
        val transport = FakeTransport().apply { authReply = JSONObject().put("id", user).put("email", "a@b.test").toString() }
        val store = MemorySession()
        val auth = SupabaseAuth(true, transport, store)
        auth.requestPasswordReset("a@b.test")
        assertTrue(transport.calls.last().contains("/recover?redirect_to="))
        assertEquals("s256", transport.lastBody!!.getString("code_challenge_method"))
        assertFalse(transport.lastBody!!.has("code_verifier"))
        assertTrue(store.proof!!.verifier.length >= 43)
        transport.authReply = authReply()
        auth.receiveAuthLink("vidangereminder://auth?code=verified-code")
        assertTrue(store.value!!.recovery)
        assertTrue(transport.calls.last().contains("grant_type=pkce"))
        assertNull(store.proof)
        auth.updatePassword("changed-password")
        assertFalse(store.value!!.recovery)
        assertTrue(transport.calls.last().contains("PUT /auth/v1/user"))
        assertTrue(runCatching { auth.receiveAuthLink("https://evil.test/#access_token=x") }.isFailure)
        assertTrue(runCatching { auth.receiveAuthLink("vidangereminder://auth?code=unrequested") }.isFailure)
    }
    @Test fun offlineChangesPersistReplayAndDoNotDuplicate() = runBlocking {
        val dir = temp.newFolder()
        val journal = SyncJournal(dir)
        val transport = FakeTransport()
        val local = state().copy(records = listOf(MaintenanceRecord(id = "r1", vehicleId = "v1", date = "2026-01-01", mileage = 50)))
        journal.importLocal(user, local, emptyMap())
        transport.online = false
        assertTrue(runCatching { CloudSyncEngine(SupabaseDataApi(transport), journal).synchronize(user, "token", local) }.isFailure)
        assertEquals(3, SyncJournal(dir).pending(user).size)
        transport.online = true
        val restored = SyncJournal(dir)
        val engine = CloudSyncEngine(SupabaseDataApi(transport), restored)
        val first = engine.synchronize(user, "token", local)
        val second = engine.synchronize(user, "token", first.state)
        assertEquals(1, second.state.vehicles.size)
        assertEquals(1, second.state.records.size)
        assertEquals(0, restored.pending(user).size)
        assertEquals(1, transport.rows["vehicles"]!!.size)
    }
    @Test fun lostUploadReplyIsIdempotent() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport().apply { failAfterWrite = true }
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        assertTrue(runCatching { engine.synchronize(user, "token", state()) }.isFailure)
        assertEquals(1, engine.synchronize(user, "token", state()).state.vehicles.size)
        assertEquals(0, journal.pending(user).size)
        assertEquals(1, transport.rows["vehicles"]!!.size)
    }
    @Test fun remoteEditsDownloadAndLocalEditsUpload() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        transport.rows["vehicles"]!!["v1"]!!.put("current_mileage", 200).put("revision", 2)
        val downloaded = engine.synchronize(user, "token", first).state
        assertEquals(200, downloaded.vehicles.single().currentMileage)
        val edited = downloaded.copy(vehicles = listOf(vehicle(300)))
        journal.recordStateChanges(user, downloaded, edited)
        engine.synchronize(user, "token", edited)
        assertEquals(300, transport.rows["vehicles"]!!["v1"]!!.getInt("current_mileage"))
    }
    @Test fun concurrentEditsCreateConflictAndRemoteChoicePreservesArchive() = runBlocking {
        val dir = temp.newFolder()
        val journal = SyncJournal(dir)
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        val local = first.copy(vehicles = listOf(vehicle(150)))
        journal.recordStateChanges(user, first, local)
        transport.rows["vehicles"]!!["v1"]!!.put("current_mileage", 200).put("revision", 2)
        val result = engine.synchronize(user, "token", local)
        assertEquals(1, result.conflictCount)
        assertEquals(150, result.state.vehicles.single().currentMileage)
        val resolved = engine.chooseRemote(user, "token", journal.conflicts(user).single(), local)
        assertEquals(200, resolved.state.vehicles.single().currentMileage)
        assertTrue(java.io.File(dir, "supabase_sync_v1.json").readText().contains("resolvedConflicts"))
    }
    @Test fun localChoiceUsesLatestRemoteRevision() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        val local = first.copy(vehicles = listOf(vehicle(150)))
        journal.recordStateChanges(user, first, local)
        transport.rows["vehicles"]!!["v1"]!!.put("current_mileage", 200).put("revision", 2)
        engine.synchronize(user, "token", local)
        engine.chooseLocal(user, "token", journal.conflicts(user).single(), local)
        assertEquals(150, transport.rows["vehicles"]!!["v1"]!!.getInt("current_mileage"))
        assertEquals(3, transport.rows["vehicles"]!!["v1"]!!.getInt("revision"))
    }
    @Test fun editDuringUploadIsRetainedAndSentNext() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        transport.afterWrite = { journal.recordStateChanges(user, state(), state(200)) }
        val first = engine.synchronize(user, "token", state())
        assertEquals(200, first.state.vehicles.single().currentMileage)
        assertTrue(journal.pending(user).any { it.entity == "vehicles" })
        engine.synchronize(user, "token", first.state)
        assertEquals(200, transport.rows["vehicles"]!!["v1"]!!.getInt("current_mileage"))
    }
    @Test fun compareAndSetRaceCannotOverwriteNewerRemoteEdit() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        val local = first.copy(vehicles = listOf(vehicle(150)))
        journal.recordStateChanges(user, first, local)
        transport.beforePatch = { transport.rows["vehicles"]!!["v1"]!!.put("current_mileage", 200).put("revision", 2) }
        val result = engine.synchronize(user, "token", local)
        assertEquals(1, result.conflictCount)
        assertEquals(200, transport.rows["vehicles"]!!["v1"]!!.getInt("current_mileage"))
    }
    @Test fun guestImportRequiresChoiceAndDoesNotOverwriteCloud() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        assertFalse(journal.isInitialized(user))
        assertTrue(runCatching { engine.synchronize(user, "token", state()) }.isFailure)
        assertTrue(transport.calls.isEmpty())
        transport.rows["vehicles"] = mutableMapOf("v1" to SyncJournal.vehicleRow(vehicle(200), user).put("revision", 1))
        val preview = engine.preview("token")
        assertEquals(1, preview.vehicles)
        val merged = engine.mergeLocal(user, "token", state(), preview)
        assertEquals(1, merged.conflictCount)
        assertEquals(200, transport.rows["vehicles"]!!["v1"]!!.getInt("current_mileage"))
    }
    @Test fun accountJournalsAndDeviceProfilesAreIsolated() {
        val dir = temp.newFolder()
        val repository = AppRepository(dir)
        repository.saveState(state())
        repository.switchProfile(user, state(200))
        assertEquals(100, repository.switchProfile(null).vehicles.single().currentMileage)
        assertEquals(200, repository.switchProfile(user).vehicles.single().currentMileage)
        assertEquals(user, AppRepository(dir).also { it.loadState() }.activeOwner)
        val journal = SyncJournal(dir)
        journal.importLocal(user, state(), emptyMap())
        assertTrue(journal.pending("other-user").isEmpty())
        assertFalse(journal.isInitialized("other-user"))
    }
    @Test fun interruptedQueueWriteRecoversDifferenceFromLocalBaseline() {
        val journal = SyncJournal(temp.newFolder())
        journal.importLocal(user, state(), emptyMap())
        journal.recoverUnqueuedChanges(user, state(400))
        assertEquals(400, journal.pending(user).single { it.entity == "vehicles" }.row.getInt("current_mileage"))
    }
    @Test fun cloudTombstoneIsNotMistakenForSameLiveRecord() {
        val live = SyncJournal.vehicleRow(vehicle(), user)
        val deleted = JSONObject(live.toString()).put("deleted_at", "2026-12-19T00:00:00Z")
        assertFalse(SyncJournal.sameData("vehicles", live, deleted))
    }
    @Test fun snapshotPaginatesBeyondPostgrestDefaultLimit() = runBlocking {
        val transport = FakeTransport()
        transport.rows["vehicles"] = (0..1000).associate { i -> "v$i" to JSONObject().put("id", "v$i") }.toMutableMap()
        assertEquals(1001, SupabaseDataApi(transport).fetchAll("vehicles", "token").size)
        assertEquals(3, transport.calls.size)
    }
    @Test fun localDeletionUploadsTombstonesAndIsNotResurrected() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        val local = state().copy(records = listOf(MaintenanceRecord(id = "r1", vehicleId = "v1", date = "2026-01-01", mileage = 50)))
        journal.importLocal(user, local, emptyMap())
        val first = engine.synchronize(user, "token", local).state
        val deleted = first.copy(vehicles = emptyList(), records = emptyList())
        journal.recordStateChanges(user, first, deleted)
        val result = engine.synchronize(user, "token", deleted).state
        assertTrue(result.vehicles.isEmpty()); assertTrue(result.records.isEmpty())
        assertFalse(transport.rows["vehicles"]!!["v1"]!!.isNull("deleted_at"))
        assertFalse(transport.rows["maintenance_records"]!!["r1"]!!.isNull("deleted_at"))
        assertTrue(engine.synchronize(user, "token", result).state.vehicles.isEmpty())
    }
    @Test fun cloudDeletionWithOfflineHistoryPreservesBothUntilChoice() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        val local = first.copy(records = listOf(MaintenanceRecord(id = "r2", vehicleId = "v1", date = "2026-01-01", mileage = 50)))
        journal.recordStateChanges(user, first, local)
        transport.rows["vehicles"]!!["v1"]!!.put("deleted_at", "2026-12-19T00:00:00Z").put("revision", 2)
        val result = engine.synchronize(user, "token", local)
        assertEquals(1, result.state.vehicles.size)
        assertEquals(1, result.state.records.size)
        assertEquals(2, result.conflictCount)
        val resolved = engine.chooseRemote(user, "token", journal.conflicts(user).first { it.entity == "vehicles" }, result.state)
        assertTrue(resolved.state.vehicles.isEmpty()); assertTrue(resolved.state.records.isEmpty())
        assertTrue(journal.pending(user).isEmpty()); assertTrue(journal.conflicts(user).isEmpty())
    }
    @Test fun restoredLocalVehicleAndHistoryCanBeUploadedAfterCloudDeletion() = runBlocking {
        val journal = SyncJournal(temp.newFolder())
        val transport = FakeTransport()
        val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
        journal.importLocal(user, state(), emptyMap())
        val first = engine.synchronize(user, "token", state()).state
        val local = first.copy(records = listOf(MaintenanceRecord(id = "r2", vehicleId = "v1", date = "2026-01-01", mileage = 50)))
        journal.recordStateChanges(user, first, local)
        transport.rows["vehicles"]!!["v1"]!!.put("deleted_at", "2026-12-19T00:00:00Z").put("revision", 2)
        val conflicted = engine.synchronize(user, "token", local)
        val afterParent = engine.chooseLocal(user, "token", journal.conflicts(user).first { it.entity == "vehicles" }, conflicted.state)
        val resolved = engine.chooseLocal(user, "token", journal.conflicts(user).single { it.entity == "maintenance_records" }, afterParent.state)
        assertEquals(1, resolved.state.vehicles.size); assertEquals(1, resolved.state.records.size)
        assertEquals(0, resolved.conflictCount)
    }
    @Test fun corruptJournalDisablesCloudWithoutOverwritingFiles() {
        val dir = temp.newFolder()
        val file = java.io.File(dir, "supabase_sync_v1.json")
        file.writeText("damaged")
        val journal = SyncJournal(dir)
        assertNotNull(journal.recoveryError)
        assertTrue(runCatching { journal.importLocal(user, state(), emptyMap()) }.isFailure)
        assertEquals("damaged", file.readText())
    }
    @Test fun journalBackupRecoversQueuedChanges() {
        val dir = temp.newFolder()
        val journal = SyncJournal(dir)
        journal.importLocal(user, state(), emptyMap())
        journal.rememberLocalSnapshot(user, state())
        java.io.File(dir, "supabase_sync_v1.json").writeText("damaged")
        assertEquals(2, SyncJournal(dir).pending(user).size)
    }
    @Test fun importingSameIdCreatesNoDuplicateAndSettingsOrderDoesNotMatter() {
        val journal = SyncJournal(temp.newFolder())
        val row = SyncJournal.vehicleRow(vehicle(), user).put("revision", 1)
        journal.importLocal(user, state(), mapOf("vehicles" to mapOf("v1" to row)))
        assertFalse(journal.pending(user).any { it.entity == "vehicles" })
        assertTrue(journal.conflicts(user).isEmpty())
        assertTrue(SyncJournal.sameData("app_settings", JSONObject("{\"settings\":{\"theme\":\"dark\",\"language\":\"fr\"}}"), JSONObject("{\"settings\":{\"language\":\"fr\",\"theme\":\"dark\"}}")))
    }
    @Test fun configurationRejectsPrivilegedKeys() {
        fun jwt(role: String) = "header." + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(JSONObject().put("role", role).toString().toByteArray()) + ".signature"
        assertTrue(SupabaseConfig.isPublicClientKey(jwt("anon")))
        assertFalse(SupabaseConfig.isPublicClientKey(jwt("service_role")))
        assertFalse(SupabaseConfig.isPublicClientKey("sb_secret_do-not-use-in-a-client"))
        assertTrue(SupabaseConfig.isPublicClientKey("sb_publishable_test-public-key"))
        assertFalse(SupabaseConfig.isPublicClientKey(""))
    }
}
