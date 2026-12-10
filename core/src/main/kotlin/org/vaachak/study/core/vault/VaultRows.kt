package org.vaachak.study.core.vault

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import org.vaachak.study.core.Profile

@Entity(tableName = "vault_keys", foreignKeys = [ForeignKey(
    entity = Profile::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT,
)])
data class VaultKeyRow(@PrimaryKey val profileId: String, val epoch: Int, val proof: ByteArray)

@Entity(tableName = "vault_notebooks", primaryKeys = ["profileId", "id"], foreignKeys = [ForeignKey(
    entity = Profile::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT,
)])
data class VaultNotebookRow(
    val profileId: String,
    val id: String,
    val epoch: Int,
    val revision: Long,
    val envelope: ByteArray,
)

/** Source ID intentionally has no document FK: deleting a source must preserve private notes. */
@Entity(tableName = "vault_notes", primaryKeys = ["profileId", "id"],
    foreignKeys = [ForeignKey(entity = VaultNotebookRow::class, parentColumns = ["profileId", "id"],
        childColumns = ["profileId", "notebookId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["profileId", "notebookId"])])
data class VaultNoteRow(
    val profileId: String,
    val id: String,
    val notebookId: String,
    val sourceId: String?,
    val kind: Int,
    val epoch: Int,
    val revision: Long,
    val envelope: ByteArray,
)

/** Ciphertext-only DAO. All calls belong inside the repository's serialized transaction. */
@Dao
interface VaultRegistryDao {
    @Query("SELECT COUNT(*) FROM profiles WHERE active = 1")
    fun activeCount(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM profiles WHERE id = :profile AND active = 1)")
    fun isActive(profile: String): Boolean

    @Query("SELECT * FROM vault_keys WHERE profileId = :profile")
    fun registration(profile: String): VaultKeyRow?

    @Insert
    fun insert(row: VaultKeyRow)

    @Query("SELECT EXISTS(SELECT 1 FROM vault_notebooks WHERE profileId = :profile UNION ALL " +
        "SELECT 1 FROM vault_notes WHERE profileId = :profile)")
    fun hasRecords(profile: String): Boolean
}

@Dao
interface VaultRecordDao {
    @Query("SELECT * FROM vault_notebooks WHERE profileId = :profile AND id = :id")
    fun notebook(profile: String, id: String): VaultNotebookRow?

    @Query("SELECT * FROM vault_notes WHERE profileId = :profile AND id = :id")
    fun note(profile: String, id: String): VaultNoteRow?

    @Query("SELECT sha256 FROM documents WHERE profileId = :profile AND id = :id AND pendingRemoval = 0")
    fun sourceHash(profile: String, id: String): String?

    @Insert
    fun insertNotebook(row: VaultNotebookRow)

    @Insert
    fun insertNote(row: VaultNoteRow)

    @Query("UPDATE vault_notebooks SET revision = :revision, envelope = :envelope " +
        "WHERE profileId = :profile AND id = :id AND revision = :expected")
    fun updateNotebook(profile: String, id: String, expected: Long, revision: Long, envelope: ByteArray): Int

    @Query("UPDATE vault_notes SET revision = :revision, envelope = :envelope " +
        "WHERE profileId = :profile AND id = :id AND revision = :expected")
    fun updateNote(profile: String, id: String, expected: Long, revision: Long, envelope: ByteArray): Int
}
