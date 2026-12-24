package com.vidangereminder.app.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.vidangereminder.app.MainActivity
import com.vidangereminder.app.R
import com.vidangereminder.app.data.AppRepository
import com.vidangereminder.app.domain.ReminderPlanner
import java.util.concurrent.Executors

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        executor.execute {
            try {
                synchronized(AppRepository.lock) {
                    val repo = AppRepository(context)
                    val state = repo.loadState()
                    if (!ReminderScheduler.canNotify(context)) return@synchronized
                    val key = intent.getStringExtra(ReminderScheduler.EXTRA_KEY) ?: return@synchronized
                    // Re-read persisted state: cancelled, edited or already delivered reminders must not leak through.
                    val item = ReminderPlanner.planReminders(state, deliveredKeys = repo.deliveredKeys()).find { it.key == key }
                        ?: return@synchronized
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(ReminderScheduler.EXTRA_VEHICLE_ID, item.vehicleId)
                    }
                    val contentIntent = PendingIntent.getActivity(context, item.id, openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    val notification = NotificationCompat.Builder(context, ReminderPlanner.CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_vidange).setColor(0xFFA8DDA9.toInt())
                        .setContentTitle(item.title).setContentText(item.body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
                        .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
                        .setOnlyAlertOnce(true).setContentIntent(contentIntent).build()
                    if (android.os.Build.VERSION.SDK_INT >= 33 &&
                        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED) return@synchronized
                    try {
                        NotificationManagerCompat.from(context).notify(item.id, notification)
                    } catch (_: SecurityException) {
                        return@synchronized
                    }
                    repo.markDelivered(key)
                    ReminderScheduler.reconcile(context, state, repo)
                }
            } catch (e: Exception) {
                android.util.Log.e("VidangeReminder", "Could not deliver reminder", e)
            } finally { pending.finish() }
        }
    }
    companion object { val executor = Executors.newSingleThreadExecutor() }
}

