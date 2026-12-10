package org.vaachak.study.core.vault

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class VaultLifecycleTest {
    private val profile = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private var state = VaultEligibility(profile, true, true, false)
    private val lifecycle = VaultLifecycle(Dispatchers.Unconfined)
    private var cleared = 0

    private fun foreground() = lifecycle.foreground { state }
    private fun enter() = lifecycle.enter(profile) { cleared++ }

    @Test fun startsClosedAndOnlyExplicitEntryOpens() {
        assertThrows(VaultSessionExpired::class.java) { enter() }
        foreground()
        val lease = enter()
        lifecycle.session.requireCurrent(lease.token)
        lifecycle.leaveProtected()
        assertEquals(1, cleared)
        lifecycle.session.assertExpired(lease)
    }

    @Test fun backgroundCancelsWorkAndClearsExactlyOnce() {
        foreground()
        val lease = enter()
        val job = lease.scope.launch(start = CoroutineStart.UNDISPATCHED) { awaitCancellation() }
        assertTrue(job.isActive)
        lifecycle.background()
        assertTrue(job.isCancelled)
        assertEquals(1, cleared)
        lifecycle.background()
        assertEquals(1, cleared)
        foreground()
        lifecycle.session.assertExpired(lease)
        assertThrows(VaultSessionExpired::class.java) { lifecycle.publish(lease) { error("Stale publication") } }
    }

    @Test fun profileChangeNeverRevivesPreviousLease() {
        foreground()
        val first = enter()
        lifecycle.leaveProtected()
        state = state.copy(activeProfile = other)
        assertThrows(VaultSessionExpired::class.java) { enter() }
        state = state.copy(activeProfile = profile)
        val next = enter()
        lifecycle.session.assertExpired(first)
        lifecycle.session.requireCurrent(next.token)
        assertEquals(1, cleared)
        lifecycle.leaveProtected()
    }

    @Test fun liveLockRejectsPublicationAndCancelsLease() {
        foreground()
        val lease = enter()
        state = state.copy(locked = true)
        var published = false
        assertThrows(VaultSessionExpired::class.java) { lifecycle.publish(lease) { published = true } }
        assertFalse(published)
        assertEquals(1, cleared)
        state = state.copy(locked = false)
        lifecycle.session.assertExpired(lease)
    }

    @Test fun replacementClearsOldLeaseAndPublishesOnlyCurrent() {
        foreground()
        val first = enter()
        val next = enter()
        assertEquals(1, cleared)
        assertThrows(VaultSessionExpired::class.java) { lifecycle.publish(first) { error("Stale publication") } }
        var published = false
        lifecycle.publish(next) { published = true }
        assertTrue(published)
        lifecycle.leaveProtected()
        assertEquals(2, cleared)
    }

    @Test fun noninteractiveDeviceDeniesEntry() {
        foreground()
        state = state.copy(interactive = false)
        assertThrows(VaultSessionExpired::class.java) { enter() }
        assertEquals(0, cleared)
    }

    @Test fun cleanupCannotReenterDuringInvalidation() {
        foreground()
        val lease = lifecycle.enter(profile) {
            assertThrows(IllegalStateException::class.java) { enter() }
            cleared++
        }
        lifecycle.background()
        lifecycle.session.assertExpired(lease)
        assertEquals(1, cleared)
    }

    private fun VaultSession.assertExpired(lease: VaultLease) {
        assertThrows(VaultSessionExpired::class.java) { requireCurrent(lease.token) }
    }
}
