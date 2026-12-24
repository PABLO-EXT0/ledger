package com.daygroups.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The two looks of the app: the gel of 3.0, and the dots on black of 2.0.2. */
enum class Look(val title: String) {
    JELLY("Jelly"), CLASSIC("Classic");

    companion object {
        private const val KEY = "theme"

        /** The look in use. What reads it while composing is drawn again when it changes. */
        var now by mutableStateOf(JELLY)
            private set

        val classic get() = now == CLASSIC

        /** In device-protected storage: an alarm that rings before the first unlock has to know how to look. */
        private fun prefs(ctx: Context): SharedPreferences =
            ctx.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences("look", Context.MODE_PRIVATE)

        fun of(name: String?): Look = entries.firstOrNull { it.name == name } ?: JELLY

        /** A look is not worth a missed alarm: whatever goes wrong while reading it, the app goes on in Jelly. */
        fun load(ctx: Context) {
            now = try { of(prefs(ctx).getString(KEY, null)) } catch (e: Exception) { JELLY }
        }

        fun set(ctx: Context, look: Look) {
            now = look
            prefs(ctx).edit().putString(KEY, look.name).apply()
        }
    }
}
