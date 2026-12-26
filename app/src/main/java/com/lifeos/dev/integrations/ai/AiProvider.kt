package com.lifeos.dev.integrations.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class AiRequest(val prompt: String)

sealed interface AiResponse {
    data class Success(val text: String, val totalTokens: Int) : AiResponse
    data class Failure(val message: String) : AiResponse
}

interface AiProvider {
    suspend fun generateResponse(request: AiRequest): AiResponse
}

fun httpError(code: Int, retryAfter: String?): String = when (code) {
    401, 403 -> "The API key was rejected."
    404 -> "Endpoint or model not found. Check Settings."
    429 -> "Rate or quota limit reached." +
            (retryAfter?.let { " Try again in $it seconds." } ?: " Try again later.")
    in 500..599 -> "The AI provider is having problems (HTTP $code)."
    else -> "The request failed (HTTP $code)."
}

/** For any service with an OpenAI-style chat completions endpoint. */
class OpenAiCompatibleProvider(
    private val endpoint: String,
    private val model: String,
    private val apiKey: String
) : AiProvider {
    override suspend fun generateResponse(request: AiRequest): AiResponse = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = URL(endpoint)
            if (url.protocol != "https") return@withContext AiResponse.Failure("The endpoint must use https.")
            val body = JSONObject()
                .put("model", model)
                .put("max_completion_tokens", 1500)
                .put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", request.prompt))
                )
            val http = url.openConnection() as HttpURLConnection
            connection = http
            http.requestMethod = "POST"
            http.connectTimeout = 10_000
            http.readTimeout = 30_000
            http.instanceFollowRedirects = false // never forward the key elsewhere
            http.doOutput = true
            http.setRequestProperty("Authorization", "Bearer $apiKey")
            http.setRequestProperty("Content-Type", "application/json")
            http.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = http.responseCode
            if (code != 200) {
                return@withContext AiResponse.Failure(httpError(code, http.getHeaderField("Retry-After")))
            }
            val json = JSONObject(http.inputStream.bufferedReader().use { it.readText() })
            val message = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val text = if (message.isNull("content")) "" else message.getString("content").trim()
            if (text.isEmpty()) {
                AiResponse.Failure("The provider returned an empty answer.")
            } else {
                AiResponse.Success(text, json.optJSONObject("usage")?.optInt("total_tokens") ?: 0)
            }
        } catch (e: SocketTimeoutException) {
            AiResponse.Failure("The AI request timed out.")
        } catch (e: IOException) {
            AiResponse.Failure("Could not reach the AI provider.")
        } catch (e: JSONException) {
            AiResponse.Failure("The provider sent a response I could not read.")
        } finally {
            connection?.disconnect()
        }
    }
}
