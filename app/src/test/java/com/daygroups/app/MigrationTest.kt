package com.daygroups.app

import androidx.sqlite.db.SupportSQLiteDatabase
import com.daygroups.app.data.MIGRATION_11_12
import java.io.File
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Builds the 1.3 database (schema 11) from Room's exported schema, migrates it and compares with schema 12. */
class MigrationTest {
    private fun schema(version: Int) =
        JSONObject(File("schemas/com.daygroups.app.data.AppDatabase/$version.json").readText()).getJSONObject("database")

    private fun create(db: Connection, version: Int) {
        val entities = schema(version).getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            db.run(e.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = e.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) db.run(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
        }
    }

    private fun Connection.run(sql: String) = createStatement().use { it.execute(sql); Unit }

    private fun Connection.rows(sql: String): List<List<Any?>> = createStatement().use { s ->
        s.executeQuery(sql).use { r ->
            buildList { while (r.next()) add((1..r.metaData.columnCount).map { r.getObject(it) }) }
        }
    }

    private fun Connection.shape(): Map<String, List<List<Any?>>> =
        rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")
            .map { it[0] as String }
            .associateWith { t ->
                rows("SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info('$t') ORDER BY name") +
                    rows("SELECT * FROM pragma_foreign_key_list('$t')") + rows("SELECT name FROM pragma_index_list('$t') ORDER BY name")
            }

    /** Only execSQL is needed by the migration. */
    private fun support(db: Connection) = Proxy.newProxyInstance(
        javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java)
    ) { _, method, args ->
        check(method.name == "execSQL") { "Unexpected call ${method.name}" }
        db.run(args[0] as String)
        null
    } as SupportSQLiteDatabase

    @Test fun version13DataSurvivesAndTheNewTableMatchesRoom() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            create(db, 11)
            db.run("INSERT INTO alarm_groups VALUES (1,'Work','',1,1,NULL,NULL,31,NULL,0,0,5,NULL,0,NULL)".named(db, "alarm_groups"))
            db.run(
                "INSERT INTO alarms (id,groupId,hour,minute,nextDay,label,enabled,snoozeMinutes,recurrence,customDaysMask) " +
                    "VALUES (7,1,6,30,0,'Up',1,10,0,0)"
            )
            db.run("INSERT INTO budget_entries (id,day,account,type,amount,toAccount,category,note) VALUES (1,20000,0,0,250,-1,'Food','x')")
            val before = listOf("alarm_groups", "alarms", "budget_entries").map { db.rows("SELECT * FROM $it") }

            MIGRATION_11_12.migrate(support(db))

            assertEquals(before, listOf("alarm_groups", "alarms", "budget_entries").map { db.rows("SELECT * FROM $it") })
            val migrated = db.shape()
            DriverManager.getConnection("jdbc:sqlite::memory:").use { fresh ->
                create(fresh, 12)
                assertEquals(fresh.shape(), migrated)
            }
        }
    }

    /** Writes a positional insert with column names, in the order the values are given here (the entity's). */
    private fun String.named(db: Connection, table: String): String {
        val fields = schema(11).getJSONArray("entities").let { all ->
            (0 until all.length()).map { all.getJSONObject(it) }.first { it.getString("tableName") == table }.getJSONArray("fields")
        }
        val columns = (0 until fields.length()).joinToString { fields.getJSONObject(it).getString("columnName") }
        return replace("INSERT INTO $table VALUES", "INSERT INTO $table ($columns) VALUES")
    }
}
