package org.vaachak.study.core

import android.app.KeyguardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import javax.crypto.AEADBadTagException

@RunWith(AndroidJUnit4::class)
class CredentialVaultTest {
    @Test fun secureDevicePolicyAndVaultIsolation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = CredentialVault(context)
        val a = UUID.randomUUID().toString()
        val b = UUID.randomUUID().toString()
        val value = "synthetic-only".encodeToByteArray()
        val guard = context.getSystemService(KeyguardManager::class.java)
        // Secure-device tests require actual authentication; never treat a missing PIN as success in CI.
        check(guard.isDeviceSecure && !guard.isDeviceLocked) { "Unlock secure test device before running" }
        try {
            assertNull(vault.get(a, "gemini"))
            vault.put(a, "gemini", value)
            assertArrayEquals(value, vault.get(a, "gemini"))
            assertNull(vault.get(b, "gemini"))
            assertNull(vault.get(a, "other"))
            assertThrows(IllegalArgumentException::class.java) { vault.get(a, "../bad") }
            val directory = File(context.noBackupFilesDir, "study-vault-v1")
            val original = File(directory, "$a.gemini")
            val backup = File(directory, "$a.gemini.bak")
            check(original.renameTo(backup))
            assertArrayEquals(value, vault.get(a, "gemini"))
            original.copyTo(File(directory, "$b.gemini"))
            assertThrows(AEADBadTagException::class.java) { vault.get(b, "gemini") }
            File(directory, "$a.gemini.new").writeBytes(byteArrayOf(1))
            vault.remove(a, "gemini")
            check(!File(directory, "$a.gemini.new").exists())
            assertNull(vault.get(a, "gemini"))
        } finally {
            vault.remove(a, "gemini")
            vault.remove(b, "gemini")
        }
    }
}
