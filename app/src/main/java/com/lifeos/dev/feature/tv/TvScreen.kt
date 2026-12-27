package com.lifeos.dev.feature.tv

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lifeos.dev.integrations.tv.LgTv
import com.lifeos.dev.integrations.tv.TvCommand
import com.lifeos.dev.integrations.tv.TvCommand.*
import com.lifeos.dev.integrations.tv.TvInfo
import com.lifeos.dev.integrations.tv.discoverTvs
import kotlinx.coroutines.launch

/** Unknown capabilities stay enabled; only a reported list can disable a button. */
private fun supported(command: TvCommand, info: TvInfo?): Boolean {
    val services = info?.services.orEmpty()
    val service = command.uri?.substringBefore('/') ?: return true
    return services.isEmpty() || service in services
}

private val LAYOUT = listOf(
    listOf(POWER_OFF, HOME, BACK), listOf(UP), listOf(LEFT, OK, RIGHT), listOf(DOWN),
    listOf(VOLUME_DOWN, VOLUME_UP), listOf(MUTE, UNMUTE),
    listOf(CHANNEL_DOWN, CHANNEL_UP), listOf(PLAY, PAUSE, STOP)
)

@Composable
fun TvScreen() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) } // bumps after adding, selecting or forgetting
    val tv = remember(version) { LgTv(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var ip by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<String>()) }
    var info by remember(tv.current?.id) { mutableStateOf<TvInfo?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }

    fun send(command: TvCommand) {
        busy = true
        status = if (tv.paired) "Sending…" else "Approve the request on your TV…"
        scope.launch {
            status = tv.send(command)
            busy = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        tv.list().forEach { item ->
            FilterChip(
                selected = item.id == tv.current?.id,
                onClick = { tv.select(item.id); version++ },
                label = { Text("${item.name} · ${item.ip}") }
            )
        }
        TextButton(enabled = !busy, onClick = {
            busy = true
            status = "Searching…"
            scope.launch {
                found = discoverTvs()
                status = if (found.isEmpty()) "No TV answered. Enter the address." else "Tap a TV to use its address."
                busy = false
            }
        }) { Text("Search for TVs") }
        found.forEach { TextButton(onClick = { ip = it }) { Text(it) } }
        OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. Bedroom") }, singleLine = true)
        OutlinedTextField(ip, { ip = it }, label = { Text("TV IP address") }, singleLine = true)
        OutlinedTextField(mac, { mac = it }, label = { Text("MAC address (for power on)") }, singleLine = true)
        Button(enabled = !busy, onClick = {
            if (tv.add(name, ip, mac)) {
                version++
                status = "Saved. Tap Check TV to pair."
            } else status = "Enter a home network address."
        }) { Text("Save TV") }
        if (tv.current != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    busy = true
                    status = if (tv.paired) "Checking…" else "Approve the request on your TV…"
                    scope.launch {
                        info = tv.info()
                        status = info?.let { "Connected ${it.model}" } ?: "Could not connect."
                        busy = false
                    }
                }) { Text("Check TV") }
                OutlinedButton(enabled = !busy, onClick = { scope.launch { status = tv.powerOn() } }) { Text("Power on") }
                TextButton(onClick = { tv.forget(); version++; status = "TV forgotten." }) { Text("Forget") }
            }
        }
        info?.inputs?.forEach { (id, label) ->
            TextButton(onClick = { scope.launch { status = tv.switchInput(id) } }) { Text("Input: $label") }
        }
        Text(status)
        LAYOUT.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { command ->
                    FilledTonalButton(
                        enabled = !busy && tv.current != null && supported(command, info),
                        onClick = { if (command == POWER_OFF) confirmOff = true else send(command) }
                    ) { Text(command.label) }
                }
            }
        }
    }

    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            text = { Text("Turn off the TV?") },
            confirmButton = { TextButton(onClick = { confirmOff = false; send(POWER_OFF) }) { Text("Turn off") } },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("Cancel") } }
        )
    }
}
