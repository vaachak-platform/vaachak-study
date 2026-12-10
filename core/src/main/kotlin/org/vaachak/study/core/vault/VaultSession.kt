package org.vaachak.study.core.vault

import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** A snapshot supplied by the foreground controller, not a device credential check. */
internal data class VaultEligibility(
    val activeProfile: UUID?,
    val foreground: Boolean,
    val interactive: Boolean,
    val locked: Boolean,
) {
    fun permits(profile: UUID): Boolean = activeProfile == profile && foreground && interactive && !locked
}

internal class VaultSessionExpired : IllegalStateException("Vault session unavailable")
internal class VaultSessionToken internal constructor(val profile: UUID)

/** The commit guard is acquired only at the final validation boundary, never during encryption. */
internal class VaultSession(private val eligibility: () -> VaultEligibility) {
    private val guard = ReentrantLock()
    private var current: VaultSessionToken? = null

    fun begin(profile: UUID): VaultSessionToken = guard.withLock {
        current = null
        if (!eligibility().permits(profile)) throw VaultSessionExpired()
        VaultSessionToken(profile).also { current = it }
    }

    fun invalidate() = guard.withLock { current = null }

    fun requireCurrent(token: VaultSessionToken) = guard.withLock {
        if (current !== token) throw VaultSessionExpired()
        var permitted = false
        try {
            permitted = eligibility().permits(token.profile)
            if (!permitted) throw VaultSessionExpired()
        } finally {
            if (!permitted) current = null
        }
    }

    // Same IO thread must hold this through Room's synchronous transaction return.
    fun lockCommit() = guard.lock()
    fun unlockCommit() = guard.unlock()
}
