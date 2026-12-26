package com.lifeos.dev.feature.devops

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifeos.dev.core.automation.Trigger
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.security.SecretStore
import com.lifeos.dev.data.local.entity.EventEntity
import com.lifeos.dev.integrations.jenkins.JenkinsClient
import com.lifeos.dev.integrations.jenkins.Reply
import com.lifeos.dev.integrations.jenkins.isAllowedUrl
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

private const val JOBS = "api/json?tree=jobs[name,lastBuild[number,result,building],lastCompletedBuild[number,result]]"

private fun jobs(body: String): List<JSONObject> {
    val array = JSONObject(body).getJSONArray("jobs")
    return List(array.length()) { array.getJSONObject(it) }
}

/** Raises one BUILD_FAILED event per failed build, for the automation rules. */
private suspend fun recordFailures(context: Context, jobs: List<JSONObject>) {
    val seen = context.getSharedPreferences("jenkins_seen", Context.MODE_PRIVATE)
    jobs.forEach { job ->
        val build = job.optJSONObject("lastCompletedBuild") ?: return@forEach
        val id = "${job.getString("name")} #${build.getInt("number")}"
        if (build.optString("result") == "FAILURE" && !seen.contains(id)) {
            AppDatabase.get(context).automationDao().insertEvent(
                EventEntity(
                    type = Trigger.BUILD_FAILED.name, subject = id,
                    createdAt = System.currentTimeMillis(), status = "PENDING", attempts = 0, result = ""
                )
            )
            seen.edit().putBoolean(id, true).apply()
        }
    }
}

@Composable
fun JenkinsSection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jenkins", Context.MODE_PRIVATE) }
    val store = remember { SecretStore(context, "jenkins") }
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(prefs.getString("url", "").orEmpty()) }
    var user by remember { mutableStateOf(prefs.getString("user", "").orEmpty()) }
    var entry by remember { mutableStateOf("") }
    var token by remember { mutableStateOf(store.read()) }
    var job by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var log by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var refresh by remember { mutableIntStateOf(0) }
    val client = remember(url, user, token) { token?.let { JenkinsClient(url, user, it) } }

    LaunchedEffect(client, job, refresh) {
        val api = client ?: return@LaunchedEffect
        val selected = job
        val path = if (selected == null) JOBS
        else "${api.jobPath(selected)}/api/json?tree=builds[number,result,duration,timestamp]%7B0,10%7D"
        val key = "cache_$path"
        status = "Loading…"
        log = null
        rows = emptyList()
        val reply = api.get(path)
        val body = if (reply is Reply.Ok) reply.body else prefs.getString(key, null)
        status = when (reply) {
            is Reply.Ok -> "Server reachable (${reply.millis} ms)"
            is Reply.Error -> reply.message + if (body != null) " Showing saved data." else ""
        }
        if (body == null) return@LaunchedEffect
        try {
            if (selected == null) {
                val list = jobs(body)
                rows = list.map {
                    val last = it.optJSONObject("lastBuild")
                    val state = when {
                        last == null -> "never built"
                        last.optBoolean("building") -> "#${last.getInt("number")} running"
                        else -> "#${last.getInt("number")} ${last.optString("result")}"
                    }
                    it.getString("name") to state
                }
                if (reply is Reply.Ok) recordFailures(context, list)
            } else {
                val builds = JSONObject(body).getJSONArray("builds")
                rows = List(builds.length()) { i ->
                    val b = builds.getJSONObject(i)
                    val result = if (b.isNull("result")) "RUNNING" else b.getString("result")
                    val time = DateFormat.getDateTimeInstance().format(Date(b.getLong("timestamp")))
                    b.getInt("number").toString() to "$result · ${b.getLong("duration") / 1000} s · $time"
                }
            }
            if (reply is Reply.Ok) prefs.edit().putString(key, body).apply()
        } catch (e: JSONException) {
            status = "Jenkins sent a response I could not read."
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (token == null) {
            var address by remember { mutableStateOf(url) }
            var name by remember { mutableStateOf(user) }
            OutlinedTextField(address, { address = it }, label = { Text("Jenkins address") }, singleLine = true)
            OutlinedTextField(name, { name = it }, label = { Text("User") }, singleLine = true)
            OutlinedTextField(
                entry, { entry = it }, label = { Text("API token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            if (address.startsWith("http://")) {
                Text("http sends the token unencrypted. Use only on a network you trust.", color = MaterialTheme.colorScheme.error)
            }
            Button(enabled = isAllowedUrl(address) && name.isNotBlank() && entry.isNotBlank(), onClick = {
                prefs.edit().clear().putString("url", address.trim()).putString("user", name.trim()).apply()
                store.save(entry.trim())
                url = address.trim()
                user = name.trim()
                token = entry.trim()
                entry = ""
            }) { Text("Connect") }
            return@Column
        }
        Row {
            TextButton(onClick = { refresh++ }) { Text("Refresh") }
            if (job != null) TextButton(onClick = { job = null }) { Text("All jobs") }
            TextButton(onClick = {
                store.clear()
                prefs.edit().clear().apply()
                token = null
                job = null
            }) { Text("Disconnect") }
        }
        Text(status)
        job?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        val shown = log
        if (shown != null) {
            TextButton(onClick = { log = null }) { Text("Close log") }
            Text(shown, style = MaterialTheme.typography.bodySmall)
        } else {
            rows.forEach { (name, detail) ->
                Card(
                    onClick = {
                        val selected = job
                        if (selected == null) {
                            job = name
                        } else {
                            scope.launch {
                                val api = client ?: return@launch
                                log = when (val r = api.get("${api.jobPath(selected)}/$name/consoleText", 4_000)) {
                                    is Reply.Ok -> r.body
                                    is Reply.Error -> r.message
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(if (job == null) name else "Build #$name")
                        Text(detail, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
