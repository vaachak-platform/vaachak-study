package org.vaachak.study.core.vault

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.Query
import org.vaachak.study.core.ProfileRow

/** No cleartext type, deck, source, prompt, due date, score, or topic columns. */
@Entity(tableName = "vault_learning", primaryKeys = ["profileId", "id"], foreignKeys = [ForeignKey(
    entity = ProfileRow::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT,
)])
class LearningRow(val profileId: String, val id: String, val epoch: Int, val revision: Long, val envelope: ByteArray)

@Dao
interface LearningDao {
    @Query("SELECT COUNT(*) FROM vault_learning WHERE profileId = :profile")
    fun count(profile: String): Int

    @Query("SELECT COALESCE(SUM(length(envelope)), 0) FROM vault_learning WHERE profileId = :profile")
    fun bytes(profile: String): Long

    @Query("SELECT * FROM vault_learning WHERE profileId = :profile ORDER BY id LIMIT :limit")
    fun page(profile: String, limit: Int): List<LearningRow>

    @Insert
    fun insert(row: LearningRow)

    @Query("UPDATE vault_learning SET revision = :revision, envelope = :envelope " +
        "WHERE profileId = :profile AND id = :id AND revision = :expected")
    fun update(profile: String, id: String, expected: Long, revision: Long, envelope: ByteArray): Int

    @Query("DELETE FROM vault_learning WHERE profileId = :profile AND id = :id AND revision = :expected")
    fun delete(profile: String, id: String, expected: Long): Int
}
