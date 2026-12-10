package org.vaachak.study.core.vault

import java.util.UUID
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultSessionTest {
    private val profile = UUID.randomUUID()
    private var state = VaultEligibility(profile, foreground = true, interactive = true, locked = false)
    private val session = VaultSession { state }

    @Test
    fun eligibleProfileCanBegin() {
        session.requireCurrent(session.begin(profile))
    }

    @Test
    fun invalidEligibilityCannotBeginOrRetainSession() {
        val valid = state
        for (invalid in listOf(valid.copy(activeProfile = null), valid.copy(activeProfile = UUID.randomUUID()),
            valid.copy(foreground = false), valid.copy(interactive = false), valid.copy(locked = true))) {
            state = valid
            val token = session.begin(profile)
            state = invalid
            assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(token) }
            assertThrows(VaultSessionExpired::class.java) { session.begin(profile) }
            state = valid
            assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(token) }
        }
    }

    @Test
    fun explicitInvalidationSurvivesReturnToSameProfile() {
        val token = session.begin(profile)
        session.invalidate()
        val next = session.begin(profile)
        assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(token) }
        session.requireCurrent(next)
    }

    @Test
    fun tokenFromAnotherSessionRejected() {
        val other = VaultSession { state }
        session.begin(profile)
        assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(other.begin(profile)) }
    }

    @Test
    fun failedEligibilitySnapshotInvalidatesToken() {
        var unavailable = false
        val guarded = VaultSession {
            check(!unavailable) { "Synthetic snapshot failure" }
            state
        }
        val token = guarded.begin(profile)
        unavailable = true
        assertThrows(IllegalStateException::class.java) { guarded.requireCurrent(token) }
        unavailable = false
        assertThrows(VaultSessionExpired::class.java) { guarded.requireCurrent(token) }
    }

    @Test
    fun failedBeginInvalidatesPriorToken() {
        val token = session.begin(profile)
        assertThrows(VaultSessionExpired::class.java) { session.begin(UUID.randomUUID()) }
        assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(token) }
    }
}
