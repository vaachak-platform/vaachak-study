package org.vaachak.study.core

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import org.vaachak.study.core.vault.VaultKeyRow
import org.vaachak.study.core.vault.VaultNotebookRow
import org.vaachak.study.core.vault.VaultNoteRow
import org.vaachak.study.core.vault.VaultRecordDao
import org.vaachak.study.core.vault.VaultRegistryDao

@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey val id: String,
    val name: String,
    val active: Boolean,
    val goal: String = "",
)

@Dao
abstract class ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY name COLLATE NOCASE, id")
    abstract fun observe(): Flow<List<Profile>>

    @Query("SELECT COUNT(*) FROM profiles")
    abstract suspend fun count(): Int

    @Insert
    abstract suspend fun insert(profile: Profile)

    @Query("UPDATE profiles SET active = 0")
    abstract suspend fun clearSelection()

    @Query("UPDATE profiles SET active = 1 WHERE id = :id")
    abstract suspend fun select(id: String): Int

    @Query("UPDATE profiles SET goal = :goal WHERE id = :id AND active = 1")
    abstract suspend fun updateActiveGoal(id: String, goal: String): Int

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

private const val BOOKMARK_SCHEMA_VERSION = 3
private const val PDF_BOOKMARK_SCHEMA_VERSION = 4
private const val WORKSPACE_SCHEMA_VERSION = 5
private const val VAULT_SCHEMA_VERSION = 6

@Database(
    entities = [Profile::class, LibraryDocument::class, EpubBookmark::class, PdfBookmark::class,
        Workspace::class, WorkspaceMember::class, VaultKeyRow::class, VaultNotebookRow::class,
        VaultNoteRow::class],
    version = VAULT_SCHEMA_VERSION,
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

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `documents` (
                    `id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `sha256` TEXT NOT NULL,
                    `format` TEXT NOT NULL, `filename` TEXT NOT NULL, `title` TEXT NOT NULL,
                    `author` TEXT, `sizeBytes` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL,
                    `pendingRemoval` INTEGER NOT NULL, `readingPosition` TEXT,
                    PRIMARY KEY(`id`), FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT)""".trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_profileId_sha256` " +
                    "ON `documents` (`profileId`, `sha256`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, BOOKMARK_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `epub_bookmarks` (
                    `id` TEXT NOT NULL, `documentId` TEXT NOT NULL, `profileId` TEXT NOT NULL,
                    `sourceSha256` TEXT NOT NULL, `locator` TEXT NOT NULL, `addedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`), FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE)""".trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_epub_bookmarks_documentId_profileId_sourceSha256` " +
                    "ON `epub_bookmarks` (`documentId`, `profileId`, `sourceSha256`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(BOOKMARK_SCHEMA_VERSION, PDF_BOOKMARK_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `pdf_bookmarks` (
                    `documentId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL,
                    `page` INTEGER NOT NULL, PRIMARY KEY(`documentId`, `profileId`, `sourceSha256`, `page`),
                    FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE)""".trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_bookmarks_documentId` " +
                    "ON `pdf_bookmarks` (`documentId`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(PDF_BOOKMARK_SCHEMA_VERSION, WORKSPACE_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `workspaces` (
                    `id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `name` TEXT NOT NULL,
                    PRIMARY KEY(`id`), FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT)""".trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspaces_profileId` ON `workspaces` (`profileId`)")
                db.execSQL("""CREATE TABLE IF NOT EXISTS `workspace_members` (
                    `workspaceId` TEXT NOT NULL, `documentId` TEXT NOT NULL,
                    PRIMARY KEY(`workspaceId`, `documentId`),
                    FOREIGN KEY(`workspaceId`) REFERENCES `workspaces`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
                    """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_members_documentId` " +
                    "ON `workspace_members` (`documentId`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(WORKSPACE_SCHEMA_VERSION, VAULT_SCHEMA_VERSION) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `vault_keys` (
                    `profileId` TEXT NOT NULL, `epoch` INTEGER NOT NULL, `proof` BLOB NOT NULL,
                    PRIMARY KEY(`profileId`), FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT)""".trimIndent())
                db.execSQL("""CREATE TABLE IF NOT EXISTS `vault_notebooks` (
                    `profileId` TEXT NOT NULL, `id` TEXT NOT NULL, `epoch` INTEGER NOT NULL,
                    `revision` INTEGER NOT NULL, `envelope` BLOB NOT NULL,
                    PRIMARY KEY(`profileId`, `id`), FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT)""".trimIndent())
                db.execSQL("""CREATE TABLE IF NOT EXISTS `vault_notes` (
                    `profileId` TEXT NOT NULL, `id` TEXT NOT NULL, `notebookId` TEXT NOT NULL,
                    `sourceId` TEXT, `kind` INTEGER NOT NULL, `epoch` INTEGER NOT NULL,
                    `revision` INTEGER NOT NULL, `envelope` BLOB NOT NULL,
                    PRIMARY KEY(`profileId`, `id`), FOREIGN KEY(`profileId`, `notebookId`)
                    REFERENCES `vault_notebooks`(`profileId`, `id`) ON UPDATE NO ACTION ON DELETE RESTRICT)
                    """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_notes_profileId_notebookId` " +
                    "ON `vault_notes` (`profileId`, `notebookId`)")
            }
        }

        fun open(context: Context): StudyDatabase = Room.databaseBuilder(
            context.applicationContext, StudyDatabase::class.java, "study.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build()
    }
}

class ProfileRepository(private val dao: ProfileDao) {
    val profiles = dao.observe()
    suspend fun initialize() = dao.initialize()

    suspend fun create(name: String) = dao.create(
        Profile(UUID.randomUUID().toString(), ProfileRules.name(name), true)
    )

    suspend fun activate(id: String) = dao.activate(ProfileRules.id(id))

    suspend fun saveGoal(id: String, goal: String) {
        check(dao.updateActiveGoal(ProfileRules.id(id), ProfileRules.goal(goal)) == 1) {
            "Profile changed; retry in the active profile"
        }
    }
}
