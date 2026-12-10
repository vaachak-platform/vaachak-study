package org.vaachak.study.core.vault

import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCommitGuardTest {
    @Test fun invalidationWaitsForSynchronousCommitGuard() {
        val profile = UUID.randomUUID()
        val session = VaultSession { VaultEligibility(profile, true, true, false) }
        val token = session.begin(profile)
        val started = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            session.lockCommit()
            try {
                executor.submit {
                    started.countDown()
                    session.invalidate()
                    finished.countDown()
                }
                assertTrue(started.await(5, TimeUnit.SECONDS))
                assertFalse(finished.await(100, TimeUnit.MILLISECONDS))
                session.requireCurrent(token)
            } finally { session.unlockCommit() }
            assertTrue(finished.await(5, TimeUnit.SECONDS))
            assertThrows(VaultSessionExpired::class.java) { session.requireCurrent(token) }
        } finally { executor.shutdownNow() }
    }
}
