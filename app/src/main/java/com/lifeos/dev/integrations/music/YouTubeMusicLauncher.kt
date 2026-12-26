package com.lifeos.dev.integrations.music

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import java.net.URLEncoder

private const val PACKAGE = "com.google.android.apps.youtube.music"

fun musicSearchUrl(query: String) =
    "https://music.youtube.com/search?q=" + URLEncoder.encode(query.trim(), "UTF-8")

/** Reports only what LifeOS knows: a request was handed over, not that music is playing. */
enum class MusicResult(val message: String) {
    PLAY_REQUESTED("Asked YouTube Music to play that. Check it there."),
    SEARCH_OPENED("Opened the search in YouTube Music. Choose a result."),
    NOT_INSTALLED("YouTube Music is not installed or is disabled."),
    FAILED("Could not open YouTube Music.")
}

class YouTubeMusicLauncher(private val context: Context) {
    fun isInstalled(): Boolean = try {
        context.packageManager.getApplicationInfo(PACKAGE, 0).enabled
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Tries Android's standard "play from search" request, then falls back to search. */
    fun play(query: String): MusicResult {
        if (!isInstalled()) return MusicResult.NOT_INSTALLED
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(PACKAGE)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query)
        return if (start(intent)) MusicResult.PLAY_REQUESTED else search(query)
    }

    fun search(query: String): MusicResult {
        if (!isInstalled()) return MusicResult.NOT_INSTALLED
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(musicSearchUrl(query))).setPackage(PACKAGE)
        return if (start(intent)) MusicResult.SEARCH_OPENED else MusicResult.FAILED
    }

    fun openStorePage(): Boolean =
        start(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PACKAGE"))) ||
                start(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PACKAGE")))

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
