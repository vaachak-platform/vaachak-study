package org.vaachak.study.core

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "workspaces", foreignKeys = [ForeignKey(entity = Profile::class,
    parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["profileId"])])
data class Workspace(@PrimaryKey val id: String, val profileId: String, val name: String)

@Entity(tableName = "workspace_members", primaryKeys = ["workspaceId", "documentId"],
    foreignKeys = [
        ForeignKey(entity = Workspace::class, parentColumns = ["id"], childColumns = ["workspaceId"],
            onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = LibraryDocument::class, parentColumns = ["id"], childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE),
    ], indices = [Index(value = ["documentId"])])
data class WorkspaceMember(val workspaceId: String, val documentId: String)

@Dao
interface WorkspaceDao {
    @Query("SELECT w.* FROM workspaces w JOIN profiles p ON p.id = w.profileId " +
        "WHERE w.profileId = :profile AND p.active = 1 ORDER BY w.name COLLATE NOCASE, w.id")
    fun observe(profile: String): Flow<List<Workspace>>

    @Query("SELECT m.* FROM workspace_members m JOIN workspaces w ON w.id = m.workspaceId " +
        "JOIN documents d ON d.id = m.documentId JOIN profiles p ON p.id = w.profileId " +
        "WHERE w.profileId = :profile AND d.profileId = :profile AND p.active = 1 AND d.pendingRemoval = 0")
    fun observeMembers(profile: String): Flow<List<WorkspaceMember>>

    @Query("SELECT * FROM workspaces WHERE profileId = :profile AND id = :id")
    suspend fun find(profile: String, id: String): Workspace?

    @Query("SELECT COUNT(*) FROM workspaces WHERE profileId = :profile")
    suspend fun count(profile: String): Int

    @Insert
    suspend fun insert(workspace: Workspace)

    @Query("UPDATE workspaces SET name = :name WHERE profileId = :profile AND id = :id")
    suspend fun rename(profile: String, id: String, name: String): Int

    @Query("DELETE FROM workspaces WHERE profileId = :profile AND id = :id")
    suspend fun delete(profile: String, id: String): Int

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun add(member: WorkspaceMember)

    @Query("DELETE FROM workspace_members WHERE workspaceId = :workspace AND documentId = :document")
    suspend fun remove(workspace: String, document: String): Int
}

data class WorkspaceSnapshot(val workspaces: List<Workspace>, val members: List<WorkspaceMember>) {
    fun documents(id: String): Set<String> = members.filter { it.workspaceId == id }.map { it.documentId }.toSet()
}
