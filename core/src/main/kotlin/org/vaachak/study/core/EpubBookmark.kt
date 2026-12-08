package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(
    tableName = "epub_bookmarks",
    foreignKeys = [ForeignKey(entity = LibraryDocument::class, parentColumns = ["id"],
        childColumns = ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["documentId", "profileId", "sourceSha256"])],
)
data class EpubBookmark(
    @PrimaryKey val id: String,
    val documentId: String,
    val profileId: String,
    val sourceSha256: String,
    val locator: String,
    val addedAt: Long,
)

@Dao
interface EpubBookmarkDao {
    @Query("SELECT * FROM epub_bookmarks WHERE documentId = :document AND profileId = :profile " +
        "AND sourceSha256 = :hash ORDER BY addedAt, id")
    suspend fun list(profile: String, document: String, hash: String): List<EpubBookmark>

    @Insert
    suspend fun insert(bookmark: EpubBookmark)

    @Query("DELETE FROM epub_bookmarks WHERE id = :id AND documentId = :document " +
        "AND profileId = :profile AND sourceSha256 = :hash")
    suspend fun remove(profile: String, document: String, hash: String, id: String): Int
}
