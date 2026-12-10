package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query

private const val PDF_PAGE_TOKEN_DOMAIN = "pdf-page"

data class PdfBookmark(val documentId: String, val profileId: String, val sourceSha256: String, val page: Int)

@Entity(tableName = "pdf_bookmarks", primaryKeys = ["documentId", "profileId", "editionToken", "pageToken"],
    foreignKeys = [ForeignKey(entity = DocumentRow::class, parentColumns = ["id"],
        childColumns = ["documentId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["documentId"])])
data class PdfBookmarkRow(val documentId: String, val profileId: String, val editionToken: String,
    val pageToken: String, val page: ByteArray)

@Dao
abstract class PdfBookmarkDao {
    @Query("SELECT * FROM pdf_bookmarks WHERE documentId = :document " +
        "AND profileId = :profile AND editionToken = :token")
    protected abstract suspend fun pageRows(profile: String, document: String, token: String): List<PdfBookmarkRow>

    suspend fun pages(profile: String, document: String, hash: String): List<Int> {
        val (key, token) = editionLookup(profile, hash)
        val rows = pageRows(profile, document, token)
        return metadataIo {
            rows.map { row ->
                val value = key.open(row.page, "pdf", document, token, row.pageToken)
                check(key.token(PDF_PAGE_TOKEN_DOMAIN, document, token, value) == row.pageToken) {
                    "Invalid bookmark token"
                }
                value.toInt()
            }.sorted()
        }
    }

    @Insert
    protected abstract suspend fun insertRow(row: PdfBookmarkRow)

    suspend fun insert(bookmark: PdfBookmark) = insertRow(metadataIo {
        val key = MetadataKeys.existing(bookmark.profileId)
        val edition = key.token("edition", bookmark.sourceSha256)
        val page = bookmark.page.toString()
        val token = key.token(PDF_PAGE_TOKEN_DOMAIN, bookmark.documentId, edition, page)
        PdfBookmarkRow(bookmark.documentId, bookmark.profileId, edition, token,
            key.seal(page, "pdf", bookmark.documentId, edition, token))
    })

    @Query("DELETE FROM pdf_bookmarks WHERE documentId = :document AND profileId = :profile " +
        "AND editionToken = :edition AND pageToken = :page")
    protected abstract suspend fun removeRow(profile: String, document: String, edition: String, page: String): Int

    suspend fun remove(profile: String, document: String, hash: String, page: Int): Int {
        val tokens = metadataIo {
            val key = MetadataKeys.existing(profile)
            val edition = key.token("edition", hash)
            edition to key.token(PDF_PAGE_TOKEN_DOMAIN, document, edition, page.toString())
        }
        return removeRow(profile, document, tokens.first, tokens.second)
    }
}
