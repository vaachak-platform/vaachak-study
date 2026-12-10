package org.vaachak.study.core.vault

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.Profile
import org.vaachak.study.core.StudyDatabase
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultActivityLifecycleTest {
    @Test fun actualDeviceEligibilityAndFocusPauseTransitions() = runBlocking {
        withContext(Dispatchers.Main) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            requireUnlocked(context)
            val profile = UUID.randomUUID()
            val lifecycle = VaultLifecycle()
            val activity = VaultActivityLifecycle(context, lifecycle) { profile.toString() }
            var cleared = 0
            try {
                activity.resume(false)
                assertThrows(VaultSessionExpired::class.java) { lifecycle.enter(profile) {} }
                activity.focusChanged(true)
                val first = lifecycle.enter(profile) { cleared++ }
                lifecycle.session.requireCurrent(first.token)
                activity.focusChanged(false)
                assertThrows(VaultSessionExpired::class.java) { lifecycle.session.requireCurrent(first.token) }
                assertEquals(1, cleared)
                activity.focusChanged(true)
                val second = lifecycle.enter(profile) { cleared++ }
                activity.pause()
                assertThrows(VaultSessionExpired::class.java) { lifecycle.session.requireCurrent(second.token) }
                assertEquals(2, cleared)
                assertThrows(VaultSessionExpired::class.java) { lifecycle.enter(profile) {} }
            } finally {
                activity.pause()
            }
            Unit
        }
    }

    @Test fun invalidatedLeaseCannotReadOrWriteAndFreshLeaseCanRead() = runBlocking {
        withContext(Dispatchers.Main) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            requireUnlocked(context)
            val profile = UUID.randomUUID()
            val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
            val lifecycle = VaultLifecycle()
            val activity = VaultActivityLifecycle(context, lifecycle) { profile.toString() }
            val repository = VaultRepository(db, lifecycle.session)
            try {
                db.profiles().insert(Profile(profile.toString(), "Lifecycle fixture", true))
                activity.resume(true)
                val first = lifecycle.enter(profile) {}
                val notebook = repository.createNotebook(first.token, "Synthetic notebook")
                val note = repository.createNote(first.token, notebook, VaultPayload("Synthetic note"))
                activity.focusChanged(false)
                rejectsExpired { repository.readNote(first.token, note) }
                rejectsExpired { repository.updateNote(first.token, note, 1, VaultPayload("Stale edit")) }
                activity.focusChanged(true)
                val fresh = lifecycle.enter(profile) {}
                val record = checkNotNull(repository.readNote(fresh.token, note))
                assertEquals("Synthetic note", record.payload.title)
                assertEquals(1L, record.identity.revision)
            } finally {
                activity.pause()
                withContext(Dispatchers.IO) {
                    db.close()
                    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                    store.deleteEntry(AndroidVaultKeys.alias(profile, 1))
                }
            }
            Unit
        }
    }

    private fun requireUnlocked(context: Context) {
        val power = checkNotNull(context.getSystemService(PowerManager::class.java))
        val keyguard = checkNotNull(context.getSystemService(KeyguardManager::class.java))
        assertTrue("Run on an interactive, unlocked test emulator",
            power.isInteractive && !keyguard.isDeviceLocked && !keyguard.isKeyguardLocked)
    }

    private suspend fun rejectsExpired(action: suspend () -> Unit) {
        try {
            action()
            error("Expired session accepted")
        } catch (expired: VaultSessionExpired) {
            assertEquals("Vault session unavailable", expired.message)
        }
    }
}
