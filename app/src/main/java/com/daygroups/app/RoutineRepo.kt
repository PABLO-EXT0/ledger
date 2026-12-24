package com.daygroups.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.room.withTransaction
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.domain.Budget
import com.daygroups.app.data.LOG_COUNTED
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.PurchaseEntity
import com.daygroups.app.data.ST_ACTIVE
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.data.ST_RETIRED
import com.daygroups.app.domain.Restore
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/** Data and side effects of the Routine tab. Every write settles past days first, in one transaction. */
object RoutineRepo {
    private const val PICTURE_PX = 512
    private const val MAX_MONEY = 1_000_000
    private const val MAX_COUNT = 999

    private val db get() = Repo.database
    private val dao get() = db.routine()

    fun today(): LocalDate = Routine.routineDay(LocalDateTime.now())

    fun pictureFile(name: String): File = File(File(Repo.context.filesDir, "products").apply { mkdirs() }, name)

    /** Stores every finished day. Safe to call any time; does not call [Repo.afterChange]. */
    suspend fun settle() = db.withTransaction { settleNow() }

    private suspend fun settleNow() {
        val before = dao.products()
        val s = Routine.settle(before, dao.logs(), today(), counted())
        s.products.filterIndexed { i, p -> p != before[i] }.forEach { dao.updateProduct(it) }
        dao.putDays(s.days)
    }

    private suspend fun <T> write(block: suspend () -> T): T {
        val result = db.withTransaction {
            settleNow()
            block()
        }
        Repo.followUp("routine") { Reminders.refresh(Repo.context) }
        Repo.afterChange()
        return result
    }

    private suspend fun edit(id: Long, change: (ProductEntity) -> ProductEntity) = write {
        dao.product(id)?.let { dao.updateProduct(change(it)) }
    }

    // ---- checklist ----------------------------------------------------------------------------

    // Ticks taken back after their use was already in the stock, so ticking again does not use a second one.
    private fun countedPrefs() = Repo.context.getSharedPreferences("routine_counted", Context.MODE_PRIVATE)

    private fun key(t: Routine.Tick) = "${t.product}:${t.day}:${t.slot}"

    private fun counted(): Set<Routine.Tick> = countedPrefs().all.keys.mapNotNull { k ->
        val f = k.split(':').mapNotNull { it.toLongOrNull() }
        if (f.size == 3) Routine.Tick(f[0], f[1], f[2].toInt()) else null
    }.toSet()

    private fun setCounted(t: Routine.Tick, on: Boolean) {
        val edit = countedPrefs().edit()
        if (on) {
            // Marks of days long settled are no longer read.
            counted().filter { it.day < t.day - 7 }.forEach { edit.remove(key(it)) }
            edit.putBoolean(key(t), true)
        } else edit.remove(key(t))
        edit.apply()
    }

    /** Writes a tick, skip or nothing ([state] null), remembering a use that was already counted. */
    private suspend fun putState(t: Routine.Tick, state: Int?) {
        val old = dao.logsOn(t.day).find { it.productId == t.product && it.slot == t.slot }?.state
        if (old == LOG_COUNTED && state != LOG_DONE && state != LOG_COUNTED) setCounted(t, true)
        when {
            state == null -> dao.deleteLog(t.product, t.day, t.slot)
            state == LOG_DONE && old == LOG_COUNTED -> Unit
            dao.product(t.product) == null -> Unit
            else -> {
                val wasCounted = state == LOG_DONE && countedPrefs().contains(key(t))
                dao.putLog(LogEntity(t.product, t.day, t.slot, if (wasCounted) LOG_COUNTED else state))
                if (wasCounted) setCounted(t, false)
            }
        }
    }

    /** Today only. [state] is LOG_DONE, LOG_SKIP or null to clear. */
    suspend fun setLog(productId: Long, slot: Int, state: Int?) = write {
        putState(Routine.Tick(productId, today().toEpochDay(), slot), state)
    }

    /** Puts a tick back the way it was ([state] null = none); a [day] that is over stays as it is. */
    suspend fun restoreLog(day: Long, productId: Long, slot: Int, state: Int?) = write {
        if (day == today().toEpochDay()) putState(Routine.Tick(productId, day, slot), state)
    }

    /**
     * Ticks everything non-optional and due in [slot] that has no tick or skip yet. A stale [day] does nothing.
     * Returns the products it ticked.
     */
    suspend fun allDone(slot: Int, day: Long): LongArray = write {
        val date = today()
        if (day != date.toEpochDay()) return@write LongArray(0)
        val due = Routine.pending(dao.products(), dao.logsOn(day), slot, date)
        due.forEach { putState(Routine.Tick(it.id, day, slot), LOG_DONE) }
        due.map { it.id }.toLongArray()
    }

    suspend fun undoAllDone(slot: Int, day: Long, ids: LongArray) = write {
        if (day != today().toEpochDay()) return@write
        dao.logsOn(day).filter { it.slot == slot && it.state != LOG_SKIP && it.productId in ids }
            .forEach { putState(Routine.Tick(it.productId, day, slot), null) }
    }

    // ---- products -----------------------------------------------------------------------------

    /** [durationDays] null keeps uses per pack. Open-pack state always comes from the stored row. */
    suspend fun save(p: ProductEntity, durationDays: Int?): Long = write {
        val upp = if (durationDays == null) p.usesPerPack else Routine.usesPerPack(durationDays, Routine.perWeek(p))
        val old = if (p.id == 0L) null else dao.product(p.id)
        if (p.id == 0L) {
            dao.insertProduct(p.copy(usesPerPack = upp, settledDay = today().toEpochDay()))
        } else if (old != null) {
            dao.updateProduct(
                p.copy(usesPerPack = upp, usesLeft = old.usesLeft, used = old.used, settledDay = old.settledDay, warned = old.warned)
            )
            if (old.picture != null && old.picture != p.picture) pictureFile(old.picture).delete()
            p.id
        } else {
            0L // deleted while being edited
        }
    }

    /** A deleted product with its ticks, kept while the delete can still be undone. */
    class Deleted(val product: ProductEntity, val logs: List<LogEntity>)

    /** The picture file stays until [dropPicture]. */
    suspend fun delete(p: ProductEntity): Deleted? = write {
        dao.product(p.id)?.let { stored ->
            val logs = dao.logs().filter { it.productId == p.id }
            dao.deleteProduct(stored)
            Deleted(stored, logs)
        }
    }

    suspend fun restore(d: Deleted) = write {
        // The same id, so its past purchases belong to it again.
        if (dao.product(d.product.id) == null) {
            dao.insertProduct(d.product)
            d.logs.forEach { dao.putLog(it) }
        }
    }

    // shortcut: if the app is killed while Undo is showing, the picture file is left behind; sweep orphans if it ever matters.
    suspend fun dropPicture(d: Deleted) {
        val name = d.product.picture ?: return
        if (dao.products().none { it.picture == name }) pictureFile(name).delete()
    }

    suspend fun setStatus(id: Long, status: Int) = edit(id) { it.copy(status = status) }

    // ---- stock --------------------------------------------------------------------------------

    /** Applies [change] to the stock including today's ticks, then marks those ticks as already counted. */
    private suspend fun correct(id: Long, change: (ProductEntity) -> ProductEntity) = write {
        val p = dao.product(id) ?: return@write
        val logs = dao.logsOn(today().toEpochDay()).filter { it.productId == id }
        dao.updateProduct(change(Routine.effective(p, logs)))
        logs.filter { it.state == LOG_DONE }.forEach { dao.putLog(it.copy(state = LOG_COUNTED)) }
    }

    suspend fun openPack(id: Long) = correct(id, Routine::open)

    suspend fun ranOut(id: Long) = correct(id, Routine::ranOut)

    suspend fun stillHave(id: Long, days: Int) = correct(id) { Routine.stillHave(it, days.coerceAtLeast(0)) }

    /** One purchase as it was stored; [entry] is 0 when it did not go into the budget. */
    data class Bought(val product: Long, val purchase: Long, val qty: Int, val oldPrice: Int, val entry: Long)

    /** With an [account] the money also goes into the budget under [category]. */
    suspend fun bought(id: Long, qty: Int, unitPrice: Int, account: Int?, category: String = Budget.HEALTH): Bought? = write {
        val p = dao.product(id) ?: return@write null
        val n = qty.coerceIn(1, MAX_COUNT)
        val price = unitPrice.coerceIn(0, MAX_MONEY)
        dao.updateProduct(p.copy(spares = (p.spares + n).coerceAtMost(MAX_COUNT), price = price))
        val day = today().toEpochDay()
        val purchase = dao.insertPurchase(PurchaseEntity(productId = id, name = p.name, qty = n, unitPrice = price, day = day))
        val total = (n.toLong() * price).coerceAtMost(Budget.MAX_AMOUNT.toLong()).toInt()
        var paid = 0L
        if (account != null && total > 0) {
            // Money is dated by the calendar like any other entry, not by the 04:00 routine day.
            val entry = EntryEntity(
                day = LocalDate.now().toEpochDay(), account = account, type = TX_PAY, amount = total, category = category,
                note = if (n == 1) p.name else "${p.name} × $n"
            )
            // The remembered account may have been archived or replaced since.
            val accounts = db.budget().accounts()
            if (accounts.any { it.id == account && !it.archived } && Budget.valid(entry, accounts)) paid = db.budget().insert(entry)
        }
        Bought(id, purchase, n, p.price, paid)
    }

    /** Takes a purchase back: its row, its expense and its packs, of which some may have been opened since. */
    suspend fun unbuy(b: Bought) = write {
        dao.deletePurchase(b.purchase)
        if (b.entry != 0L) db.budget().delete(b.entry)
        val p = dao.product(b.product) ?: return@write
        val used = (b.qty - p.spares).coerceAtLeast(0)
        dao.updateProduct(
            p.copy(
                spares = (p.spares - b.qty).coerceAtLeast(0), price = b.oldPrice,
                usesLeft = p.usesLeft?.let { (it - used * p.usesPerPack).coerceAtLeast(0.0) }
            )
        )
    }

    /**
     * Products that just became low, with today's ticks applied; each is returned once until it recovers.
     * Marks them as warned, so call it only where the notice is really posted.
     */
    suspend fun newlyLow(): List<ProductEntity> = db.withTransaction {
        settleNow()
        val logs = dao.logsOn(today().toEpochDay())
        dao.products().mapNotNull { p ->
            val e = Routine.effective(p, logs)
            val warned = Routine.staysWarned(e, p.warned)
            if (warned != p.warned) dao.updateProduct(p.copy(warned = warned))
            e.takeIf { warned && !p.warned }
        }
    }

    // ---- pictures -----------------------------------------------------------------------------

    /** Copies a picked image into the app, at most 512 px on its long side. Throws if it cannot be read. */
    suspend fun savePicture(uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = Repo.context.contentResolver
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val scale = PICTURE_PX.toFloat() / max(info.size.width, info.size.height)
                if (scale < 1) decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            // shortcut: no EXIF rotation below API 28, add it if sideways pictures matter on Android 8.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PICTURE_PX) sample *= 2
            val raw = resolver.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: error("Not a picture")
            val scale = PICTURE_PX.toFloat() / max(raw.width, raw.height)
            if (scale >= 1) raw else Bitmap.createScaledBitmap(
                raw, (raw.width * scale).roundToInt().coerceAtLeast(1), (raw.height * scale).roundToInt().coerceAtLeast(1), true
            )
        }
        val name = newPictureName()
        pictureFile(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        name
    }

    private fun newPictureName() = "${UUID.randomUUID()}.jpg"

    // ---- export / import ----------------------------------------------------------------------

    /** Adds "products", "purchases" and "days" to a backup. */
    suspend fun exportInto(root: JSONObject) = db.withTransaction {
        settleNow()
        val products = dao.products()
        val logs = dao.logs().groupBy { it.productId }
        val list = JSONArray()
        for (p in products) {
            val ticks = JSONArray()
            logs[p.id].orEmpty().forEach { ticks.put(JSONObject().put("day", it.day).put("slot", it.slot).put("state", it.state)) }
            val picture = p.picture?.let { pictureFile(it) }?.takeIf { it.isFile }
            list.put(
                JSONObject().put("name", p.name).put("category", p.category).put("price", p.price)
                    .put("pictureData", picture?.let { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) } ?: JSONObject.NULL)
                    .put("instructions", p.instructions).put("morningDays", p.morningDays).put("showerDays", p.showerDays)
                    .put("nightDays", p.nightDays).put("usesPerPack", p.usesPerPack).put("optional", p.optional)
                    .put("restock", p.restock).put("status", p.status).put("usesLeft", p.usesLeft ?: JSONObject.NULL)
                    .put("used", p.used).put("spares", p.spares).put("settledDay", p.settledDay).put("warned", p.warned)
                    .put("timerSeconds", p.timerSeconds).put("health", p.health)
                    .put("logs", ticks)
            )
        }
        val purchases = JSONArray()
        for (b in dao.purchases()) purchases.put(
            // "product" is the index in "products", -1 once the product has been deleted.
            JSONObject().put("product", products.indexOfFirst { it.id == b.productId }).put("name", b.name)
                .put("qty", b.qty).put("unitPrice", b.unitPrice).put("day", b.day)
        )
        val days = JSONArray()
        dao.days().forEach { days.put(JSONObject().put("day", it.day).put("due", it.due).put("done", it.done)) }
        root.put("products", list).put("purchases", purchases).put("days", days)
    }

    private fun JSONObject.items(key: String): List<JSONObject> =
        optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()

    private fun JSONObject.amount(key: String): Double = optDouble(key, 0.0).let { if (it.isFinite()) it.coerceIn(0.0, 100_000.0) else 0.0 }

    /**
     * Adds the products whose name is not present yet (or only as an untouched one, which is overwritten),
     * with their ticks and purchases, plus unknown day records. Must run inside a transaction so that bad data
     * rolls everything back; new picture files are added to [written], ones to delete after success to [obsolete].
     */
    suspend fun importFrom(root: JSONObject, written: MutableList<File>, obsolete: MutableList<File>): Int {
        settleNow()
        val today = today().toEpochDay()
        val present = dao.products()
        val ticked = dao.logs().map { it.productId }.toSet()
        val boughtIds = dao.purchases().map { it.productId }.toSet()
        val newIds = mutableMapOf<Int, Long>()
        val incoming = root.items("products")
        // Untouched products (such as seeded ones on a fresh install) may be overwritten by their namesake.
        val matches = Restore.matchProducts(
            present.map { it.name to Routine.isUntouched(it, it.id in ticked, it.id in boughtIds) },
            incoming.map { it.getString("name") }
        )
        incoming.forEachIndexed { index, o ->
            val name = o.getString("name").trim()
            require(name.isNotEmpty()) { "A product in the backup has no name" }
            val match = matches[index]
            if (match == Restore.Match.Skip) return@forEachIndexed
            val target = (match as? Restore.Match.Replace)?.let { present[it.index] }
            val picture = if (o.isNull("pictureData")) null else {
                val bytes = Base64.decode(o.getString("pictureData"), Base64.DEFAULT)
                // The file name is always our own, never taken from the backup.
                newPictureName().also { n -> pictureFile(n).also { written.add(it) }.writeBytes(bytes) }
            }
            val product = ProductEntity(
                name = name, category = o.optString("category"), price = o.optInt("price").coerceIn(0, MAX_MONEY),
                picture = picture, instructions = o.optString("instructions"),
                morningDays = o.optInt("morningDays") and Schedule.ALL_DAYS,
                showerDays = o.optInt("showerDays") and Schedule.ALL_DAYS,
                nightDays = o.optInt("nightDays") and Schedule.ALL_DAYS,
                usesPerPack = o.amount("usesPerPack"), optional = o.optBoolean("optional"),
                restock = o.optBoolean("restock", true), status = o.optInt("status").coerceIn(ST_ACTIVE, ST_RETIRED),
                usesLeft = if (o.isNull("usesLeft")) null else o.amount("usesLeft"), used = o.amount("used"),
                spares = o.optInt("spares").coerceIn(0, MAX_COUNT),
                // At most a year is caught up, so a bad value cannot loop for ever.
                settledDay = o.optLong("settledDay", today).coerceIn(today - 366, today),
                warned = o.optBoolean("warned"),
                timerSeconds = o.optInt("timerSeconds").coerceIn(0, 3600),
                health = o.optBoolean("health")
            )
            val id = if (target == null) {
                dao.insertProduct(product)
            } else {
                dao.updateProduct(product.copy(id = target.id))
                target.picture?.let { obsolete.add(pictureFile(it)) }
                target.id
            }
            newIds[index] = id
            for (l in o.items("logs")) dao.putLog(
                LogEntity(id, l.getLong("day"), l.getInt("slot").coerceIn(0, 2), l.getInt("state").coerceIn(LOG_DONE, LOG_COUNTED))
            )
        }
        val existing = dao.purchases().map { listOf(it.name.lowercase(), it.qty, it.unitPrice, it.day) }.toSet()
        for (o in root.items("purchases")) {
            val index = o.optInt("product", -1)
            val purchase = PurchaseEntity(
                productId = newIds[index] ?: 0, name = o.getString("name"), qty = o.getInt("qty").coerceIn(1, MAX_COUNT),
                // A wild date would crash every screen that formats it.
                unitPrice = o.getInt("unitPrice").coerceIn(0, MAX_MONEY), day = o.getLong("day").coerceIn(0, Restore.MAX_DAY)
            )
            // Spending on an already deleted product has no owner: add it unless it is already here.
            val orphan = index !in incoming.indices &&
                listOf(purchase.name.lowercase(), purchase.qty, purchase.unitPrice, purchase.day) !in existing
            if (index in newIds || orphan) dao.insertPurchase(purchase)
        }
        dao.putDays(root.items("days").map {
            val due = it.getInt("due").coerceIn(0, MAX_COUNT)
            DayRecordEntity(it.getLong("day"), due, it.getInt("done").coerceIn(0, due))
        })
        return newIds.size
    }
}
