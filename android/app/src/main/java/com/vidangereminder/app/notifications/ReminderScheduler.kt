package com.vidangereminder.app.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.vidangereminder.app.R
import com.vidangereminder.app.data.AppRepository
import com.vidangereminder.app.domain.ReminderPlanner
import com.vidangereminder.app.model.AppState

object ReminderScheduler {
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun requestReconcile(context: Context, repository: AppRepository) {
        val app = context.applicationContext
        worker.execute {
            try {
                synchronized(AppRepository.lock) {
                    reconcile(app, repository.loadState(), repository)
                }
            } catch (error: Exception) {
                android.util.Log.e("VidangeReminder", "Could not refresh reminders", error)
            }
        }
    }

    const val EXTRA_KEY = "reminder_key"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"
    const val EXTRA_VEHICLE_ID = "vehicle_id"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            ReminderPlanner.CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_desc)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(context: Context): Boolean {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            manager.getNotificationChannel(ReminderPlanner.CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun reconcile(context: Context, state: AppState, repository: AppRepository) = synchronized(AppRepository.lock) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val previousIds = repository.loadScheduledIds()
        val planned = if(canNotify(context)) ReminderPlanner.planReminders(state, deliveredKeys = repository.deliveredKeys()) else emptyList()
        val plannedIds = planned.map { it.id }.toSet()

        // Cancel obsolete alarms
        for (oldId in previousIds - plannedIds) {
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                oldId,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(oldId)
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        // Schedule active alarms using inexact setAndAllowWhileIdle (no special permission required)
        for (item in planned) {
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra(EXTRA_KEY, item.key)
                putExtra(EXTRA_NOTIFICATION_ID, item.id)
                putExtra(EXTRA_TITLE, item.title)
                putExtra(EXTRA_BODY, item.body)
                putExtra(EXTRA_VEHICLE_ID, item.vehicleId)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                item.id,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                item.triggerAtMillis,
                pi,
            )
        }

        repository.saveScheduledIds(plannedIds)
    }
}
