package org.vaachak.study.core.vault

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.UUID

internal class VaultLease(val token: VaultSessionToken, val scope: CoroutineScope)

/** Activity/ViewModel-owned boundary. Mutations and publication are confined to its owner thread. */
class VaultLifecycle internal constructor(private val dispatcher: CoroutineDispatcher) {
    constructor() : this(Dispatchers.Main.immediate)

    private val owner = Thread.currentThread()
    @Volatile private var probe: () -> VaultEligibility = { denied() }
    internal val session = VaultSession { probe() }
    private var current: VaultLease? = null
    private var clear: (() -> Unit)? = null
    private var closing = false

    internal fun foreground(eligibility: () -> VaultEligibility) {
        checkOwner()
        background()
        probe = eligibility
    }

    internal fun background() {
        checkOwner()
        probe = { denied() }
        leaveProtected()
    }

    /** Also called before a profile mutation. Never reopens a session automatically. */
    fun leaveProtected() {
        checkOwner()
        val previous = current
        val cleanup = clear
        current = null
        clear = null
        session.invalidate()
        if (previous != null) {
            closing = true
            try {
                previous.scope.cancel()
            } finally {
                try {
                    cleanup?.invoke()
                } finally {
                    closing = false
                }
            }
        }
    }

    internal fun enter(profile: UUID, clear: () -> Unit): VaultLease {
        checkOwner()
        check(!closing) { "Vault session closing" }
        leaveProtected()
        val token = session.begin(profile)
        this.clear = clear
        return VaultLease(token, CoroutineScope(SupervisorJob() + dispatcher)).also { current = it }
    }

    /** Protected consumers must publish results through this gate, not directly from a worker. */
    internal fun publish(lease: VaultLease, action: () -> Unit) {
        checkOwner()
        if (current !== lease) throw VaultSessionExpired()
        var allowed = false
        try {
            session.requireCurrent(lease.token)
            allowed = true
        } finally {
            if (!allowed) leaveProtected()
        }
        action()
    }

    private fun checkOwner() = check(Thread.currentThread() === owner) { "Wrong vault lifecycle thread" }

    private fun denied() = VaultEligibility(null, false, false, true)
}
