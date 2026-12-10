package org.vaachak.study.core.vault

import java.util.UUID
import javax.crypto.SecretKey

/** Production adapter: only the explicit missing-alias signal permits initialization. */
internal object AndroidRegistryKeys : VaultKeyAccess {
    override fun find(profile: UUID, epoch: Int): SecretKey? = try {
        AndroidVaultKeys.existing(profile, epoch)
    } catch (_: MissingVaultKey) {
        null
    }

    override fun createNew(profile: UUID, epoch: Int): SecretKey = AndroidVaultKeys.createNew(profile, epoch)
}
