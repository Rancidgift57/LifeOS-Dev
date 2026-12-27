package com.lifeos.dev.feature.notes

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LIMIT = 20L * 1024 * 1024

fun attachmentFolder(context: Context, noteId: String) = File(context.filesDir, "attachments/$noteId")

/** Copies the chosen file into app storage, stopping at the size limit. */
private fun copy(context: Context, uri: Uri, folder: File) {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "file"
    folder.mkdirs()
    val target = File(folder, "${System.currentTimeMillis()}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)}")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(8_192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > LIMIT) throw IOException("File is larger than 20 MB")
                    output.write(buffer, 0, count)
                }
            }
        } ?: throw IOException("Cannot read file")
    } catch (e: IOException) {
        target.delete()
        throw e
    }
}

@Composable
fun Attachments(noteId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = remember(noteId) { attachmentFolder(context, noteId) }
    var files by remember { mutableStateOf(folder.listFiles().orEmpty().toList()) }
    var message by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = try {
                withContext(Dispatchers.IO) { copy(context, uri, folder) }
                ""
            } catch (e: IOException) {
                e.message ?: "Could not attach the file."
            }
            files = folder.listFiles().orEmpty().toList()
        }
    }
    TextButton(onClick = { pick.launch(arrayOf("image/*", "application/pdf", "text/*")) }) { Text("Attach file") }
    files.forEach { file ->
        Row {
            TextButton(onClick = {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, context.contentResolver.getType(uri))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    )
                } catch (e: ActivityNotFoundException) {
                    message = "No app can open this file."
                }
            }) { Text(file.name.substringAfter('_')) }
            TextButton(onClick = {
                file.delete()
                files = folder.listFiles().orEmpty().toList()
            }) { Text("Remove") }
        }
    }
    Text(message)
}
