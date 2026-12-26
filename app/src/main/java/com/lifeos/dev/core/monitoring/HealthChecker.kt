package com.lifeos.dev.core.monitoring

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.networking.ConnectivityObserver
import com.lifeos.dev.core.networking.ConnectivityState
import com.lifeos.dev.data.local.entity.CheckEntity
import com.lifeos.dev.integrations.jenkins.isAllowedUrl
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun probe(url: String): Pair<Health, Long> {
    var connection: HttpURLConnection? = null
    val start = System.currentTimeMillis()
    return try {
        require(isAllowedUrl(url))
        val http = URL(url).openConnection() as HttpURLConnection
        connection = http
        http.connectTimeout = 10_000
        http.readTimeout = 10_000
        http.instanceFollowRedirects = false
        val code = http.responseCode
        val millis = System.currentTimeMillis() - start
        classifyHealth(code, millis) to millis
    } catch (e: IOException) {
        Health.UNAVAILABLE to System.currentTimeMillis() - start
    } finally {
        connection?.disconnect()
    }
}

/** Returns false without recording anything if the phone itself is offline. */
suspend fun checkAll(context: Context): Boolean = withContext(Dispatchers.IO) {
    if (ConnectivityObserver(context).current() == ConnectivityState.OFFLINE) return@withContext false
    val dao = AppDatabase.get(context).monitoringDao()
    dao.endpoints().forEach { endpoint ->
        val (health, millis) = probe(endpoint.url)
        dao.record(
            CheckEntity(endpointId = endpoint.id, state = health.name, millis = millis,
                checkedAt = System.currentTimeMillis())
        )
        alertFor(Health.valueOf(endpoint.state), health)?.let { notify(context, endpoint.name, it) }
    }
    true
}

@SuppressLint("MissingPermission") // guarded by areNotificationsEnabled
private fun notify(context: Context, name: String, message: String) {
    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel("health", "Service health", NotificationManager.IMPORTANCE_HIGH)
    )
    manager.notify(
        name.hashCode(),
        NotificationCompat.Builder(context, "health")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("$name $message")
            .build()
    )
}

class HealthWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        checkAll(applicationContext)
        Result.success()
    } catch (e: SQLiteException) {
        Result.retry()
    }
}

/** 15 minutes is Android's shortest periodic interval, and runs may be delayed. */
fun scheduleHealthChecks(context: Context, enabled: Boolean) {
    val work = WorkManager.getInstance(context)
    if (!enabled) {
        work.cancelUniqueWork("health")
        return
    }
    work.enqueueUniquePeriodicWork(
        "health", ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<HealthWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
    )
}
