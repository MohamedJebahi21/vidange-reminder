package com.vidangereminder.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vidangereminder.app.data.AppRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        ReminderReceiver.executor.execute {
            try {
                val repo = AppRepository(context.applicationContext)
                ReminderScheduler.reconcile(context.applicationContext, repo.loadState(), repo)
            } catch (e: Exception) {
                android.util.Log.e("VidangeReminder", "Could not refresh reminders", e)
            } finally { pending.finish() }
        }
    }
}
