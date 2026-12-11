@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.data.ACC_CASH
import com.daygroups.app.data.AccountEntity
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
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Serif
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import kotlin.math.abs

private enum class AccountPickerTarget { PRIMARY, TRANSFER_TO }

/** Add (id 0) or edit one budget entry; a new one opens on the number pad as an expense. */
@Composable
fun EntryScreen(vm: BudgetViewModel, nav: NavController, entryId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { EntryForm(vm, nav, entryId, it) }
}

@Composable
private fun EntryForm(vm: BudgetViewModel, nav: NavController, entryId: Long, d: BudgetData) {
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
        existing?.account
            ?: last?.account?.takeIf { id -> activeAccounts.any { it.id == id } }
            ?: activeAccounts.firstOrNull { it.id == ACC_CASH }?.id
            ?: activeAccounts.firstOrNull()?.id
            ?: ACC_CASH
    }

    var account by rememberSaveable { mutableIntStateOf(defaultAccount) }
    var type by rememberSaveable { mutableIntStateOf(existing?.type ?: TX_PAY) }
    var incomeTag by rememberSaveable {
        mutableStateOf(
            when (existing?.type) {
                TX_SALARY -> "Salary"
                TX_ADD -> existing.category.takeIf { it in Budget.INCOME_TAGS } ?: "Other"
                else -> Budget.INCOME_TAGS.first()
            }
        )
    }
    var moreOpen by rememberSaveable {
        mutableStateOf(existing?.type in listOf(TX_INVEST, TX_WITHDRAW, TX_CORRECT))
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
    var done by remember { mutableStateOf(false) }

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
        if (t !in listOf(TX_INVEST, TX_WITHDRAW, TX_CORRECT)) moreOpen = false
    }

    val evaluated = if (correcting) {
        expr.toLongOrNull()?.takeIf { it <= Budget.MAX_AMOUNT }
    } else {
        Budget.evalExpression(expr)
    }
    val valid = evaluated != null && (correcting || evaluated > 0L) && (type != TX_TRANSFER || to != -1)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New entry" else "Edit entry", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (existing == null && last != null) {
                        TextButton(onClick = {
                            val targetAcc = if (activeAccounts.any { it.id == last.account }) last.account else account
                            choose(targetAcc, TX_PAY)
                            expr = last.amount.toString()
                            category = last.category
                            note = last.note
                        }) { Text("Repeat last") }
                    }
                    if (existing != null) {
                        TextButton(onClick = {
                            if (!done) {
                                done = true
                                vm.delete(existing.id) { gone -> undo.offer("Entry deleted", { vm.restore(gone) }) }
                                nav.popBackStack()
                            }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        val typing = WindowInsets.isImeVisible
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DirectionBar(
                type = type,
                moreOpen = moreOpen,
                canMove = others.isNotEmpty(),
                tracksInvest = accEntity?.tracksInvest ?: false,
                onSpend = { choose(account, TX_PAY) },
                onAdd = { choose(account, if (incomeTag == "Salary") TX_SALARY else TX_ADD) },
                onMove = { if (others.isNotEmpty()) choose(account, TX_TRANSFER) },
                onToggleMore = { moreOpen = !moreOpen },
                onPickMore = { t -> choose(account, t); moreOpen = true }
            )

            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroAmount(
                    expr = expr,
                    type = type,
                    negative = negative,
                    accountName = Budget.accountName(account, allAccounts)
                )

                if (existing == null && type == TX_PAY && frequent.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        frequent.forEach { q ->
                            val label = q.note.ifBlank { q.category }.ifBlank { "Pay" }
                            QuickChip("${label} · ${Fmt.money(q.amount.toLong())}") {
                                val targetAcc = if (activeAccounts.any { it.id == q.account }) q.account else account
                                choose(targetAcc, TX_PAY)
                                expr = q.amount.toString()
                                category = q.category
                                note = q.note
                            }
                        }
                    }
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DgColors.Sheet)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (type == TX_TRANSFER) {
                            MetaPill(
                                "${Budget.accountName(account, allAccounts)} ▾",
                                Modifier.weight(1f)
                            ) { pickingAccount = AccountPickerTarget.PRIMARY }
                            Text("→", color = DgColors.Gold, style = MaterialTheme.typography.titleMedium)
                            MetaPill(
                                "${if (to >= 0) Budget.accountName(to, allAccounts) else "Account"} ▾",
                                Modifier.weight(1f)
                            ) { pickingAccount = AccountPickerTarget.TRANSFER_TO }
                        } else {
                            MetaPill(
                                "${Budget.accountName(account, allAccounts)} ▾",
                                Modifier.weight(1f)
                            ) { pickingAccount = AccountPickerTarget.PRIMARY }
                        }
                        MetaPill(
                            when (day) {
                                today -> "Today ▾"
                                today - 1 -> "Yesterday ▾"
                                else -> "${Fmt.date(day)} ▾"
                            }
                        ) { pickingDate = true }
                    }

                    if (type == TX_PAY) {
                        val ordered = remember(names, d.entries) { Budget.categoryOrder(names, d.entries) }
                        val allCats = if (category.isEmpty() || category in ordered) ordered else ordered + category
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allCats.forEach { cat ->
                                LedgerTagChip(cat, selected = cat == category) { category = cat }
                            }
                        }
                    } else if (type == TX_ADD || type == TX_SALARY) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Budget.INCOME_TAGS.forEach { tag ->
                                val selected = (type == TX_SALARY && tag == "Salary") || (type == TX_ADD && incomeTag == tag)
                                LedgerTagChip(tag, selected = selected, accent = DgColors.Sage, accentDim = DgColors.SageDim) {
                                    incomeTag = tag
                                    type = if (tag == "Salary") TX_SALARY else TX_ADD
                                }
                            }
                        }
                    }

                    LedgerField(note, "Note (optional)", { note = it.take(80) })
                }
            }

            if (!typing) {
                NumberPad(
                    corner = if (correcting) "−" else "+",
                    onCorner = {
                        if (correcting) {
                            negative = !negative
                        } else if (expr.isNotEmpty() && !expr.endsWith('+') && expr.length < 24) {
                            expr += "+"
                        }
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
                    onErase = { expr = expr.dropLast(1) },
                    ruled = true
                )
            }

            Box(Modifier.padding(bottom = 10.dp)) {
                PrimaryButton("Save entry", enabled = valid && !done) {
                    done = true
                    val value = if (correcting) {
                        Budget.correction(
                            d.entries,
                            account,
                            if (negative) -evaluated!! else evaluated!!,
                            existing?.id ?: 0L,
                            allAccounts
                        )
                    } else {
                        evaluated!!.toInt()
                    }
                    vm.save(
                        EntryEntity(
                            id = existing?.id ?: 0L,
                            day = day,
                            account = account,
                            type = type,
                            amount = value,
                            toAccount = if (type == TX_TRANSFER) to else -1,
                            category = when (type) {
                                TX_PAY -> category
                                TX_ADD -> incomeTag
                                else -> ""
                            },
                            note = note.trim()
                        )
                    )
                    nav.popBackStack()
                }
            }
        }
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
                RuledRow(onClick = {
                    if (target == AccountPickerTarget.PRIMARY) choose(acc.id, type) else toAccount = acc.id
                    pickingAccount = null
                }) {
                    Column(Modifier.weight(1f)) {
                        Text(acc.name, color = if (active) DgColors.Gold else DgColors.Text)
                        if (m.invested > 0) {
                            Text("Invested ${Fmt.money(m.invested)}", style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
                        }
                    }
                    Text(
                        Fmt.money(m.balance),
                        color = if (m.balance < 0) DgColors.Error else if (active) DgColors.Gold else DgColors.Secondary,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectionBar(
    type: Int,
    moreOpen: Boolean,
    canMove: Boolean,
    tracksInvest: Boolean,
    onSpend: () -> Unit,
    onAdd: () -> Unit,
    onMove: () -> Unit,
    onToggleMore: () -> Unit,
    onPickMore: (Int) -> Unit
) {
    val isMoreType = type in listOf(TX_INVEST, TX_WITHDRAW, TX_CORRECT)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(DgColors.Sheet)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentBtn("− Spend", type == TX_PAY, DgColors.ErrorDim, DgColors.Error, Modifier.weight(1f), onClick = onSpend)
            SegmentBtn("+ Add", type == TX_ADD || type == TX_SALARY, DgColors.SageDim, DgColors.Sage, Modifier.weight(1f), onClick = onAdd)
            SegmentBtn("⇄ Move", type == TX_TRANSFER, DgColors.GoldDim, DgColors.Gold, Modifier.weight(1f), enabled = canMove, onClick = onMove)
            SegmentBtn("More ▾", isMoreType || moreOpen, DgColors.GoldDim, DgColors.Gold, Modifier.weight(1f), onClick = onToggleMore)
        }
        if (moreOpen || isMoreType) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (tracksInvest) {
                    LedgerTagChip("Invest", selected = type == TX_INVEST) { onPickMore(TX_INVEST) }
                    LedgerTagChip("Withdraw", selected = type == TX_WITHDRAW, accent = DgColors.Sage, accentDim = DgColors.SageDim) {
                        onPickMore(TX_WITHDRAW)
                    }
                }
                LedgerTagChip("Correct balance", selected = type == TX_CORRECT) { onPickMore(TX_CORRECT) }
            }
        }
    }
}

@Composable
private fun SegmentBtn(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeBg else Color.Transparent)
            .then(if (enabled) Modifier.clickable(role = Role.Tab, onClick = onClick) else Modifier)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> DgColors.Track
                active -> activeFg
                else -> DgColors.Secondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HeroAmount(expr: String, type: Int, negative: Boolean, accountName: String) {
    val correcting = type == TX_CORRECT
    val preview = if (correcting) (expr.toLongOrNull() ?: 0L) else Budget.previewExpression(expr)
    val prefix = when (type) {
        TX_PAY -> "−"
        TX_ADD, TX_SALARY, TX_WITHDRAW -> "+"
        TX_TRANSFER -> "⇄"
        TX_CORRECT -> if (negative) "−" else ""
        else -> ""
    }
    val color = when (type) {
        TX_PAY -> DgColors.Error
        TX_ADD, TX_SALARY, TX_WITHDRAW -> DgColors.Sage
        else -> DgColors.Gold
    }
    val formatted = Fmt.money(preview)
    val fontSize = if (formatted.length >= 8) 38.sp else 52.sp

    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (correcting || type == TX_WITHDRAW) {
            Text(
                if (correcting) "What $accountName really holds" else "Taken out of invested",
                style = MaterialTheme.typography.bodySmall,
                color = DgColors.Secondary
            )
        }
        if ('+' in expr) {
            Text(
                expr.replace("+", " + "),
                style = MaterialTheme.typography.bodySmall,
                color = DgColors.Muted
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "$prefix$formatted",
                fontFamily = Serif,
                fontSize = fontSize,
                lineHeight = fontSize * 1.1f,
                color = if (expr.isEmpty()) color.copy(alpha = 0.55f) else color,
                maxLines = 1,
                modifier = Modifier.alignByBaseline()
            )
            Text(
                Fmt.currency,
                style = MaterialTheme.typography.labelLarge,
                color = DgColors.Secondary,
                modifier = Modifier.alignByBaseline()
            )
        }
    }
}

@Composable
private fun QuickChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DgColors.Raised)
            .border(1.dp, DgColors.Hairline, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = DgColors.Secondary, maxLines = 1)
    }
}

@Composable
private fun MetaPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DgColors.Raised)
            .border(1.dp, DgColors.Hairline, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = DgColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LedgerTagChip(
    text: String,
    selected: Boolean,
    accent: Color = DgColors.Gold,
    accentDim: Color = DgColors.GoldDim,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentDim,
            selectedLabelColor = accent,
            containerColor = Color.Transparent,
            labelColor = DgColors.Secondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = DgColors.Hairline,
            selectedBorderColor = accent
        )
    )
}

@Composable
internal fun <T> Choices(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(name(o)) }) }
        }
    }
}

@Composable
internal fun NumberPad(corner: String, onCorner: () -> Unit, onDigit: (String) -> Unit, onErase: () -> Unit, ruled: Boolean = false) {
    val haptic = LocalHapticFeedback.current
    Column {
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(corner, "0", "⌫"))
        rows.forEachIndexed { i, row ->
            Row(if (ruled && i < rows.lastIndex) Modifier.hairline() else Modifier) {
                row.forEach { key ->
                    val spoken = when (key) { "⌫" -> "Erase digit"; "−" -> "Below zero"; "+" -> "Plus"; else -> key }
                    Box(
                        Modifier.weight(1f).heightIn(min = 50.dp)
                            .then(
                                if (key.isEmpty()) Modifier else Modifier.clickable(role = Role.Button) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (key) { "⌫" -> onErase(); corner -> onCorner(); else -> onDigit(key) }
                                }.semantics { contentDescription = spoken }
                            ),
                        contentAlignment = Alignment.Center
                    ) { Text(key, style = MaterialTheme.typography.headlineSmall) }
                }
            }
        }
    }
}
