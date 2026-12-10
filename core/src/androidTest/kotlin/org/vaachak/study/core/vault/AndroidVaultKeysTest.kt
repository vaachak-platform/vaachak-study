package org.vaachak.study.core.vault

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidVaultKeysTest {
    private fun store(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Test
    fun realKeystoreRoundTripAndNoReplacement() {
        val profile = UUID.randomUUID()
        val alias = AndroidVaultKeys.alias(profile, 1)
        val identity = VaultIdentity(profile, UUID.randomUUID(), VaultKind.NOTE, 1, 1)
        val payload = "synthetic keystore round trip".toByteArray(Charsets.UTF_8)
        check(!store().containsAlias(alias))
        try {
            val key = AndroidVaultKeys.createNew(profile, 1)
            assertNull(key.encoded)
            val first = VaultCipher.encrypt(key, identity, payload)
            val second = VaultCipher.encrypt(key, identity, payload)
            assertFalse(first.contentEquals(second))
            assertThrows(IllegalStateException::class.java) { AndroidVaultKeys.createNew(profile, 1) }
            assertArrayEquals(payload, VaultCipher.decrypt(AndroidVaultKeys.existing(profile, 1), identity, first))
            assertArrayEquals(payload, VaultCipher.decrypt(AndroidVaultKeys.existing(profile, 1), identity, second))
        } finally {
            store().deleteEntry(alias)
        }
    }

    @Test
    fun missingAliasDoesNotGenerateKey() {
        val profile = UUID.randomUUID()
        val alias = AndroidVaultKeys.alias(profile, 1)
        assertThrows(MissingVaultKey::class.java) { AndroidVaultKeys.existing(profile, 1) }
        assertFalse(store().containsAlias(alias))
    }

    @Test
    fun keysAreProfileAndEpochSpecific() {
        val profile = UUID.randomUUID()
        val other = UUID.randomUUID()
        val aliases = listOf(AndroidVaultKeys.alias(profile, 1), AndroidVaultKeys.alias(profile, 2),
            AndroidVaultKeys.alias(other, 1))
        check(aliases.none { store().containsAlias(it) })
        try {
            val key = AndroidVaultKeys.createNew(profile, 1)
            val otherEpoch = AndroidVaultKeys.createNew(profile, 2)
            val otherProfile = AndroidVaultKeys.createNew(other, 1)
            val identity = VaultIdentity(profile, UUID.randomUUID(), VaultKind.NOTE, 1, 1)
            val data = byteArrayOf(1, 2, 3)
            val envelope = VaultCipher.encrypt(key, identity, data)
            for (wrong in listOf(otherEpoch, otherProfile)) {
                assertThrows(GeneralSecurityException::class.java) { VaultCipher.decrypt(wrong, identity, envelope) }
            }
            assertArrayEquals(data, VaultCipher.decrypt(AndroidVaultKeys.existing(profile, 1), identity, envelope))
        } finally {
            aliases.forEach { store().deleteEntry(it) }
        }
    }
}
