package com.lifeos.dev.feature.monitoring

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.monitoring.Health
import com.lifeos.dev.core.monitoring.checkAll
import com.lifeos.dev.core.monitoring.scheduleHealthChecks
import com.lifeos.dev.data.local.entity.EndpointEntity
import com.lifeos.dev.integrations.jenkins.isAllowedUrl
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.launch

private fun time(at: Long) = DateFormat.getDateTimeInstance().format(Date(at))

@Composable
fun MonitoringScreen() {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).monitoringDao() }
    val endpoints by remember { dao.observeEndpoints() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(endpoints.isNotEmpty()) {
        if (endpoints.isNotEmpty()) scheduleHealthChecks(context, true)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(name, { name = it }, label = { Text("Service name") }, singleLine = true)
        OutlinedTextField(url, { url = it }, label = { Text("Health address") }, singleLine = true)
        Button(enabled = name.isNotBlank() && isAllowedUrl(url), onClick = {
            val endpoint = EndpointEntity(
                UUID.randomUUID().toString(), name.trim(), url.trim(), Health.UNKNOWN.name, 0, null
            )
            scope.launch { dao.save(endpoint) }
            name = ""
            url = ""
        }) { Text("Add") }
        Button(enabled = endpoints.isNotEmpty() && !checking, onClick = {
            checking = true
            scope.launch {
                message = if (checkAll(context)) "" else "The phone is offline, so nothing was checked."
                checking = false
            }
        }) { Text(if (checking) "Checking…" else "Check now") }
        Text(message)

        endpoints.forEach { endpoint ->
            val health = Health.valueOf(endpoint.state)
            Card(
                onClick = { selected = if (selected == endpoint.id) null else endpoint.id },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(endpoint.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        health.label + (endpoint.lastCheckedAt?.let { " · ${endpoint.lastMillis} ms · ${time(it)}" } ?: ""),
                        color = if (health.isDown) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface
                    )
                    if (selected == endpoint.id) {
                        val history by remember(endpoint.id) { dao.observeHistory(endpoint.id) }
                            .collectAsStateWithLifecycle(emptyList())
                        history.forEach {
                            Text("${time(it.checkedAt)}: ${Health.valueOf(it.state).label}, ${it.millis} ms")
                        }
                        TextButton(onClick = {
                            scope.launch {
                                dao.remove(endpoint.id)
                                if (dao.endpoints().isEmpty()) scheduleHealthChecks(context, false)
                            }
                        }) { Text("Remove") }
                    }
                }
            }
        }
    }
}
