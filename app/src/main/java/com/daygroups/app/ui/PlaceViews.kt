package com.daygroups.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.launch
import com.daygroups.app.Repo
import com.daygroups.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daygroups.app.alarm.PlaceWatch
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.ui.theme.DgColors

/** Opens the page of a place alarm, or of a new one for 0. */
val LocalOpenPlace = staticCompositionLocalOf<(Long) -> Unit> { {} }

/** The place alarms that wait, listed with the one-day ones, and under them the places to set one for again. */
@Composable
fun PlaceRows(places: List<PlaceAlarm>) {
    if (places.isEmpty()) return
    val ctx = LocalContext.current
    val open = LocalOpenPlace.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val status by PlaceWatch.status.collectAsStateWithLifecycle()
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    val precise = remember(resumed) { PlaceWatch.precise(ctx) }
    val always = remember(resumed) { PlaceWatch.always(ctx) }
    val located = remember(resumed) { PlaceWatch.locationOn(ctx) }

    places.filter { it.active }.forEach { p ->
        val distance = status.distances[p.id]
        // The line says what is wrong first: a row must not look armed when it cannot ring.
        val (tag, bad) = when {
            !precise -> "Off: Ledger may not see your precise location" to true
            !located -> "Off: Location is turned off" to true
            status.lost -> "GPS signal lost" to true
            !p.waiting -> "You're here. Rings next time you arrive" to false
            !always -> "When you arrive. Stops if the phone restarts" to false
            else -> "Rings ${PlaceAlarms.distanceText(p.radius.toDouble())} before" to false
        }
        PlaceRow(p, distance?.let(PlaceAlarms::distanceText) ?: "GPS", tag, bad, Modifier.then(oneTimeGround()), open) {
            MiniButton({ scope.launch { Repo.savePlace(p.copy(active = false)) } }) { Text("Off") }
        }
    }

    val history = PlaceAlarms.history(places)
    if (history.isEmpty()) return
    var all by rememberSaveable { mutableStateOf(false) }
    // Starred places always show, and the last few others.
    val few = history.filterIndexed { i, p -> p.star || i < FEW }
    SectionTitle(
        "Places", if (history.size > few.size) (if (all) "Fewer" else "All ${history.size}") else null,
        onTrailing = if (history.size > few.size) { { all = !all } } else null
    )
    (if (all) history else few).forEach { p ->
        PlaceRow(p, null, "${PlaceAlarms.distanceText(p.radius.toDouble())} before", false, Modifier.hairline(), open) {
            StarButton(p.star, p.label.ifBlank { "this place" }) { scope.launch { Repo.savePlace(p.copy(star = !p.star)) } }
            MiniButton({
                if (!PlaceWatch.precise(ctx)) open(p.id) // its page asks for what is missing
                else scope.launch {
                    val inside = lastPosition(ctx)?.let { PlaceAlarms.metres(it.latitude, it.longitude, p.lat, p.lon) <= p.radius } == true
                    Repo.savePlace(p.copy(active = true, waiting = !inside, used = System.currentTimeMillis()))
                    undo.offer(
                        if (inside) "You're there now. Rings next time you arrive" else "Rings when you arrive",
                        { scope.launch { Repo.savePlace(p) } }
                    )
                }
            }) { Text("Set") }
        }
    }
}

private const val FEW = 3

@Composable
private fun PlaceRow(
    p: PlaceAlarm, figure: String?, tag: String, bad: Boolean, ground: Modifier, open: (Long) -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val source = remember(p.id) { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().squish(source).then(ground)
            .clickable(source, null, onClickLabel = "Edit", role = Role.Button) { open(p.id) }
            .heightIn(min = 66.dp).padding(horizontal = if (figure != null) 16.dp else 0.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (figure != null) Text(
            figure, Modifier.widthIn(min = 72.dp),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 22.sp), maxLines = 1, softWrap = false
        )
        Column(Modifier.weight(1f)) {
            Text(p.label.ifBlank { PlaceAlarms.NAME }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tag, style = MaterialTheme.typography.labelLarge, color = if (bad) DgColors.Error else DgColors.Accent)
        }
        actions()
    }
}

@Composable
fun StarButton(on: Boolean, name: String, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            painterResource(if (on) R.drawable.ic_star else R.drawable.ic_star_outline),
            if (on) "Remove the star from $name" else "Star $name", tint = if (on) DgColors.Accent else DgColors.Muted
        )
    }
}
