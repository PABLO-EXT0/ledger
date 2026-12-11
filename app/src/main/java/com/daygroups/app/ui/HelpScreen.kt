@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Perms

private data class Topic(val title: String, val body: String)

private val TOPICS = listOf(
    Topic(
        "How Ledger works",
        "An alarm belongs to a group (for example \"Thursday Home Early\"). Each group repeats on the weekdays you pick, " +
            "optionally only inside a date range. The group switch turns every alarm in it on or off at once. " +
            "Alarms that ring after midnight (like a 12:30 AM bedtime) use the \"Rings after midnight\" option so they " +
            "belong to the previous day's group."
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
        "Routine",
        "The Routine tab lists the products due today in Morning, Shower and Night. Tick them as you go, or skip one for " +
            "the day, and \"All done\" ticks everything still open for a time of day except optional products (Undo takes " +
            "it back). Stock counts down from the first tick or \"Open bottle\": every scheduled use that passes is subtracted " +
            "unless skipped or paused (optional products only when ticked). You are warned 10 days before the last pack " +
            "runs out, and each row shows the days left. Log purchases with \"Bought\", and correct the estimate with \"Adjust days\" or \"Ran out\". " +
            "Shopping list, History and Price history are on the Routine tab. " +
            "Reminder times are in Settings. The routine day starts at 4 AM."
    ),
    Topic(
        "Budget",
        "Add money in and out on the Budget tab: pick the account, the type and, for spending, a category. Balances come " +
            "from your entries. \"Categories and limits\" sets a monthly limit per category and warns you about it. " +
            "\"Salary and bill reminders\" notifies you at 10:00 on the day of the month you set (the last day in shorter " +
            "months). Nothing is logged until you tap \"Log it\"; there you can change the amount, or skip the month. " +
            "Unanswered ones stay listed under Due."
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
            "A snoozed alarm is forgotten if the phone restarts before it rings."
    )
)

@Composable
fun HelpScreen(nav: NavController) {
    val ctx = LocalContext.current
    var expanded by remember { mutableStateOf(setOf(0)) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Help & reliability", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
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
                                    color = if (isOpen) MaterialTheme.colorScheme.primary else DgColors.Text
                                )
                                if (isOpen) {
                                    Icon(painterResource(R.drawable.ic_down), null, tint = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DgColors.Muted)
                                }
                            }
                            if (isOpen) {
                                Text(
                                    t.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DgColors.Secondary,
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
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DgColors.Muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
