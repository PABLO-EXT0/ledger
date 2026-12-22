package com.daygroups.app

import androidx.sqlite.db.SupportSQLiteDatabase
import com.daygroups.app.data.*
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

    /** Every step from the first release. Version 1 had no exported schema, so it is schema 12 minus what came later. */
    @Test fun firstReleaseDataSurvivesEveryMigration() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.run(
                "CREATE TABLE alarm_groups (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, " +
                    "enabled INTEGER NOT NULL, alwaysActive INTEGER NOT NULL, startEpochDay INTEGER, endEpochDay INTEGER, " +
                    "daysMask INTEGER NOT NULL, soundUri TEXT, vibration INTEGER NOT NULL, sortOrder INTEGER NOT NULL)"
            )
            db.run(
                "CREATE TABLE alarms (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, groupId INTEGER NOT NULL, hour INTEGER NOT NULL, " +
                    "minute INTEGER NOT NULL, nextDay INTEGER NOT NULL, label TEXT NOT NULL, enabled INTEGER NOT NULL, soundUri TEXT, " +
                    "vibration INTEGER, snoozeMinutes INTEGER NOT NULL, " +
                    "FOREIGN KEY(groupId) REFERENCES alarm_groups(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.run("CREATE INDEX index_alarms_groupId ON alarms (groupId)")
            db.run("INSERT INTO alarm_groups VALUES (1,'Work','',1,1,NULL,NULL,31,NULL,0,0)")
            db.run("INSERT INTO alarms VALUES (7,1,6,30,0,'Up',1,NULL,NULL,10)")

            listOf(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
                MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12
            ).forEach { it.migrate(support(db)) }

            assertEquals(listOf(listOf<Any?>("Work")), db.rows("SELECT name FROM alarm_groups"))
            assertEquals(listOf(listOf<Any?>(6, 30, "Up")), db.rows("SELECT hour, minute, label FROM alarms"))
            DriverManager.getConnection("jdbc:sqlite::memory:").use { fresh ->
                create(fresh, 12)
                assertEquals(fresh.columns(), db.columns())
            }
        }
    }

    /** Names, types, nullability and keys; a column added by migration may carry a default that a fresh one lacks. */
    private fun Connection.columns() = rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")
        .map { it[0] as String }
        .associateWith { rows("SELECT name, type, \"notnull\", pk FROM pragma_table_info('$it') ORDER BY name") }

    /** Writes a positional insert with column names, in the order the values are given here (the entity's). */
    private fun String.named(db: Connection, table: String): String {
        val fields = schema(11).getJSONArray("entities").let { all ->
            (0 until all.length()).map { all.getJSONObject(it) }.first { it.getString("tableName") == table }.getJSONArray("fields")
        }
        val columns = (0 until fields.length()).joinToString { fields.getJSONObject(it).getString("columnName") }
        return replace("INSERT INTO $table VALUES", "INSERT INTO $table ($columns) VALUES")
    }
}
