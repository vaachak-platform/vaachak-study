package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Workspace(val id: String, val profileId: String, val name: String)

@Entity(tableName = "workspaces", foreignKeys = [ForeignKey(entity = ProfileRow::class,
    parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["profileId"])])
data class WorkspaceRow(@PrimaryKey val id: String, val profileId: String, val name: ByteArray)

@Entity(tableName = "workspace_members", primaryKeys = ["workspaceId", "documentId"],
    foreignKeys = [
        ForeignKey(entity = WorkspaceRow::class, parentColumns = ["id"], childColumns = ["workspaceId"],
            onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = DocumentRow::class, parentColumns = ["id"], childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE),
    ], indices = [Index(value = ["documentId"])])
data class WorkspaceMember(val workspaceId: String, val documentId: String)

private fun WorkspaceRow.domain(key: MetadataCipher) = Workspace(id, profileId,
    key.open(name, "workspace", id, "name"))

private fun decodeRows(profile: String, rows: List<WorkspaceRow>): List<Workspace> {
    if (rows.isEmpty()) return emptyList()
    val key = MetadataKeys.existing(profile)
    return rows.map { it.domain(key) }.sortedWith(compareBy<Workspace> { asciiSortKey(it.name) }.thenBy { it.id })
}

/** Compile-time SQL operations; inherited by the encrypted domain DAO. */
abstract class WorkspaceRowQueries {
    @Query("SELECT w.* FROM workspaces w JOIN profiles p ON p.id = w.profileId " +
        "WHERE w.profileId = :profile AND p.active = 1")
    protected abstract fun observeRows(profile: String): Flow<List<WorkspaceRow>>

    @Query("SELECT m.* FROM workspace_members m JOIN workspaces w ON w.id = m.workspaceId " +
        "JOIN documents d ON d.id = m.documentId JOIN profiles p ON p.id = w.profileId " +
        "WHERE w.profileId = :profile AND d.profileId = :profile AND p.active = 1 AND d.pendingRemoval = 0")
    abstract fun observeMembers(profile: String): Flow<List<WorkspaceMember>>

    @Query("SELECT * FROM workspaces WHERE profileId = :profile AND id = :id")
    protected abstract suspend fun findRow(profile: String, id: String): WorkspaceRow?

    @Query("SELECT COUNT(*) FROM workspaces WHERE profileId = :profile")
    abstract suspend fun count(profile: String): Int

    @Insert
    protected abstract suspend fun insertRow(workspace: WorkspaceRow)

    @Query("UPDATE workspaces SET name = :name WHERE profileId = :profile AND id = :id")
    protected abstract suspend fun renameRow(profile: String, id: String, name: ByteArray): Int

    @Query("DELETE FROM workspaces WHERE profileId = :profile AND id = :id")
    abstract suspend fun delete(profile: String, id: String): Int

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    abstract suspend fun add(member: WorkspaceMember)

    @Query("DELETE FROM workspace_members WHERE workspaceId = :workspace AND documentId = :document")
    abstract suspend fun remove(workspace: String, document: String): Int

    fun observe(profile: String): Flow<List<Workspace>> = observeRows(profile).map { rows ->
        metadataIo { decodeRows(profile, rows) }
    }
}

@Dao
abstract class WorkspaceDao : WorkspaceRowQueries() {
    suspend fun find(profile: String, id: String): Workspace? {
        val row = findRow(profile, id) ?: return null
        return metadataIo { row.domain(MetadataKeys.existing(profile)) }
    }

    suspend fun insert(workspace: Workspace) = insertRow(metadataIo {
        WorkspaceRow(workspace.id, workspace.profileId, MetadataKeys.existing(workspace.profileId)
            .seal(workspace.name, "workspace", workspace.id, "name"))
    })

    @Transaction
    open suspend fun rename(profile: String, id: String, name: String): Int {
        val row = findRow(profile, id) ?: return 0
        val encrypted = metadataIo {
            val key = MetadataKeys.existing(profile)
            row.domain(key)
            key.seal(name, "workspace", id, "name")
        }
        return renameRow(profile, id, encrypted)
    }
}

data class WorkspaceSnapshot(val workspaces: List<Workspace>, val members: List<WorkspaceMember>) {
    fun documents(id: String): Set<String> = members.filter { it.workspaceId == id }.map { it.documentId }.toSet()
}
