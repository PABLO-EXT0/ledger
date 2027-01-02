@file:OptIn(ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.daygroups.app.Repo
import com.daygroups.app.alarm.PlaceStore
import com.daygroups.app.alarm.PlaceWatch
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.ui.theme.DgColors
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private data class Found(val name: String, val lat: Double, val lon: Double)

/** Places by name, from OpenStreetMap's search; one question each time the person asks. Null if it could not ask. */
private suspend fun search(text: String): List<Found>? = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=5&q=" + URLEncoder.encode(text, "UTF-8")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", Tiles.AGENT)
        c.setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
        try {
            val list = JSONArray(c.inputStream.use { String(it.readBytes()) })
            (0 until list.length()).map { list.getJSONObject(it) }
                .map { Found(it.getString("display_name"), it.getString("lat").toDouble(), it.getString("lon").toDouble()) }
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

/** A position of the last two minutes, if the phone has one; null otherwise, or without the permission. */
@SuppressLint("MissingPermission")
fun lastPosition(ctx: Context): Location? {
    val lm = ctx.getSystemService(LocationManager::class.java)
    return lm.allProviders.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 120_000_000_000L }
        .minByOrNull { it.accuracy }
}

/** The phone's position while the page is open. */
@SuppressLint("MissingPermission")
@Composable
private fun rememberPosition(allowed: Boolean): Location? {
    val ctx = LocalContext.current.applicationContext
    var here by remember { mutableStateOf<Location?>(null) }
    DisposableEffect(allowed) {
        val lm = ctx.getSystemService(LocationManager::class.java)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val old = here
                if (old == null || location.accuracy <= old.accuracy * 2 ||
                    location.elapsedRealtimeNanos - old.elapsedRealtimeNanos > 15_000_000_000L
                ) here = location
            }
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("Called by Android 9 and older")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        if (allowed) {
            for (provider in lm.allProviders.filter { it != LocationManager.PASSIVE_PROVIDER }) runCatching {
                lm.getLastKnownLocation(provider)
                    ?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 120_000_000_000L }
                    ?.let(listener::onLocationChanged)
                lm.requestLocationUpdates(provider, 2000L, 0f, listener, Looper.getMainLooper())
            }
        }
        onDispose { lm.removeUpdates(listener) }
    }
    return here
}

private const val LAST = "map_last"

/** Where the map opens: where it was last saved, or else the whole world. */
private fun start(ctx: Context): MapState {
    val last = ctx.getSharedPreferences("places", Context.MODE_PRIVATE).getString(LAST, null)?.let(PlaceAlarms::coordinates)
    return if (last == null) MapState(27.0, 30.0, 4.0) else MapState(last.first, last.second, 15.0)
}

/** A place alarm: put the pin on the place, choose how near counts, save. */
@Composable
fun PlaceScreen(nav: NavController, id: Long) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val focus = LocalFocusManager.current
    val old = remember(id) { if (id == 0L) null else PlaceStore.get(ctx, id) }
    val map = remember(id) { old?.let { MapState(it.lat, it.lon, 15.0) } ?: start(ctx) }
    // Kept over a turn of the phone.
    var star by rememberSaveable { mutableStateOf(old?.star == true) }
    var label by rememberSaveable { mutableStateOf(old?.label.orEmpty()) }
    var radius by rememberSaveable { mutableIntStateOf(old?.radius ?: PlaceAlarms.RADIUS) }
    var lat by rememberSaveable { mutableStateOf(map.lat) }
    var lon by rememberSaveable { mutableStateOf(map.lon) }
    var zoom by rememberSaveable { mutableStateOf(map.zoom) }
    // The pin has been put somewhere on purpose: a new one is not saved wherever the map happened to open.
    var placed by rememberSaveable { mutableStateOf(old != null) }
    remember(map) { map.move(lat, lon, zoom) }
    val opened = remember(map) { map.x to map.y }
    LaunchedEffect(map.x, map.y, map.zoom) {
        lat = map.lat
        lon = map.lon
        zoom = map.zoom
        if (map.x to map.y != opened && map.zoom >= 10) placed = true
    }

    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    var granted by remember(resumed) { mutableStateOf(PlaceWatch.precise(ctx)) }
    val here = rememberPosition(granted)
    var goHere by remember { mutableStateOf(false) }
    var saveAfter by remember { mutableStateOf(false) }
    var askAlways by remember { mutableStateOf(false) }

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Found>>(emptyList()) }
    var note by remember { mutableStateOf("") }

    fun toast(text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()

    LaunchedEffect(goHere, here) {
        if (goHere && here != null) {
            map.move(here.latitude, here.longitude, 16.0)
            placed = true
            goHere = false
        }
    }

    fun leave() {
        nav.popBackStack()
    }

    fun commit() {
        val inside = here != null && PlaceAlarms.metres(here.latitude, here.longitude, map.lat, map.lon) <= radius
        val p = PlaceAlarm(
            old?.id ?: 0, label.trim(), map.lat, map.lon, radius, waiting = !inside, star = star, used = System.currentTimeMillis()
        )
        ctx.getSharedPreferences("places", Context.MODE_PRIVATE).edit().putString(LAST, "${p.lat}, ${p.lon}").apply()
        scope.launch {
            val saved = Repo.savePlace(p)
            undo.offer(
                if (inside) "You're there now. Rings next time you arrive" else "Rings when you arrive",
                { scope.launch { if (old == null) Repo.deletePlace(saved.id) else Repo.savePlace(old) } }
            )
        }
        leave()
    }

    val askBackground = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { commit() }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = PlaceWatch.precise(ctx)
        if (!granted) toast("Ledger needs your precise location for this. Allow it in the phone's settings for Ledger.")
        else if (saveAfter) {
            if (PlaceWatch.always(ctx)) commit() else askAlways = true
        }
        saveAfter = false
    }

    fun ask() = askLocation.launch(
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    )

    fun find() {
        focus.clearFocus()
        results = emptyList()
        val typed = PlaceAlarms.coordinates(query)
        if (typed != null) {
            map.move(typed.first, typed.second, 16.0)
            placed = true
            note = ""
            return
        }
        if (query.isBlank()) return
        if (!Tiles.online(ctx)) {
            note = "Searching by name needs internet. Coordinates and \"Where I am\" work without it."
            return
        }
        note = "Searching"
        scope.launch {
            val r = search(query.trim())
            results = r.orEmpty()
            note = when {
                r == null -> "Could not search. Try again."
                r.isEmpty() -> "Nothing found by that name."
                else -> ""
            }
        }
    }

    // The keyboard takes the room of the panel under the map while searching.
    var searching by remember { mutableStateOf(false) }
    val typing = searching && WindowInsets.isImeVisible
    Page(
        title = if (old == null) PlaceAlarms.NAME else "Edit place alarm", onClose = ::leave,
        actions = {
            if (old != null) MiniButton({
                scope.launch {
                    Repo.deletePlace(old.id)
                    undo.offer("Place alarm deleted", { scope.launch { Repo.savePlace(old) } })
                }
                leave()
            }) { Text("Delete", color = DgColors.Error) }
        },
        foot = if (typing) null else {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { LedgerField(label, "Name (optional)", { label = it }, placeholder = "Home, work, the station") }
                    StarButton(star, label.ifBlank { "this place" }) { star = !star }
                }
                Text("Ring this far before the place", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaceAlarms.RADII.forEach { r ->
                        Chip(r == radius, { radius = r }, Modifier.weight(1f)) { Text(PlaceAlarms.distanceText(r.toDouble()), maxLines = 1) }
                    }
                }
                PrimaryButton(if (placed) "Ring once when I arrive" else "Put the pin on a place first", enabled = placed) {
                    when {
                        !PlaceWatch.precise(ctx) -> { saveAfter = true; ask() }
                        !PlaceWatch.always(ctx) -> askAlways = true
                        else -> commit()
                    }
                }
            }
        }
    ) {
        TextField(
            value = query, onValueChange = { query = it.take(120); note = "" }, singleLine = true, shape = MaterialTheme.shapes.large,
            colors = ledgerFieldColors(), textStyle = MaterialTheme.typography.titleSmall,
            placeholder = { Text("Search a place, or paste coordinates", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { find() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).onFocusChanged { searching = it.isFocused }.semantics { contentDescription = "Search a place" }
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            MapView(map, radius, DgColors.Accent, here?.let { it.latitude to it.longitude }, Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp)) {
                val offline = remember(resumed, map.zoom) { !Tiles.online(ctx) }
                val message = note.ifEmpty {
                    if (offline) "No internet: the map shows only what you've looked at before." else ""
                }
                val card = Modifier.fillMaxWidth().background(DgColors.Background, MaterialTheme.shapes.medium)
                if (message.isNotEmpty()) Text(message, card.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                if (results.isNotEmpty()) Column(card.heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    results.forEach { f ->
                        RuledRow(onClick = {
                            map.move(f.lat, f.lon, 16.0)
                            placed = true
                            if (label.isBlank()) label = f.name.substringBefore(',')
                            results = emptyList()
                        }) { Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            Text(
                "© OpenStreetMap",
                Modifier.align(Alignment.BottomStart).background(DgColors.Background.copy(alpha = 0.7f)).padding(horizontal = 6.dp),
                style = MaterialTheme.typography.labelSmall
            )
            MiniButton(
                {
                    if (!PlaceWatch.precise(ctx)) {
                        goHere = true
                        ask()
                    } else if (!PlaceWatch.locationOn(ctx)) {
                        toast("Turn Location on first")
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    } else goHere = true
                },
                Modifier.align(Alignment.BottomEnd).padding(8.dp).background(DgColors.Background, MaterialTheme.shapes.large)
            ) { Text(if (goHere) "Finding you" else "Where I am") }
        }
    }

    if (askAlways) LedgerConfirm(
        title = "Allow location all the time",
        body = "Ledger only uses it while a place alarm waits. On the next screen pick \"Allow all the time\", so the alarm " +
            "keeps working after the phone restarts or the app updates.",
        action = "Continue", dismissText = "Not now",
        onDismiss = { askAlways = false; commit() },
        onConfirm = {
            askAlways = false
            if (Build.VERSION.SDK_INT >= 29) askBackground.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) else commit()
        }
    )
}
