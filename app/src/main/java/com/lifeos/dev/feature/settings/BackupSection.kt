package com.lifeos.dev.feature.settings

import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.lifeos.dev.core.backup.BackupCrypto
import com.lifeos.dev.core.backup.exportData
import com.lifeos.dev.core.backup.mergeData
import com.lifeos.dev.core.backup.restoreData
import java.io.IOException
import java.security.GeneralSecurityException
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

@Composable
fun BackupSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passphrase by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JSONObject?>(null) }

    fun work(block: suspend () -> String) {
        busy = true
        status = "Working…"
        scope.launch {
            status = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: GeneralSecurityException) {
                "Wrong passphrase or damaged file."
            } catch (e: IOException) {
                "Could not read or write the file."
            } catch (e: JSONException) {
                "The backup contents are invalid."
            } catch (e: SQLiteException) {
                "Database error. Nothing was replaced."
            } catch (e: IllegalArgumentException) {
                e.message ?: "Invalid backup."
            }
            busy = false
        }
    }

    fun read(uri: Uri): ByteArray = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IOException("No stream")

    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && passphrase.length >= 10) work {
            val sealed = BackupCrypto.seal(exportData(context).toString().toByteArray(), passphrase)
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(sealed) }
                ?: throw IOException("No stream")
            BackupCrypto.open(read(uri), passphrase) // read back to verify
            "Backup saved and verified."
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            val backup = JSONObject(String(BackupCrypto.open(read(uri), passphrase)))
            val tables = backup.getJSONObject("tables")
            pending = backup
            "Backup from ${DateFormat.getDateTimeInstance().format(Date(backup.getLong("created")))}: " +
                    "${tables.getJSONArray("notes").length()} notes, " +
                    "${tables.getJSONArray("tasks").length()} tasks, " +
                    "${tables.getJSONArray("reminders").length()} reminders, " +
                    "${tables.getJSONArray("knowledge").length()} knowledge items."
        }
    }

    Text("Backup", style = MaterialTheme.typography.titleMedium)
    Text("If you forget the passphrase, the backup cannot be recovered.")
    OutlinedTextField(
        passphrase, { passphrase = it; pending = null },
        label = { Text("Passphrase (at least 10 characters)") },
        visualTransformation = PasswordVisualTransformation(), singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val ready = passphrase.length >= 10 && !busy
    Button(enabled = ready, onClick = { create.launch("lifeos-${System.currentTimeMillis()}.losb") }) {
        Text("Create backup")
    }
    OutlinedButton(enabled = ready, onClick = { pending = null; pick.launch(arrayOf("*/*")) }) {
        Text("Open backup")
    }
    Text(status)
    pending?.let { backup ->
        Button(enabled = !busy, onClick = {
            pending = null
            work {
                restoreData(context, backup)
                "Restore complete."
            }
        }) { Text("Replace all current data with this backup") }
        OutlinedButton(enabled = !busy, onClick = {
            pending = null
            work { mergeData(context, backup) }
        }) { Text("Merge into current data") }
    }
}
