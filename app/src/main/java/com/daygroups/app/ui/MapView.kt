package com.daygroups.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MIN_ZOOM = 2.0
private const val MAX_ZOOM = 18.0
private const val METRES_AROUND = 40_075_016.0

/** Where the map looks. [x] and [y] are shares of the world's width and height, from its top left. */
@Stable
class MapState(lat: Double, lon: Double, zoom: Double) {
    var x by mutableDoubleStateOf(0.0)
    var y by mutableDoubleStateOf(0.0)
    var zoom by mutableDoubleStateOf(zoom)

    val lat get() = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))
    val lon get() = x * 360 - 180

    init { move(lat, lon) }

    fun move(lat: Double, lon: Double, zoom: Double = this.zoom) {
        val r = Math.toRadians(lat.coerceIn(-85.0, 85.0))
        x = (lon + 180) / 360
        y = (1 - ln(tan(r) + 1 / cos(r)) / PI) / 2
        this.zoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }
}

/**
 * OpenStreetMap's tiles. Each one seen is kept on the phone and drawn from there from then on, so places looked at
 * before show without internet. The network is used only while the map is on the screen.
 */
internal object Tiles {
    private const val SERVER = "https://tile.openstreetmap.org"
    private const val KEEP_BYTES = 80L * 1024 * 1024
    const val AGENT = "Ledger-Android/1.0"

    private val memory = object : LruCache<String, ImageBitmap>(48) {}
    private var trimmed = false

    private fun dir(ctx: Context) = File(ctx.filesDir, "maps")

    fun get(key: String): ImageBitmap? = memory.get(key)

    fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** True once [key] ("z/x/y") is in memory. */
    fun load(ctx: Context, key: String): Boolean {
        if (memory.get(key) != null) return true
        val file = File(dir(ctx), "$key.png")
        try {
            if (!file.exists()) {
                if (!online(ctx)) return false
                val c = URL("$SERVER/$key.png").openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("User-Agent", AGENT)
                try {
                    if (c.responseCode != 200) return false
                    file.parentFile?.mkdirs()
                    val part = File(file.path + ".part")
                    c.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
                    part.renameTo(file)
                } finally {
                    c.disconnect()
                }
            }
            val bitmap = BitmapFactory.decodeFile(file.path)?.let(::night) ?: run { file.delete(); return false }
            memory.put(key, bitmap.asImageBitmap())
            return true
        } catch (e: Exception) {
            return false
        }
    }

    /** How light each lightness of the day map becomes at night: the ground goes dark, streets and names stay readable. */
    private val NIGHT = listOf(0 to 225, 110 to 165, 170 to 60, 215 to 52, 238 to 30, 246 to 40, 255 to 108).let { points ->
        IntArray(256) { l ->
            val (low, high) = points.zipWithNext().first { l <= it.second.first }
            low.second + (high.second - low.second) * (l - low.first) / (high.first - low.first)
        }
    }

    /** The tile turned dark: each point moved to its night lightness with its colour kept, so water stays blue. */
    private fun night(day: Bitmap): Bitmap {
        val w = day.width
        val h = day.height
        val pixels = IntArray(w * h)
        day.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = c shr 16 and 0xFF
            val g = c shr 8 and 0xFF
            val b = c and 0xFF
            val l = (r * 77 + g * 150 + b * 29) shr 8
            val shift = NIGHT[l] - l
            pixels[i] = (0xFF shl 24) or ((r + shift).coerceIn(0, 255) shl 16) or
                ((g + shift).coerceIn(0, 255) shl 8) or (b + shift).coerceIn(0, 255)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Drops the oldest once the kept map grows past its room. */
    fun trim(ctx: Context) {
        if (trimmed) return
        trimmed = true
        val files = dir(ctx).walk().filter { it.isFile }.toList()
        var size = files.sumOf { it.length() }
        for (f in files.sortedBy { it.lastModified() }) {
            if (size <= KEEP_BYTES) break
            size -= f.length()
            f.delete()
        }
    }
}

/**
 * A map with the chosen point fixed in its middle: dragging moves the map under it. The ring is [radius] metres.
 * [me] is where the phone is, if known.
 */
@Composable
fun MapView(state: MapState, radius: Int, accent: Color, me: Pair<Double, Double>?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val density = LocalDensity.current
    // A tile drawn at its own size is too small to read on a dense screen.
    val tile = 256f * density.density.coerceAtMost(2f)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var arrived by remember { mutableIntStateOf(0) }

    /** The tiles in view, as (column, row, key) at the whole zoom below the current one. */
    fun visible(z: Int): List<Triple<Int, Int, String>> {
        val n = 1 shl z
        val side = tile * 2.0.pow(state.zoom - z)
        val cx = state.x * n
        val cy = state.y * n
        val halfW = size.width / 2 / side
        val halfH = size.height / 2 / side
        return (floor(cx - halfW).toInt()..floor(cx + halfW).toInt()).flatMap { i ->
            (floor(cy - halfH).toInt()..floor(cy + halfH).toInt()).filter { it in 0 until n }
                .map { j -> Triple(i, j, "$z/${Math.floorMod(i, n)}/$j") }
        }
    }

    val z = floor(state.zoom).toInt()
    val wanted = if (size == IntSize.Zero) emptyList() else visible(z).map { it.third }
    LaunchedEffect(wanted) {
        delay(120) // not for tiles that only fly past
        withContext(Dispatchers.IO) {
            Tiles.trim(ctx)
            wanted.filter { Tiles.get(it) == null }.chunked(2).forEach { pair ->
                coroutineScope { pair.map { async { if (Tiles.load(ctx, it)) arrived++ } }.awaitAll() }
            }
        }
    }

    Canvas(
        modifier.clipToBounds()
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, zoomBy, _ ->
                    val zoom = (state.zoom + ln(zoomBy.toDouble()) / ln(2.0)).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val before = tile * 2.0.pow(state.zoom)
                    val after = tile * 2.0.pow(zoom)
                    // The point between the fingers stays under them.
                    val dx = centroid.x - this.size.width / 2f
                    val dy = centroid.y - this.size.height / 2f
                    state.x = (state.x + dx / before - dx / after - pan.x / after).mod(1.0)
                    state.y = (state.y + dy / before - dy / after - pan.y / after).coerceIn(0.0, 1.0)
                    state.zoom = zoom
                }
            }
            .pointerInput(state) {
                detectTapGestures(onDoubleTap = { state.zoom = (state.zoom + 1).coerceAtMost(MAX_ZOOM) })
            }
            .semantics { contentDescription = "Map. Drag it so that the pin is on the place" }
    ) {
        if (size != IntSize(this.size.width.roundToInt(), this.size.height.roundToInt())) {
            size = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt())
        }
        arrived // redraw as tiles come in
        drawRect(Color(0xFF15171B))
        val n = 1 shl z
        val side = tile * 2.0.pow(state.zoom - z)
        for ((i, j, key) in visible(z)) {
            val left = (this.size.width / 2 + (i - state.x * n) * side).roundToInt()
            val top = (this.size.height / 2 + (j - state.y * n) * side).roundToInt()
            val w = (this.size.width / 2 + (i + 1 - state.x * n) * side).roundToInt() - left
            val h = (this.size.height / 2 + (j + 1 - state.y * n) * side).roundToInt() - top
            // Without the tile itself (no internet, or not here yet), the part of a wider one that covers it.
            for (up in 0..6) {
                if (z - up < 0) break
                val x = Math.floorMod(i, n)
                val found = Tiles.get(if (up == 0) key else "${z - up}/${x shr up}/${j shr up}") ?: continue
                val part = found.width shr up
                drawImage(
                    found, IntOffset((x and ((1 shl up) - 1)) * part, (j and ((1 shl up) - 1)) * part), IntSize(part, part),
                    IntOffset(left, top), IntSize(w, h), filterQuality = FilterQuality.Medium
                )
                break
            }
        }
        val world = tile * 2.0.pow(state.zoom)
        val middle = center
        me?.let { (lat, lon) ->
            val other = MapState(lat, lon, state.zoom)
            val at = Offset((middle.x + (other.x - state.x) * world).toFloat(), (middle.y + (other.y - state.y) * world).toFloat())
            drawCircle(Color.White, 8.dp.toPx(), at)
            drawCircle(Color(0xFF3D8BFF), 5.5.dp.toPx(), at)
        }
        val ring = (radius / (METRES_AROUND * cos(Math.toRadians(state.lat))) * world).toFloat()
        drawCircle(accent.copy(alpha = 0.16f), ring, middle)
        drawCircle(accent, ring, middle, style = Stroke(2.dp.toPx()))
        // The pin: its tip is the point.
        val head = middle - Offset(0f, 30.dp.toPx())
        drawLine(accent, head, middle, 3.dp.toPx())
        drawCircle(accent, 11.dp.toPx(), head)
        drawCircle(Color.Black, 4.dp.toPx(), head)
    }
}
