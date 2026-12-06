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
import kotlinx.coroutines.flow.Flow
import java.util.UUID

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

@Database(entities = [Profile::class], version = 1, exportSchema = true)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao

    companion object {
        fun open(context: Context): StudyDatabase = Room.databaseBuilder(
            context.applicationContext, StudyDatabase::class.java, "study.db"
        ).build()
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
