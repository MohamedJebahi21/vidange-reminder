package com.vidangereminder.app.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vidangereminder.app.data.AppRepository
import com.vidangereminder.app.data.CloudPreview
import com.vidangereminder.app.data.CloudSyncEngine
import com.vidangereminder.app.data.KeystoreSessionStore
import com.vidangereminder.app.data.SupabaseAuth
import com.vidangereminder.app.data.SupabaseDataApi
import com.vidangereminder.app.data.SupabaseException
import com.vidangereminder.app.data.SupabaseTransport
import com.vidangereminder.app.data.SyncConflict
import com.vidangereminder.app.data.SyncJournal
import com.vidangereminder.app.data.SyncResult
import com.vidangereminder.app.data.UrlConnectionSupabaseTransport
import com.vidangereminder.app.data.SupabaseConfig
import com.vidangereminder.app.model.AppLanguage
import com.vidangereminder.app.model.AppState
import com.vidangereminder.app.model.MaintenanceRecord
import com.vidangereminder.app.model.ReminderSettings
import com.vidangereminder.app.model.ThemeMode
import com.vidangereminder.app.model.Vehicle
import com.vidangereminder.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import com.vidangereminder.app.domain.Validation
import com.vidangereminder.app.domain.BackupMerger

data class CloudAccountUiState(
    val configured: Boolean,
    val email: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val preview: CloudPreview? = null,
    val migrationRequired: Boolean = false,
    val conflictCount: Int = 0,
    val conflicts: List<SyncConflict> = emptyList(),
    val lastSyncMessage: String? = null,
    val recovery: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncMillis: Long? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val runtime = com.vidangereminder.app.data.CloudRuntime.get(application)
    private val repository = runtime.repository
    private val sessionStore = runtime.sessions
    private val supabaseAuth = runtime.auth
    private val syncJournal = runtime.journal
    private val syncEngine = runtime.engine
    private val cloudMutex = runtime.mutex
    private val localMutex = runtime.localMutex
    @Volatile private var syncJob: Job? = null
    @Volatile private var syncAgain = false
    @Volatile private var retryJob: Job? = null
    @Volatile private var retryAttempt = 0
    private val connectivity = application.getSystemService(ConnectivityManager::class.java)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { viewModelScope.launch { syncNow() } }
    }
    private val _state = runtime.state
    val state: StateFlow<AppState> = _state.asStateFlow()
    val storageUnavailable: Boolean get() = repository.storageUnavailable
    private val _reminderRoute = MutableStateFlow<String?>(null)
    val reminderRoute: StateFlow<String?> = _reminderRoute.asStateFlow()

    fun openReminder(vehicleId: String) {
        if (_state.value.vehicles.any { it.id == vehicleId }) {
            submitLocal({ selectVehicle(vehicleId) }) {
                if (it) _reminderRoute.value = vehicleId
            }
        }
    }

    fun clearReminderRoute() { _reminderRoute.value = null }
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _cloud = MutableStateFlow(sessionStore.load().let { session ->
        CloudAccountUiState(SupabaseConfig.isConfigured, session?.email,
            pendingCount = session?.let { syncJournal.pending(it.userId).size } ?: 0,
            lastSyncMillis = session?.let { syncJournal.lastSyncMillis(it.userId) })
    })
    val cloud = _cloud.asStateFlow()

    init {
        reconcileReminders()
        runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }
        if (sessionStore.load() != null && SupabaseConfig.isConfigured) cloudAction { prepareSignedInAccount() }
    }

    /** Serialize local commits with cloud/profile operations and keep disk work off the UI thread. */
    fun submitLocal(action: () -> Boolean, completed: (Boolean) -> Unit = {}): Job = viewModelScope.launch {
        val saved = localMutex.withLock { withContext(Dispatchers.IO) { action() } }
        completed(saved)
        if (saved) syncNow()
    }

    suspend fun importBackupAsync(text: String): Boolean {
        val saved = localMutex.withLock { withContext(Dispatchers.IO) { importBackup(text) } }
        if (saved) syncNow()
        return saved
    }

    suspend fun saveRemindersAsync(settings: ReminderSettings): Boolean {
        val saved = localMutex.withLock { withContext(Dispatchers.IO) { updateReminders(settings) } }
        if (saved) syncNow()
        return saved
    }

    suspend fun recoverBackupAsync(text: String): Boolean =
        localMutex.withLock { withContext(Dispatchers.IO) { recoverBackup(text) } }

    private fun updateState(transform: (AppState) -> AppState): Boolean {
        return try {
            val previous = _state.value
            val next = transform(previous)
            Validation.state(next)
            repository.saveState(next)
            repository.activeOwner?.let { userId ->
                runCatching { syncJournal.recordStateChanges(userId, previous, next) }
                    .onFailure { _cloud.value = _cloud.value.copy(error = "Local data saved; sync queue could not be updated: ${it.message}") }
                _cloud.value = _cloud.value.copy(pendingCount = syncJournal.pending(userId).size)
            }
            if (sessionStore.load() != null) com.vidangereminder.app.data.CloudRuntime.schedule(getApplication())
            _state.value = next
            _error.value = null
            ReminderScheduler.requestReconcile(getApplication(), repository)
            true
        } catch (error: IllegalArgumentException) {
            _error.value = error.message ?: "invalid"
            false
        } catch (_: Exception) {
            _error.value = "save_failed"
            false
        }
    }

    fun clearError() { _error.value = null }

    fun recoveryFile(backup: Boolean): String = repository.recoveryFile(backup)

    fun recoverBackup(text: String): Boolean = runCatching {
        val restored = repository.recoverFromBackup(text)
        _state.value = restored
        _error.value = null
        ReminderScheduler.requestReconcile(getApplication(), repository)
        true
    }.getOrDefault(false)

    fun exportBackup(): String = repository.encode(_state.value)

    fun previewBackup(text: String): BackupMerger.Preview? = runCatching {
        BackupMerger.preview(_state.value, repository.decode(text))
    }.getOrNull()

    fun importBackup(text: String): Boolean = updateState { current ->
        BackupMerger.merge(current, repository.decode(text))
    }

    fun reconcileReminders() {
        ReminderScheduler.requestReconcile(getApplication(), repository)
    }

    fun selectVehicle(id: String): Boolean =
        if (_state.value.vehicles.any { it.id == id }) updateState { it.copy(selectedVehicleId = id) } else false

    fun upsertVehicle(vehicle: Vehicle, correction: Boolean = false): Boolean {
        return updateState { current ->
            val exists = current.vehicles.any { it.id == vehicle.id }
            val updated = if (exists) {
                current.vehicles.map { if (it.id == vehicle.id) vehicle else it }
            } else {
                current.vehicles + vehicle
            }
            Validation.vehicle(vehicle, current.vehicles.firstOrNull { it.id == vehicle.id }, current.records, correction)
            current.copy(
                vehicles = updated,
                selectedVehicleId = if (!exists) vehicle.id else current.selectedVehicleId ?: vehicle.id,
                onboardingDone = true,
            )
        }
    }

    fun deleteVehicle(id: String): Boolean {
        return updateState { current ->
            val remaining = current.vehicles.filterNot { it.id == id }
            current.copy(
                vehicles = remaining,
                records = current.records.filterNot { it.vehicleId == id },
                disabledReminderVehicleIds = current.disabledReminderVehicleIds - id,
                selectedVehicleId = if (current.selectedVehicleId == id) remaining.firstOrNull()?.id else current.selectedVehicleId,
            )
        }
    }

    fun setVehicleReminders(id: String, enabled: Boolean): Boolean {
        return updateState { current ->
            if (enabled) current.copy(disabledReminderVehicleIds = current.disabledReminderVehicleIds - id)
            else current.copy(disabledReminderVehicleIds = current.disabledReminderVehicleIds + id)
        }
    }

    fun upsertRecord(record: MaintenanceRecord): Boolean {
        return updateState { current ->
            Validation.record(record, current)
            val exists = current.records.any { it.id == record.id }
            val updatedRecords = if (exists) {
                current.records.map { if (it.id == record.id) record else it }
            } else {
                current.records + record
            }
            val updatedVehicles = current.vehicles.map { v ->
                if (v.id == record.vehicleId) v.copy(currentMileage = max(v.currentMileage, record.mileage)) else v
            }
            current.copy(records = updatedRecords, vehicles = updatedVehicles)
        }
    }

    fun deleteRecord(id: String): Boolean {
        return updateState { it.copy(records = it.records.filterNot { r -> r.id == id }) }
    }

    fun updateMileage(vehicleId: String, mileage: Int, correction: Boolean = false): Boolean {
        return updateState { current ->
            val vehicle = current.vehicles.firstOrNull { it.id == vehicleId } ?: throw IllegalArgumentException("vehicle")
            Validation.vehicle(vehicle.copy(currentMileage = mileage), vehicle, current.records, correction)
            current.copy(
                vehicles = current.vehicles.map { v ->
                    if (v.id == vehicleId) v.copy(currentMileage = mileage) else v
                }
            )
        }
    }

    fun updateReminders(settings: ReminderSettings): Boolean {
        return updateState { Validation.reminders(settings); it.copy(reminders = settings) }
    }

    fun setTheme(theme: ThemeMode): Boolean {
        return updateState { it.copy(theme = theme) }
    }

    fun setLanguage(language: AppLanguage): Boolean {
        return updateState { it.copy(language = language) }
    }

    fun setCurrency(currency: String): Boolean {
        return updateState { it.copy(currency = currency) }
    }

    fun register(email: String, password: String) = cloudAction {
        setCloudBusy()
        runCatching { supabaseAuth.signUp(email, password) }.onSuccess { session ->
            if (session == null) _cloud.value = _cloud.value.copy(busy = false, message = "Check your email to confirm your account, then sign in.", error = null)
            else prepareSignedInAccount()
        }.onFailure { showCloudError(it) }
    }

    fun signIn(email: String, password: String) = cloudAction {
        setCloudBusy()
        runCatching { supabaseAuth.signIn(email, password) }.onSuccess { prepareSignedInAccount() }.onFailure { showCloudError(it) }
    }

    fun requestPasswordReset(email: String) = cloudAction {
        setCloudBusy()
        runCatching { supabaseAuth.requestPasswordReset(email) }
            .onSuccess { _cloud.value = _cloud.value.copy(busy = false, message = "If the address is registered, a password reset email has been sent.", error = null) }
            .onFailure { showCloudError(it) }
    }

    fun signOut() = cloudAction {
        setCloudBusy()
        runCatching { supabaseAuth.signOut() }
            .onSuccess {
                localMutex.withLock { _state.value = repository.switchProfile(null) }
                _cloud.value = CloudAccountUiState(SupabaseConfig.isConfigured, message = "Signed out. Guest data is available; account data remains cached separately.")
                reconcileReminders()
            }
            .onFailure { showCloudError(it) }
    }

    fun deleteAccount() = cloudAction {
        setCloudBusy()
        val owner = supabaseAuth.deleteAccount()
        val cleaned = runCatching {
            localMutex.withLock {
                if (repository.activeOwner == owner) _state.value = repository.switchProfile(null)
                syncJournal.removeAccount(owner)
                repository.purgeAccountFiles(owner)
            }
        }.isSuccess
        _cloud.value = CloudAccountUiState(SupabaseConfig.isConfigured, message = if (cleaned) "Account deleted" else
            "Account deleted online. Local cleanup failed; clear app storage to remove remaining copies.")
        reconcileReminders()
    }

    private suspend fun prepareSignedInAccount() {
        val current = sessionStore.load()
        if (current != null && repository.activeOwner != current.userId) {
            localMutex.withLock {
                _state.value = repository.switchProfile(if (syncJournal.isInitialized(current.userId)) current.userId else null)
            }
        }
        _cloud.value = _cloud.value.copy(configured = SupabaseConfig.isConfigured, email = current?.email, recovery = current?.recovery == true, busy = true, error = null, message = null)
        try {
            val session = supabaseAuth.validSession() ?: throw IllegalStateException("Sign in again to continue")
            if (!syncJournal.isInitialized(session.userId)) {
                val preview = syncEngine.preview(session.accessToken)
                val conflicts = syncJournal.conflicts(session.userId)
                _cloud.value = _cloud.value.copy(busy = false, preview = preview, migrationRequired = true, conflicts = conflicts, conflictCount = conflicts.size)
            } else {
                val snapshot = localMutex.withLock {
                    _state.value.also { syncJournal.recoverUnqueuedChanges(session.userId, it) }
                }
                val result = syncEngine.synchronize(session.userId, session.accessToken, snapshot)
                applySyncIfUnchanged(result, snapshot, "Cloud sync complete")
            }
        } catch (e: Exception) { showCloudError(e) }
    }

    fun chooseCloudData() = cloudAction {
        val userId = sessionStore.load()?.userId ?: return@cloudAction
        val preview = _cloud.value.preview ?: return@cloudAction
        setCloudBusy()
        localMutex.withLock {
            repository.archiveBeforeCloudMigration(_state.value)
            val result = syncEngine.acceptCloud(userId, preview)
            _state.value = repository.switchProfile(userId, result.state)
            applySync(result, "Cloud data loaded")
        }
    }

    fun mergeLocalData() = cloudAction {
        val session = try { supabaseAuth.validSession() } catch (e: Exception) { showCloudError(e); return@cloudAction } ?: return@cloudAction
        val preview = _cloud.value.preview ?: return@cloudAction
        setCloudBusy()
        val snapshot = localMutex.withLock {
            repository.archiveBeforeCloudMigration(_state.value)
            _state.value = repository.switchProfile(session.userId, _state.value)
            _state.value
        }
        val result = syncEngine.mergeLocal(session.userId, session.accessToken, snapshot, preview)
        applySyncIfUnchanged(result, snapshot, "Local and cloud data merged")
    }

    fun syncNow() {
        if (!SupabaseConfig.isConfigured || sessionStore.load() == null) return
        syncAgain = true
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            cloudMutex.withLock {
                do {
                    syncAgain = false
                    try {
                        val session = supabaseAuth.validSession() ?: break
                        if (!syncJournal.isInitialized(session.userId)) { prepareSignedInAccount(); break }
                        if (repository.activeOwner != session.userId) break
                        val snapshot = localMutex.withLock {
                            _state.value.also { syncJournal.recoverUnqueuedChanges(session.userId, it) }
                        }
                        setCloudBusy()
                        val result = syncEngine.synchronize(session.userId, session.accessToken, snapshot)
                        localMutex.withLock {
                            if (_state.value == snapshot) applySync(result, "Last sync just now")
                            else {
                                syncAgain = true
                                _cloud.value = _cloud.value.copy(busy = false)
                            }
                        }
                    } catch (e: Exception) { localMutex.withLock { showCloudError(e) }; break }
                } while (syncAgain)
            }
        }
    }

    fun resolveConflict(conflict: SyncConflict, useLocal: Boolean) = cloudAction {
        val session = runCatching { supabaseAuth.validSession() }.getOrElse { showCloudError(it); null } ?: return@cloudAction
        _cloud.value = _cloud.value.copy(busy = true, error = null)
        val snapshot = localMutex.withLock { _state.value }
        runCatching {
            val latest = syncJournal.conflicts(session.userId).firstOrNull { it.entity == conflict.entity && it.id == conflict.id } ?: conflict
            if (useLocal) syncEngine.chooseLocal(session.userId, session.accessToken, latest, snapshot)
            else syncEngine.chooseRemote(session.userId, session.accessToken, latest, snapshot)
        }.onSuccess { applySyncIfUnchanged(it, snapshot, "Conflict choice saved") }.onFailure { showCloudError(it) }
    }

    fun refreshCloudOnResume() { syncNow() }

    fun receiveAuthLink(link: String) = cloudAction {
        setCloudBusy()
        supabaseAuth.receiveAuthLink(link)
        prepareSignedInAccount()
    }

    fun updatePassword(password: String) = cloudAction {
        setCloudBusy()
        supabaseAuth.updatePassword(password)
        _cloud.value = _cloud.value.copy(busy = false, recovery = false, message = "Password updated")
    }

    private suspend fun applySync(result: SyncResult, message: String) {
        withContext(Dispatchers.IO) {
            Validation.state(result.state)
            repository.saveState(result.state)
            repository.activeOwner?.let { syncJournal.rememberLocalSnapshot(it, result.state, syncCompleted = true) }
            _state.value = result.state
        }
        retryAttempt = 0
        retryJob?.cancel()
        ReminderScheduler.requestReconcile(getApplication(), repository)
        val session = sessionStore.load()
        _cloud.value = _cloud.value.copy(busy = false, email = session?.email, migrationRequired = false, preview = null,
            conflicts = session?.let { syncJournal.conflicts(it.userId) }.orEmpty(), conflictCount = result.conflictCount,
            pendingCount = session?.let { syncJournal.pending(it.userId).size } ?: 0,
            lastSyncMillis = session?.let { syncJournal.lastSyncMillis(it.userId) },
            lastSyncMessage = if (result.conflictCount > 0) "${message} · ${result.conflictCount} conflict(s) need review" else message, error = null)
    }

    private suspend fun applySyncIfUnchanged(result: SyncResult, snapshot: AppState, message: String) {
        val applied = localMutex.withLock {
            if (_state.value != snapshot) false else { applySync(result, message); true }
        }
        if (!applied) {
            _cloud.value = _cloud.value.copy(busy = false)
            syncNow()
        }
    }

    private fun cloudAction(action: suspend () -> Unit): Job = viewModelScope.launch(Dispatchers.IO) {
        cloudMutex.withLock {
            try { action() } catch (e: Exception) { localMutex.withLock { showCloudError(e) } }
        }
    }

    private fun setCloudBusy() { _cloud.value = _cloud.value.copy(busy = true, error = null, message = null) }
    private fun showCloudError(error: Throwable) {
        if (sessionStore.load() == null && repository.activeOwner != null) {
            runCatching { _state.value = repository.switchProfile(null) }
            reconcileReminders()
        }
        _cloud.value = _cloud.value.copy(busy = false, email = sessionStore.load()?.email, error = error.message ?: "Could not reach the cloud service")
        if (sessionStore.load() != null && retryAttempt < 8 && (error is java.io.IOException || error is SupabaseException && error.status >= 500)) {
            val waitMillis = (5000L shl retryAttempt++).coerceAtMost(300_000L)
            retryJob?.cancel()
            retryJob = viewModelScope.launch { delay(waitMillis); syncNow() }
        }
    }

    override fun onCleared() {
        runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }
}
