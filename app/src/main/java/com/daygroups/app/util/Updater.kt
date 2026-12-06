package com.daygroups.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Manual update check against the GitHub release feed. Only runs when the user taps the button. */
object Updater {
    const val FEED = "https://github.com/PABLO-EXT0/ledger/releases/latest/download/latest.json"

    /** Returns a message for the user; opens the download in the browser when a newer build exists. */
    suspend fun check(ctx: Context): String = withContext(Dispatchers.IO) {
        try {
            val c = URL(FEED).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            val feed = try { JSONObject(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
            val latest = feed.getLong("versionCode")
            val apk = feed.getString("apk")
            val current = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
            if (latest <= current) return@withContext "You are up to date."
            // shortcut: only trusts our own https feed; the APK is installed by the system installer after the user opens it.
            if (!apk.startsWith("https://github.com/PABLO-EXT0/ledger/")) return@withContext "Update feed looks wrong."
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apk)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Version ${feed.getString("versionName")} (build $latest) found. Opening the download."
        } catch (e: Exception) {
            "Could not check for updates. Check your connection."
        }
    }
}
