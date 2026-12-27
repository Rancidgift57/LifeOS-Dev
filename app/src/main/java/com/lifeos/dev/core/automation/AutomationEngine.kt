package com.lifeos.dev.core.automation

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifeos.dev.core.database.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AutomationEngine(private val context: Context) {
    private val dao = AppDatabase.get(context).automationDao()

    /** Processes events while the app is visible; earlier ones are picked up on opening. */
    suspend fun run() {
        dao.observePendingCount().collect {
            dao.pending().forEach { event ->
                try {
                    val goIds = withContext(Dispatchers.IO) {
                        goMatches(context, dao.enabledRules(), event.type, event.subject)
                    }
                    dao.process(event, System.currentTimeMillis(), goIds).forEach(::notify)
                } catch (e: SQLiteException) {
                    dao.markFailure(event.id)
                }
            }
        }
    }

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled
    private fun notify(text: String) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("automation", "Automation", NotificationManager.IMPORTANCE_DEFAULT)
        )
        manager.notify(
            text.hashCode(),
            NotificationCompat.Builder(context, "automation")
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("LifeOS automation")
                .setContentText(text)
                .build()
        )
    }
}
