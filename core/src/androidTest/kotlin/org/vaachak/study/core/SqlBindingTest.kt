package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Real Room DAO integration: adversarial values must remain data, never predicates. */
@RunWith(AndroidJUnit4::class)
class SqlBindingTest {
    @Test fun boundValuesCannotAlterOtherProfilesOrDocuments() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            val owner = UUID.randomUUID().toString()
            val other = UUID.randomUUID().toString()
            val first = UUID.randomUUID().toString()
            val second = UUID.randomUUID().toString()
            val hostile = "x' OR 1=1 --"
            db.profiles().insert(Profile(owner, "Owner", true))
            db.profiles().insert(Profile(other, "Other", false, "Original"))
            db.library().insert(LibraryDocument(first, owner, "a".repeat(64), "PDF", "one.pdf", "One", null, 100, 1))
            db.library().insert(LibraryDocument(second, other, "b".repeat(64), "PDF", "two.pdf", "Two", null, 100, 2))
            assertEquals(1, db.profiles().updateActiveGoal(owner, hostile))
            assertEquals(0, db.profiles().updateActiveGoal(hostile, "Changed"))
            assertEquals(1, db.library().updateMetadata(owner, first, hostile, hostile))
            assertEquals(0, db.library().updateMetadata(hostile, first, "Changed", null))
            assertEquals(0, db.library().updatePosition(owner, hostile, "Changed"))
            assertEquals(0, db.library().markRemoval(hostile, first))
            assertNull(db.library().find(hostile, first))
            assertNull(db.library().find(owner, hostile))
            assertEquals(hostile, db.library().find(owner, first)?.title)
            assertEquals(hostile, db.library().find(owner, first)?.author)
            assertEquals("Two", db.library().find(other, second)?.title)
            val profiles = db.profiles().observe().first().associateBy { it.id }
            assertEquals(hostile, profiles[owner]?.goal)
            assertEquals("Original", profiles[other]?.goal)
            assertEquals(2, profiles.size)
        } finally {
            db.close()
        }
    }
}
