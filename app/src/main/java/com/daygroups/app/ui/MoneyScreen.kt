@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_INVEST
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.data.TX_WITHDRAW
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Money
import com.daygroups.app.domain.Recount
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Selection
import com.daygroups.app.ui.sand.sandTube
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private fun monthName(m: YearMonth) = m.format(DateTimeFormatter.ofPattern("MMMM"))
private fun monthTitle(m: YearMonth) = m.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
private fun shortDay(day: Long, today: LocalDate): String = when (day) {
    today.toEpochDay() -> "today"
    today.toEpochDay() - 1 -> "yesterday"
    else -> LocalDate.ofEpochDay(day).let { it.format(DateTimeFormatter.ofPattern(if (it.year == today.year) "d MMM" else "d MMM yyyy")) }
}

private fun sumText(amount: Long) = "${Fmt.money(amount)} ${Fmt.currency}"
private fun Money?.orZero() = this ?: Money(0L, 0L)

/** What there is, and what is left per day, for the start of the app. */
@Composable
fun moneyFace(vm: BudgetViewModel, hidden: Boolean): Face {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = now.toLocalDate()
    val d = data ?: return Face.Empty
    val total = remember(d) { Budget.accountMap(d.entries, d.accounts).values.sumOf { it.balance } }
    val spent = remember(d, today) { Budget.spent(d.entries, YearMonth.from(today)) }
    val limit = d.categories.firstOrNull { it.name == Budget.TOTAL }?.monthLimit ?: 0
    val perDay = Budget.dailyBudgetLeft(spent, limit, today)
    return Face(
        Fmt.masked(Fmt.money(total), hidden), "",
        if (perDay != null) "${Fmt.masked(sumText(perDay), hidden)} a day" else "${Fmt.masked(sumText(spent), hidden)} spent",
        if (perDay != null) "left to spend" else "this month", spendingOf(d, today, hidden)
    )
}

/** What each of the last three weeks' days cost; nothing while amounts are hidden. */
@Composable
private fun spendingOf(d: BudgetData, today: LocalDate, hidden: Boolean): Strip? = remember(d.entries, today, hidden) {
    if (hidden) null else {
        val byDay = d.entries.filter { it.type == TX_PAY }.groupBy { it.day }
        Strip.Days((20L downTo 0L).map { ago -> byDay[today.toEpochDay() - ago].orEmpty().sumOf { it.amount.toLong() } })
    }
}

@Composable
fun MoneyAction(nav: NavController, tight: Boolean, hidden: Boolean, onToggleHidden: () -> Unit) {
    val eye: @Composable () -> Unit = {
        GoButton(
            "", onToggleHidden, icon = if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye,
            description = if (hidden) "Show amounts" else "Hide amounts", main = false
        )
    }
    val spend: @Composable () -> Unit = {
        GoButton("Spend", { nav.navigate("entry/0") }, icon = R.drawable.ic_add, description = "Add expense")
    }
    // Under Spend where the row is tall enough, so the total keeps its width; beside it where it is not.
    if (tight) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { eye(); spend() } else { spend(); eye() }
}

@Composable
fun MoneyPage(vm: BudgetViewModel, routine: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val routineData by routine.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = now.toLocalDate()
    val routineToday = Routine.routineDay(now)
    val undo = LocalUndo.current

    var logging by remember { mutableStateOf<Pair<MoneyReminderEntity, Int>?>(null) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterAccountId by rememberSaveable { mutableStateOf<Int?>(null) }
    var filterCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var filterDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDay by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(Repo.budgetHidden) }

    val month = YearMonth.from(today).minusMonths(back.toLong())
    val routineRestock = remember(routineData, routineToday) {
        routineData?.let { Routine.needToBuy(it.effective(routineToday)).sumOf { p -> p.price.toLong() } } ?: 0L
    }
    val dueForList = remember(data?.reminders, today) {
        data?.reminders.orEmpty().mapNotNull { r -> Due.pending(r, today).takeIf { it.isNotEmpty() }?.let { r to it } }
    }

    val dNow = data
    val shown = remember(dNow?.entries, month) { dNow?.entries.orEmpty().filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == month } }
    val q = searchQuery.trim()
    val filtered = remember(shown, filterAccountId, filterCategory, filterDay, q, dNow?.accounts) {
        shown.filter { e ->
            (filterDay == null || e.day == filterDay) &&
                (filterAccountId == null || e.account == filterAccountId || e.toAccount == filterAccountId) &&
                Search.spendingIn(e, filterCategory) &&
                Search.entry(e, dNow?.accounts.orEmpty(), q)
        }
    }
    val hasFilter = filterAccountId != null || filterCategory != null || filterDay != null || q.isNotEmpty()

    val visibleIds = remember(filtered) { filtered.map { it.id } }
    var sel by remember { mutableStateOf(Selection()) }
    val selection = sel.within(visibleIds)
    var categoryPicker by remember { mutableStateOf(false) }
    var recount by remember { mutableStateOf<Pair<Set<Long>, List<Recount>>?>(null) }
    fun deleteSelected(ids: Set<Long>, fixes: List<Recount>) {
        sel = Selection()
        vm.deleteMany(ids) { removed ->
            fixes.forEach { vm.save(it.new) }
            if (removed.isNotEmpty()) undo.offer(
                "Deleted ${removed.size} ${if (removed.size == 1) "entry" else "entries"}",
                { vm.restoreMany(removed); fixes.forEach { vm.save(it.old) } }
            )
        }
    }
    BackHandler(enabled = selection.active) { sel = Selection() }

    Page(
        title = if (selection.active) "${selection.count} selected" else Area.MONEY.title,
        onClose = if (selection.active) { { sel = Selection() } } else null,
        closeLabel = "Close selection", closeIcon = Icons.Default.Close,
        actions = {
            if (selection.active) MiniButton(
                { sel = if (selection.allSelected(visibleIds)) Selection() else selection.selectAll(visibleIds) },
                Modifier.semantics { contentDescription = "Select all ${visibleIds.size} shown entries" }
            ) { Text(if (selection.allSelected(visibleIds)) "None" else "All") }
            else IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
        },
        foot = if (!selection.active) null else {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton({ categoryPicker = true }, Modifier.weight(1.4f)) { Text("Category", maxLines = 1) }
                    WideButton({
                        val ids = selection.ids
                        val all = data?.entries.orEmpty()
                        val fixes = Budget.keepCounted(all, all.filter { it.id in ids }, emptyList())
                        if (fixes.isEmpty()) deleteSelected(ids, fixes) else recount = ids to fixes
                    }, Modifier.weight(1f)) { Text("Delete", color = DgColors.Error, maxLines = 1) }
                }
            }
        }
    ) {
        val d = data ?: return@Page
        val money = remember(d.entries, d.accounts) { Budget.accountMap(d.entries, d.accounts) }
        val shownAccounts = remember(d.accounts, money) {
            Budget.shown(d.accounts, money)
        }
        val upcomingBills = remember(d.reminders, today) { Due.billsAhead(d.reminders, today) }
        val upcomingTotal = upcomingBills + routineRestock

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp)
        ) {
            item(key = "total") {
                val total = money.values.sumOf { it.balance }
                val invested = money.values.sumOf { it.invested }
                val free = total - upcomingTotal
                Column {
                    val totalText = Fmt.masked(Fmt.money(total), hidden)
                    Hero(
                        Area.MONEY, totalText, spendingOf(d, today, hidden),
                        "Total balance ${if (hidden) Fmt.HIDDEN_DESC else totalText}"
                    )
                    val freeText = "${Fmt.masked(sumText(free), hidden)} free\nafter what is coming up"
                    Say(freeText, Modifier.amountDesc(hidden, freeText))
                    val small = listOfNotNull(
                        if (upcomingTotal > 0) "Coming up ${Fmt.masked(Fmt.money(upcomingTotal), hidden)}" else null,
                        if (invested != 0L) "Invested ${Fmt.masked(Fmt.money(invested), hidden)}" else null
                    ).joinToString(", ")
                    if (small.isNotEmpty()) Text(small, Modifier.amountDesc(hidden, small).padding(bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WideButton(
                            { hidden = !hidden; Repo.budgetHidden = hidden },
                            Modifier.width(56.dp).semantics { contentDescription = if (hidden) "Show amounts" else "Hide amounts" }
                        ) { Icon(painterResource(if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye), null, Modifier.size(24.dp)) }
                        WideButton({ nav.navigate("income") }, Modifier.weight(1f)) { Text("Add money", maxLines = 1) }
                        WideButton({ nav.navigate("entry/0") }, Modifier.weight(1f), primary = true) {
                            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                            Text("Expense", maxLines = 1)
                        }
                    }
                    val oneAccount = d.accounts.ifEmpty { Budget.DEFAULT_ACCOUNTS }.count { !it.archived } < 2
                    WideButton(
                        { nav.navigate(if (oneAccount) "accounts" else "transfer") }, Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) { Text("Transfer", maxLines = 1) }
                    if (oneAccount) Text(
                        "Transfer needs a second account. Add one under Accounts.",
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            items(dueForList, key = { "due${it.first.id}" }) { (r, months) ->
                val dueMonth = months.first()
                val on = shortDay(Due.date(dueMonth, r.dayOfMonth).toEpochDay(), today)
                val more = if (months.size > 1) ", ${months.size - 1} more after this" else ""
                val text = "${Fmt.masked(Fmt.cur(r.amount), hidden)}, ${Budget.accountName(r.account, d.accounts)}, due $on$more"
                DueCard(
                    r.name, text, Modifier.amountDesc(hidden, text),
                    onSkip = { TapGuard.dueSkip.run { vm.skipDue(r.id, dueMonth) { a -> undo.offer("${r.name} skipped", { vm.unanswer(a) }) } } },
                    onLog = { logging = r to dueMonth }
                )
            }
            item(key = "month") {
                val spent = remember(d.entries, month) { Budget.byCategory(d.entries, month) }
                val totalSpent = remember(d.entries, month) { Budget.spent(d.entries, month) }
                // Total first, then the categories in their own order, then what has no limit.
                val limits = remember(d.categories) { d.categories.filter { it.monthLimit > 0 }.sortedBy { it.name != Budget.TOTAL } }
                val limited = remember(limits) { limits.map { it.name }.toSet() }
                val other = remember(spent, limited) {
                    spent.entries.filter { (cat, amt) -> amt > 0L && cat !in limited }.sortedByDescending { it.value }
                }
                Column {
                    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Spent in ${if (month.year == today.year) monthName(month) else monthTitle(month)}",
                            Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = { back++; filterDay = null }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                        IconButton(onClick = { back--; filterDay = null }, enabled = back > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
                    }
                    if (back == 0) Budget.dailyBudgetLeft(totalSpent, limits.firstOrNull { it.name == Budget.TOTAL }?.monthLimit ?: 0, today)?.let {
                        val text = "${Fmt.masked(sumText(it), hidden)} a day left to spend"
                        Text(text, Modifier.amountDesc(hidden, text).padding(bottom = 10.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    val bars = limits.map { Bar(it.name, if (it.name == Budget.TOTAL) totalSpent else spent[it.name] ?: 0L, it.monthLimit) }
                    if (bars.isNotEmpty()) LimitBars(
                        bars, if (back == 0) today.dayOfMonth.toFloat() / month.lengthOfMonth() else null, hidden, filterCategory
                    ) { name -> if (name == Budget.TOTAL) nav.navigate("categories") else filterCategory = if (filterCategory == name) null else name }
                    other.forEach { (cat, amount) ->
                        val active = filterCategory == cat
                        RuledRow(
                            selected = active, onClick = { filterCategory = if (active) null else cat },
                            onClickLabel = if (active) "Clear category filter" else "Filter by ${cat.ifEmpty { "Uncategorized" }}"
                        ) {
                            Text(cat.ifEmpty { "Uncategorized" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Figure(Fmt.money(amount), hidden)
                        }
                    }
                    LinkRow(if (limits.isEmpty()) "Set monthly limits" else "Categories and limits") { nav.navigate("categories") }

                    val c = remember(d.entries, month, today) { Budget.compare(d.entries, month, today) }
                    SectionTitle(if (back == 0) "So far" else monthName(month))
                    if (back == 0) MoneyRow("Spent today", remember(d.entries, today) { Budget.spentOn(d.entries, today) }, hidden)
                    MoneyRow(if (back == 0) "Spent this month" else "Spent", c.spent, hidden)
                    if (c.lastTotal > 0) {
                        val before = monthName(month.minusMonths(1))
                        if (back == 0) MoneyRow("By this day in $before", c.sameDays, hidden)
                        MoneyRow("All of $before", c.lastTotal, hidden)
                    }
                    MoneyRow("Salary", Budget.salary(d.entries, month), hidden)
                    LinkRow("Salary and bill reminders") { nav.navigate("reminders") }
                }
            }
            item(key = "accounts") {
                Column {
                    SectionTitle("Accounts", "Manage", onTrailing = { nav.navigate("accounts") })
                    shownAccounts.forEach { acc ->
                        val m = money[acc.id].orZero()
                        val salary = d.entries.firstOrNull { it.account == acc.id && it.type == TX_SALARY }
                        val sub = listOfNotNull(
                            if (acc.archived) "Archived" else null,
                            if (m.invested > 0) "Invested ${Fmt.masked(Fmt.money(m.invested), hidden)}" else null,
                            salary?.let { "Salary landed ${shortDay(it.day, today)}" }
                        ).joinToString(", ")
                        val active = filterAccountId == acc.id
                        RuledRow(
                            selected = active, onClick = { filterAccountId = if (active) null else acc.id },
                            onClickLabel = if (active) "Clear account filter" else "Filter by ${acc.name}"
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(acc.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (sub.isNotEmpty()) Text(sub, Modifier.amountDesc(hidden, sub), style = MaterialTheme.typography.bodySmall)
                            }
                            Figure(Fmt.money(m.balance), hidden, if (m.balance < 0) DgColors.Error else DgColors.Text, MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
            }
            item(key = "log") {
                val logTrailing = when {
                    filtered.isEmpty() && !hasFilter -> null
                    !hasFilter -> "${filtered.size}"
                    else -> "${filtered.size}, ${Fmt.masked(Fmt.money(sumOf(filtered, filterAccountId)), hidden)}"
                }
                Column {
                    SectionTitle("Log", logTrailing, trailingDescription = if (hidden) logTrailing?.let { hiddenDesc(it) } else null)
                    SearchField(searchQuery, "Note, category or account", { searchQuery = it })
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Chip(filterDay != null, { if (filterDay == null) pickingDay = true else filterDay = null }) {
                            Text(filterDay?.let { "${Fmt.dayHeader(it, today)} ✕" } ?: "Pick a day")
                        }
                        filterAccountId?.let { id -> Chip(true, { filterAccountId = null }) { Text("${Budget.accountName(id, d.accounts)} ✕") } }
                        filterCategory?.let { cat -> Chip(true, { filterCategory = null }) { Text("${cat.ifEmpty { "Uncategorized" }} ✕") } }
                    }
                }
            }
            if (filtered.isEmpty()) item(key = "nothing") {
                Text(
                    when {
                        d.entries.isEmpty() -> "Nothing logged yet. To set what an account holds now, add an entry and pick Correct balance."
                        hasFilter -> "No matching entries in ${monthName(month)}."
                        else -> "Nothing logged in ${monthName(month)}."
                    },
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
            Budget.byDay(filtered).forEach { (day, spentThatDay, list) ->
                item(key = "day$day") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp).hairline().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                        Text(Fmt.dayHeader(day, today), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                        if (spentThatDay > 0) Fmt.masked(Fmt.money(spentThatDay), hidden).let {
                            Text(it, Modifier.amountDesc(hidden, it), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                items(list, key = { it.id }) { e ->
                    EntryRow(
                        e, d.accounts, today, hidden,
                        selecting = selection.active, selected = e.id in selection,
                        onLongClick = { sel = selection.add(e.id) }
                    ) { if (selection.active) sel = selection.toggle(e.id) else nav.navigate("entry/${e.id}") }
                }
            }
        }
    }

    recount?.let { (ids, fixes) ->
        CountedDialog(fixes, { recount = null }) { recount = null; deleteSelected(ids, it) }
    }

    if (categoryPicker) {
        val names = data?.categories.orEmpty().map { it.name }.filter { it.isNotBlank() }
        LedgerSheet(title = "Category for ${selection.count} selected", onDismiss = { categoryPicker = false }) {
            Text("Applies to expenses and added money; other entry types are left as they are.", style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
            (listOf("") + names).forEach { name ->
                RuledRow(onClick = {
                    categoryPicker = false
                    val ids = selection.ids
                    sel = Selection()
                    vm.setCategoryMany(ids, name) { prev ->
                        if (prev.isNotEmpty()) undo.offer(
                            "Changed category of ${prev.size} ${if (prev.size == 1) "entry" else "entries"}",
                            { vm.restoreCategories(prev) }
                        )
                    }
                }, onClickLabel = "Set category to ${name.ifEmpty { "Uncategorized" }}") {
                    Text(name.ifEmpty { "Uncategorized" }, Modifier.weight(1f))
                }
            }
        }
    }

    if (pickingDay) DateDialog(filterDay ?: today.toEpochDay(), { pickingDay = false }, maxEpochDay = today.toEpochDay()) {
        filterDay = it
        // The log shows one month, so go to the picked day's.
        back = ChronoUnit.MONTHS.between(YearMonth.from(LocalDate.ofEpochDay(it)), YearMonth.from(today)).toInt().coerceAtLeast(0)
    }

    val accounts = data?.accounts.orEmpty()
    logging?.let { (r, dueMonth) ->
        var amount by remember(r.id, dueMonth) { mutableStateOf(r.amount.toString()) }
        val value = amount.toIntOrNull() ?: 0
        val on = shortDay(Due.date(dueMonth, r.dayOfMonth).toEpochDay(), today)
        LedgerSheet(title = "Log ${r.name}", onDismiss = { logging = null }) {
            Text(
                "${Budget.accountName(r.account, accounts)}, due $on",
                style = MaterialTheme.typography.bodySmall,
                color = DgColors.Secondary
            )
            LedgerNumberField(amount, "Amount, ${Fmt.currency}", 9) { amount = it }
            PrimaryButton("Log it", enabled = value > 0) {
                vm.logDue(r.id, dueMonth, value)
                logging = null
            }
        }
    }
}

/** What the shown entries add up to: plain spending on its own, otherwise in minus out. */
private fun sumOf(entries: List<EntryEntity>, account: Int?): Long =
    if (entries.isNotEmpty() && entries.all { it.type == TX_PAY }) entries.sumOf { it.amount.toLong() }
    else entries.sumOf { e ->
        when (e.type) {
            TX_PAY, TX_INVEST -> -e.amount.toLong()
            TX_SALARY, TX_WITHDRAW, TX_ADD, TX_CORRECT -> e.amount.toLong()
            TX_TRANSFER -> when (account) {
                e.account -> -e.amount.toLong()
                e.toAccount -> e.amount.toLong()
                else -> 0L
            }
            else -> 0L
        }
    }

@Composable
private fun DueCard(name: String, text: String, textModifier: Modifier, onSkip: () -> Unit, onLog: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).then(
            if (LocalPalette.current.classic) Modifier.border(1.5.dp, DgColors.Accent, MaterialTheme.shapes.large)
            else Modifier.gel(corner = 30.dp, bevel = 16.dp)
        ).padding(18.dp)
    ) {
        Text("$name is due", style = MaterialTheme.typography.headlineSmall)
        Text(text, textModifier.padding(top = 2.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(onSkip, Modifier.weight(1f).semantics { contentDescription = "Skip $name" }, minHeight = 50.dp) { Text("Skip") }
            WideButton(onLog, Modifier.weight(1f).semantics { contentDescription = "Log $name" }, primary = true, minHeight = 50.dp) { Text("Log it") }
        }
    }
}

private class Bar(val name: String, val spent: Long, val limit: Int)

/** One tube for each limit, filling as it is spent and running over past it; the line across, [marker], is where the month is. */
@Composable
private fun LimitBars(bars: List<Bar>, marker: Float?, hidden: Boolean, picked: String?, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 6.dp
        val each = ((maxWidth + gap) / bars.size - gap).coerceAtLeast(66.dp)
        val tube = minOf(each * 0.72f, 58.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            bars.forEach { b ->
                val part = b.spent.toFloat() / b.limit
                val name = b.name.ifEmpty { "All" }
                val now = DgColors.Text
                val source = remember { MutableInteractionSource() }
                val spoken = if (hidden) "$name, ${Fmt.HIDDEN_DESC}" else "$name, ${Fmt.money(b.spent)} of ${Fmt.money(b.limit.toLong())}"
                Column(
                    Modifier.width(each).squish(source, 20.dp).clickable(source, null, role = Role.Button) { onPick(b.name) }
                        .clearAndSetSemantics {
                            contentDescription = spoken
                            role = Role.Button
                            selected = picked == b.name
                            onClick { onPick(b.name); true }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Canvas(Modifier.width(tube).height(150.dp)) {
                        if (p.sand) {
                            sandTube(part.coerceIn(0f, 1f), if (part > 1f) p.error else p.accent, p.tint, marker, now)
                            return@Canvas
                        }
                        if (p.classic) {
                            // A column of dots, one of them where spending should be by now.
                            val rows = 15
                            val step = size.height / rows
                            val cols = (size.width / step).toInt().coerceIn(1, 8)
                            val left = (size.width - (cols - 1) * step) / 2
                            val lit = (part.coerceIn(0f, 1f) * rows).roundToInt().coerceAtLeast(if (b.spent > 0) 1 else 0)
                            val due = marker?.let { (it * rows).roundToInt().coerceIn(1, rows) - 1 }
                            for (r in 0 until rows) for (c in 0 until cols) {
                                val color = if (r == due) now else if (r < lit) { if (part > 1f) p.error else p.accent } else p.tint
                                drawCircle(color, step * if (r < lit || r == due) 0.42f else 0.3f, Offset(left + c * step, size.height - (r + 0.5f) * step))
                            }
                            return@Canvas
                        }
                        val round = size.width / 2
                        gel(p.hollow, Offset.Zero, size, round.toDp(), 10.dp, hollow = true)
                        val edge = 5.dp.toPx()
                        val wide = size.width - 2 * edge
                        val room = size.height - 2 * edge
                        val tall = (room * part.coerceIn(0f, 1f)).coerceAtLeast(wide)
                        if (b.spent > 0) gel(p.gel.copy(lamp = false), Offset(edge, size.height - edge - tall), Size(wide, tall), (wide / 2).toDp(), 15.dp)
                        // Over the limit it stands above the rim and runs down the side.
                        if (part > 1f) {
                            val drop = 15.dp.toPx()
                            gel(p.gel.copy(lamp = false), Offset(size.width * 0.12f, -6.dp.toPx()), Size(size.width * 0.76f, 18.dp.toPx()), 9.dp, 9.dp)
                            gel(p.gel.copy(lamp = false), Offset(size.width - drop * 0.6f, 6.dp.toPx()), Size(drop, 46.dp.toPx()), 8.dp, 8.dp)
                        }
                        if (marker != null) {
                            val y = edge + room * (1 - marker.coerceIn(0f, 1f))
                            drawRoundRect(now, Offset(-4.dp.toPx(), y - 1.5.dp.toPx()), Size(size.width + 8.dp.toPx(), 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                        }
                    }
                    Fig(Fmt.masked(Fmt.money(b.spent), hidden), Modifier.padding(top = 7.dp), size = 24.dp, color = if (Budget.level(b.spent, b.limit) == 2) DgColors.Error else DgColors.Text)
                    Text("of ${Fmt.masked(Fmt.money(b.limit.toLong()), hidden)}", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    Text(
                        name, style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (picked == b.name) TextDecoration.Underline else null, modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    RuledRow(onClick = onClick) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
private fun Figure(text: String, hidden: Boolean, color: Color = DgColors.Text, style: TextStyle = MaterialTheme.typography.titleMedium) {
    val shown = Fmt.masked(text, hidden)
    Text(shown, Modifier.amountDesc(hidden, shown), color = color, style = style, maxLines = 1)
}

/** Screen readers hear "Amount hidden" instead of the dots while amounts are masked. */
internal fun Modifier.amountDesc(hidden: Boolean, shown: String): Modifier =
    if (!hidden) this else clearAndSetSemantics { contentDescription = hiddenDesc(shown) }

private fun hiddenDesc(shown: String): String = shown.replace(Fmt.masked("", true), Fmt.HIDDEN_DESC)

@Composable
private fun MoneyRow(label: String, amount: Long, hidden: Boolean) {
    RuledRow {
        Text(label, Modifier.weight(1f))
        Figure(Fmt.money(amount), hidden)
    }
}

@Composable
private fun EntryRow(
    e: EntryEntity, accounts: List<AccountEntity>, today: LocalDate, hidden: Boolean,
    selecting: Boolean, selected: Boolean, onLongClick: () -> Unit, onClick: () -> Unit
) {
    val account = Budget.accountName(e.account, accounts)
    val kind = when (e.type) {
        TX_PAY -> e.category.ifEmpty { "Pay" }
        TX_ADD -> e.category.ifEmpty { "Add" }
        else -> Budget.TYPE_NAMES.getOrElse(e.type) { "Entry" }
    }
    val where = if (e.type == TX_TRANSFER) "$account to ${Budget.accountName(e.toAccount, accounts)}" else account
    val title = e.note.ifBlank { kind }
    val sub = listOfNotNull(if (e.note.isBlank()) null else kind, where, shortDay(e.day, today)).joinToString(", ")
    val sign = when (e.type) {
        TX_PAY -> "−"
        TX_SALARY, TX_WITHDRAW, TX_ADD -> "+"
        TX_CORRECT -> if (e.amount > 0) "+" else ""
        else -> ""
    }
    val figureColor = when (e.type) {
        TX_SALARY, TX_ADD -> DgColors.Good
        else -> DgColors.Text
    }
    RuledRow(
        selected = selected,
        modifier = if (selected) Modifier.semantics { stateDescription = "Selected" } else Modifier,
        onClick = onClick,
        onClickLabel = if (selecting) (if (selected) "Deselect entry" else "Select entry") else "Edit entry",
        onLongClick = onLongClick,
        onLongClickLabel = "Select entries"
    ) {
        if (selecting) Icon(
            Icons.Default.CheckCircle, null,
            tint = if (selected) DgColors.Text else DgColors.Muted
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Figure(sign + Fmt.money(e.amount.toLong()), hidden, figureColor)
    }
}
