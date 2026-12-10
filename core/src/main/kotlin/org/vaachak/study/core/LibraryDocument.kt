package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class LibraryDocument(
    val id: String,
    val profileId: String,
    val sha256: String,
    val format: String,
    val filename: String,
    val title: String,
    val author: String?,
    val sizeBytes: Long,
    val addedAt: Long,
    val pendingRemoval: Boolean = false,
    val readingPosition: String? = null,
)

@Entity(tableName = "documents", foreignKeys = [ForeignKey(entity = ProfileRow::class, parentColumns = ["id"],
    childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["profileId", "editionToken"], unique = true)])
data class DocumentRow(
    @PrimaryKey val id: String,
    val profileId: String,
    val editionToken: String,
    val sha256: ByteArray,
    val format: ByteArray,
    val filename: ByteArray,
    val title: ByteArray,
    val author: ByteArray,
    val sizeBytes: ByteArray,
    val addedAt: ByteArray,
    val pendingRemoval: Boolean,
    val readingPosition: ByteArray,
)

internal fun MetadataCipher.documentField(id: String, field: String, value: String) = seal(value, "document", id, field)
private fun MetadataCipher.readField(id: String, field: String, value: ByteArray) = open(value, "document", id, field)
private fun nullableText(value: String?) = if (value == null) "0" else "1$value"
private fun readNullable(value: String): String? = when {
    value == "0" -> null
    value.startsWith("1") -> value.substring(1)
    else -> error("Invalid nullable metadata")
}

private fun LibraryDocument.row(): DocumentRow = with(MetadataKeys.existing(profileId)) {
    DocumentRow(id, profileId, token("edition", sha256), documentField(id, "sha256", sha256),
        documentField(id, "format", format), documentField(id, "filename", filename), documentField(id, "title", title),
        documentField(id, "author", nullableText(author)), documentField(id, "size", sizeBytes.toString()),
        documentField(id, "added", addedAt.toString()), pendingRemoval,
        documentField(id, "position", nullableText(readingPosition)))
}

internal fun DocumentRow.authenticatedHash(): String = with(MetadataKeys.existing(profileId)) {
    readField(id, "sha256", sha256).also { check(token("edition", it) == editionToken) { "Invalid edition token" } }
}

private fun DocumentRow.domain(key: MetadataCipher): LibraryDocument = with(key) {
    val hash = readField(id, "sha256", sha256)
    check(token("edition", hash) == editionToken) { "Invalid edition token" }
    LibraryDocument(id, profileId, hash, readField(id, "format", format), readField(id, "filename", filename),
        readField(id, "title", title), readNullable(readField(id, "author", author)),
        readField(id, "size", sizeBytes).toLong(), readField(id, "added", addedAt).toLong(), pendingRemoval,
        readNullable(readField(id, "position", readingPosition)))
}

private fun decodeRows(profile: String, rows: List<DocumentRow>): List<LibraryDocument> {
    if (rows.isEmpty()) return emptyList()
    val key = MetadataKeys.existing(profile)
    return rows.map { it.domain(key) }.sortedWith(compareByDescending<LibraryDocument> { it.addedAt }.thenBy { it.id })
}

/** Compile-time SQL operations; inherited by the encrypted domain DAO. */
abstract class DocumentRowQueries {
    @Query("SELECT * FROM documents WHERE profileId = :profile")
    protected abstract fun observeRows(profile: String): Flow<List<DocumentRow>>

    @Query("SELECT * FROM documents WHERE profileId = :profile AND editionToken = :token LIMIT 1")
    protected abstract suspend fun duplicateRow(profile: String, token: String): DocumentRow?

    @Query("SELECT * FROM documents WHERE profileId = :profile AND id = :id")
    protected abstract suspend fun findRow(profile: String, id: String): DocumentRow?

    @Query("SELECT id FROM documents WHERE profileId = :profile")
    abstract suspend fun ids(profile: String): List<String>

    @Query("SELECT COUNT(*) FROM profiles WHERE id = :profile AND active = 1")
    abstract suspend fun active(profile: String): Int

    @Insert
    protected abstract suspend fun insertRow(row: DocumentRow)

    @Query("UPDATE documents SET pendingRemoval = 1 WHERE profileId = :profile AND id = :id")
    abstract suspend fun markRemoval(profile: String, id: String): Int

    @Query("DELETE FROM documents WHERE profileId = :profile AND id = :id AND pendingRemoval = 1")
    abstract suspend fun finishRemoval(profile: String, id: String): Int

    @Query("UPDATE documents SET title = :title, author = :author " +
        "WHERE profileId = :profile AND id = :id AND pendingRemoval = 0")
    protected abstract suspend fun updateMetadataRow(
        profile: String, id: String, title: ByteArray, author: ByteArray,
    ): Int

    @Query("UPDATE documents SET readingPosition = :position " +
        "WHERE profileId = :profile AND id = :id AND pendingRemoval = 0")
    protected abstract suspend fun updatePositionRow(profile: String, id: String, position: ByteArray): Int
}

@Dao
abstract class LibraryDao : DocumentRowQueries() {
    fun observe(profile: String): Flow<List<LibraryDocument>> = observeRows(profile).map { rows ->
        metadataIo { decodeRows(profile, rows) }
    }

    suspend fun duplicate(profile: String, hash: String): LibraryDocument? {
        val (key, token) = editionLookup(profile, hash)
        val row = duplicateRow(profile, token) ?: return null
        return metadataIo { row.domain(key).also { check(it.sha256 == hash) { "Edition mismatch" } } }
    }

    suspend fun find(profile: String, id: String): LibraryDocument? {
        val row = findRow(profile, id) ?: return null
        return metadataIo { row.domain(MetadataKeys.existing(profile)) }
    }

    suspend fun insert(document: LibraryDocument) = insertRow(metadataIo { document.row() })

    @Transaction
    open suspend fun updateMetadata(profile: String, id: String, title: String, author: String?): Int {
        val row = findRow(profile, id)?.takeUnless { it.pendingRemoval } ?: return 0
        val encrypted = metadataIo {
            val key = MetadataKeys.existing(profile)
            row.domain(key) // Authenticate existing fields before overwriting.
            key.documentField(id, "title", title) to key.documentField(id, "author", nullableText(author))
        }
        return updateMetadataRow(profile, id, encrypted.first, encrypted.second)
    }

    @Transaction
    open suspend fun updatePosition(profile: String, id: String, position: String): Int {
        val row = findRow(profile, id)?.takeUnless { it.pendingRemoval } ?: return 0
        val encrypted = metadataIo {
            val key = MetadataKeys.existing(profile)
            row.domain(key)
            key.documentField(id, "position", nullableText(position))
        }
        return updatePositionRow(profile, id, encrypted)
    }
}
