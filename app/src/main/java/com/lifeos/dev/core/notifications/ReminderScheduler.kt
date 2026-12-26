package com.lifeos.dev.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.lifeos.dev.domain.model.Reminder

const val ACTION_FIRE = "com.lifeos.dev.FIRE"
const val ACTION_SNOOZE = "com.lifeos.dev.SNOOZE"
const val ACTION_DONE = "com.lifeos.dev.DONE"

/** False for completed reminders and for an old alarm of a reminder moved to later. */
fun shouldNotify(reminder: Reminder, now: Long) =
    !reminder.completed && reminder.scheduledAt <= now + 1_000

fun reminderIntent(context: Context, action: String, id: String): PendingIntent =
    PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("lifeos://reminder/$id")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(reminder: Reminder) {
        if (reminder.completed) return cancel(reminder.id)
        val intent = reminderIntent(context, ACTION_FIRE, reminder.id)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.scheduledAt, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.scheduledAt, intent)
        }
    }

    fun cancel(id: String) {
        alarms.cancel(reminderIntent(context, ACTION_FIRE, id))
    }
}
