package com.lifeos.dev.integrations.jenkins

import android.util.Base64
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** https anywhere; http only to private addresses, where the token travels unencrypted. */
fun isAllowedUrl(url: String): Boolean {
    val uri = try { URI(url.trim()) } catch (e: java.net.URISyntaxException) { return false }
    val host = uri.host ?: return false
    if (uri.userInfo != null) return false
    if (uri.scheme == "https") return true
    val private = Regex("(10(\\.\\d{1,3}){3})|(192\\.168(\\.\\d{1,3}){2})|(172\\.(1[6-9]|2\\d|3[01])(\\.\\d{1,3}){2})")
    return uri.scheme == "http" && private.matches(host)
}

sealed interface Reply {
    data class Ok(val body: String, val millis: Long) : Reply
    data class Error(val message: String) : Reply
}

class JenkinsClient(private val baseUrl: String, private val user: String, private val token: String) {

    fun jobPath(name: String) = "job/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    /** keep limits memory use: only the last characters of a long console log are returned. */
    suspend fun get(path: String, keep: Int = 500_000): Reply = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            if (!isAllowedUrl(baseUrl)) return@withContext Reply.Error("This address is not allowed.")
            val start = System.currentTimeMillis()
            val http = URL(baseUrl.trim().trimEnd('/') + "/" + path).openConnection() as HttpURLConnection
            connection = http
            http.connectTimeout = 10_000
            http.readTimeout = 20_000
            http.instanceFollowRedirects = false
            val auth = Base64.encodeToString("$user:$token".toByteArray(), Base64.NO_WRAP)
            http.setRequestProperty("Authorization", "Basic $auth")
            when (val code = http.responseCode) {
                200 -> {
                    val text = StringBuilder()
                    val buffer = CharArray(8_192)
                    http.inputStream.reader().use { reader ->
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            text.append(buffer, 0, count)
                            if (text.length > keep * 2) text.delete(0, text.length - keep)
                        }
                    }
                    Reply.Ok(text.toString().takeLast(keep), System.currentTimeMillis() - start)
                }
                401, 403 -> Reply.Error("Jenkins rejected the user or token.")
                404 -> Reply.Error("Not found. Check the address.")
                else -> Reply.Error("Jenkins answered HTTP $code.")
            }
        } catch (e: IOException) {
            Reply.Error("Could not reach Jenkins: ${e.message}")
        } finally {
            connection?.disconnect()
        }
    }
}
