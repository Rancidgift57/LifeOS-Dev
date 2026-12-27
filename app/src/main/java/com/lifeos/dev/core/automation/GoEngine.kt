package com.lifeos.dev.core.automation

import android.content.Context
import com.lifeos.dev.data.local.entity.RuleEntity
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Runs the Go rule engine as a short-lived process. Returns the matching rule ids, or null
 * when Go is unavailable (for example on an x86 emulator), so Kotlin matching is used.
 */
fun goMatches(context: Context, rules: List<RuleEntity>, type: String, subject: String): Set<String>? {
    val binary = File(context.applicationInfo.nativeLibraryDir, "libgoengine.so")
    if (!binary.canExecute()) return null
    var process: Process? = null
    return try {
        val array = JSONArray()
        rules.forEach {
            array.put(
                JSONObject().put("id", it.id).put("trigger", it.trigger).put("containsText", it.containsText)
                    .put("action", it.action).put("actionText", it.actionText).put("enabled", it.enabled)
            )
        }
        val input = JSONObject().put("rules", array)
            .put("event", JSONObject().put("type", type).put("subject", subject))
        val running = ProcessBuilder(binary.path, "-eval").start()
        process = running
        running.outputStream.use { it.write(input.toString().toByteArray()) }
        if (!running.waitFor(3, TimeUnit.SECONDS) || running.exitValue() != 0) return null
        val actions = JSONArray(running.inputStream.bufferedReader().use { it.readText() })
        List(actions.length()) { actions.getJSONObject(it).getString("ruleId") }.toSet()
    } catch (e: IOException) {
        null
    } catch (e: JSONException) {
        null
    } finally {
        process?.destroy()
    }
}
