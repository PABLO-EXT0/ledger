package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.Alert
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Comparison
import com.daygroups.app.domain.Money
import com.daygroups.app.domain.ProductSort
import com.daygroups.app.domain.QuickExpense
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.StatusFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val dec = YearMonth.of(2026, 12)

    private fun e(
        id: Long, type: Int, amount: Int, account: Int = ACC_BANK, date: LocalDate = today,
        to: Int = -1, category: String = ""
    ) = EntryEntity(id, date.toEpochDay(), account, type, amount, to, category)

    @Test fun eachTypeMovesTheRightMoney() {
        val m = Budget.accounts(
            listOf(
                e(1, TX_SALARY, 10_000), e(2, TX_PAY, 300), e(3, TX_INVEST, 4_000),
                e(4, TX_TRANSFER, 1_000, to = ACC_CASH), e(5, TX_CORRECT, -50), e(6, TX_WITHDRAW, 1_500)
            )
        )
        assertEquals(Money(6_150, 2_500), m[ACC_BANK])
        assertEquals(Money(1_000, 0), m[ACC_CASH])
        assertEquals(Money(0, 0), m[ACC_HALAN])
    }

    @Test fun balanceMayGoBelowZero() {
        assertEquals(-80L, Budget.accounts(listOf(e(1, TX_PAY, 80, ACC_CASH)))[ACC_CASH].balance)
    }

    @Test fun withdrawOverInvestedKeepsInvestedAtZero() {
        val m = Budget.accounts(listOf(e(1, TX_INVEST, 1_000), e(2, TX_WITHDRAW, 1_300)))
        assertEquals(Money(300, 0), m[ACC_BANK])
    }

    @Test fun withdrawDatedBeforeTheInvestIsNeverNegative() {
        val m = Budget.accounts(listOf(e(1, TX_INVEST, 1_000), e(2, TX_WITHDRAW, 400, date = today.minusDays(1))))
        assertEquals(Money(-600, 1_000), m[ACC_BANK])
    }

    @Test fun correctionRecordsTheDifference() {
        val log = listOf(e(1, TX_SALARY, 1_000))
        assertEquals(-250, Budget.correction(log, ACC_BANK, 750, 0))
        assertEquals(500, Budget.correction(emptyList(), ACC_CASH, 500, 0))
    }

    @Test fun savingACorrectionUnchangedKeepsTheBalance() {
        val log = listOf(e(1, TX_SALARY, 1_000), e(2, TX_CORRECT, -250), e(3, TX_PAY, 100))
        val shown = Budget.accounts(log)[ACC_BANK].balance
        assertEquals(-250, Budget.correction(log, ACC_BANK, shown, excluding = 2))
    }

    @Test fun onlyPayIsSpendingAndOnlySalaryIsSalary() {
        val log = listOf(
            e(1, TX_SALARY, 9_000), e(2, TX_PAY, 100, category = "Food"), e(3, TX_INVEST, 500),
            e(4, TX_TRANSFER, 700, to = ACC_CASH), e(5, TX_WITHDRAW, 200), e(6, TX_CORRECT, -40),
            e(7, TX_PAY, 60, date = LocalDate.of(2026, 11, 30), category = "Food")
        )
        assertEquals(100L, Budget.spent(log, dec))
        assertEquals(9_000L, Budget.salary(log, dec))
        assertEquals(mapOf("Food" to 100L), Budget.byCategory(log, dec))
    }

    @Test fun limitSteps() {
        assertEquals(0, Budget.level(79, 100))
        assertEquals(1, Budget.level(80, 100))
        assertEquals(1, Budget.level(99, 100))
        assertEquals(2, Budget.level(100, 100))
        assertEquals(0, Budget.level(5_000, 0))
    }

    @Test fun comparesTheSameDaysOfLastMonth() {
        val log = listOf(
            e(1, TX_PAY, 10, date = today), e(2, TX_PAY, 20, date = LocalDate.of(2026, 11, 5)),
            e(3, TX_PAY, 40, date = LocalDate.of(2026, 11, 6))
        )
        assertEquals(Comparison(10, 20, 60), Budget.compare(log, dec, today))
    }

    @Test fun shorterLastMonthIsTakenWhole() {
        val log = listOf(e(1, TX_PAY, 7, date = LocalDate.of(2026, 11, 30)), e(2, TX_PAY, 3, date = LocalDate.of(2026, 12, 31)))
        assertEquals(Comparison(3, 7, 7), Budget.compare(log, dec, LocalDate.of(2026, 12, 31)))
    }

    @Test fun finishedMonthComparesWholeMonths() {
        val log = listOf(e(1, TX_PAY, 5, date = LocalDate.of(2026, 10, 31)), e(2, TX_PAY, 9, date = LocalDate.of(2026, 11, 20)))
        assertEquals(Comparison(9, 5, 5), Budget.compare(log, YearMonth.of(2026, 11), today))
    }

    @Test fun categoriesByRecentUseAndLastExpense() {
        val log = listOf(e(1, TX_PAY, 1, category = "Bills"), e(2, TX_PAY, 2, category = "Other"), e(3, TX_SALARY, 3))
        assertEquals(listOf("Other", "Bills", "Food", "Health"), Budget.categoryOrder(listOf("Food", "Bills", "Health", "Other"), log))
        assertEquals(2L, Budget.lastExpense(log)!!.id)
        assertNull(Budget.lastExpense(emptyList()))
    }

    @Test fun eachLimitStepAlertsOnce() {
        val cats = listOf(CategoryEntity(Budget.TOTAL, 1_000), CategoryEntity("Food", 100), CategoryEntity("Bills"))
        val log = listOf(e(1, TX_PAY, 100, category = "Food"), e(2, TX_PAY, 750, category = "Bills"))
        val seen = mutableMapOf<String, Int>()
        val first = Budget.alerts(cats, log, dec) { seen[it] ?: 0 }
        assertEquals(listOf(Alert(Budget.TOTAL, 1, 850, 1_000), Alert("Food", 2, 100, 100)), first)
        first.forEach { seen[it.name] = it.level }
        assertTrue(Budget.alerts(cats, log, dec) { seen[it] ?: 0 }.isEmpty())
    }

    @Test fun badRowsAreRejected() {
        assertTrue(Budget.valid(e(1, TX_SALARY, 10)))
        assertTrue(Budget.valid(e(1, TX_SALARY, 10, ACC_CASH)))
        assertTrue(Budget.valid(e(1, TX_ADD, 10, ACC_CASH)))
        assertTrue(Budget.valid(e(1, TX_CORRECT, -10, ACC_CASH)))
        assertFalse(Budget.valid(e(1, TX_INVEST, 10, ACC_CASH)))
        assertFalse(Budget.valid(e(1, TX_WITHDRAW, 10, ACC_CASH)))
        assertFalse(Budget.valid(e(1, TX_PAY, 10, account = 7)))
        assertFalse(Budget.valid(e(1, 9, 10)))
        assertFalse(Budget.valid(e(1, TX_PAY, 0)))
        assertFalse(Budget.valid(e(1, TX_PAY, -5)))
        assertFalse(Budget.valid(e(1, TX_TRANSFER, 10, to = ACC_BANK)))
        assertFalse(Budget.valid(e(1, TX_TRANSFER, 10)))
        assertFalse(Budget.valid(e(1, TX_PAY, 10, to = ACC_CASH)))
        assertFalse(Budget.valid(e(1, TX_PAY, Budget.MAX_AMOUNT + 1)))
    }

    @Test fun txAddAddsToBalanceWithoutCountingAsSpentOrSalary() {
        val log = listOf(
            e(1, TX_SALARY, 5_000),
            e(2, TX_ADD, 750, ACC_CASH, category = "Freelance"),
            e(3, TX_PAY, 200, ACC_CASH, category = "Food")
        )
        val m = Budget.accounts(log)
        assertEquals(Money(5_000, 0), m[ACC_BANK])
        assertEquals(Money(550, 0), m[ACC_CASH])
        assertEquals(200L, Budget.spent(log, dec))
        assertEquals(5_000L, Budget.salary(log, dec))
    }

    @Test fun customAccountsInAccountMapAndValid() {
        val custom = listOf(
            AccountEntity(0, "Wallet", tracksInvest = false, sortOrder = 0),
            AccountEntity(5, "Brokerage", tracksInvest = true, sortOrder = 1)
        )
        assertTrue(Budget.valid(e(1, TX_INVEST, 500, account = 5), custom))
        assertFalse(Budget.valid(e(1, TX_INVEST, 500, account = 0), custom))
        assertTrue(Budget.valid(e(1, TX_TRANSFER, 200, account = 0, to = 5), custom))
        assertFalse(Budget.valid(e(1, TX_TRANSFER, 200, account = 0, to = ACC_CASH), custom))

        val map = Budget.accountMap(
            listOf(
                e(1, TX_ADD, 1_000, account = 0),
                e(2, TX_TRANSFER, 400, account = 0, to = 5),
                e(3, TX_INVEST, 300, account = 5)
            ),
            custom
        )
        assertEquals(Money(600, 0), map[0])
        assertEquals(Money(100, 300), map[5])
    }

    @Test fun expressionEvaluationAndPreview() {
        assertEquals(205L, Budget.evalExpression("145+60"))
        assertEquals(145L, Budget.evalExpression("145"))
        assertNull(Budget.evalExpression("145+"))
        assertNull(Budget.evalExpression("+145"))
        assertNull(Budget.evalExpression(""))
        assertNull(Budget.evalExpression("abc"))
        assertNull(Budget.evalExpression("${Budget.MAX_AMOUNT}+1"))

        assertEquals(205L, Budget.previewExpression("145+60"))
        assertEquals(145L, Budget.previewExpression("145+"))
        assertEquals(0L, Budget.previewExpression(""))
    }

    @Test fun frequentExpensesOrderingAndDailyBudgetLeft() {
        val log = listOf(
            EntryEntity(1, today.toEpochDay(), ACC_CASH, TX_PAY, 45, category = "Food", note = "Coffee"),
            EntryEntity(2, today.toEpochDay(), ACC_BANK, TX_PAY, 45, category = "Food", note = "Coffee "),
            EntryEntity(3, today.toEpochDay(), ACC_CASH, TX_PAY, 120, category = "Transport", note = "Uber"),
            EntryEntity(4, today.toEpochDay(), ACC_HALAN, TX_PAY, 120, category = "Transport", note = "Uber"),
            EntryEntity(5, today.toEpochDay(), ACC_CASH, TX_PAY, 50, category = "Food", note = "Snack"),
            EntryEntity(6, today.toEpochDay(), ACC_CASH, TX_PAY, 80, category = "Bills", note = "Net"),
            EntryEntity(7, today.toEpochDay(), ACC_CASH, TX_SALARY, 5_000, note = "Paycheck")
        )
        assertEquals(
            listOf(
                QuickExpense(120, "Transport", "Uber", ACC_HALAN),
                QuickExpense(45, "Food", "Coffee", ACC_BANK),
                QuickExpense(80, "Bills", "Net", ACC_CASH)
            ),
            Budget.frequentExpenses(log, limit = 3)
        )

        assertNull(Budget.dailyBudgetLeft(500, 0, today))
        // Dec 5 -> Dec 31 inclusive = 27 days left; (3_200 - 500) / 27 = 100
        assertEquals(100L, Budget.dailyBudgetLeft(500, 3_200, today))
        // Overspent clamps at 0
        assertEquals(0L, Budget.dailyBudgetLeft(4_000, 3_200, today))
    }

    private fun p(id: Long, name: String, category: String = "", price: Int = 0, usesLeft: Double? = 7.0, status: Int = ST_ACTIVE) =
        ProductEntity(id, name, category, price, morningDays = 127, usesPerPack = 30.0, usesLeft = usesLeft, status = status)

    private val shelf = listOf(
        p(1, "b serum", "Face", 300, usesLeft = 20.0),
        p(2, "Aloe", "", 100, usesLeft = null),
        p(3, "Cream", "body", 200, usesLeft = 3.0),
        p(4, "Dye", "Face", 50, usesLeft = 15.0, status = ST_PAUSED),
        p(5, "Old", "Face", 10, status = ST_RETIRED)
    )

    private fun ids(sort: ProductSort, category: String? = null, status: StatusFilter = StatusFilter.ALL) =
        Routine.listed(shelf, sort, category, status).map { it.id }

    @Test fun productSorting() {
        assertEquals(listOf(3L, 5L, 4L, 1L, 2L), ids(ProductSort.DAYS))
        assertEquals(listOf(2L, 1L, 3L, 4L, 5L), ids(ProductSort.NAME))
        assertEquals(listOf(5L, 4L, 2L, 3L, 1L), ids(ProductSort.PRICE))
        assertEquals(listOf(3L, 1L, 4L, 5L, 2L), ids(ProductSort.CATEGORY))
    }

    @Test fun productFilters() {
        assertEquals(listOf(1L, 4L, 5L), ids(ProductSort.NAME, "Face"))
        assertEquals(listOf(3L), ids(ProductSort.NAME, status = StatusFilter.LOW))
        assertEquals(listOf(2L, 1L, 3L), ids(ProductSort.NAME, status = StatusFilter.ACTIVE))
        assertEquals(listOf(2L), ids(ProductSort.NAME, status = StatusFilter.NOT_OPENED))
        assertEquals(listOf(4L), ids(ProductSort.NAME, status = StatusFilter.PAUSED))
        assertEquals(listOf(5L), ids(ProductSort.NAME, status = StatusFilter.RETIRED))
    }

    @Test fun todayAndDayGrouping() {
        val y = today.minusDays(1)
        val list = listOf(
            e(1, TX_PAY, 100), e(2, TX_PAY, 50), e(3, TX_SALARY, 999),
            e(4, TX_PAY, 70, date = y)
        )
        assertEquals(150L, Budget.spentOn(list, today))
        val g = Budget.byDay(list.shuffled())
        assertEquals(listOf(today.toEpochDay(), y.toEpochDay()), g.map { it.first })
        assertEquals(listOf(150L, 70L), g.map { it.second })
        assertEquals(3, g[0].third.size)
    }

    @Test fun dayHeadersAndCurrency() {
        assertEquals("Today", com.daygroups.app.util.Fmt.dayHeader(today.toEpochDay(), today))
        assertEquals("Yesterday", com.daygroups.app.util.Fmt.dayHeader(today.toEpochDay() - 1, today))
        assertTrue(com.daygroups.app.util.Fmt.dayHeader(today.toEpochDay() - 3, today).contains("Dec"))
        val f = com.daygroups.app.util.Fmt
        assertEquals("1,200 EGP", f.cur(1200))
        f.currency = "USD"
        try { assertEquals("1,200 USD", f.cur(1200)) } finally { f.currency = "EGP" }
    }
}
