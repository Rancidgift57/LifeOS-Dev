package com.lifeos.dev.core.notifications

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifeos.dev.MainActivity
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.repository.ReminderRepositoryImpl
import com.lifeos.dev.domain.model.Reminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val CHANNEL = "reminders"

private fun BroadcastReceiver.inBackground(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try { block() } finally { pending.finish() }
    }
}

private fun repository(context: Context) =
    ReminderRepositoryImpl(AppDatabase.get(context).reminderDao())

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment ?: return
        inBackground {
            val repository = repository(context)
            val reminder = repository.getReminder(id) ?: return@inBackground
            val manager = NotificationManagerCompat.from(context)
            when (intent.action) {
                ACTION_FIRE ->
                    if (shouldNotify(reminder, System.currentTimeMillis())) show(context, reminder)
                ACTION_SNOOZE -> {
                    val later = reminder.copy(scheduledAt = System.currentTimeMillis() + 10 * 60_000)
                    repository.saveReminder(later)
                    ReminderScheduler(context).schedule(later)
                    manager.cancel(id.hashCode())
                }
                ACTION_DONE -> {
                    repository.saveReminder(reminder.copy(completed = true))
                    ReminderScheduler(context).cancel(id)
                    manager.cancel(id.hashCode())
                }
            }
            Unit
        }
    }

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled
    private fun show(context: Context, reminder: Reminder) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            reminder.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(reminder.title)
                .setContentText(reminder.description)
                .setContentIntent(open)
                .addAction(0, "Snooze 10 min", reminderIntent(context, ACTION_SNOOZE, reminder.id))
                .addAction(0, "Done", reminderIntent(context, ACTION_DONE, reminder.id))
                .build()
        )
    }
}

/** Alarms are lost on reboot, so rebuild them from the database. Missed ones fire at once. */
class BootReceiver : BroadcastReceiver() {
    private val handled = setOf(
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in handled) return
        inBackground {
            val scheduler = ReminderScheduler(context)
            repository(context).observeReminders().first().forEach { scheduler.schedule(it) }
        }
    }
}
