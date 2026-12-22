package com.daygroups.app.domain

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_INVEST
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.data.TX_WITHDRAW
import java.time.LocalDate

/** CSV export and import of budget transactions. Pure: no Android, no database. Accounts and categories go by name. */
object Csv {
    val HEADER = listOf("date", "account", "type", "amount", "to_account", "category", "note")
    private val TYPES = mapOf(
        TX_PAY to "pay", TX_INVEST to "invest", TX_SALARY to "salary", TX_TRANSFER to "transfer",
        TX_CORRECT to "correct", TX_WITHDRAW to "withdraw", TX_ADD to "add"
    )
    private val TYPE_BY_NAME = TYPES.entries.associate { it.value to it.key }
    const val MAX_ROWS = 50_000
    const val NAME_CHARS = 30
    const val NOTE_CHARS = 500

    class CsvException(message: String) : Exception(message)

    // ---- RFC 4180 ------------------------------------------------------------------------------

    fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    fun write(rows: List<List<String>>): String = rows.joinToString("") { r -> r.joinToString(",") { escape(it) } + "\r\n" }

    /** Records of fields. Accepts CRLF, LF or CR line ends and a leading byte order mark; blank lines are skipped. */
    fun parse(input: String): List<List<String>> {
        val text = input.removePrefix("﻿")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var quotedField = false
        var i = 0
        fun endField() { row.add(field.toString()); field.setLength(0); quotedField = false }
        fun endRow() {
            val blank = row.isEmpty() && field.isEmpty() && !quotedField
            endField()
            if (!blank) rows.add(row)
            row = ArrayList()
        }
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(c)
            } else when (c) {
                '"' -> {
                    if (field.isNotEmpty() || quotedField) throw CsvException("Stray quote in the middle of a field")
                    inQuotes = true; quotedField = true
                }
                ',' -> endField()
                '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; endRow() }
                '\n' -> endRow()
                else -> {
                    if (quotedField) throw CsvException("Text after a closing quote")
                    field.append(c)
                }
            }
            i++
        }
        if (inQuotes) throw CsvException("A quoted field is never closed")
        if (field.isNotEmpty() || quotedField || row.isNotEmpty()) endRow()
        return rows
    }

    // ---- spreadsheet formula guard -------------------------------------------------------------

    private const val DANGER = "=+@-"
    private val NUMERIC = Regex("-?\\d+")
    private const val LEAD = "' \t\r\n"

    /** A formula character, possibly behind quotes and blanks, or a leading tab or carriage return. */
    private fun risky(s: String): Boolean {
        if (NUMERIC.matches(s)) return false
        val lead = s.takeWhile { it in LEAD }
        return s.getOrNull(lead.length)?.let { it in DANGER } == true || lead.any { it == '\t' || it == '\r' }
    }

    /** Text a spreadsheet would run as a formula gets a leading quote. A text that already has quotes before such a character gets one more. */
    fun guard(s: String): String = if (risky(s)) "'$s" else s

    /** Undoes [guard]: one leading quote goes only when what follows would have been guarded. */
    fun unguard(s: String): String = if (s.startsWith('\'') && risky(s.substring(1))) s.substring(1) else s

    /** The file as text. Anything that is not UTF-8 is refused: replacing its letters would garble names and notes. */
    fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (e: java.nio.charset.CharacterCodingException) {
        throw CsvException("It is not UTF-8 text. Save it as \"CSV UTF-8\" and try again")
    }

    // ---- export --------------------------------------------------------------------------------

    fun export(entries: List<EntryEntity>, accounts: List<AccountEntity>): String {
        val twice = accounts.groupBy { it.name.trim().lowercase() }.filterValues { it.size > 1 }.keys
        // Accounts that share a name get their number too, so that the file can be read back.
        val name = accounts.associate { it.id to if (it.name.trim().lowercase() in twice) "${it.name} [#${it.id}]" else it.name }
        val rows = ArrayList<List<String>>()
        rows.add(HEADER)
        for (e in entries.sortedWith(compareBy({ it.day }, { it.id }))) {
            rows.add(
                listOf(
                    LocalDate.ofEpochDay(e.day).toString(), guard(name[e.account] ?: "#${e.account}"), TYPES[e.type] ?: e.type.toString(),
                    e.amount.toString(), if (e.toAccount >= 0) guard(name[e.toAccount] ?: "#${e.toAccount}") else "", guard(e.category), guard(e.note)
                )
            )
        }
        return write(rows)
    }

    // ---- import --------------------------------------------------------------------------------

    data class Rejected(val row: Int, val reason: String)

    /** Everything the preview needs. Nothing has been written yet. [canApply] is false if any row was rejected. */
    data class Plan(
        val fileError: String?,
        val toAdd: List<EntryEntity>,
        val rejected: List<Rejected>,
        val duplicates: Int,
        val newCategories: List<String>
    ) {
        val canApply get() = fileError == null && rejected.isEmpty() && toAdd.isNotEmpty()
    }

    private fun failed(msg: String) = Plan(msg, emptyList(), emptyList(), 0, emptyList())

    /**
     * Parses and validates the whole file. Rows already in the log (same everything) are skipped as duplicates, so importing
     * a file twice never counts money twice. One bad row blocks the import: nothing is half applied.
     */
    fun plan(
        text: String,
        accounts: List<AccountEntity>,
        existing: List<EntryEntity>,
        categories: List<String>,
        today: LocalDate
    ): Plan {
        val records = try { parse(text) } catch (e: CsvException) { return failed("Not a valid CSV file: ${e.message}") }
        if (records.isEmpty()) return failed("The file is empty")
        val header = records[0].map { it.trim().lowercase() }
        val col = header.withIndex().associate { (i, h) -> h to i }
        val missing = listOf("date", "account", "type", "amount").filter { it !in col }
        if (missing.isNotEmpty()) return failed("Missing column: ${missing.joinToString(", ")}")
        if (records.size - 1 > MAX_ROWS) return failed("Too many rows (more than $MAX_ROWS)")
        if (records.size == 1) return failed("The file has no transactions")

        val byName = accounts.groupBy { it.name.trim().lowercase() }
        val numbered = Regex("(.*) \\[#(\\d{1,9})]")
        fun tagged(n: String): AccountEntity? = numbered.matchEntire(n.trim())?.let { m ->
            byName[m.groupValues[1].trim().lowercase()]?.firstOrNull { it.id == m.groupValues[2].toInt() }
        }
        fun account(n: String): AccountEntity? = byName[n.trim().lowercase()]?.singleOrNull() ?: tagged(n)
        fun accountProblem(n: String): String? = when {
            n.isBlank() -> "account is empty"
            account(n) != null -> null
            byName[n.trim().lowercase()] == null -> "unknown account \"$n\""
            byName[n.trim().lowercase()]!!.size > 1 -> "several accounts are called \"$n\""
            else -> null
        }
        val knownCats = categories.associateBy { it.lowercase() }
        val newCats = LinkedHashMap<String, String>()

        // Multiset of what is already logged, consumed as duplicates are met.
        val have = HashMap<EntryEntity, Int>()
        // Keys of recurring entries are not in the file, so they must not take part in the comparison.
        for (e in existing) { val k = e.copy(id = 0, sourceKey = null); have[k] = (have[k] ?: 0) + 1 }

        val add = ArrayList<EntryEntity>()
        val rejected = ArrayList<Rejected>()
        var dupes = 0
        for ((idx, r) in records.withIndex()) {
            if (idx == 0) continue
            val rowNo = idx + 1
            fun cell(name: String): String = col[name]?.let { r.getOrNull(it) } ?: ""
            fun reject(why: String) { rejected.add(Rejected(rowNo, why)) }
            if (r.size > header.size) { reject("more fields than the header"); continue }
            val date = try { LocalDate.parse(cell("date").trim()) } catch (e: Exception) { reject("bad date \"${cell("date")}\" (use yyyy-mm-dd)"); continue }
            if (date.isAfter(today)) { reject("date is in the future"); continue }
            if (date.toEpochDay() < 0) { reject("date is too early"); continue }
            val accText = unguard(cell("account"))
            val accBad = accountProblem(accText)
            if (accBad != null) { reject(accBad); continue }
            val acc = account(accText)!!
            val type = TYPE_BY_NAME[cell("type").trim().lowercase()]
            if (type == null) { reject("unknown type \"${cell("type")}\""); continue }
            val amount = cell("amount").trim().let { s ->
                if (!Regex("-?\\d{1,9}").matches(s)) { reject("amount must be a whole number"); null } else s.toInt()
            } ?: continue
            val toText = unguard(cell("to_account"))
            var to = -1
            if (type == TX_TRANSFER) {
                val toBad = accountProblem(toText)
                if (toBad != null) { reject("to_account: $toBad"); continue }
                to = account(toText)!!.id
            } else if (toText.isNotBlank()) { reject("to_account only applies to transfers"); continue }
            var category = unguard(cell("category").trim())
            if (category.length > NAME_CHARS) { reject("category is longer than $NAME_CHARS characters"); continue }
            val note = unguard(cell("note"))
            if (note.length > NOTE_CHARS) { reject("note is longer than $NOTE_CHARS characters"); continue }
            (knownCats[category.lowercase()] ?: newCats[category.lowercase()])?.let { category = it }
            val e = EntryEntity(0, date.toEpochDay(), acc.id, type, amount, to, category, note)
            if (!Budget.valid(e, accounts)) { reject("not possible for account \"${acc.name}\" (type, amount or accounts)"); continue }
            val left = have[e] ?: 0  // e has no key either
            if (left > 0) { have[e] = left - 1; dupes++; continue }
            if (category.isNotEmpty() && category.lowercase() !in knownCats) newCats.putIfAbsent(category.lowercase(), category)
            add.add(e)
        }
        return Plan(null, add, rejected, dupes, newCats.values.toList())
    }
}
