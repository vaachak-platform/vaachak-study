package org.vaachak.reader.study

import java.util.UUID

/** Owner-thread, memory-only UX preference. This is not an authorization grant. */
internal class LinkedEntryPolicy {
    private var active: String? = null
    private var acknowledged = false
    private var pending = false
    private var lastNotebook: UUID? = null

    fun profileChanged(profile: String?) {
        if (active == profile) return
        active = profile
        acknowledged = false
        pending = false
        lastNotebook = null
    }

    fun acknowledge(profile: String) { if (profile == active) acknowledged = true }
    fun request(profile: String) { pending = profile == active && acknowledged }
    fun take(profile: String): Boolean {
        val allowed = profile == active && pending
        pending = false
        return allowed
    }
    fun cancel() { pending = false }
    fun saved(profile: String, notebook: UUID) { if (profile == active) lastNotebook = notebook }
    fun suggestion(profile: String?) = lastNotebook.takeIf { profile != null && profile == active }
}
