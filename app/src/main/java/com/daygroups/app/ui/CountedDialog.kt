package com.daygroups.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.daygroups.app.domain.Recount
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

/**
 * Asked when a change lands before a "Correct balance": should the counted figure stay, or move with the change?
 * [onPick] gets the corrections to adjust (none to move the balance); closing the dialog changes nothing at all.
 */
@Composable
internal fun CountedDialog(fixes: List<Recount>, onCancel: () -> Unit, onPick: (List<Recount>) -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = DgColors.Background,
        title = { Text("Keep the counted balance?") },
        text = {
            Text(
                "The balance was corrected on ${fixes.map { Fmt.date(it.old.day) }.distinct().joinToString(" and ")}, " +
                    "after the date of this change. Keep what was counted then, or let the balance move?"
            )
        },
        confirmButton = { TextButton(onClick = { onPick(fixes) }) { Text("Keep counted") } },
        dismissButton = { TextButton(onClick = { onPick(emptyList()) }) { Text("Move balance") } }
    )
}
