package org.vaachak.study.core.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

internal class MissingVaultKey : GeneralSecurityException("Vault key unavailable")

/** Only the future registry may authorize createNew. Reads never create or replace keys. */
internal object AndroidVaultKeys {
    private const val PROVIDER = "AndroidKeyStore"
    private const val KEY_BITS = 256
    private const val PURPOSES = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT

    internal fun alias(profile: UUID, epoch: Int): String {
        require(epoch > 0) { "Invalid vault epoch" }
        return "org.vaachak.study.vault.v1.$profile.$epoch"
    }

    private fun store(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun validate(key: SecretKey): SecretKey {
        val factory = SecretKeyFactory.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        val info = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
        check(info.keySize == KEY_BITS && !info.isUserAuthenticationRequired && info.purposes == PURPOSES) {
            "Unexpected vault key policy"
        }
        check(info.blockModes.contentEquals(arrayOf(KeyProperties.BLOCK_MODE_GCM)) &&
            info.encryptionPaddings.contentEquals(arrayOf(KeyProperties.ENCRYPTION_PADDING_NONE))) {
            "Unexpected vault key algorithm"
        }
        return key
    }

    @Synchronized
    fun existing(profile: UUID, epoch: Int): SecretKey {
        val name = alias(profile, epoch)
        val keys = store()
        if (!keys.containsAlias(name)) throw MissingVaultKey()
        val key = keys.getKey(name, null) as? SecretKey ?: throw GeneralSecurityException("Invalid vault key")
        return validate(key)
    }

    @Synchronized
    fun createNew(profile: UUID, epoch: Int): SecretKey {
        val name = alias(profile, epoch)
        // Never overwrite an alias. Registry/orphan recovery will be handled by the repository.
        check(!store().containsAlias(name)) { "Vault key already exists" }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(name, PURPOSES)
                .setKeySize(KEY_BITS)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .setUnlockedDeviceRequired(false)
                .build()
        )
        return validate(generator.generateKey())
    }
}
