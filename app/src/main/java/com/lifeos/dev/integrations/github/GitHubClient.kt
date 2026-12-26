package com.lifeos.dev.integrations.github

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class Section(val label: String, val path: String) {
    COMMITS("Commits", "commits?per_page=10"),
    PULLS("Pull requests", "pulls?state=open&per_page=10"),
    RUNS("Workflow runs", "actions/runs?per_page=10"),
    BRANCHES("Branches", "branches?per_page=20")
}

data class Row(val title: String, val detail: String)

/** note explains stale or missing data; rows then come from the cache, if any. */
data class Listing(val rows: List<Row>, val note: String? = null)

fun githubError(code: Int, remaining: String?) = when {
    code == 401 -> "GitHub rejected the token. It may have expired or been revoked."
    code == 429 || (code == 403 && remaining == "0") -> "GitHub rate limit reached. Try again later."
    code == 403 -> "The token lacks permission for this."
    code == 404 -> "Not found, or the token has no access."
    else -> "GitHub request failed (HTTP $code)."
}

class GitHubClient(context: Context) {
    // Private to the app and excluded from device backup
    private val cache = File(context.noBackupFilesDir, "github")

    fun clearCache() {
        cache.deleteRecursively()
    }

    suspend fun repositories(token: String) = load(token, "user/repos?sort=pushed&per_page=20") { body ->
        objects(JSONArray(body)).map {
            Row(it.getString("full_name"), if (it.getBoolean("private")) "Private" else "Public")
        }
    }

    suspend fun section(token: String, repo: String, section: Section) =
        load(token, "repos/$repo/${section.path}") { body ->
            val array = if (section == Section.RUNS) {
                JSONObject(body).getJSONArray("workflow_runs")
            } else {
                JSONArray(body)
            }
            objects(array).map { item ->
                when (section) {
                    Section.COMMITS -> {
                        val commit = item.getJSONObject("commit")
                        val author = commit.getJSONObject("author")
                        Row(
                            commit.getString("message").lineSequence().first(),
                            "${author.getString("name")} · ${author.getString("date").take(10)}"
                        )
                    }
                    Section.PULLS -> Row(item.getString("title"), "#${item.getInt("number")}")
                    Section.RUNS -> {
                        val result = if (item.isNull("conclusion")) item.getString("status")
                        else item.getString("conclusion")
                        Row(item.getString("name"), "$result · ${item.getString("head_branch")}")
                    }
                    Section.BRANCHES -> Row(item.getString("name"), "")
                }
            }
        }

    private fun objects(array: JSONArray) = List(array.length()) { array.getJSONObject(it) }

    /** Sends the saved ETag so unchanged data is not downloaded again. */
    private suspend fun load(token: String, path: String, parse: (String) -> List<Row>): Listing =
        withContext(Dispatchers.IO) {
            val file = File(cache, path.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            val tagFile = File(file.path + ".etag")
            fun cached(note: String?): Listing = try {
                if (!file.exists()) {
                    Listing(emptyList(), note)
                } else {
                    val saved = DateFormat.getDateTimeInstance().format(Date(file.lastModified()))
                    Listing(parse(file.readText()), note?.let { "$it Showing data saved $saved." })
                }
            } catch (e: JSONException) {
                Listing(emptyList(), "Saved data is unreadable.")
            }

            var connection: HttpURLConnection? = null
            try {
                val http = URL("https://api.github.com/$path").openConnection() as HttpURLConnection
                connection = http
                http.connectTimeout = 10_000
                http.readTimeout = 20_000
                http.instanceFollowRedirects = false
                http.setRequestProperty("Authorization", "Bearer $token")
                http.setRequestProperty("Accept", "application/vnd.github+json")
                http.setRequestProperty("User-Agent", "LifeOSDev")
                if (file.exists() && tagFile.exists()) {
                    http.setRequestProperty("If-None-Match", tagFile.readText())
                }
                when (val code = http.responseCode) {
                    200 -> {
                        val body = http.inputStream.bufferedReader().use { it.readText() }
                        val rows = parse(body)
                        cache.mkdirs()
                        file.writeText(body)
                        http.getHeaderField("ETag")?.let { tagFile.writeText(it) } ?: tagFile.delete()
                        Listing(rows)
                    }
                    304 -> cached(null)
                    else -> cached(githubError(code, http.getHeaderField("X-RateLimit-Remaining")))
                }
            } catch (e: IOException) {
                cached("Could not reach GitHub.")
            } catch (e: JSONException) {
                cached("GitHub sent a response I could not read.")
            } finally {
                connection?.disconnect()
            }
        }
}
