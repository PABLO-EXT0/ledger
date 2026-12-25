@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Perms

private data class Topic(val title: String, val body: String)

private val TOPICS = listOf(
    Topic(
        "How Ledger works",
        "An alarm belongs to a group (for example \"Thursday Home Early\"). Each group repeats on the weekdays you pick, " +
            "optionally only inside a date range. On the Alarms page, tap a group to turn all its alarms on or off. The arrow " +
            "opens the group. Its ⋮ menu has edit, shift, skip today, duplicate, info and delete. Hold a group to select " +
            "several. Type an alarm time on the number keys (6 3 0). " +
            "Alarms that ring after midnight (like a 12:30 AM bedtime) use the \"Rings after midnight\" option so they " +
            "belong to the previous day's group. \"Skip\" leaves out only the next ring. Skipped rings are listed on the " +
            "Alarms page until their time passes, and \"Bring back\" sets one again."
    ),
    Topic(
        "Exclusive days, widget and tile",
        "In Settings, \"Exclusive days\": on the days you pick, only one group rings, the one you switched on last. Any " +
            "other group that runs that day is silenced for that day only and keeps ringing on its other days. " +
            "The home screen widget and the Quick Settings tile both jump to the next group in your list, switch it on " +
            "and switch the others off. To add the tile, swipe down twice, tap the pencil, and drag \"Ledger\" in."
    ),
    Topic(
        "Duplicate alarms",
        "Saving an alarm with the same time and name as another one in its group asks \"Save anyway?\". Duplicates " +
            "already there are marked in the group. Nothing is removed for you."
    ),
    Topic(
        "One-day alarms",
        "For a time you only need once: tap \"Once\" next to the next alarm, or \"One-day alarm\" on the Alarms page, type the time, add a label if you " +
            "like and save. It has no group and rings once, today if the time is still ahead, otherwise tomorrow. After " +
            "you stop it, it stays listed as done until that day ends, then it is deleted for good. If the phone was off " +
            "at its time, you get a \"Missed alarm\" notification. Deleting one yourself moves it to Trash."
    ),
    Topic(
        "Routine",
        "The Routine page lists the products due today in Morning, Shower and Night. Tick them as you go, or skip one for " +
            "the day. \"All done\" ticks everything still open for a time of day except optional products (Undo takes " +
            "it back). Stock counts down from the first tick or \"Open bottle\". Every scheduled use that passes is subtracted " +
            "unless skipped or paused (optional products only when ticked). You are warned 10 days before the last pack " +
            "runs out, and then the product shows the days left. Log purchases with \"Bought\", and correct the estimate with " +
            "\"Adjust days\" or \"Ran out\". Shopping list, History and Price history are on the Routine page. " +
            "Reminder times are in Settings. The routine day starts at 4 AM."
    ),
    Topic(
        "Money",
        "To save an expense, tap \"Spend\" on the start screen, or \"Expense\" on the Money page, type the amount and tap its category. Use " +
            "\"Add money\" for money coming in. Balances come from your entries. \"Categories and limits\" sets a monthly " +
            "limit per category and warns you about it. \"Salary and bill reminders\" notifies you at 10:00 on the day of the " +
            "month you set (the last day in shorter months). Nothing is logged until you tap \"Log it\", unless you set a " +
            "reminder to post automatically. When you log one you can change the amount. You can also skip the month. " +
            "Unanswered ones stay near the top of the Money page."
    ),
    Topic(
        "Backup",
        "Settings > \"Backup and trash\": Export saves a file now. Automatic backup writes one every day around 21:00 " +
            "to a folder you choose (or the next time you open the app if the day was missed), keeps the newest 7, and " +
            "notifies you after 3 days of failure. The files are not encrypted and contain your money log. To restore, " +
            "use Import."
    ),
    Topic(
        "Step 1: allow the basics",
        "Open Settings and clear every row in the reliability checklist: Notifications, Exact alarms, Full-screen alarm " +
            "and Battery optimization. Then use \"Ring a test alarm in 1 minute\", lock the phone, and wait."
    ),
    Topic(
        "Step 2: turn off battery optimization",
        "Standard Android: Settings > Apps > Ledger > Battery > Unrestricted (or \"Don't optimize\"). " +
            "Samsung: Settings > Battery > Background usage limits > Never sleeping apps > add Ledger."
    ),
    Topic(
        "Oppo / Realme (ColorOS, realme UI)",
        "1. Settings > Apps > App management > Ledger > Battery usage: turn on \"Allow background activity\" and " +
            "\"Allow auto launch\" (also shown as Auto-start).\n" +
            "2. Settings > Battery > More battery settings (or App battery management) > Ledger > Don't optimize / Allow.\n" +
            "3. Open the recent apps screen, pull down on the Ledger card or tap its menu, and choose Lock so it is not cleared.\n" +
            "4. Settings > Notifications & status bar > Ledger > allow Lock screen notifications and Banners."
    ),
    Topic(
        "Xiaomi / Redmi / POCO (MIUI, HyperOS)",
        "1. Settings > Apps > Manage apps > Ledger > Autostart: ON.\n" +
            "2. Same page > Battery saver > No restrictions.\n" +
            "3. Same page > Other permissions: allow \"Display pop-up windows while running in the background\" and " +
            "\"Show on lock screen\".\n" +
            "4. In recent apps, lock Ledger (press and hold the card, tap the padlock)."
    ),
    Topic(
        "Vivo / Huawei and others",
        "Look for Auto-start / Background app management in the phone manager, allow Ledger, and set battery usage to " +
            "unrestricted. The site dontkillmyapp.com lists steps per brand."
    ),
    Topic(
        "Good to know",
        "Do not force-stop the app: Android cancels its alarms until you open it again. Alarms use the alarm volume, so " +
            "check that it is not at zero. Do Not Disturb can silence alarms on some phones, so allow alarms in its settings. " +
            "While an alarm rings, opening Ledger always shows the screen that snoozes or stops it, even if its notification " +
            "was swiped away. Hold the button at the bottom to stop it, or tap the one at the top to snooze. " +
            "A snoozed alarm is forgotten if the phone restarts before it rings."
    )
)

@Composable
fun HelpScreen(nav: NavController) {
    val ctx = LocalContext.current
    var expanded by remember { mutableStateOf(setOf(0)) }

    Page("Help & reliability", { nav.popBackStack() }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                TOPICS.forEachIndexed { i, t ->
                    val isOpen = i in expanded
                    RuledRow(
                        onClick = { expanded = if (isOpen) expanded - i else expanded + i },
                        onClickLabel = if (isOpen) "Collapse" else "Expand"
                    ) {
                        Column(Modifier.weight(1f).animateContentSize()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    t.title,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isOpen) DgColors.Accent else DgColors.Text
                                )
                                if (isOpen) {
                                    Icon(painterResource(R.drawable.ic_down), null)
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                                }
                            }
                            if (isOpen) {
                                Text(
                                    t.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
            SettingsSection("Device settings") {
                Column {
                    listOf(
                        "Battery optimization" to { Perms.batterySettings(ctx) },
                        "Auto-start settings" to { Perms.autostart(ctx) },
                        "App settings" to { Perms.appDetails(ctx) }
                    ).forEach { (label, action) ->
                        RuledRow(onClick = action) {
                            Text(label, Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
