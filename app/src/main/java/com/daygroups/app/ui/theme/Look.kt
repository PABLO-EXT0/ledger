package com.daygroups.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The looks of the app: the sand of 4.0, the dots on black of 2.0.2, and the gel of 3.0 (put away since 3.8). */
enum class Look(val title: String) {
    SAND("Sand"), JELLY("Jelly"), CLASSIC("Classic");

    companion object {
        // A new name, so that everyone starts in Sand whatever an older version had stored.
        private const val KEY = "look"

        /** The look in use. What reads it while composing is drawn again when it changes. */
        var now by mutableStateOf(SAND)
            private set

        val classic get() = now == CLASSIC
        val jelly get() = now == JELLY
        val sand get() = now == SAND

        /** In device-protected storage: an alarm that rings before the first unlock has to know how to look. */
        private fun prefs(ctx: Context): SharedPreferences =
            ctx.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences("look", Context.MODE_PRIVATE)

        /** Jelly is put away: a stored choice of it, like none at all, gives Sand. */
        fun of(name: String?): Look = if (name == CLASSIC.name) CLASSIC else SAND

        fun load(ctx: Context) {
            // Device-protected storage is there before the first unlock; should reading fail all the same, Sand it is.
            now = of(runCatching { prefs(ctx).getString(KEY, null) }.getOrNull())
        }

        /** Settings offers Sand and Classic; tests also set Jelly, to keep its code working. */
        fun set(ctx: Context, look: Look) {
            now = look
            prefs(ctx).edit().putString(KEY, look.name).apply()
        }
    }
}
