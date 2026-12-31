package com.daygroups.app

import android.content.Intent
import android.content.pm.PackageInfo
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.ui.jelly.JellyHost
import com.daygroups.app.ui.theme.Look
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowWebView

/** The app around its web screens. The page itself does not run here: what it would call is called by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-440dpi")
class JellyWindowTest {
    private var opened: ActivityController<MainActivity>? = null

    /** Lets the last frame come, because Compose waits for it for ever in the next test if it never does. */
    @After fun close() {
        opened?.pause()?.stop()?.destroy()
        opened = null
        run(300)
    }

    private fun run(ms: Long) = repeat((ms / 16).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS)
        Thread.sleep(1)
    }

    /** Waits in earnest, because delays inside the screens go by the real clock. */
    private fun until(what: String, ms: Long = 10_000, met: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!met()) { if (System.currentTimeMillis() > end) throw AssertionError("Not in time: $what"); run(16) }
    }

    private fun start(chrome: String?, intent: Intent? = null): MainActivity {
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        ShadowWebView.setCurrentWebViewPackage(chrome?.let { PackageInfo().apply { packageName = "com.google.android.webview"; versionName = it } })
        // Jelly is put away, so no setting leads here; the test keeps its code working.
        Look.set(RuntimeEnvironment.getApplication(), Look.JELLY)
        val c = if (intent == null) Robolectric.buildActivity(MainActivity::class.java) else Robolectric.buildActivity(MainActivity::class.java, intent)
        opened = c
        return c.setup().get().also { run(600) }
    }

    private fun web(v: View): WebView? = v as? WebView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { web(g.getChildAt(it)) } }
    private fun MainActivity.web() = web(window.decorView)
    private fun hasPage() = "index.html" in RuntimeEnvironment.getApplication().assets.list("jelly").orEmpty()

    /** Calls [name] the way the web view does, from another thread. */
    private fun WebView.call(name: String, vararg args: Any): Any? {
        val o = shadowOf(this).getJavascriptInterface("LedgerApp")
        val m = o.javaClass.methods.single { it.name == name && it.parameterCount == args.size }
        var r: Any? = null
        var over = false
        thread(isDaemon = true) { try { r = m.invoke(o, *args) } finally { over = true } }
        val end = System.currentTimeMillis() + 30_000
        while (!over) { check(System.currentTimeMillis() < end) { "$name hangs" }; run(16) }
        run(100)
        return r
    }

    @Test fun `without a web view, or with one too old, the app shows its own screens`() {
        assertNull(start(null).web())
        close()
        assertNull(start("74.0.3729.185").web())
    }

    @Test fun `the page is shown, answered and told of changes`() {
        assumeTrue(hasPage())
        val activity = start("120.0.6099.230")
        val w = activity.web()!!
        val shadow = shadowOf(w)
        assertEquals("https://appassets.androidplatform.net/assets/jelly/index.html", shadow.lastLoadedUrl)
        assertEquals(activity.window.decorView.run { width to height }, (w.parent as View).run { width to height })
        assertTrue(JSONObject(w.call("state") as String).has("alarms"))
        w.call("ready")
        run(300)
        val answer = JSONObject(w.call("act", "startTimer", "[60,\"Tea\"]") as String)
        assertTrue(answer.getBoolean("ok"))
        run(300)
        w.evaluateJavascript("none", null)
        // Somebody else changes something: the widget, a notification, a page of the app.
        val other = thread(isDaemon = true) { kotlinx.coroutines.runBlocking { Repo.saveDayAlarm(0, 6, 30, "Elsewhere") } }
        until("push") { "LedgerPush" in shadow.lastEvaluatedJavascript }
        // Seen through to its end: left behind, it keeps the scheduler's lock and a later test class waits for ever.
        until("saved") { !other.isAlive }
    }

    @Test fun `a page of the app opens over the web view and back returns to it`() {
        assumeTrue(hasPage())
        val activity = start("120.0.6099.230")
        val w = activity.web()!!
        w.call("state")
        w.call("ready")
        for (to in listOf("full/alarms", "full/routine", "full/money", "full/timer", "settings", "shopping", "history", "entry/0", "product/0", "groupEdit/0")) {
            w.call("open", to)
            until(to) { w.visibility == View.INVISIBLE }
            run(300)
            activity.onBackPressedDispatcher.onBackPressed()
            until("back from $to") { w.visibility == View.VISIBLE }
            run(300)
        }
        w.call("open", "javascript:alert(1)")
        run(300)
        assertEquals(View.VISIBLE, w.visibility)
        // At the start of the page, back leaves the app without ending it.
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue("LedgerBack" in shadowOf(w).lastEvaluatedJavascript)
        run(800)
        assertTrue(!activity.isFinishing)
    }

    @Test fun `a page that never draws makes way for the app's own screens`() {
        assumeTrue(hasPage())
        val usual = JellyHost.patienceMs
        JellyHost.patienceMs = 700
        try {
            val activity = start("120.0.6099.230")
            val first = activity.web()
            assertNotNull(first)
            until("a second try") { activity.web().let { it != null && it !== first } }
            until("the app's own screens") { activity.web() == null }
        } finally {
            JellyHost.patienceMs = usual
        }
    }

    @Test fun `the web view survives the activity`() {
        assumeTrue(hasPage())
        val w = start("120.0.6099.230").web()!!
        val first = opened!!.get()
        opened!!.configurationChange(Configuration(first.resources.configuration).apply { uiMode = uiMode xor (Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_NIGHT_NO) })
        opened!!.visible() // Robolectric leaves the new window out
        run(300)
        val second = opened!!.get()
        assertTrue(first !== second)
        until("the same web view") { second.web() === w }
    }

    @Test fun `only known pages can be asked for`() {
        for (ok in listOf("settings", "transfer", "entry/12", "alarmEdit/3/0", "permission/exact", "full/money")) assertEquals(ok, JellyHost.route(ok))
        assertEquals("full/alarms", JellyHost.route("alarmEdit/0/1000000000005"))
        for (bad in listOf("", "home", "entry/", "entry/-1", "entry/1/2", "full/x", "settings/../x", "https://example.com", "entry/${"9".repeat(40)}")) assertNull(bad, JellyHost.route(bad))
    }
}
