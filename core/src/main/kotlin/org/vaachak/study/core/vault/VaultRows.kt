package org.vaachak.study.core.vault

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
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
