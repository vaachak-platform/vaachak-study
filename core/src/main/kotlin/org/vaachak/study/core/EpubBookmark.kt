package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

data class EpubBookmark(
    val id: String,
    val documentId: String,
    val profileId: String,
    val sourceSha256: String,
    val locator: String,
    val addedAt: Long,
)

@Entity(tableName = "epub_bookmarks", foreignKeys = [ForeignKey(entity = DocumentRow::class,
    parentColumns = ["id"], childColumns = ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["documentId", "profileId", "editionToken"])])
data class EpubBookmarkRow(@PrimaryKey val id: String, val documentId: String, val profileId: String,
    val editionToken: String, val locator: ByteArray, val addedAt: ByteArray)

@Dao
abstract class EpubBookmarkDao {
    @Query("SELECT * FROM epub_bookmarks WHERE documentId = :document AND profileId = :profile " +
        "AND editionToken = :token")
    protected abstract suspend fun listRows(profile: String, document: String, token: String): List<EpubBookmarkRow>

    suspend fun list(profile: String, document: String, hash: String): List<EpubBookmark> {
        val (key, token) = editionLookup(profile, hash)
        val rows = listRows(profile, document, token)
        return metadataIo {
            rows.map { row ->
                val locator = key.open(row.locator, "epub", document, token, row.id, "locator")
                EpubBookmark(row.id, document, profile, hash, locator,
                    key.open(row.addedAt, "epub", document, token, row.id, "added").toLong())
            }.sortedWith(compareBy<EpubBookmark> { it.addedAt }.thenBy { it.id })
        }
    }

    @Insert
    protected abstract suspend fun insertRow(bookmark: EpubBookmarkRow)

    suspend fun insert(bookmark: EpubBookmark) = insertRow(metadataIo {
        val key = MetadataKeys.existing(bookmark.profileId)
        val token = key.token("edition", bookmark.sourceSha256)
        EpubBookmarkRow(bookmark.id, bookmark.documentId, bookmark.profileId, token,
            key.seal(bookmark.locator, "epub", bookmark.documentId, token, bookmark.id, "locator"),
            key.seal(bookmark.addedAt.toString(), "epub", bookmark.documentId, token, bookmark.id, "added"))
    })

    @Query("DELETE FROM epub_bookmarks WHERE id = :id AND documentId = :document " +
        "AND profileId = :profile AND editionToken = :token")
    protected abstract suspend fun removeRow(profile: String, document: String, token: String, id: String): Int

    suspend fun remove(profile: String, document: String, hash: String, id: String): Int =
        removeRow(profile, document, metadataIo { MetadataKeys.existing(profile).token("edition", hash) }, id)
}
