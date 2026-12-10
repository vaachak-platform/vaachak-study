package org.vaachak.study.core.vault

import java.util.UUID

/** Stable UUID-string traversal, not chronological order or a cross-request snapshot. */
internal class VaultPageRequest(val after: UUID? = null, val limit: Int = DEFAULT_LIMIT) {
    init {
        require(limit in 1..MAX_LIMIT) { "Invalid vault page limit" }
        require(after != UUID(0, 0)) { "Reserved vault cursor" }
    }

    val afterKey: String get() = after?.toString().orEmpty()
    val fetchLimit: Int get() = limit + 1

    /** The lookahead is authenticated too. No partial page on authentication failure. */
    fun page(records: List<VaultRecord>): VaultPage {
        require(records.size <= fetchLimit) { "Unexpected vault page size" }
        val ids = records.map { it.identity.record.toString() }
        require(ids.all { it > afterKey } && ids.zipWithNext().all { (a, b) -> a < b }) {
            "Invalid vault page order"
        }
        val visible = records.take(limit)
        val next = if (records.size > limit) visible.last().identity.record else null
        return VaultPage(visible, next)
    }

    private companion object {
        const val DEFAULT_LIMIT = 10
        const val MAX_LIMIT = 20
    }
}

/** Contains private plaintext in memory; publish only through the existing lifecycle gate. */
internal class VaultPage(val records: List<VaultRecord>, val nextAfter: UUID?)
