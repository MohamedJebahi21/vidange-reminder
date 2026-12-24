package com.vidangereminder.app.data

import android.content.Context
import androidx.work.*
import com.vidangereminder.app.domain.Validation
import com.vidangereminder.app.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** One journal/session/state instance shared by the UI and durable background work. */
class CloudRuntime private constructor(context: Context) {
    val repository = AppRepository(context)
    val sessions = KeystoreSessionStore(context)
    val state = MutableStateFlow(repository.loadState().let { loaded ->
        if (!repository.storageUnavailable && repository.activeOwner != null && sessions.load() == null) repository.switchProfile(null) else loaded
    })
    val transport: SupabaseTransport = UrlConnectionSupabaseTransport(SupabaseConfig.url, SupabaseConfig.anonKey)
    val auth = SupabaseAuth(SupabaseConfig.isConfigured, transport, sessions)
    val journal = SyncJournal(context.filesDir, repository.codec)
    val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
    val mutex = Mutex()
    val localMutex = Mutex()
    companion object {
        @Volatile private var instance: CloudRuntime? = null
        fun get(context: Context): CloudRuntime = instance ?: synchronized(this) {
            instance ?: CloudRuntime(context.applicationContext).also { instance = it }
        }
        fun schedule(context: Context) {
            if (!SupabaseConfig.isConfigured) return
            val work = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork("vidange-cloud-sync", ExistingWorkPolicy.KEEP, work)
        }
    }

    init {
        Thread({
            runCatching { repository.migrateLegacyFiles() }
                .onFailure { android.util.Log.w("VidangeStorage", "Legacy file encryption could not finish") }
        }, "vidange-storage-migration").start()
    }
}

class CloudSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val runtime = CloudRuntime.get(applicationContext)
        runtime.mutex.withLock {
            try {
                val session = runtime.auth.validSession() ?: return@withLock Result.success()
                if (!runtime.journal.isInitialized(session.userId) || runtime.repository.activeOwner != session.userId) return@withLock Result.success()
                val snapshot = runtime.localMutex.withLock {
                    runtime.state.value.also { runtime.journal.recoverUnqueuedChanges(session.userId, it) }
                }
                val result = runtime.engine.synchronize(session.userId, session.accessToken, snapshot)
                val applied = runtime.localMutex.withLock {
                    if (runtime.state.value != snapshot) false else {
                        Validation.state(result.state)
                        runtime.repository.saveState(result.state)
                        runtime.state.value = result.state
                        runtime.journal.rememberLocalSnapshot(session.userId, result.state, syncCompleted = true)
                        ReminderScheduler.requestReconcile(applicationContext, runtime.repository)
                        true
                    }
                }
                if (!applied) return@withLock Result.retry()
                if (runtime.journal.pending(session.userId).isNotEmpty() && result.conflictCount == 0) Result.retry() else Result.success()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                if (e is java.io.IOException || e is SupabaseException && (e.status >= 500 || e.status == 429)) Result.retry()
                else Result.failure()
            }
        }
    }
}
