package com.daygroups.app.domain

import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/**
 * A one-time alarm that rings on arriving at a place, and the place itself: once it has rung or was turned off it stays
 * in the history, to be set again. [radius] is how far before the place it rings. [waiting] is false when it was set
 * while already there: then it has to be left first. [used] is when it was last set or rang.
 */
data class PlaceAlarm(
    val id: Long,
    val label: String,
    val lat: Double,
    val lon: Double,
    val radius: Int,
    val waiting: Boolean = true,
    val active: Boolean = true,
    val star: Boolean = false,
    val used: Long = 0
)

/** Rules of place alarms (no Android dependencies). */
object PlaceAlarms {
    /** Their ids, below those of the one-day alarms, so that they meet no other alarm's. */
    const val ID_BASE = 400_000_000L
    private const val ID_END = 500_000_000L
    const val NAME = "Place alarm"
    val RADII = listOf(100, 300, 1000, 3000)
    const val RADIUS = 300

    /** How many places without a star the history keeps. */
    private const val HISTORY = 20

    /** A position rougher than this says nothing about a small circle. */
    private const val ROUGH_M = 150f

    fun isPlace(id: Long) = id > ID_BASE && id < ID_END

    fun metres(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = Math.PI / 180
        val a = sin((lat2 - lat1) * r / 2).let { it * it } +
            cos(lat1 * r) * cos(lat2 * r) * sin((lon2 - lon1) * r / 2).let { it * it }
        return 12_742_000.0 * asin(min(1.0, sqrt(a)))
    }

    sealed interface Step {
        data object Stay : Step
        /** Clearly away from a place it was set in: from now on arriving counts. */
        data object Left : Step
        data object Arrived : Step
    }

    /** What a position [distance] metres from the place, good to [accuracy] metres, means for [p]. */
    fun step(p: PlaceAlarm, distance: Double, accuracy: Float): Step = when {
        !p.active -> Step.Stay
        !p.waiting -> if (distance - accuracy > p.radius) Step.Left else Step.Stay
        distance <= p.radius && accuracy <= maxOf(p.radius.toFloat(), ROUGH_M) -> Step.Arrived
        else -> Step.Stay
    }

    /**
     * How often to look, from how far the nearest circle's edge is: often enough that even at motorway speed it cannot
     * be passed through unseen, and rarely while it is far, for the battery.
     */
    fun interval(edgeMetres: Double): Long = when {
        edgeMetres < 2_000 -> 5_000L
        edgeMetres < 6_000 -> 20_000L
        edgeMetres < 20_000 -> 60_000L
        else -> 180_000L
    }

    fun distanceText(metres: Double): String =
        if (metres < 950) "${(metres / 10).toInt() * 10} m"
        else String.format(Locale.US, if (metres < 9_950) "%.1f" else "%.0f", metres / 1000).removeSuffix(".0") + " km"

    /** "30.0444, 31.2357", as map apps copy it; null if it is anything else. */
    fun coordinates(text: String): Pair<Double, Double>? {
        val m = Regex("""^\s*\(?\s*(-?\d{1,2}(?:\.\d+)?)\s*[,; ]\s*(-?\d{1,3}(?:\.\d+)?)\s*\)?\s*$""").matchEntire(text) ?: return null
        val lat = m.groupValues[1].toDouble()
        val lon = m.groupValues[2].toDouble()
        return if (lat in -85.0..85.0 && lon in -180.0..180.0) lat to lon else null
    }

    /** The history: starred places first, then the latest used. */
    fun history(list: List<PlaceAlarm>): List<PlaceAlarm> =
        list.filter { !it.active }.sortedWith(compareByDescending<PlaceAlarm> { it.star }.thenByDescending { it.used })

    /** [list] without the oldest places that fell off the end of the history. Starred ones always stay. */
    fun trimmed(list: List<PlaceAlarm>): List<PlaceAlarm> {
        val old = history(list).filter { !it.star }.drop(HISTORY).map { it.id }.toSet()
        return list.filter { it.id !in old }
    }

    fun toJson(list: List<PlaceAlarm>): JSONArray = JSONArray().also { a ->
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("label", it.label).put("lat", it.lat).put("lon", it.lon)
                    .put("radius", it.radius).put("waiting", it.waiting).put("active", it.active).put("star", it.star).put("used", it.used)
            )
        }
    }

    /** What cannot be read is left out. */
    fun fromJson(a: JSONArray?): List<PlaceAlarm> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a!!.optJSONObject(i) ?: return@mapNotNull null
        val lat = o.optDouble("lat")
        val lon = o.optDouble("lon")
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
        PlaceAlarm(
            o.optLong("id"), o.optString("label"), lat, lon, o.optInt("radius", RADIUS).coerceIn(50, 5000),
            o.optBoolean("waiting", true), o.optBoolean("active"), o.optBoolean("star"), o.optLong("used")
        )
    }
}
