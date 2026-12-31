package com.daygroups.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The two looks of the app: the gel of 3.0 (put away since 3.8), and the dots on black of 2.0.2. */
enum class Look(val title: String) {
    JELLY("Jelly"), CLASSIC("Classic");

    companion object {
        private const val KEY = "theme"

        /** The look in use. What reads it while composing is drawn again when it changes. */
        var now by mutableStateOf(CLASSIC)
            private set

        val classic get() = now == CLASSIC

        /** In device-protected storage: an alarm that rings before the first unlock has to know how to look. */
        private fun prefs(ctx: Context): SharedPreferences =
            ctx.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences("look", Context.MODE_PRIVATE)

        fun of(name: String?): Look = entries.firstOrNull { it.name == name } ?: CLASSIC

        /**
         * Jelly is put away for now: the app always starts in Classic, also where Jelly was chosen before. Its code
         * stays; bringing it back means reading the stored choice here again and giving Settings its picker.
         */
        fun load(@Suppress("UNUSED_PARAMETER") ctx: Context) {
            now = CLASSIC
        }

        /** No screen offers this while Jelly is put away; tests use it to keep the Jelly code working. */
        fun set(ctx: Context, look: Look) {
            now = look
            prefs(ctx).edit().putString(KEY, look.name).apply()
        }
    }
}
