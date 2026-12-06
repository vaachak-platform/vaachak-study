package org.vaachak.study.core

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecretEnvelope {
    private const val VERSION: Byte = 1
    private const val IV_SIZE = 12
    private const val TAG_SIZE = 16
    private const val TAG_BITS = TAG_SIZE * 8
    const val MAX_SECRET = 16384
    const val MAX_ENVELOPE = 1 + IV_SIZE + MAX_SECRET + TAG_SIZE
    private const val TRANSFORM = "AES/GCM/NoPadding"

    fun seal(key: SecretKey, context: ByteArray, plaintext: ByteArray): ByteArray {
        require(plaintext.isNotEmpty() && plaintext.size <= MAX_SECRET)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == IV_SIZE)
        cipher.updateAAD(context)
        return byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(plaintext)
    }

    fun open(key: SecretKey, context: ByteArray, envelope: ByteArray): ByteArray {
        require(envelope.size in (1 + IV_SIZE + TAG_SIZE + 1)..MAX_ENVELOPE)
        require(envelope[0] == VERSION)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, envelope.copyOfRange(1, 1 + IV_SIZE)))
        cipher.updateAAD(context)
        return cipher.doFinal(envelope, 1 + IV_SIZE, envelope.size - 1 - IV_SIZE)
    }
}
