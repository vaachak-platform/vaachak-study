package org.vaachak.study.core.vault

import java.util.UUID

/** A snapshot supplied by the eventual foreground controller, not a device credential check. */
internal data class VaultEligibility(
    val activeProfile: UUID?,
    val foreground: Boolean,
    val interactive: Boolean,
    val locked: Boolean,
) {
    fun permits(profile: UUID): Boolean = activeProfile == profile && foreground && interactive && !locked
}

internal class VaultSessionExpired : IllegalStateException("Vault session unavailable")

/** Identity, not a persisted credential. Tokens are valid only on their issuing session. */
internal class VaultSessionToken internal constructor(val profile: UUID)

/**
 * In-memory generation gate. Call invalidate on every background, screen-off/lock,
 * profile switch and protected-screen exit, even if eligibility later becomes true again.
 * The integration must also cancel work and clear UI/cache state; this gate retains no payloads.
 */
internal class VaultSession(private val eligibility: () -> VaultEligibility) {
    private var current: VaultSessionToken? = null

    @Synchronized
    fun begin(profile: UUID): VaultSessionToken {
        current = null
        if (!eligibility().permits(profile)) throw VaultSessionExpired()
        return VaultSessionToken(profile).also { current = it }
    }

    @Synchronized
    fun invalidate() {
        current = null
    }

    @Synchronized
    fun requireCurrent(token: VaultSessionToken) {
        if (current !== token) throw VaultSessionExpired()
        var permitted = false
        try {
            permitted = eligibility().permits(token.profile)
            if (!permitted) throw VaultSessionExpired()
        } finally {
            if (!permitted) current = null
        }
    }
}
