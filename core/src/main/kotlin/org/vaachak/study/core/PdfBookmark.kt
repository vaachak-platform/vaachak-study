package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.Query

@Entity(tableName = "pdf_bookmarks",
    primaryKeys = ["documentId", "profileId", "sourceSha256", "page"],
    foreignKeys = [ForeignKey(entity = LibraryDocument::class, parentColumns = ["id"],
        childColumns = ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["documentId"])],
)
data class PdfBookmark(val documentId: String, val profileId: String, val sourceSha256: String, val page: Int)

@Dao
interface PdfBookmarkDao {
    @Query("SELECT page FROM pdf_bookmarks WHERE documentId = :document AND profileId = :profile " +
        "AND sourceSha256 = :hash ORDER BY page")
    suspend fun pages(profile: String, document: String, hash: String): List<Int>

    @Insert
    suspend fun insert(bookmark: PdfBookmark)

    @Query("DELETE FROM pdf_bookmarks WHERE documentId = :document AND profileId = :profile " +
        "AND sourceSha256 = :hash AND page = :page")
    suspend fun remove(profile: String, document: String, hash: String, page: Int): Int
}
