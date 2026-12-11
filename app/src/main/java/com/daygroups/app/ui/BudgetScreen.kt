@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.semantics.stateDescription
import com.daygroups.app.domain.Selection
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private fun monthName(m: YearMonth) = m.format(DateTimeFormatter.ofPattern("MMMM"))
private fun monthTitle(m: YearMonth) = m.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
private fun shortDay(day: Long, today: LocalDate): String = when (day) {
    today.toEpochDay() -> "today"
    today.toEpochDay() - 1 -> "yesterday"
    else -> LocalDate.ofEpochDay(day).let { it.format(DateTimeFormatter.ofPattern(if (it.year == today.year) "d MMM" else "d MMM yyyy")) }
}

@Composable
fun BudgetScreen(vm: BudgetViewModel, routine: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val routineData by routine.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = now.toLocalDate()
    val routineToday = Routine.routineDay(now)
    val undo = LocalUndo.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var logging by remember { mutableStateOf<Pair<MoneyReminderEntity, Int>?>(null) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterAccountId by rememberSaveable { mutableStateOf<Int?>(null) }
    var filterCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var filterDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDay by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(Repo.budgetHidden) }

    val month = YearMonth.from(today).minusMonths(back.toLong())
    val routineRestock = remember(routineData, routineToday) {
        routineData?.let { Routine.needToBuy(it.effective(routineToday)).sumOf { p -> p.price }.toLong() } ?: 0L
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
                (filterCategory == null || e.category == filterCategory) &&
                Search.entry(e, dNow?.accounts.orEmpty(), q)
        }
    }
    val hasFilter = filterAccountId != null || filterCategory != null || filterDay != null || q.isNotEmpty()

    val visibleIds = remember(filtered) { filtered.map { it.id } }
    var sel by remember { mutableStateOf(Selection()) }
    val selection = sel.within(visibleIds)
    var categoryPicker by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.active) { sel = Selection() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(LocalUndo.current.state) },
        topBar = {
            if (selection.active) TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { sel = Selection() }) { Icon(Icons.Default.Close, "Close selection") }
                },
                title = { Text("${selection.count} selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) },
                actions = {
                    TextButton(
                        onClick = { sel = if (selection.allSelected(visibleIds)) Selection() else selection.selectAll(visibleIds) },
                        modifier = Modifier.semantics { contentDescription = "Select all ${visibleIds.size} shown entries" }
                    ) { Text("All") }
                    IconButton(onClick = { categoryPicker = true }) {
                        Icon(Icons.Default.Edit, "Change category of ${selection.count} selected", tint = DgColors.Secondary)
                    }
                    IconButton(onClick = {
                        val ids = selection.ids
                        sel = Selection()
                        vm.deleteMany(ids) { removed ->
                            if (removed.isNotEmpty()) undo.offer(
                                "Deleted ${removed.size} ${if (removed.size == 1) "entry" else "entries"}",
                                { vm.restoreMany(removed) }
                            )
                        }
                    }) {
                        Icon(Icons.Default.Delete, "Delete ${selection.count} selected", tint = MaterialTheme.colorScheme.error)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            ) else TopAppBar(
                title = {
                    Column {
                        Text("Budget", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                        Text(monthTitle(month), style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        hidden = !hidden
                        Repo.budgetHidden = hidden
                    }, modifier = Modifier.semantics { contentDescription = if (hidden) "Show amounts" else "Hide amounts" }) {
                        Text(if (hidden) "🙈" else "👁")
                    }
                    IconButton(onClick = {
                        val opening = !searching
                        searching = opening
                        if (!opening) {
                            searchQuery = ""
                        } else if (data != null) {
                            val logIndex = 4 + if (dueForList.isNotEmpty()) 1 else 0
                            scope.launch { listState.animateScrollToItem(logIndex) }
                        }
                    }) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = if (searching) "Close search" else "Search log",
                            tint = if (searching) MaterialTheme.colorScheme.primary else DgColors.Secondary
                        )
                    }
                    IconButton(onClick = { nav.navigate("settings") }) {
                        Icon(painterResource(R.drawable.ic_settings), "Settings", tint = DgColors.Secondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate("entry/0") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "Add expense") }
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        val money = remember(d.entries, d.accounts) { Budget.accountMap(d.entries, d.accounts) }
        val shownAccounts = remember(d.accounts, money) {
            d.accounts.filter { acc ->
                !acc.archived || (money[acc.id]?.let { it.balance != 0L || it.invested != 0L } ?: false)
            }
        }
        val currentMonthIdx = Due.index(YearMonth.from(today))
        val upcomingBills = remember(d.reminders, today) {
            d.reminders.filter { it.type == TX_PAY }.sumOf { r ->
                val pend = Due.pending(r, today)
                var sum = pend.size * r.amount.toLong()
                if (currentMonthIdx !in pend && r.doneMonth < currentMonthIdx &&
                    Due.date(currentMonthIdx, r.dayOfMonth).isAfter(today)
                ) {
                    sum += r.amount.toLong()
                }
                sum
            }
        }
        val upcomingTotal = upcomingBills + routineRestock


        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 112.dp)
        ) {
            item {
                val totalBalance = money.values.sumOf { it.balance }
                val totalInvested = money.values.sumOf { it.invested }
                val freeToSpend = totalBalance - upcomingTotal
                Column(Modifier.padding(top = 8.dp)) {
                    Text("Total balance, ${Fmt.currency}", style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
                    Text(
                        Fmt.masked(Fmt.money(totalBalance), hidden),
                        modifier = Modifier.amountDesc(hidden, Fmt.masked(Fmt.money(totalBalance), hidden)),
                        style = MaterialTheme.typography.displayMedium,
                        color = if (totalBalance < 0) DgColors.Error else MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("Invested ${Fmt.masked(Fmt.money(totalInvested), hidden)}", Modifier.amountDesc(hidden, "Invested ${Fmt.masked(Fmt.money(totalInvested), hidden)}"), style = MaterialTheme.typography.bodyMedium, color = DgColors.Secondary)
                        Text("·", style = MaterialTheme.typography.bodyMedium, color = DgColors.Muted)
                        Text(
                            "Upcoming ${Fmt.masked(Fmt.money(upcomingTotal), hidden)}",
                            modifier = Modifier.amountDesc(hidden, "Upcoming ${Fmt.masked(Fmt.money(upcomingTotal), hidden)}"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (upcomingTotal > 0) DgColors.Warn else DgColors.Secondary
                        )
                        Text("·", style = MaterialTheme.typography.bodyMedium, color = DgColors.Muted)
                        Text(
                            "Free ${Fmt.masked(Fmt.money(freeToSpend), hidden)}",
                            modifier = Modifier.amountDesc(hidden, "Free ${Fmt.masked(Fmt.money(freeToSpend), hidden)}"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (freeToSpend >= 0) DgColors.Sage else DgColors.Error
                        )
                    }
                }
            }
            if (dueForList.isNotEmpty()) item {
                Column {
                    SectionTitle("Due", "${dueForList.sumOf { it.second.size }}")
                    dueForList.forEach { (r, months) ->
                        val dueMonth = months.first()
                        val on = shortDay(Due.date(dueMonth, r.dayOfMonth).toEpochDay(), today)
                        val more = if (months.size > 1) " · ${months.size - 1} more after this" else ""
                        RuledRow {
                            Column(Modifier.weight(1f)) {
                                Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val dueText = "${Fmt.masked(Fmt.cur(r.amount), hidden)} · ${Budget.accountName(r.account, d.accounts)} · due $on$more"
                                Text(
                                    dueText,
                                    Modifier.amountDesc(hidden, dueText),
                                    style = MaterialTheme.typography.bodySmall, color = DgColors.Warn
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { vm.skipDue(r.id, dueMonth) { a -> undo.offer("${r.name} skipped", { vm.unanswer(a) }) } },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.semantics { contentDescription = "Skip ${r.name}" }
                                ) { Text("Skip", color = DgColors.Secondary) }
                                TextButton(
                                    onClick = { logging = r to dueMonth },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.semantics { contentDescription = "Log ${r.name}" }
                                ) { Text("Log it") }
                            }
                        }
                    }
                }
            }
            item {
                Column {
                    SectionTitle("Accounts", "+ Manage", onTrailing = { nav.navigate("accounts") })
                    shownAccounts.forEach { acc ->
                        val m = money[acc.id] ?: Money(0L, 0L)
                        val salary = d.entries.firstOrNull { it.account == acc.id && it.type == TX_SALARY }
                        val sub = listOfNotNull(
                            if (m.invested > 0) "Invested ${Fmt.masked(Fmt.money(m.invested), hidden)}" else null,
                            salary?.let { "Salary landed ${shortDay(it.day, today)}" }
                        ).joinToString(" · ")
                        val active = filterAccountId == acc.id
                        RuledRow(
                            onClick = { filterAccountId = if (active) null else acc.id },
                            onClickLabel = if (active) "Clear account filter" else "Filter by ${acc.name}"
                        ) {
                            if (active) {
                                Box(Modifier.width(3.dp).height(32.dp).background(DgColors.Gold))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (acc.archived) "${acc.name} (archived)" else acc.name,
                                    color = when {
                                        active -> DgColors.Gold
                                        acc.archived -> DgColors.Secondary
                                        else -> DgColors.Text
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (sub.isNotEmpty()) Text(sub, Modifier.amountDesc(hidden, sub), style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
                            }
                            Figure(Fmt.money(m.balance), hidden, if (m.balance < 0) DgColors.Error else DgColors.Text)
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { back++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                        Text(
                            monthTitle(month), Modifier.weight(1f), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                        )
                        IconButton(onClick = { back-- }, enabled = back > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
                    }
                    val c = remember(d.entries, month, today) { Budget.compare(d.entries, month, today) }
                    MoneyRow("Spent", c.spent, hidden)
                    if (back == 0) MoneyRow("Spent today", remember(d.entries, today) { Budget.spentOn(d.entries, today) }, hidden)
                    if (c.lastTotal > 0) {
                        val before = monthName(month.minusMonths(1))
                        if (back == 0) MoneyRow("By this day in $before", c.sameDays, hidden)
                        MoneyRow("$before total", c.lastTotal, hidden)
                    }
                    MoneyRow("Salary", Budget.salary(d.entries, month), hidden)
                }
            }
            item {
                val spent = remember(d.entries, month) { Budget.byCategory(d.entries, month) }
                val totalSpent = remember(d.entries, month) { Budget.spent(d.entries, month) }
                // Total first, then the categories in their own order.
                val limits = remember(d.categories) {
                    d.categories.filter { it.monthLimit > 0 }.sortedBy { it.name != Budget.TOTAL }
                }
                val totalLimit = limits.firstOrNull { it.name == Budget.TOTAL }?.monthLimit ?: 0
                val dailyLeftText = if (back == 0 && totalLimit > 0) {
                    Budget.dailyBudgetLeft(totalSpent, totalLimit, today)?.let { Fmt.masked("${Fmt.cur(it.toInt())}/day left", hidden) }
                } else null
                val marker = if (back == 0) today.dayOfMonth.toFloat() / month.lengthOfMonth() else null
                val limitedNames = remember(limits) { limits.map { it.name }.toSet() }
                val otherSpent = remember(spent, limitedNames) {
                    spent.entries
                        .filter { (cat, amt) -> amt > 0L && cat !in limitedNames }
                        .sortedByDescending { it.value }
                }

                Column {
                    SectionTitle("Limits & spending", dailyLeftText, trailingDescription = if (hidden) dailyLeftText?.let { hiddenDesc(it) } else null)
                    limits.forEach { c ->
                        val isTotal = c.name == Budget.TOTAL
                        val s = if (isTotal) totalSpent else spent[c.name] ?: 0L
                        val color = when (Budget.level(s, c.monthLimit)) {
                            2 -> DgColors.Error
                            1 -> DgColors.Warn
                            else -> MaterialTheme.colorScheme.primary
                        }
                        val active = !isTotal && filterCategory == c.name
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isTotal) Modifier
                                    else Modifier.clickable(
                                        role = Role.Button,
                                        onClickLabel = if (active) "Clear category filter" else "Filter by ${c.name}"
                                    ) { filterCategory = if (active) null else c.name }
                                )
                                .padding(top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (active) {
                                Box(Modifier.width(3.dp).height(32.dp).background(DgColors.Gold))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row {
                                    Text(
                                        c.name.ifEmpty { "Total" },
                                        Modifier.weight(1f),
                                        color = if (active) DgColors.Gold else DgColors.Text
                                    )
                                    val limitText = Fmt.masked("${Fmt.money(s)} of ${Fmt.money(c.monthLimit.toLong())}", hidden)
                                    Text(
                                        limitText,
                                        Modifier.amountDesc(hidden, limitText),
                                        color = if (color == DgColors.Error || color == DgColors.Warn) color else DgColors.Secondary
                                    )
                                }
                                TickRuler(s.toFloat() / c.monthLimit, color, marker = marker)
                            }
                        }
                    }
                    otherSpent.forEach { (cat, amount) ->
                        val active = filterCategory == cat
                        RuledRow(
                            onClick = { filterCategory = if (active) null else cat },
                            onClickLabel = if (active) "Clear category filter" else "Filter by ${cat.ifEmpty { "Uncategorized" }}"
                        ) {
                            if (active) {
                                Box(Modifier.width(3.dp).height(24.dp).background(DgColors.Gold))
                            }
                            Text(
                                cat.ifEmpty { "Uncategorized" },
                                Modifier.weight(1f),
                                color = if (active) DgColors.Gold else DgColors.Text
                            )
                            Figure(Fmt.money(amount), hidden, if (active) DgColors.Gold else DgColors.Secondary)
                        }
                    }
                    LinkRow("Categories and limits") { nav.navigate("categories") }
                    LinkRow("Salary and bill reminders") { nav.navigate("reminders") }
                }
            }
            item {
                val logTrailing = when {
                    filtered.isEmpty() && !hasFilter -> null
                    !hasFilter -> "${filtered.size}"
                    else -> {
                        val spentOnly = filtered.isNotEmpty() && filtered.all { it.type == TX_PAY }
                        val sum = if (spentOnly) {
                            filtered.sumOf { it.amount.toLong() }
                        } else {
                            filtered.sumOf { e ->
                                when (e.type) {
                                    TX_PAY, TX_INVEST -> -e.amount.toLong()
                                    TX_SALARY, TX_WITHDRAW, TX_ADD, TX_CORRECT -> e.amount.toLong()
                                    TX_TRANSFER -> when (filterAccountId) {
                                        e.account -> -e.amount.toLong()
                                        e.toAccount -> e.amount.toLong()
                                        else -> 0L
                                    }
                                    else -> 0L
                                }
                            }
                        }
                        "${filtered.size} · ${Fmt.masked(Fmt.money(sum), hidden)}"
                    }
                }
                Column {
                    SectionTitle("Log", logTrailing, trailingDescription = if (hidden) logTrailing?.let { hiddenDesc(it) } else null)
                    if (searching) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.weight(1f)) {
                                LedgerField(
                                    value = searchQuery,
                                    label = "Search log",
                                    onChange = { searchQuery = it },
                                    placeholder = "Note, category, or account"
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, "Clear search", tint = DgColors.Secondary)
                                }
                            }
                        }
                    }
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = filterDay != null,
                            onClick = { if (filterDay == null) pickingDay = true else filterDay = null },
                            label = { Text(filterDay?.let { "Day: ${Fmt.dayHeader(it, today)} ✕" } ?: "Day") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DgColors.GoldDim,
                                selectedLabelColor = DgColors.Gold
                            )
                        )
                            filterAccountId?.let { id ->
                                FilterChip(
                                    selected = true,
                                    onClick = { filterAccountId = null },
                                    label = { Text("Account: ${Budget.accountName(id, d.accounts)} ✕") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DgColors.GoldDim,
                                        selectedLabelColor = DgColors.Gold
                                    )
                                )
                            }
                            filterCategory?.let { cat ->
                                FilterChip(
                                    selected = true,
                                    onClick = { filterCategory = null },
                                    label = { Text("Category: ${cat.ifEmpty { "Uncategorized" }} ✕") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DgColors.GoldDim,
                                        selectedLabelColor = DgColors.Gold
                                    )
                                )
                            }
                    }
                }
            }
            if (filtered.isEmpty()) item {
                Text(
                    when {
                        d.entries.isEmpty() -> "Nothing logged yet. To set what an account holds now, add an entry and pick Correct balance."
                        hasFilter -> "No matching entries in ${monthName(month)}."
                        else -> "Nothing logged in ${monthName(month)}."
                    },
                    color = DgColors.Secondary, modifier = Modifier.padding(vertical = 16.dp)
                )
            }
            Budget.byDay(filtered).forEach { (day, spentThatDay, list) ->
                item(key = "day$day") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp).hairline(), verticalAlignment = Alignment.Bottom) {
                        Text(Fmt.dayHeader(day, today), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = DgColors.Text)
                        if (spentThatDay > 0) Text(Fmt.masked(Fmt.money(spentThatDay), hidden), Modifier.amountDesc(hidden, Fmt.masked(Fmt.money(spentThatDay), hidden)), style = MaterialTheme.typography.titleSmall, color = DgColors.Secondary)
                    }
                }
                items(list, key = { it.id }) { e ->
                    EntryRow(
                        e, d.accounts, today, hidden,
                        selecting = selection.active,
                        selected = e.id in selection,
                        onLongClick = { sel = selection.add(e.id) }
                    ) { if (selection.active) sel = selection.toggle(e.id) else nav.navigate("entry/${e.id}") }
                }
            }
        }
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

    if (pickingDay) DateDialog(filterDay ?: today.toEpochDay(), { pickingDay = false }, maxEpochDay = today.toEpochDay()) { filterDay = it }

    val accounts = data?.accounts.orEmpty()
    logging?.let { (r, dueMonth) ->
        var amount by remember(r.id, dueMonth) { mutableStateOf(r.amount.toString()) }
        val value = amount.toIntOrNull() ?: 0
        val on = shortDay(Due.date(dueMonth, r.dayOfMonth).toEpochDay(), today)
        LedgerSheet(title = "Log ${r.name}", onDismiss = { logging = null }) {
            Text(
                "${Budget.accountName(r.account, accounts)} · due $on",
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

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    RuledRow(onClick = onClick) {
        Text(text, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DgColors.Muted)
    }
}

@Composable
private fun Figure(text: String, hidden: Boolean, color: Color = DgColors.Text) {
    val shown = Fmt.masked(text, hidden)
    Text(shown, Modifier.amountDesc(hidden, shown), color = color, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp))
}

/** Screen readers hear "Amount hidden" instead of the dots while amounts are masked. */
private fun Modifier.amountDesc(hidden: Boolean, shown: String): Modifier =
    if (!hidden) this else clearAndSetSemantics { contentDescription = hiddenDesc(shown) }

private fun hiddenDesc(shown: String): String = shown.replace(Fmt.masked("", true), Fmt.HIDDEN_DESC)

@Composable
private fun MoneyRow(label: String, amount: Long, hidden: Boolean) {
    RuledRow {
        Text(label, Modifier.weight(1f), color = DgColors.Secondary)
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
    val sub = listOfNotNull(if (e.note.isBlank()) null else kind, where, shortDay(e.day, today)).joinToString(" · ")
    val sign = when (e.type) {
        TX_PAY -> "−"
        TX_SALARY, TX_WITHDRAW, TX_ADD -> "+"
        TX_CORRECT -> if (e.amount > 0) "+" else ""
        else -> ""
    }
    val figureColor = when (e.type) {
        TX_SALARY -> MaterialTheme.colorScheme.primary
        TX_ADD -> DgColors.Sage
        else -> DgColors.Text
    }
    RuledRow(
        modifier = if (selected) Modifier.background(DgColors.GoldDim).semantics { stateDescription = "Selected" } else Modifier,
        onClick = onClick,
        onClickLabel = if (selecting) (if (selected) "Deselect entry" else "Select entry") else "Edit entry",
        onLongClick = onLongClick,
        onLongClickLabel = "Select entries"
    ) {
        if (selecting) Icon(
            Icons.Default.CheckCircle, null,
            tint = if (selected) DgColors.Gold else DgColors.Track
        )
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = DgColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Figure(sign + Fmt.money(e.amount.toLong()), hidden, figureColor)
    }
}
