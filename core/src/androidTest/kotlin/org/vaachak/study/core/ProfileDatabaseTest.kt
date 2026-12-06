package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProfileDatabaseTest {
    @Test fun isolatesGoalsAndRejectsStaleWrites() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            val repo = ProfileRepository(db.profiles())
            repo.initialize()
            repo.initialize()
            val initial = repo.profiles.first().single()
            repo.saveGoal(initial.id, "First subject")
            repo.create("Second")
            val second = repo.profiles.first().single { it.active }
            assertEquals("", second.goal)
            assertTrue(runCatching { repo.saveGoal(initial.id, "stale") }.isFailure)
            assertTrue(runCatching { repo.activate(UUID.randomUUID().toString()) }.isFailure)
            assertEquals(second.id, repo.profiles.first().single { it.active }.id)
            repo.saveGoal(second.id, "Second subject")
            repo.activate(initial.id)
            assertEquals("First subject", repo.profiles.first().single { it.active }.goal)
            repo.activate(second.id)
            assertEquals("Second subject", repo.profiles.first().single { it.active }.goal)
        } finally {
            db.close()
        }
    }
    @Test fun durableDatabaseCanReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "test-${UUID.randomUUID()}.db"
        val db = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()
        val id = try {
            val repo = ProfileRepository(db.profiles())
            repo.initialize()
            repo.create("Persistence test")
            val active = repo.profiles.first().single { it.active }
            repo.saveGoal(active.id, "Saved")
            active.id
        } finally { db.close() }
        val reopened = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()
        try {
            val profile = reopened.profiles().observe().first().single { it.active }
            assertEquals(id, profile.id)
            assertEquals("Saved", profile.goal)
        } finally {
            reopened.close()
            context.deleteDatabase(name)
        }
    }
}
