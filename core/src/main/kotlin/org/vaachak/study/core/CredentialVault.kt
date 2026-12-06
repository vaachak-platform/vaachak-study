package org.vaachak.study.core

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

// Foundation only: no provider and no credential editor ship in S01.
// Calls are serialized by one process-wide monitor. Run on an IO dispatcher.
class CredentialVault(context: Context) {
    private val app = context.applicationContext
    private val keyguard = app.getSystemService(KeyguardManager::class.java)
    private val root = File(app.noBackupFilesDir, "study-vault-v1")

    fun put(profile: String, slot: String, value: ByteArray) = synchronized(LOCK) {
        requireUnlocked()
        val location = location(profile, slot)
        val bytes = SecretEnvelope.seal(key(create = true), aad(profile, slot), value)
        check(root.isDirectory || root.mkdirs())
        val stream = location.startWrite()
        try {
            stream.write(bytes)
            location.finishWrite(stream)
        } catch (failure: java.io.IOException) {
            location.failWrite(stream)
            throw failure
        }
    }

    fun get(profile: String, slot: String): ByteArray? = synchronized(LOCK) {
        requireUnlocked()
        val location = location(profile, slot)
        if (!location.baseFile.exists() && !sidecar(location, ".bak").exists()) {
            return@synchronized null
        }
        val bytes = location.openRead().use { input ->
            val size = input.channel.size()
            require(size in 1..SecretEnvelope.MAX_ENVELOPE.toLong())
            val data = ByteArray(size.toInt())
            java.io.DataInputStream(input).readFully(data)
            data
        }
        SecretEnvelope.open(key(create = false), aad(profile, slot), bytes)
    }

    fun remove(profile: String, slot: String) = synchronized(LOCK) {
        requireUnlocked()
        val file = location(profile, slot)
        file.delete()
        check(listOf(file.baseFile, sidecar(file, ".bak"), sidecar(file, ".new")).none { it.exists() }) {
            "Credential cleanup failed"
        }
    }

    private fun sidecar(file: AtomicFile, suffix: String): File =
        File(file.baseFile.path + suffix)

    private fun requireUnlocked() {
        check(keyguard.isDeviceSecure && !keyguard.isDeviceLocked) { "Secure unlocked device required" }
    }

    private fun location(profile: String, slot: String): AtomicFile {
        ProfileRules.id(profile)
        require(slot.matches(Regex("[a-z][a-z0-9_-]{0,31}")))
        return AtomicFile(File(root, "$profile.$slot"))
    }

    private fun aad(profile: String, slot: String): ByteArray = "study-v1:$profile:$slot".encodeToByteArray()

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null)
        if (existing != null) return existing as SecretKey
        check(create) { "Credential key unavailable" }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(KEY_BITS)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUnlockedDeviceRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        val LOCK = Any()
        const val ALIAS = "study.credentials.v1"
        const val KEY_BITS = 256
    }
}
