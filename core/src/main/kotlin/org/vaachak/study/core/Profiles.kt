package org.vaachak.study.core

import android.content.Context
import androidx.room.Dao
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import org.vaachak.study.core.vault.VaultKeyRow
import org.vaachak.study.core.vault.LearningRow
import org.vaachak.study.core.vault.LearningDao
import org.vaachak.study.core.vault.VaultNotebookRow
import org.vaachak.study.core.vault.VaultNoteRow
import org.vaachak.study.core.vault.VaultRecordDao
import org.vaachak.study.core.vault.VaultRegistryDao

data class Profile(val id: String, val name: String, val active: Boolean, val goal: String = "")

@Entity(tableName = "profiles")
data class ProfileRow(@PrimaryKey val id: String, val name: ByteArray, val active: Boolean, val goal: ByteArray)

/** Compile-time SQL operations; inherited by the encrypted domain DAO. */
abstract class ProfileRowQueries {
    @Query("SELECT * FROM profiles")
    protected abstract fun observeRows(): Flow<List<ProfileRow>>

    @Query("SELECT COUNT(*) FROM profiles")
    abstract suspend fun count(): Int

    @Query("SELECT * FROM profiles WHERE id = :id")
    protected abstract suspend fun findRow(id: String): ProfileRow?

    @Insert
    protected abstract suspend fun insertRow(row: ProfileRow)

    @Query("UPDATE profiles SET active = 0")
    abstract suspend fun clearSelection()

    @Query("UPDATE profiles SET active = 1 WHERE id = :id")
    abstract suspend fun select(id: String): Int

    @Query("UPDATE profiles SET goal = :goal WHERE id = :id AND active = 1")
    protected abstract suspend fun updateGoalRow(id: String, goal: ByteArray): Int

    fun observe(): Flow<List<Profile>> = observeRows().map { rows -> metadataIo {
        rows.map { row ->
            val key = MetadataKeys.existing(row.id)
            Profile(row.id, key.open(row.name, "profile", "name", row.id), row.active,
                key.open(row.goal, "profile", "goal", row.id))
        }.sortedWith(compareBy<Profile> { asciiSortKey(it.name) }.thenBy { it.id })
    } }
}

@Dao
abstract class ProfileDao : ProfileRowQueries() {
    @Transaction
    open suspend fun insert(profile: Profile) {
        check(findRow(profile.id) == null) { "Profile already exists" }
        val row = metadataIo {
            MetadataKeys.create(profile.id)
            val key = MetadataKeys.existing(profile.id)
            ProfileRow(profile.id, key.seal(profile.name, "profile", "name", profile.id), profile.active,
                key.seal(profile.goal, "profile", "goal", profile.id))
        }
        insertRow(row)
    }

    @Transaction
    open suspend fun updateActiveGoal(id: String, goal: String): Int {
        val row = findRow(id)?.takeIf { it.active } ?: return 0
        val encrypted = metadataIo {
            val key = MetadataKeys.existing(id)
            key.open(row.name, "profile", "name", id)
            key.open(row.goal, "profile", "goal", id)
            key.seal(goal, "profile", "goal", id)
        }
        return updateGoalRow(id, encrypted)
    }

    @Transaction
    open suspend fun initialize() {
        if (count() == 0) insert(Profile(UUID.randomUUID().toString(), "Default", true))
    }

    @Transaction
    open suspend fun create(profile: Profile) {
        clearSelection()
        insert(profile)
    }

    @Transaction
    open suspend fun activate(id: String) {
        clearSelection()
        check(select(id) == 1) { "Profile not found" }
    }
}

private const val SECURE_SCHEMA_VERSION = 8

@Database(
    entities = [ProfileRow::class, DocumentRow::class, EpubBookmarkRow::class, PdfBookmarkRow::class,
        WorkspaceRow::class, WorkspaceMember::class, VaultKeyRow::class, VaultNotebookRow::class,
        VaultNoteRow::class, LearningRow::class],
    version = SECURE_SCHEMA_VERSION,
    autoMigrations = [AutoMigration(from = 7, to = 8)],
    exportSchema = true,
)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun library(): LibraryDao
    abstract fun epubBookmarks(): EpubBookmarkDao
    abstract fun pdfBookmarks(): PdfBookmarkDao
    abstract fun workspaces(): WorkspaceDao
    abstract fun vaultRegistry(): VaultRegistryDao
    abstract fun vaultRecords(): VaultRecordDao
    abstract fun learning(): LearningDao

    companion object {
        // Pre-release v1–v6 are deliberately unsupported. No destructive fallback.
        fun open(context: Context): StudyDatabase = Room.databaseBuilder(
            context.applicationContext, StudyDatabase::class.java, "study.db"
        ).build()
    }
}

class ProfileRepository(private val dao: ProfileDao) {
    val profiles = dao.observe()
    suspend fun initialize() = dao.initialize()
    suspend fun create(name: String) = dao.create(Profile(UUID.randomUUID().toString(), ProfileRules.name(name), true))
    suspend fun activate(id: String) = dao.activate(ProfileRules.id(id))
    suspend fun saveGoal(id: String, goal: String) {
        check(dao.updateActiveGoal(ProfileRules.id(id), ProfileRules.goal(goal)) == 1) {
            "Profile changed; retry in the active profile"
        }
    }
}
