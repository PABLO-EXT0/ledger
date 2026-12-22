package com.daygroups.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.daygroups.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Feed(val versionName: String, val versionCode: Long, val apk: String, val sha256: String)

/** Pure helpers, unit-tested. */
object UpdateFeed {
    fun parse(text: String): Feed {
        val j = JSONObject(text)
        val f = Feed(j.getString("versionName"), j.getLong("versionCode"), j.getString("apk"), j.getString("sha256").lowercase())
        require(f.sha256.matches(Regex("[0-9a-f]{64}"))) { "bad sha256" }
        return f
    }

    fun isNewer(feed: Feed, current: Long) = feed.versionCode > current

    /**
     * The APK must be an https download from the releases of the same repository as the feed (GitHub redirects the
     * download itself to its CDN afterwards).
     */
    fun trusted(feedUrl: String, apk: String): Boolean {
        val feed = URL(feedUrl)
        val url = URL(apk)
        val releases = feed.path.substringBefore("/releases/") + "/releases/"
        return url.protocol == "https" && feed.protocol == "https" && url.authority.equals(feed.authority, ignoreCase = true) &&
            url.path.startsWith(releases, ignoreCase = true) && "/../" !in url.path
    }
}

/**
 * Checks the release feed at most once a day, downloads a newer APK into the cache, verifies its SHA-256
 * and exposes it as [ready]. Installing always goes through Android's own confirmation screen.
 */
object Updater {
    /** Set when a verified newer APK is waiting in the cache; the UI shows the "Update ready" prompt. */
    val ready = MutableStateFlow<Feed?>(null)

    private const val DAY = 24 * 60 * 60 * 1000L
    private fun dir(ctx: Context) = File(ctx.cacheDir, "update")
    private fun file(ctx: Context) = File(dir(ctx), "Ledger-android.apk")

    /** One check or download at a time: two would delete each other's files. */
    private val lock = Mutex()

    /** Debug builds have their own package name; the release APK would install next to them as a second app. */
    private fun testBuild(ctx: Context) = ctx.packageName.endsWith(".dev")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("updater", Context.MODE_PRIVATE)

    private fun installed(ctx: Context) = PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))

    /** On app open: silent, at most once a day, never throws. */
    suspend fun autoCheck(ctx: Context) {
        if (testBuild(ctx)) return
        withContext(Dispatchers.IO) { lock.withLock { runCatching { cleanup(ctx); offerCached(ctx) } } }
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        if (now - p.getLong("last", 0) < DAY) return
        if (run(ctx) !is Result.Failed) p.edit().putLong("last", now).apply()
    }

    /** Deletes a cached APK once the installed version has caught up with it (or it cannot be read). */
    private fun cleanup(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) { dir(ctx).deleteRecursively(); return }
        val cached = ctx.packageManager.getPackageArchiveInfo(f.path, 0)?.let(PackageInfoCompat::getLongVersionCode) ?: 0L
        if (cached <= installed(ctx)) dir(ctx).deleteRecursively()
    }

    /** Offers an APK already downloaded and checked, after the process was restarted. */
    private fun offerCached(ctx: Context) {
        val f = file(ctx)
        val feed = prefs(ctx).getString("feed", null)?.let { UpdateFeed.parse(it) } ?: return
        if (ready.value == null && f.exists() && UpdateFeed.isNewer(feed, installed(ctx)) && sha256(f) == feed.sha256) ready.value = feed
    }

    /** Settings button: ignores the daily limit and returns a message for the user. */
    suspend fun check(ctx: Context): String = if (testBuild(ctx)) "Test builds do not update themselves." else when (val r = run(ctx)) {
        is Result.Failed -> r.msg
        is Result.UpToDate -> "You are up to date."
        is Result.Ready -> "Version ${r.feed.versionName} (build ${r.feed.versionCode}) is ready to install."
    }

    private sealed interface Result {
        object UpToDate : Result
        class Ready(val feed: Feed) : Result
        class Failed(val msg: String) : Result
    }

    private suspend fun run(ctx: Context): Result = withContext(Dispatchers.IO) { lock.withLock { fetch(ctx) } }

    private fun fetch(ctx: Context): Result {
        try {
            val url = ctx.getString(R.string.update_feed)
            val text = get(url).use { it.readBytes() }.decodeToString()
            val feed = UpdateFeed.parse(text)
            if (!UpdateFeed.isNewer(feed, installed(ctx))) {
                dir(ctx).deleteRecursively(); ready.value = null
                return Result.UpToDate
            }
            if (!UpdateFeed.trusted(url, feed.apk)) return Result.Failed("Update feed looks wrong.")
            val f = file(ctx)
            if (!(f.exists() && sha256(f) == feed.sha256)) {
                dir(ctx).deleteRecursively(); dir(ctx).mkdirs()
                val part = File(dir(ctx), "download.part")
                get(feed.apk).use { i -> part.outputStream().use { o -> i.copyTo(o) } }
                if (sha256(part) != feed.sha256) { part.delete(); return Result.Failed("The download did not match its checksum, so it was discarded.") }
                if (!part.renameTo(f)) return Result.Failed("Could not save the download.")
            }
            prefs(ctx).edit().putString("feed", text).apply()
            ready.value = feed
            return Result.Ready(feed)
        } catch (e: Exception) {
            return Result.Failed("Could not check for updates. Check your connection.")
        }
    }

    private fun get(url: String): java.io.InputStream {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 30_000
        return c.inputStream
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Hands the verified file to Android's installer; sends the user to the "install unknown apps" switch first if needed. */
    fun install(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) { ready.value = null; return }
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.update", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
