package com.daygroups.app.ui.jelly

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.MutableContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.AndroidViewModel
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.daygroups.app.ui.theme.Area
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking

/**
 * The one web view with the start screens. It lives as long as the app is open, so that coming back from a page is
 * instant, and is made anew if its process dies. After too many failures, or without a usable WebView, [usable] turns
 * false and the app shows its own screens instead.
 */
class JellyHost(app: Application) : AndroidViewModel(app) {
    companion object {
        private const val HOST = WebViewAssetLoader.DEFAULT_DOMAIN
        private const val PATH = "/assets/jelly/"
        private const val START = "https://$HOST${PATH}index.html"
        /** The scripts need about this much; anything older is a phone whose WebView was never updated. */
        private const val OLDEST_CHROME = 80
        private const val MAX_FAILURES = 3
        private const val FAILURE_SPAN_MS = 5 * 60_000L
        /** A page that has not drawn anything after this long is not going to. */
        internal var patienceMs = 12_000L
        /** Only what is in the app: no network, no frames, no code from anywhere else. */
        private const val POLICY = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; " +
            "font-src 'self' data:; media-src 'self' data: blob:; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"

        private fun supported(ctx: Context): Boolean = try {
            val chrome = WebViewCompat.getCurrentWebViewPackage(ctx)?.versionName?.substringBefore('.')?.toIntOrNull()
            chrome != null && chrome >= OLDEST_CHROME && ctx.assets.list("jelly").orEmpty().contains("index.html")
        } catch (e: Exception) {
            false
        }

        /** Where a page may send the app, or null for anything it may not. */
        internal fun route(asked: String): String? = when {
            // One-day alarms have no page of their own; they are edited on the page of all alarms.
            Regex("alarmEdit/0/\\d{1,18}").matches(asked) -> "full/alarms"
            ROUTES.any { it.matches(asked) } -> asked
            else -> null
        }

        private val ROUTES = listOf(
            Regex("settings|help|trash|income|accounts|categories|reminders|shopping|history|prices"),
            Regex("(entry|product|group|groupEdit)/\\d{1,18}"), Regex("alarmEdit/\\d{1,18}/\\d{1,18}"),
            Regex("full/(alarms|routine|money|timer)"), Regex("permission/(notifications|exact|fullscreen|battery)")
        )

        private val SCENES = mapOf(
            "alarms" to Area.ALARMS, "group" to Area.ALARMS, "set" to Area.ALARMS, "routine" to Area.ROUTINE, "step" to Area.ROUTINE,
            "money" to Area.MONEY, "spend" to Area.MONEY, "timer" to Area.TIMER, "length" to Area.TIMER
        )

        private val ASKS = setOf("startTimer", "addAlarm", "toggleGroup", "toggleAlarm")
    }

    var usable by mutableStateOf(supported(app))
        private set
    /** Counts the web views made; a new number means the old one is gone. */
    var generation by mutableIntStateOf(0)
        private set
    /** The page has drawn its first frame. */
    var ready by mutableStateOf(false)
        private set
    /** That frame, or the scene asked for from outside, has reached the screen. */
    var visible by mutableStateOf(false)
        private set
    /** The area of the scene that is open, for the colour of pages without one of their own. */
    var area by mutableStateOf(Area.ALARMS)
        private set
    /** The scene lies on a dark ground, so the icons in the status bar have to be light. */
    var dark by mutableStateOf(Area.ALARMS.colors.dark)
        private set

    /** Set by the screen that shows the page. */
    var onOpen: (String) -> Unit = {}
    var onAskNotifications: () -> Unit = {}

    private val main = Handler(Looper.getMainLooper())
    private val debug = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    private val failures = ArrayDeque<Long>()
    private var page: WebView? = null
    private var going: String? = null
    private var shown = false

    private val loader = WebViewAssetLoader.Builder().setDomain(HOST).addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(app)).build()

    // ---- the page -----------------------------------------------------------------------------

    /** The web view, attached to nothing. Null if there is no making one, and then [usable] is false. */
    fun view(activity: Context): WebView? {
        page?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            (it.context as MutableContextWrapper).baseContext = activity
            return it
        }
        // The provider can be missing or in the middle of an update, and says so with whatever exception it likes.
        return try { make(MutableContextWrapper(activity)).also { page = it; it.loadUrl(START) } } catch (e: Exception) {
            Log.e("Ledger", "no web view", e)
            usable = false
            null
        }
    }

    /** Lets go of the activity, which may be about to be destroyed. */
    fun release(view: View) {
        (view.context as? MutableContextWrapper)?.baseContext = getApplication<Application>()
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun make(ctx: MutableContextWrapper) = WebView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(Area.ALARMS.colors.card.toArgb())
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        isHapticFeedbackEnabled = false
        // Nothing to select on a screen of buttons, except in a field.
        setOnLongClickListener { hitTestResult.type != WebView.HitTestResult.EDIT_TEXT_TYPE }
        // The page gets the insets in its snapshot; the web view must not make room for them a second time.
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            setSupportZoom(false)
            builtInZoomControls = false
            textZoom = 100
        }
        if (Build.VERSION.SDK_INT in 29..32 && WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDark(settings, WebSettingsCompat.FORCE_DARK_OFF)
        }
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
        WebView.setWebContentsDebuggingEnabled(debug)
        webViewClient = Client()
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (debug) Log.d("Ledger", "${m.sourceId()?.substringAfterLast('/')}:${m.lineNumber()} ${m.message()}")
                return true
            }
        }
        addJavascriptInterface(Bridge(this), "LedgerApp")
    }

    private inner class Client : WebViewClient() {
        private fun refuse(code: Int, reason: String) =
            WebResourceResponse("text/plain", "utf-8", code, reason, emptyMap(), ByteArrayInputStream(ByteArray(0)))

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url
            if (url.scheme == "data" || url.scheme == "blob") return null
            if (url.scheme != "https" || url.host != HOST || url.path?.startsWith(PATH) != true) return refuse(403, "Blocked")
            val file = loader.shouldInterceptRequest(url)?.takeIf { it.data != null } ?: return refuse(404, "Missing")
            file.responseHeaders = file.responseHeaders.orEmpty() + mapOf("Content-Security-Policy" to POLICY, "Cache-Control" to "no-store")
            return file
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // The system may end it to get memory back while the app is behind others. That is no fault of the page.
            if (view === page) drop(detail.didCrash() || shown)
            return true
        }
    }

    private fun drop(failed: Boolean) {
        val old = page ?: return
        page = null
        ready = false
        visible = false
        (old.parent as? ViewGroup)?.removeView(old)
        old.destroy()
        if (failed) {
            val now = SystemClock.elapsedRealtime()
            failures.removeAll { now - it > FAILURE_SPAN_MS }
            failures.addLast(now)
            if (failures.size >= MAX_FAILURES) usable = false
        }
        generation++
    }

    /** The page did not come up in time: it gets one more try. */
    fun late() {
        if (ready || page == null) return
        Log.e("Ledger", "the page did not draw")
        failures.addLast(SystemClock.elapsedRealtime()) // counts twice, because it takes so long to notice
        drop(true)
    }

    /** Covered or behind other apps, the page neither draws nor runs. */
    fun show(on: Boolean) {
        shown = on
        page?.apply {
            visibility = if (on) View.VISIBLE else View.INVISIBLE
            if (on) onResume() else onPause()
        }
    }

    override fun onCleared() {
        page?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        page = null
    }

    // ---- to the page --------------------------------------------------------------------------

    /** The page takes the state itself, so what it gets is never older than the answer to its own last action. */
    fun push() {
        if (ready) page?.evaluateJavascript("window.LedgerPush&&LedgerPush(LedgerApp.state(),'push')", null)
    }

    /** Opens a scene from outside: "alarms", "routine", "money", "timer", "spend", "newtimer". */
    fun go(where: String) {
        if (!ready) { going = where; return }
        page?.evaluateJavascript("window.LedgerGo&&LedgerGo('$where')", null)
    }

    /** Asks the page to go one step back, and calls [leave] if it is at the start or does not answer. */
    fun back(leave: () -> Unit) {
        val p = page
        if (p == null || !ready) return leave()
        var over = false
        val giveUp = Runnable { if (!over) { over = true; leave() } }
        main.postDelayed(giveUp, 600)
        p.evaluateJavascript("!!(window.LedgerBack&&LedgerBack())") { handled ->
            main.removeCallbacks(giveUp)
            if (!over) { over = true; if (handled != "true") leave() }
        }
    }

    // ---- from the page ------------------------------------------------------------------------

    /** The object LedgerApp of the page. Its methods run on a thread of the web view, one at a time. */
    @Suppress("unused") // called by name from the page, see proguard-rules.pro
    inner class Bridge(private val view: WebView) {
        private fun ui(block: () -> Unit) { main.post { if (view === page) block() } }

        private fun answer(block: suspend () -> String): String = try { runBlocking { block() } } catch (e: Exception) {
            Log.e("Ledger", "bridge", e)
            "null"
        }

        @JavascriptInterface fun state(): String = answer { JellyCore.state() }

        @JavascriptInterface fun act(name: String?, args: String?): String = answer {
            JellyCore.act(name.orEmpty(), args.orEmpty()).also {
                val head = it.substringBefore("\"state\":")
                if (name in ASKS && "\"ok\":true" in head && "\"on\":false" !in head) ui { onAskNotifications() }
            }
        }

        @JavascriptInterface fun open(asked: String?) {
            val to = route(asked.orEmpty())
            if (to == null) Log.w("Ledger", "no such page") else ui { onOpen(to) }
        }

        @JavascriptInterface fun buzz(kind: String?) = ui {
            val effect = when (kind) {
                "tick" -> HapticFeedbackConstants.CLOCK_TICK
                "press" -> HapticFeedbackConstants.VIRTUAL_KEY
                "thud" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
                else -> return@ui
            }
            view.rootView.performHapticFeedback(effect)
        }

        @JavascriptInterface fun ready() = ui {
            ready = true
            going?.let { going = null; go(it) }
            // After the page has gone where it was asked to, so that the start screen does not flash by.
            view.evaluateJavascript("1") {
                view.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) { if (view === page) visible = true }
                })
            }
            // Behind another page nothing is drawn, and the callback may wait for long.
            main.postDelayed({ if (view === page) visible = true }, 1500)
        }

        @JavascriptInterface fun scene(name: String?, isDark: Boolean) = ui {
            SCENES[name]?.let { area = it }
            if (name == "routine") onAskNotifications() // its reminders need them, as on the page of the app
            dark = isDark
        }
    }
}
