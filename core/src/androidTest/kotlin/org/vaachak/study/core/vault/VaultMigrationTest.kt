package org.vaachak.study.core.vault

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.StudyDatabase
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultMigrationTest {
    @Test fun versionFivePreservesEveryExistingTable() = runBlocking {
        withContext(Dispatchers.IO) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "vault-migration-${UUID.randomUUID()}.db"
            try {
                val path = context.getDatabasePath(name)
                check(path.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
                SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
                    createHistoricalSchema(old)
                    seed(old)
                }
                val db = Room.databaseBuilder(context, StudyDatabase::class.java, name)
                    .addMigrations(StudyDatabase.MIGRATION_5_6).build()
                try {
                    verifyRows(db)
                } finally {
                    db.close()
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
        Unit
    }

    private fun createHistoricalSchema(db: SQLiteDatabase) {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = assets.open("org.vaachak.study.core.StudyDatabase/5.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val entities = schema.getJSONArray("entities")
        for (index in 0 until entities.length()) {
            val entity = entities.getJSONObject(index)
            val name = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", name))
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (i in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
        }
        db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
        db.execSQL("INSERT INTO room_master_table VALUES (42, ?)", arrayOf(schema.getString("identityHash")))
        db.version = schema.getInt("version")
    }

    private fun seed(db: SQLiteDatabase) {
        db.execSQL("INSERT INTO profiles VALUES ('p', 'Profile', 1, 'Goal')")
        db.execSQL("INSERT INTO documents VALUES ('d', 'p', 'hash', 'PDF', 'file.pdf', 'Title', 'Author'," +
            " 100, 10, 0, 'Position')")
        db.execSQL("INSERT INTO epub_bookmarks VALUES ('e', 'd', 'p', 'hash', 'Locator', 12)")
        db.execSQL("INSERT INTO pdf_bookmarks VALUES ('d', 'p', 'hash', 3)")
        db.execSQL("INSERT INTO workspaces VALUES ('w', 'p', 'Workspace')")
        db.execSQL("INSERT INTO workspace_members VALUES ('w', 'd')")
    }

    private fun verifyRows(db: StudyDatabase) {
        val sql = db.openHelper.readableDatabase
        assertEquals(6, sql.version)
        val expected = mapOf(
            "profiles" to "p|Profile|1|Goal",
            "documents" to "d|p|hash|PDF|file.pdf|Title|Author|100|10|0|Position",
            "epub_bookmarks" to "e|d|p|hash|Locator|12",
            "pdf_bookmarks" to "d|p|hash|3",
            "workspaces" to "w|p|Workspace",
            "workspace_members" to "w|d",
        )
        for ((table, values) in expected) {
            sql.query("SELECT * FROM $table").use { cursor ->
                assertEquals(1, cursor.count)
                check(cursor.moveToFirst())
                assertEquals(values, (0 until cursor.columnCount).joinToString("|") { cursor.getString(it) })
            }
        }
        for (table in listOf("vault_keys", "vault_notebooks", "vault_notes")) {
            sql.query("SELECT COUNT(*) FROM $table").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
        sql.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
    }
}
