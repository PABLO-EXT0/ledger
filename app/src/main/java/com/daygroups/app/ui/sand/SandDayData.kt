package com.daygroups.app.ui.sand

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daygroups.app.alarm.RangLog
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.SandDay
import com.daygroups.app.ui.BudgetViewModel
import com.daygroups.app.ui.RoutineViewModel
import com.daygroups.app.ui.rememberMinute
import com.daygroups.app.ui.theme.Area
import java.time.LocalDate

/** The tan sand the bed and the jars always stand on, then the areas in their order. */
val SandColors: List<Color> = listOf(Color(0xFFC9A877)) + Area.entries.map { it.sandColor }

fun bedLayers(day: SandDay): IntArray = intArrayOf(7) + day.layers()

/** Every day that has something in its jar, today with what has been done so far, and the run of finished routine days. */
data class SandDays(val days: Map<Long, SandDay>, val today: LocalDate, val streak: Int) {
    val now get() = days[today.toEpochDay()] ?: SandDay()
}

@Composable
fun rememberSandDays(routine: RoutineViewModel, budget: BudgetViewModel): SandDays {
    val ctx = LocalContext.current.applicationContext
    val data by routine.data.collectAsStateWithLifecycle()
    val records by routine.days.collectAsStateWithLifecycle()
    val money by budget.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    var resumed by remember { mutableIntStateOf(0) }
    // What rang while another screen was in front.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ }
    val today = Routine.routineDay(now)
    val rung = remember(now, resumed) { RangLog.all(ctx) }
    return remember(data, records, money, rung, today) {
        val past: List<DayRecordEntity> = records.orEmpty().filter { it.day < today.toEpochDay() }
        val (done, due) = data?.let { Routine.progress(it.products, it.logs, today) } ?: (0 to 0)
        val todayRecord = DayRecordEntity(today.toEpochDay(), due, done)
        SandDays(
            SandDay.of(past + todayRecord, money?.entries.orEmpty(), rung),
            today, Routine.streak(past, today, due, done)
        )
    }
}

/** True once each time the streak has grown since it was last seen. */
fun streakGrew(ctx: Context, streak: Int): Boolean {
    val p = ctx.getSharedPreferences("sand", Context.MODE_PRIVATE)
    val old = p.getInt("streak", -1)
    if (old != streak) p.edit().putInt("streak", streak).apply()
    return old >= 0 && streak > old
}
