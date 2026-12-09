package org.vaachak.reader.study

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Synthetic, temporary records in the dedicated debug app for full-shell visual qualification. */
internal class LibraryNativeFixture : AutoCloseable {
    private val registry = InstrumentationRegistry.getInstrumentation()
    private val db = StudyDatabase.open(registry.targetContext)
    private val repository = LibraryRepository(db, registry.targetContext, Dispatchers.IO)
    private val profile = runBlocking { db.profiles().observe().first().single { it.active } }
    private val entries = mutableListOf<LibraryDocument>()

    fun seed(files: List<String> = listOf("text.pdf", "paper.pdf", "book.epub")): List<LibraryDocument> = runBlocking {
        for (file in files) {
            val imported = repository.importStream(profile.id, file) {
                registry.context.assets.open("s02/$file")
            } as ImportResult.Added
            entries.add(imported.document)
        }
        freezeFixtureDates()
        entries.forEach { document ->
            check(db.library().find(profile.id, document.id) == document) { "Fixture date was not persisted" }
        }
        entries.toList()
    }

    // Preserve the approved date without changing the real import path, system clock or production UI.
    private fun freezeFixtureDates() {
        val noon = LocalDate.parse("2026-12-06").atTime(LocalTime.NOON)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        db.runInTransaction(Runnable {
            val sql = "UPDATE documents SET addedAt = ? WHERE profileId = ? AND id = ?"
            db.openHelper.writableDatabase.compileStatement(sql).use { statement ->
                entries.forEachIndexed { index, document ->
                    val addedAt = noon + index.toLong()
                    statement.bindLong(1, addedAt)
                    statement.bindString(2, profile.id)
                    statement.bindString(3, document.id)
                    check(statement.executeUpdateDelete() == 1) { "Expected one synthetic fixture record" }
                    entries[index] = document.copy(addedAt = addedAt)
                }
            }
        })
    }

    override fun close() {
        try {
            runBlocking {
                entries.forEach { document ->
                    if (db.library().find(profile.id, document.id) != null) repository.remove(profile.id, document.id)
                }
            }
        } finally {
            db.close()
        }
    }
}
