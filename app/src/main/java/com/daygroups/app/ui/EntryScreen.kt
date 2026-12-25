@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_INVEST
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.data.TX_WITHDRAW
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Money
import com.daygroups.app.domain.Recount
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import kotlin.math.abs

private enum class AccountPickerTarget { PRIMARY, TRANSFER_TO }

/** Add (id 0) or edit one budget entry; a new one opens on the number pad as an expense, as money in when [income], or as a [transfer]. */
@Composable
fun EntryScreen(vm: BudgetViewModel, nav: NavController, entryId: Long, income: Boolean = false, transfer: Boolean = false) {
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { EntryForm(vm, nav, entryId, income, transfer, it) }
}

@Composable
private fun EntryForm(vm: BudgetViewModel, nav: NavController, entryId: Long, income: Boolean, transfer: Boolean, d: BudgetData) {
    // Read once: after a delete the row is gone while this screen is still animating out.
    val existing = remember { d.entries.firstOrNull { it.id == entryId } }
    if (entryId != 0L && existing == null) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val allAccounts = remember(d.accounts) { d.accounts.ifEmpty { Budget.DEFAULT_ACCOUNTS } }
    val activeAccounts = remember(allAccounts) { allAccounts.filter { !it.archived } }
    val money = remember(d.entries, allAccounts) { Budget.accountMap(d.entries, allAccounts) }
    val last = remember(d.entries) { Budget.lastExpense(d.entries) }
    val frequent = remember(d.entries) { Budget.frequentExpenses(d.entries) }
    val names = remember(d.categories) { d.categories.map { it.name }.filter { it != Budget.TOTAL } }
    val today = LocalDate.now().toEpochDay()

    val defaultAccount = remember(existing, last, activeAccounts) {
        existing?.account ?: Budget.defaultAccount(d.entries, activeAccounts)
    }

    var account by rememberSaveable { mutableIntStateOf(defaultAccount) }
    var type by rememberSaveable { mutableIntStateOf(existing?.type ?: if (transfer) TX_TRANSFER else if (income) TX_ADD else TX_PAY) }
    var incomeTag by rememberSaveable {
        mutableStateOf(
            when (existing?.type) {
                TX_SALARY -> "Salary"
                TX_ADD -> existing.category.takeIf { it in Budget.INCOME_TAGS } ?: "Other"
                else -> "Other"
            }
        )
    }
    // For Correct balance the figure is what the account really holds, not the difference.
    val start = remember {
        when {
            existing == null -> 0L
            existing.type == TX_CORRECT -> money[existing.account]?.balance ?: 0L
            else -> existing.amount.toLong()
        }
    }
    var expr by rememberSaveable { mutableStateOf(if (existing == null) "" else abs(start).toString()) }
    var negative by rememberSaveable { mutableStateOf(start < 0) }
    var category by rememberSaveable {
        mutableStateOf(existing?.category ?: Budget.categoryOrder(names, d.entries).firstOrNull().orEmpty())
    }
    var toAccount by rememberSaveable { mutableIntStateOf(existing?.toAccount ?: -1) }
    var day by rememberSaveable { mutableLongStateOf(existing?.day ?: today) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingAccount by remember { mutableStateOf<AccountPickerTarget?>(null) }
    var prefilled by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    // A change waiting for the "keep the counted balance?" answer.
    var recount by remember { mutableStateOf<Pair<List<Recount>, (List<Recount>) -> Unit>?>(null) }
    val hidden = Repo.budgetHidden

    val undo = LocalUndo.current
    val correcting = type == TX_CORRECT
    val accEntity = allAccounts.firstOrNull { it.id == account }
    val allowedTypes = accEntity?.let { Budget.types(it) } ?: Budget.types(account)
    val others = allAccounts.filter { (!it.archived || it.id == toAccount) && it.id != account }
    val to = toAccount.takeIf { id -> others.any { it.id == id } } ?: others.firstOrNull()?.id ?: -1

    /** The pad's figure means something else for Correct balance, so it does not carry across. */
    fun choose(newAccount: Int, newType: Int) {
        val nextAcc = allAccounts.firstOrNull { it.id == newAccount }
        val allowed = nextAcc?.let { Budget.types(it) } ?: Budget.types(newAccount)
        val t = if (newType in allowed) newType else TX_PAY
        if ((type == TX_CORRECT || t == TX_CORRECT) && (t != type || newAccount != account)) {
            expr = ""
            negative = false
        }
        account = newAccount
        type = t
    }

    val evaluated = if (correcting) {
        expr.toLongOrNull()?.takeIf { it <= Budget.MAX_AMOUNT }
    } else {
        Budget.evalExpression(expr)
    }
    val valid = evaluated != null && (correcting || evaluated > 0L) && (type != TX_TRANSFER || to != -1)

    fun save(tag: String) {
        if (done || !valid) return
        val newType = if (type == TX_ADD || type == TX_SALARY) (if (tag == "Salary") TX_SALARY else TX_ADD) else type
        val entry =
            EntryEntity(
                id = existing?.id ?: 0L, day = day, account = account, type = newType,
                amount = if (correcting) Budget.correction(
                    d.entries, account, if (negative) -evaluated!! else evaluated!!, existing?.id ?: 0L, allAccounts
                ) else evaluated!!.toInt(),
                toAccount = if (type == TX_TRANSFER) to else -1,
                category = if (newType == TX_PAY || newType == TX_ADD) tag else "",
                note = note.trim()
            )
        fun commit(fixes: List<Recount>) {
            done = true
            vm.save(entry, fixes.map { it.new })
            nav.popBackStack()
        }
        // Changing a correction is itself a new count.
        val fixes = if (entry.type == TX_CORRECT || existing?.type == TX_CORRECT) emptyList()
        else Budget.keepCounted(d.entries, listOfNotNull(existing), listOf(entry))
        if (fixes.isEmpty()) commit(fixes) else recount = fixes to ::commit
    }

    fun remove(old: EntryEntity, fixes: List<Recount>) {
        done = true
        vm.delete(old.id) { gone ->
            fixes.forEach { vm.save(it.new) }
            undo.offer("Entry deleted", { vm.restore(gone); fixes.forEach { vm.save(it.old) } })
        }
        nav.popBackStack()
    }

    val tags = when (type) {
        TX_PAY -> Budget.categoryOrder(names, d.entries).let { list ->
            // An entry without a category, or with one that was deleted since, can be saved as it was.
            if (category in list || (category.isEmpty() && (list.isEmpty() || (existing == null && !prefilled)))) list else list + category
        }
        TX_ADD, TX_SALARY -> Budget.INCOME_TAGS
        else -> emptyList()
    }
    // What this entry was saved as, or what the picked quick expense would be.
    val was = when {
        type == TX_PAY -> if (existing != null || prefilled) category else null
        existing != null && existing.type == type -> incomeTag
        else -> null
    }

    Page(
        if (existing != null) "Edit entry" else if (transfer) "Transfer" else "New entry", { nav.popBackStack() },
        closeIcon = Icons.Default.Close, closeLabel = "Close",
        actions = {
            if (existing != null) MiniButton(onClick = {
                if (!done) {
                    val fixes = if (existing.type == TX_CORRECT) emptyList()
                    else Budget.keepCounted(d.entries, listOf(existing), emptyList())
                    if (fixes.isEmpty()) remove(existing, fixes) else recount = fixes to { picked -> remove(existing, picked) }
                }
            }) { Text("Delete", color = DgColors.Error) }
        },
        foot = {
            if (!WindowInsets.isImeVisible) {
                NumberPad(
                    corner = if (correcting) "−" else "+",
                    onCorner = {
                        if (correcting) negative = !negative
                        else if (expr.isNotEmpty() && !expr.endsWith('+') && expr.length < 24) expr += "+"
                    },
                    onDigit = { c ->
                        val lastSeg = expr.substringAfterLast('+')
                        when {
                            lastSeg == "0" && c == "0" -> Unit
                            lastSeg == "0" -> expr = expr.dropLast(1) + c
                            lastSeg.isEmpty() && c == "0" && !correcting -> Unit
                            lastSeg.length < 9 -> expr += c
                        }
                    },
                    onErase = { expr = expr.dropLast(1) }
                )
                Spacer(Modifier.height(8.dp))
            }
            if (tags.isEmpty()) PrimaryButton("Save entry", enabled = valid && !done) { save(category) }
            else SaveKeys(tags, was, valid && !done) { save(it) }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val row = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            Row(row, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(type == TX_PAY, { choose(account, TX_PAY) }) { Text("Spend") }
                Chip(type == TX_ADD || type == TX_SALARY, { choose(account, TX_ADD) }) { Text("Add") }
                if (others.isNotEmpty()) Chip(type == TX_TRANSFER, { choose(account, TX_TRANSFER) }) { Text("Transfer") }
                if (TX_INVEST in allowedTypes) {
                    Chip(type == TX_INVEST, { choose(account, TX_INVEST) }) { Text("Invest") }
                    Chip(type == TX_WITHDRAW, { choose(account, TX_WITHDRAW) }) { Text("Withdraw") }
                }
                Chip(correcting, { choose(account, TX_CORRECT) }) { Text("Correct balance") }
            }
            Amount(expr, type, negative, Budget.accountName(account, allAccounts), tags.isNotEmpty())

            if (existing == null && type == TX_PAY && (last != null || frequent.isNotEmpty())) {
                fun fill(from: Int, amount: Int, cat: String, text: String) {
                    choose(if (activeAccounts.any { it.id == from }) from else account, TX_PAY)
                    expr = amount.toString()
                    category = cat
                    note = text
                    prefilled = true
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (last != null) Chip(false, pick = false, onClick = { fill(last.account, last.amount, last.category, last.note) }) { Text("Repeat last") }
                    frequent.forEach { q ->
                        Chip(false, pick = false, onClick = { fill(q.account, q.amount, q.category, q.note) }) {
                            val label = "${q.note.ifBlank { q.category }.ifBlank { "Pay" }} ${Fmt.masked(Fmt.money(q.amount.toLong()), hidden)}"
                            Text(label, Modifier.amountDesc(hidden, label), maxLines = 1)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(if (type == TX_TRANSFER) "From" else "Account", Budget.accountName(account, allAccounts), Modifier.weight(1f)) {
                    pickingAccount = AccountPickerTarget.PRIMARY
                }
                if (type == TX_TRANSFER) Field("To", if (to >= 0) Budget.accountName(to, allAccounts) else "Pick one", Modifier.weight(1f)) {
                    pickingAccount = AccountPickerTarget.TRANSFER_TO
                }
                Field("Day", when (day) { today -> "Today"; today - 1 -> "Yesterday"; else -> Fmt.date(day) }, Modifier.weight(1f)) { pickingDate = true }
            }
            LedgerField(note, "Note (optional)", { note = it.take(com.daygroups.app.domain.Csv.NOTE_CHARS) })
        }
    }

    recount?.let { (fixes, then) ->
        CountedDialog(fixes, { recount = null }) { recount = null; if (!done) then(it) }
    }

    if (pickingDate) DateDialog(day, { pickingDate = false }, maxEpochDay = today) { day = it }

    pickingAccount?.let { target ->
        val options = when (target) {
            AccountPickerTarget.PRIMARY -> allAccounts.filter { !it.archived || it.id == account }
            AccountPickerTarget.TRANSFER_TO -> others
        }
        val selectedId = if (target == AccountPickerTarget.PRIMARY) account else to
        LedgerSheet(
            title = if (target == AccountPickerTarget.PRIMARY) "Account" else "Transfer to",
            onDismiss = { pickingAccount = null }
        ) {
            options.forEach { acc ->
                val m = money[acc.id] ?: Money(0L, 0L)
                val active = acc.id == selectedId
                RuledRow(selected = active, onClick = {
                    if (target == AccountPickerTarget.PRIMARY) choose(acc.id, type) else toAccount = acc.id
                    pickingAccount = null
                }) {
                    Column(Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleMedium)
                        if (m.invested > 0) {
                            val invested = "Invested ${Fmt.masked(Fmt.money(m.invested), hidden)}"
                            Text(invested, Modifier.amountDesc(hidden, invested), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val balance = Fmt.masked(Fmt.money(m.balance), hidden)
                    Text(
                        balance,
                        Modifier.amountDesc(hidden, balance),
                        color = if (m.balance < 0) DgColors.Error else DgColors.Text,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

/** The keys that save: one tap on what the money was for. [was] is the one it is saved under now. */
@Composable
private fun SaveKeys(tags: List<String>, was: String?, enabled: Boolean, onSave: (String) -> Unit) {
    Column(
        Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Large text needs wider keys, or names like "Transport" are cut off.
        val columns = if (LocalDensity.current.fontScale > 1.15f) 2 else 3
        tags.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tag ->
                    WideButton(
                        { onSave(tag) }, Modifier.weight(1f).semantics { contentDescription = "Save as ${tag.ifEmpty { "Uncategorized" }}" },
                        primary = true, enabled = enabled, minHeight = 50.dp
                    ) {
                        if (tag == was) Icon(painterResource(R.drawable.ic_tick), null, Modifier.size(16.dp))
                        Text(tag.ifEmpty { "No category" }, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Amount(expr: String, type: Int, negative: Boolean, accountName: String, tapSaves: Boolean) {
    val correcting = type == TX_CORRECT
    val preview = if (correcting) (expr.toLongOrNull() ?: 0L) else Budget.previewExpression(expr)
    Column {
        Fig((if (correcting && negative) "−" else "") + Fmt.money(preview), Modifier.fillMaxWidth(), size = 108.dp)
        Text(
            when {
                '+' in expr -> expr.replace("+", " + ")
                correcting -> "What $accountName really holds, ${Fmt.currency}"
                type == TX_WITHDRAW -> "Taken out of invested, ${Fmt.currency}"
                type == TX_INVEST -> "Put into invested, ${Fmt.currency}"
                tapSaves -> "${Fmt.currency}. Type it, then tap what it was for to save."
                else -> Fmt.currency
            },
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium
        )
    }
}

/** A tappable box with a small label over its value, the look of a filled text field. */
@Composable
private fun Field(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.squish(source, 20.dp).gel(Gum.HOLLOW, corner = 20.dp, bevel = 9.dp).clickable(source, null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Phone-style keys; [corner] is the one at the bottom left. */
@Composable
internal fun NumberPad(corner: String, onCorner: () -> Unit, onDigit: (String) -> Unit, onErase: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // Shorter keys on a short screen, so that what is typed stays in view.
    val key = if (LocalConfiguration.current.screenHeightDp < 720) 46.dp else 54.dp
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(corner, "0", "⌫")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { k ->
                    val spoken = when (k) { "⌫" -> "Erase digit"; "−" -> "Below zero"; "+" -> "Plus"; else -> k }
                    val source = remember { MutableInteractionSource() }
                    Box(
                        Modifier.weight(1f).height(key).squish(source, 26.dp).gel(if (LocalPalette.current.classic) Gum.HOLLOW else Gum.MILD, corner = 26.dp, bevel = 17.dp)
                            .clickable(source, null, role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (k) { "⌫" -> onErase(); corner -> onCorner(); else -> onDigit(k) }
                            }
                            .clearAndSetSemantics {
                                contentDescription = spoken
                                role = Role.Button
                                onClick { when (k) { "⌫" -> onErase(); corner -> onCorner(); else -> onDigit(k) }; true }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(k, style = MaterialTheme.typography.titleLarge.copy(fontSize = 27.sp)) }
                }
            }
        }
    }
}
