package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    foreignKeys = [ForeignKey(entity = Profile::class, parentColumns = ["id"],
        childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["profileId", "sha256"], unique = true)],
)
data class LibraryDocument(
    @PrimaryKey val id: String,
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

@Dao
interface LibraryDao {
    @Query("SELECT * FROM documents WHERE profileId = :profile ORDER BY addedAt DESC, id")
    fun observe(profile: String): Flow<List<LibraryDocument>>

    @Query("SELECT * FROM documents WHERE profileId = :profile AND sha256 = :hash LIMIT 1")
    suspend fun duplicate(profile: String, hash: String): LibraryDocument?

    @Query("SELECT * FROM documents WHERE profileId = :profile AND id = :id")
    suspend fun find(profile: String, id: String): LibraryDocument?

    @Query("SELECT id FROM documents WHERE profileId = :profile")
    suspend fun ids(profile: String): List<String>

    @Query("SELECT COUNT(*) FROM profiles WHERE id = :profile AND active = 1")
    suspend fun active(profile: String): Int

    @Insert
    suspend fun insert(document: LibraryDocument)

    @Query("UPDATE documents SET pendingRemoval = 1 WHERE profileId = :profile AND id = :id")
    suspend fun markRemoval(profile: String, id: String): Int

    @Query("DELETE FROM documents WHERE profileId = :profile AND id = :id AND pendingRemoval = 1")
    suspend fun finishRemoval(profile: String, id: String): Int

    @Query("UPDATE documents SET title = :title, author = :author " +
        "WHERE profileId = :profile AND id = :id AND pendingRemoval = 0")
    suspend fun updateMetadata(profile: String, id: String, title: String, author: String?): Int

    @Query("UPDATE documents SET readingPosition = :position " +
        "WHERE profileId = :profile AND id = :id AND pendingRemoval = 0")
    suspend fun updatePosition(profile: String, id: String, position: String): Int
}
