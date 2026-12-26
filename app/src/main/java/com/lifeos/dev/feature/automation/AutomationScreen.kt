package com.lifeos.dev.feature.automation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.dev.core.automation.Action
import com.lifeos.dev.core.automation.Trigger
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.local.entity.RuleEntity
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun AutomationScreen() {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).automationDao() }
    val rules by remember { dao.observeRules() }.collectAsStateWithLifecycle(emptyList())
    val history by remember { dao.observeHistory() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var trigger by remember { mutableStateOf(Trigger.TASK_COMPLETED) }
    var action by remember { mutableStateOf(Action.CREATE_TASK) }
    var contains by remember { mutableStateOf("") }
    var actionText by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("When", style = MaterialTheme.typography.titleMedium)
        Trigger.entries.forEach {
            FilterChip(selected = trigger == it, onClick = { trigger = it }, label = { Text(it.label) })
        }
        OutlinedTextField(contains, { contains = it }, label = { Text("Title contains (optional)") })
        Text("Then", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action.entries.forEach {
                FilterChip(selected = action == it, onClick = { action = it }, label = { Text(it.label) })
            }
        }
        OutlinedTextField(actionText, { actionText = it }, label = { Text("Task title or message") })
        Button(
            enabled = actionText.isNotBlank(),
            onClick = {
                val rule = RuleEntity(
                    UUID.randomUUID().toString(), trigger.name, contains.trim(),
                    action.name, actionText.trim(), true, null
                )
                scope.launch { dao.saveRule(rule) }
                actionText = ""
                contains = ""
            }
        ) { Text("Add rule") }

        Text("Rules", style = MaterialTheme.typography.titleMedium)
        rules.forEach { rule ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(rule.enabled, { on -> scope.launch { dao.saveRule(rule.copy(enabled = on)) } })
                Text(
                    "${Trigger.valueOf(rule.trigger).label} → ${Action.valueOf(rule.action).label}: ${rule.actionText}",
                    Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                TextButton(onClick = { scope.launch { dao.deleteRule(rule.id) } }) { Text("Delete") }
            }
        }
        Text("Recent events", style = MaterialTheme.typography.titleMedium)
        history.forEach {
            Text("${it.type.lowercase().replace('_', ' ')}: ${it.subject} (${it.result.ifEmpty { it.status }})")
        }
    }
}
