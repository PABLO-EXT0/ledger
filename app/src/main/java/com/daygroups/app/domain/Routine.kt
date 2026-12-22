package com.daygroups.app.domain

import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.PurchaseEntity
import com.daygroups.app.data.ST_ACTIVE
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.data.ST_RETIRED
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** How a day shows in the history calendar. */
enum class DayMark { COMPLETE, PARTIAL, MISSED, NONE }

enum class ProductSort(val label: String) { DAYS("Days left"), NAME("Name"), PRICE("Price"), CATEGORY("Category") }

enum class StatusFilter(val label: String) {
    ALL("All"), LOW("Low"), ACTIVE("Active"), NOT_OPENED("Not opened"), PAUSED("Paused"), RETIRED("Retired")
}

/** Pure stock, history and money rules of the Routine tab. */
object Routine {
    const val DAY_START_HOUR = 4
    private const val EPS = 1e-9

    fun routineDay(now: LocalDateTime): LocalDate = now.minusHours(DAY_START_HOUR.toLong()).toLocalDate()

    fun perWeek(p: ProductEntity): Int =
        listOf(p.morningDays, p.showerDays, p.nightDays).sumOf { Integer.bitCount(it and Schedule.ALL_DAYS) }

    /** A product with no scheduled days is counted as one use a day. */
    private fun weekly(n: Int) = if (n == 0) 7 else n

    fun usesPerPack(days: Int, perWeek: Int): Double = days * weekly(perWeek) / 7.0

    fun packDays(p: ProductEntity): Int = (p.usesPerPack * 7 / weekly(perWeek(p))).roundToInt()

    private fun scheduled(p: ProductEntity, slot: Int, day: LocalDate) = p.daysFor(slot) and Schedule.bit(day.dayOfWeek) != 0

    fun isDue(p: ProductEntity, slot: Int, day: LocalDate): Boolean = p.status == ST_ACTIVE && scheduled(p, slot, day)

    /** Next time the clock shows [minutes] after midnight, strictly after [now]. */
    fun nextAt(minutes: Int, now: LocalDateTime): LocalDateTime {
        val t = now.toLocalDate().atTime(minutes / 60, minutes % 60)
        return if (t.isAfter(now)) t else t.plusDays(1)
    }

    private const val LATE_MS = 2 * 60 * 60 * 1000L

    /**
     * Epoch ms to arm a reminder for. An [armed] time that passed recently and was never delivered
     * (inexact alarm running late, reboot) is kept, so re-arming cannot push it to tomorrow.
     */
    fun armAt(next: Long, armed: Long, now: Long): Long = if (armed in (now - LATE_MS)..now) armed else next

    /** What [slot] still asks for on [day]: due, not optional, neither ticked nor skipped. */
    fun pending(products: List<ProductEntity>, logs: List<LogEntity>, slot: Int, day: LocalDate): List<ProductEntity> {
        val logged = logs.filter { it.day == day.toEpochDay() && it.slot == slot }.map { it.productId }.toSet()
        return products.filter { isDue(it, slot, day) && !it.optional && it.id !in logged }
    }

    /**
     * The first open item to offer at [now], with its slot: through the day in order, and from 6 PM the night first,
     * because a morning step that was missed is no longer the next one.
     */
    fun nextUp(products: List<ProductEntity>, logs: List<LogEntity>, now: LocalDateTime): Pair<ProductEntity, Int>? {
        val evening = now.hour >= 18 || now.hour < DAY_START_HOUR
        val slots = if (evening) listOf(2, 1, 0) else listOf(0, 1, 2)
        return slots.firstNotNullOfOrNull { slot -> pending(products, logs, slot, routineDay(now)).firstOrNull()?.let { it to slot } }
    }

    /** Done and due uses on [day], or in one [only] slot of it; optional and skipped ones do not count. */
    fun progress(products: List<ProductEntity>, logs: List<LogEntity>, day: LocalDate, only: Int? = null): Pair<Int, Int> {
        val states = logs.filter { it.day == day.toEpochDay() }.associate { (it.productId to it.slot) to it.state }
        var done = 0
        var due = 0
        for (p in products) for (slot in if (only == null) 0..2 else only..only) {
            val state = states[p.id to slot]
            if (!isDue(p, slot, day) || p.optional || state == LOG_SKIP) continue
            due++
            if (state != null) done++
        }
        return done to due
    }

    /** Nothing has happened to this product yet, so a backup may replace it. */
    fun isUntouched(p: ProductEntity, hasLogs: Boolean, hasPurchases: Boolean): Boolean =
        p.usesLeft == null && p.spares == 0 && !hasLogs && !hasPurchases

    fun consume(p: ProductEntity, n: Int): ProductEntity {
        if (n <= 0 || p.usesPerPack <= 0) return p
        val o = if (p.usesLeft == null) open(p) else p
        var left = o.usesLeft!! - n
        var used = o.used + n
        var spares = o.spares
        while (left <= EPS && spares > 0) {
            spares--
            left += o.usesPerPack
            used = o.usesPerPack - left // the carry-over counts against the new pack
        }
        return o.copy(usesLeft = max(left, 0.0), used = used, spares = spares)
    }

    fun open(p: ProductEntity): ProductEntity = p.copy(spares = max(p.spares - 1, 0), usesLeft = p.usesPerPack, used = 0.0)

    fun ranOut(p: ProductEntity): ProductEntity {
        if (p.usesLeft == null) return p
        val q = if (p.used >= 1) p.copy(usesPerPack = (p.usesPerPack + p.used) / 2) else p
        return if (q.spares > 0) open(q) else q.copy(usesLeft = 0.0, used = 0.0)
    }

    fun stillHave(p: ProductEntity, daysLeft: Int): ProductEntity = p.copy(usesLeft = daysLeft * weekly(perWeek(p)) / 7.0)

    /** Days of stock in the open pack plus spares; null if not opened, unscheduled or without a duration. */
    fun daysLeft(p: ProductEntity): Int? {
        val left = p.usesLeft ?: return null
        val week = perWeek(p)
        if (week == 0 || p.usesPerPack <= 0) return null
        return floor((left + p.spares * p.usesPerPack) * 7 / week + 1e-6).toInt()
    }

    /** [p] with today's ticks applied; not to be stored while those ticks are still LOG_DONE. */
    fun effective(p: ProductEntity, todayLogs: List<LogEntity>): ProductEntity =
        consume(p, todayLogs.count { it.productId == p.id && it.state == LOG_DONE })

    fun isLow(p: ProductEntity): Boolean = p.status == ST_ACTIVE && p.restock && daysLeft(p).let { it != null && it <= 10 }

    /** One warning per low spell: pausing or "Don't restock" does not re-arm it, only stock above 10 days does. */
    fun staysWarned(p: ProductEntity, wasWarned: Boolean): Boolean =
        isLow(p) || (wasWarned && daysLeft(p).let { it != null && it <= 10 })

    data class Settled(val products: List<ProductEntity>, val days: List<DayRecordEntity>)

    /** One tick or skip: the product, the day and the slot. */
    data class Tick(val product: Long, val day: Long, val slot: Int)

    /**
     * Accounts for every day before [today] that has not been yet.
     * [counted] are ticks taken back after their use was already in the stock.
     */
    fun settle(products: List<ProductEntity>, logs: List<LogEntity>, today: LocalDate, counted: Set<Tick> = emptySet()): Settled {
        val end = today.toEpochDay()
        val start = products.minOfOrNull { it.settledDay } ?: end
        val byUse = logs.associateBy { Triple(it.productId, it.day, it.slot) }
        val current = products.toMutableList()
        val records = mutableListOf<DayRecordEntity>()
        for (d in start until end) {
            val date = LocalDate.ofEpochDay(d)
            var due = 0
            var done = 0
            for (i in current.indices) {
                if (current[i].settledDay > d) continue
                for (slot in 0..2) {
                    val p = current[i]
                    val state = byUse[Triple(p.id, d, slot)]?.state
                    val counts = isDue(p, slot, date) && !p.optional && state != LOG_SKIP
                    if (counts) {
                        due++
                        if (state != null) done++
                    }
                    // LOG_COUNTED and LOG_SKIP use nothing here; an unticked use needs an already open pack.
                    val assumed = state == null && counts && p.usesLeft != null && Tick(p.id, d, slot) !in counted &&
                        (p.usesLeft > EPS || p.spares > 0) // an empty pack with no spare has nothing to use
                    if (state == LOG_DONE || assumed) current[i] = consume(p, 1)
                }
            }
            records += DayRecordEntity(d, due, done)
        }
        return Settled(current.map { if (it.settledDay < end) it.copy(settledDay = end) else it }, records)
    }

    fun needToBuy(effective: List<ProductEntity>): List<ProductEntity> =
        effective.filter { it.status == ST_ACTIVE && it.restock && daysLeft(it).let { d -> d != null && d <= 30 } }
            .sortedBy { daysLeft(it) }

    fun monthlyAverage(products: List<ProductEntity>): Int =
        products.filter { it.health && it.status == ST_ACTIVE && it.restock && packDays(it) > 0 }
            .sumOf { it.price * 30.0 / packDays(it) }.roundToInt()

    /** Only purchases of Health products; ones whose product was deleted no longer count. */
    fun spentIn(purchases: List<PurchaseEntity>, products: List<ProductEntity>, month: YearMonth): Long {
        val health = products.filter { it.health }.map { it.id }.toSet()
        return purchases.filter { it.productId in health && YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }.sumOf { it.qty.toLong() * it.unitPrice }
    }

    /** A day that is not [over] yet cannot be missed. */
    fun dayMark(due: Int, done: Int, over: Boolean): DayMark = when {
        due <= 0 -> DayMark.NONE
        done >= due -> DayMark.COMPLETE
        done > 0 -> DayMark.PARTIAL
        over -> DayMark.MISSED
        else -> DayMark.NONE
    }

    /** Complete days in a row up to now. Days with nothing due neither count nor break it. */
    fun streak(records: List<DayRecordEntity>, today: LocalDate, todayDue: Int, todayDone: Int): Int {
        val past = records.filter { it.day < today.toEpochDay() && it.due > 0 }
            .sortedByDescending { it.day }
            .takeWhile { it.done >= it.due }
            .size
        return past + if (todayDue > 0 && todayDone >= todayDue) 1 else 0
    }

    /** The product list as asked for; a null [category] shows all of them. */
    fun listed(products: List<ProductEntity>, sort: ProductSort, category: String?, status: StatusFilter): List<ProductEntity> {
        val byName = compareBy<ProductEntity> { it.name.lowercase() }
        val order = when (sort) {
            ProductSort.DAYS -> compareBy<ProductEntity> { daysLeft(it) ?: Int.MAX_VALUE }.then(byName)
            ProductSort.NAME -> byName
            ProductSort.PRICE -> compareBy<ProductEntity> { it.price }.then(byName)
            ProductSort.CATEGORY -> compareBy<ProductEntity>({ it.category.isBlank() }, { it.category.lowercase() }).then(byName)
        }
        return products.filter { p ->
            (category == null || p.category == category) && when (status) {
                StatusFilter.ALL -> true
                StatusFilter.LOW -> isLow(p)
                StatusFilter.ACTIVE -> p.status == ST_ACTIVE
                StatusFilter.NOT_OPENED -> p.usesLeft == null && p.status != ST_RETIRED
                StatusFilter.PAUSED -> p.status == ST_PAUSED
                StatusFilter.RETIRED -> p.status == ST_RETIRED
            }
        }.sortedWith(order)
    }
}
