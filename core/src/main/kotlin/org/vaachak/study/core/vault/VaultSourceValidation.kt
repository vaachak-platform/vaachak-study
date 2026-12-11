package org.vaachak.study.core.vault

import java.util.UUID

internal fun validateSource(rows: VaultRecordDao, profile: String, source: UUID?, payload: VaultPayload) {
    if (source == null) {
        require(payload.sourceSha256.isEmpty() && payload.locator.isEmpty()) { "Unexpected source fields" }
    } else if (rows.sourceHash(profile, source.toString()) != payload.sourceSha256) {
        throw VaultReferenceUnavailable()
    }
}
