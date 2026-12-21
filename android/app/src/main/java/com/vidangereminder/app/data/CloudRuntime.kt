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
    val state = MutableStateFlow(repository.loadState())
    val sessions = KeystoreSessionStore(context)
    val transport: SupabaseTransport = UrlConnectionSupabaseTransport(SupabaseConfig.url, SupabaseConfig.anonKey)
    val auth = SupabaseAuth(SupabaseConfig.isConfigured, transport, sessions)
    val journal = SyncJournal(context.filesDir)
    val engine = CloudSyncEngine(SupabaseDataApi(transport), journal)
    val mutex = Mutex()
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
}

class CloudSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main.immediate) {
        val runtime = CloudRuntime.get(applicationContext)
        runtime.mutex.withLock {
            try {
                val session = runtime.auth.validSession() ?: return@withLock Result.success()
                if (!runtime.journal.isInitialized(session.userId) || runtime.repository.activeOwner != session.userId) return@withLock Result.success()
                runtime.journal.recoverUnqueuedChanges(session.userId, runtime.state.value)
                val result = runtime.engine.synchronize(session.userId, session.accessToken, runtime.state.value)
                Validation.state(result.state)
                runtime.repository.saveState(result.state)
                runtime.state.value = result.state
                runtime.journal.rememberLocalSnapshot(session.userId, result.state)
                ReminderScheduler.reconcile(applicationContext, result.state, runtime.repository)
                if (runtime.journal.pending(session.userId).isNotEmpty() && result.conflictCount == 0) Result.retry() else Result.success()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                if (e is java.io.IOException || e is SupabaseException && (e.status >= 500 || e.status == 429)) Result.retry()
                else Result.failure()
            }
        }
    }
}
