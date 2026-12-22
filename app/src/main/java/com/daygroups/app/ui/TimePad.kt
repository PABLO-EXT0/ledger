package com.daygroups.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.daygroups.app.domain.TypedTime
import com.daygroups.app.util.Fmt

/** A clock time being typed on the number pad. Nothing typed yet leaves [minutes] as it was. */
@Stable
class TimeInput(start: Int, val is24: Boolean) {
    var minutes by mutableIntStateOf(start)
        private set
    private var typed by mutableStateOf("")
    private var pm = start >= 720

    val hour get() = minutes / 60
    val minute get() = minutes % 60
    val text get() = Fmt.time(hour, minute, is24)

    fun type(key: String) = read(TypedTime.type(typed, key))
    fun erase() = read(typed.dropLast(1))

    private fun read(digits: String) {
        typed = digits
        TypedTime.minutes(digits, pm, is24)?.let { minutes = it }
    }

    fun setPm(on: Boolean) {
        pm = on
        minutes = minutes % 720 + if (on) 720 else 0
    }

    companion object {
        val Saver: Saver<TimeInput, Any> = listSaver({ listOf(it.minutes, if (it.is24) 1 else 0) }, { TimeInput(it[0], it[1] == 1) })
    }
}

@Composable
fun rememberTimeInput(start: Int): TimeInput {
    val is24 = is24Hour()
    return rememberSaveable(saver = TimeInput.Saver) { TimeInput(start, is24) }
}

/** The time in large figures, with AM and PM to pick from on a 12-hour clock. */
@Composable
fun TypedTimeFigure(input: TimeInput) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Fig(
            input.text.substringBefore(' '),
            Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { contentDescription = "Time ${input.text}" }, size = 132.dp
        )
        if (!input.is24) Segments(listOf(false to "AM", true to "PM"), input.hour >= 12) { input.setPm(it) }
    }
}

@Composable
fun TimeKeys(input: TimeInput) = NumberPad("00", { input.type("00") }, { input.type(it) }, { input.erase() })

/** A sheet that asks for a time of day. */
@Composable
fun TimeSheet(title: String, start: Int, onDismiss: () -> Unit, onSave: (minutes: Int) -> Unit) {
    val input = rememberTimeInput(start)
    LedgerSheet(title, onDismiss) {
        TypedTimeFigure(input)
        TimeKeys(input)
        PrimaryButton("Save ${input.text}") { onSave(input.minutes) }
    }
}
