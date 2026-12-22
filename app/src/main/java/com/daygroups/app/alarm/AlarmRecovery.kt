package com.daygroups.app.alarm

import android.content.Context
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Recoveries
import com.daygroups.app.domain.Recovery

/** Catches up entries that were not delivered or answered, and arms everything while the phone is still locked. */
object AlarmRecovery {
    /**
     * Rings or reports whatever is overdue. Returns the ids whose regular trigger may still be on its way and so
     * must not be replaced yet. Uses only device-protected storage.
     */
    fun catchUp(ctx: Context, booted: Boolean): Set<Long> {
        val held = HashSet<Long>()
        val now = System.currentTimeMillis()
        val ringing = AlarmService.ringingIds()
        // Ringing ones first, so an older entry never overwrites a newer overdue one of the same id.
        for (e in ArmedStore.all(ctx).sortedByDescending { it.kind == Armed.RINGING }) {
            // A countdown from before the clock moved is put right by the caller first.
            when (Recoveries.decide(e, now, booted, e.id in ringing)) {
                Recovery.NOTHING -> Unit
                Recovery.HOLD -> if (e.kind == Armed.ALARM) held += e.id
                Recovery.RING -> {
                    ArmedStore.remove(ctx, e.id, e.kind)
                    ArmedStore.put(ctx, e.copy(kind = Armed.RINGING, since = now, elapsed = 0))
                    AlarmScheduler.arm(ctx, e.id, now + 1_000, AlarmScheduler.RECOVER)
                }
                Recovery.MISSED -> {
                    ArmedStore.remove(ctx, e.id, e.kind)
                    // Before unlock nothing else would arm the one after it.
                    if (e.kind == Armed.ALARM && e.after > now) {
                        AlarmScheduler.scheduleAt(ctx, e.id, e.after, details = e.copy(after = 0))
                    }
                    // The one-day sweep reports its own, from the database.
                    if (!DayAlarms.isDayAlarm(e.id)) AlarmNotices.missed(ctx, e)
                }
            }
        }
        return held
    }

    /** Before the first unlock: the database cannot be read, so arm exactly what the store says. */
    fun restoreLocked(ctx: Context, booted: Boolean) {
        for (e in ArmedStore.all(ctx)) {
            val at = ArmedStore.corrected(ctx, e) ?: e.at
            if (e.kind != Armed.RINGING && (at != e.at || at > System.currentTimeMillis())) {
                AlarmScheduler.scheduleAt(ctx, e.id, at, e.kind == Armed.SNOOZE)
            }
        }
        catchUp(ctx, booted)
        // A regular one that was just caught up still has its next occurrence to arm.
        for (e in ArmedStore.all(ctx)) {
            if (e.kind == Armed.RINGING && e.after > System.currentTimeMillis() && ArmedStore.get(ctx, Armed.ALARM, e.id) == null) {
                AlarmScheduler.scheduleAt(ctx, e.id, e.after, details = e.copy(after = 0))
            }
        }
    }
}
