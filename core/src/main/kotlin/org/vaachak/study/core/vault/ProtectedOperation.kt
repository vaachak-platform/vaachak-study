package org.vaachak.study.core.vault

import java.security.GeneralSecurityException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The same cancellation, lease publication and redacted failure boundary for Notes and Learning. */
internal fun <T> VaultLifecycle.runProtected(lease: VaultLease, action: suspend () -> T,
    publish: (T) -> Unit, failed: (NotesFailure) -> Unit, expired: () -> Unit) {
    lease.scope.launch {
        try {
            val result = action()
            this@runProtected.publish(lease) { publish(result) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: VaultSessionExpired) { expired() }
        catch (failure: IllegalStateException) { failed(NotesFailure.of(failure)) }
        catch (failure: IllegalArgumentException) { failed(NotesFailure.of(failure)) }
        catch (failure: GeneralSecurityException) { failed(NotesFailure.of(failure)) }
        catch (_: Exception) { failed(NotesFailure.FAILED) }
    }
}
