package org.vaachak.study.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Independent profile metadata keys. Existing rows never authorize key creation. */
internal object MetadataKeys {
    private const val PROVIDER = "AndroidKeyStore"
    private const val BITS = 256
    private const val AES_PURPOSES = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    private const val MAC_PURPOSES = KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY

    fun alias(profile: String, kind: String): String = "org.vaachak.study.metadata.v1.${ProfileRules.id(profile)}.$kind"

    private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    @Synchronized
    fun create(profile: String) {
        val aes = alias(profile, "aes")
        val mac = alias(profile, "mac")
        val store = store()
        check(!store.containsAlias(aes) && !store.containsAlias(mac)) { "Metadata key already exists" }
        generate(KeyProperties.KEY_ALGORITHM_AES, KeyGenParameterSpec.Builder(aes, AES_PURPOSES)
            .setKeySize(BITS).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).setUserAuthenticationRequired(false)
            .setUnlockedDeviceRequired(false).build())
        generate(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KeyGenParameterSpec.Builder(mac, MAC_PURPOSES)
            .setKeySize(BITS).setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(false).setUnlockedDeviceRequired(false).build())
    }

    private fun generate(algorithm: String, spec: KeyGenParameterSpec) {
        KeyGenerator.getInstance(algorithm, PROVIDER).apply { init(spec) }.generateKey()
    }

    fun existing(profile: String): MetadataCipher {
        val keys = store()
        val aes = requireKey(keys, alias(profile, "aes"), KeyProperties.KEY_ALGORITHM_AES, AES_PURPOSES)
        val mac = requireKey(keys, alias(profile, "mac"), KeyProperties.KEY_ALGORITHM_HMAC_SHA256, MAC_PURPOSES)
        return MetadataCipher(profile, aes, mac)
    }

    private fun requireKey(keys: KeyStore, name: String, algorithm: String, purposes: Int): SecretKey {
        val key = keys.getKey(name, null) as? SecretKey ?: error("Metadata key unavailable")
        val info = SecretKeyFactory.getInstance(algorithm, PROVIDER).getKeySpec(key, KeyInfo::class.java) as KeyInfo
        check(key.algorithm.equals(algorithm, ignoreCase = true) && info.keySize == BITS &&
            info.purposes == purposes && !info.isUserAuthenticationRequired && key.encoded == null) {
            "Unexpected metadata key policy"
        }
        return key
    }
}

/** Versioned, independently randomized field envelopes; authenticated field/record/profile identity. */
internal class MetadataCipher(private val profile: String, private val aes: SecretKey, private val mac: SecretKey) {
    fun seal(value: String, vararg identity: String): ByteArray {
        val bytes = value.toByteArray(Charsets.UTF_8)
        try {
            require(bytes.size <= MAX_BYTES) { "Metadata field exceeds limit" }
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, aes)
            check(cipher.iv.size == IV_BYTES)
            cipher.updateAAD(context("field", identity))
            return byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(bytes)
        } finally { bytes.fill(0) }
    }

    fun open(envelope: ByteArray, vararg identity: String): String {
        require(envelope.size in OVERHEAD..MAX_BYTES + OVERHEAD && envelope[0] == VERSION) {
            "Invalid metadata envelope"
        }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, aes, GCMParameterSpec(TAG_BITS, envelope, 1, IV_BYTES))
        cipher.updateAAD(context("field", identity))
        val bytes = cipher.doFinal(envelope, 1 + IV_BYTES, envelope.size - 1 - IV_BYTES)
        try { return bytes.toString(Charsets.UTF_8) } finally { bytes.fill(0) }
    }

    fun token(vararg identity: String): String = Mac.getInstance("HmacSHA256").run {
        init(mac)
        doFinal(context("lookup", identity)).toHexToken()
    }

    private fun context(domain: String, identity: Array<out String>): ByteArray = ByteArrayOutputStream().use { bytes ->
        DataOutputStream(bytes).use { out ->
            out.writeUTF("study.metadata.v1")
            out.writeUTF(domain)
            out.writeUTF(profile)
            identity.forEach(out::writeUTF)
        }
        bytes.toByteArray()
    }

    private companion object {
        const val VERSION: Byte = 1
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val OVERHEAD = 1 + IV_BYTES + TAG_BITS / 8
        const val MAX_BYTES = 64 * 1024
    }
}

internal suspend fun <T> metadataIo(
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    action: () -> T,
): T = withContext(dispatcher) { action() }

/** A validated handle lives only for one repository operation. */
internal suspend fun editionLookup(profile: String, hash: String) = metadataIo {
    val key = MetadataKeys.existing(profile)
    key to key.token("edition", hash)
}

// Preserve SQLite NOCASE (ASCII only) for existing user-visible sort order.
internal fun asciiSortKey(value: String) = value.map { if (it in 'A'..'Z') it.lowercaseChar() else it }.joinToString("")

private const val HEX_DIGITS = "0123456789abcdef"
private const val HEX_MASK = 15
private const val HEX_SHIFT = 4

private fun ByteArray.toHexToken(): String = buildString(size * 2) {
    for (byte in this@toHexToken) {
        append(HEX_DIGITS[(byte.toInt() ushr HEX_SHIFT) and HEX_MASK])
        append(HEX_DIGITS[byte.toInt() and HEX_MASK])
    }
}
