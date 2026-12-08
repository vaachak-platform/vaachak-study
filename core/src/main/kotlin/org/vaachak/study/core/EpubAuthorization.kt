package org.vaachak.study.core

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Sticky revocation, independent of the UI's subscription to the database flow. */
internal class EpubAuthorization(authorization: Flow<Boolean>) {
    val valid = AtomicBoolean(true)
    val authorized = authorization.catch { emit(false) }
        .onEach { if (!it) revoke() }.map { it && valid.get() }
    private val monitor = CoroutineScope(Dispatchers.IO).launch {
        try { authorized.firstOrNull { !it } } finally { revoke() }
    }

    fun revoke() { valid.set(false) }

    suspend fun close() {
        revoke()
        monitor.cancelAndJoin()
    }
}
