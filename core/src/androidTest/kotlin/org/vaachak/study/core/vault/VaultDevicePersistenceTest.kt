package org.vaachak.study.core.vault

import android.app.KeyguardManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile
import org.vaachak.study.core.StudyDatabase
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID

/** Default CI invocation is self-contained; explicit probe modes preserve only synthetic fixtures. */
@RunWith(AndroidJUnit4::class)
class VaultDevicePersistenceTest {
    @Test fun persistentSyntheticVault() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val mode = args.getString("vaultMode") ?: "self"
        val runId = args.getString("vaultRun")?.let(UUID::fromString) ?: UUID.randomUUID()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = DeviceVaultFixture(context, runId)
        when (mode) {
            "self" -> try {
                fixture.requireUnlocked(null)
                fixture.seed()
                fixture.verify()
            } finally { fixture.cleanup() }
            "seed" -> { fixture.requireUnlocked(false); fixture.seed() }
            "read" -> {
                val expected = checkNotNull(args.getString("vaultSecure"))
                require(expected in setOf("true", "false"))
                fixture.requireUnlocked(expected.toBoolean())
                fixture.verify()
            }
            "locked" -> fixture.requireLocked()
            "screen" -> fixture.verifyScreenRevocation()
            "cleanup" -> fixture.cleanup()
            else -> error("Unknown synthetic probe mode")
        }
        Unit
    }
}

private class DeviceVaultFixture(private val context: Context, runId: UUID) {
    private val profile = runId
    private val source = UUID.nameUUIDFromBytes("source:$runId".toByteArray())
    private val name = "vault-device-$runId.db"
    private val state = File(context.noBackupFilesDir, "vault-device-$runId.ids")
    private val marker = "synthetic-vault-private-$runId-end"
    private val sourceHash = "b".repeat(64)
    private val inspector = VaultCanaryInspector(context, marker)
    private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
    private val keyguard = checkNotNull(context.getSystemService(KeyguardManager::class.java))
    private val session = VaultSession {
        VaultEligibility(profile, true, power.isInteractive, keyguard.isDeviceLocked || keyguard.isKeyguardLocked)
    }

    fun requireUnlocked(secure: Boolean?) {
        assertTrue("Interactive and unlocked device required", power.isInteractive && !keyguard.isDeviceLocked &&
            !keyguard.isKeyguardLocked)
        if (secure != null) assertTrue("Unexpected secure credential state", keyguard.isDeviceSecure == secure)
    }

    suspend fun requireLocked() = withContext(Dispatchers.Main) {
        assertTrue("Secure device must actually be locked", keyguard.isDeviceSecure && keyguard.isDeviceLocked)
        val lifecycle = VaultLifecycle()
        val activity = VaultActivityLifecycle(context, lifecycle) { profile.toString() }
        try {
            activity.resume(true)
            assertThrows(VaultSessionExpired::class.java) { lifecycle.enter(profile) {} }
        } finally { activity.pause() }
        Unit
    }

    // Explicit local mode only: dedicated no-credential emulator. Default self mode is unchanged.
    suspend fun verifyScreenRevocation() {
        requireUnlocked(false)
        val lifecycle = withContext(Dispatchers.Main) { VaultLifecycle() }
        val activity = withContext(Dispatchers.Main) {
            VaultActivityLifecycle(context, lifecycle) { profile.toString() }
        }
        val cleared = CompletableDeferred<Unit>()
        try {
            val lease = withContext(Dispatchers.Main) {
                activity.resume(true)
                lifecycle.enter(profile) { cleared.complete(Unit) }
            }
            lifecycle.session.requireCurrent(lease.token)
            screenCommand("input keyevent KEYCODE_SLEEP")
            withTimeout(SCREEN_TIMEOUT_MS) { cleared.await() }
            withTimeout(SCREEN_TIMEOUT_MS) {
                while (power.isInteractive) delay(SCREEN_POLL_MS)
            }
            assertThrows(VaultSessionExpired::class.java) { lifecycle.session.requireCurrent(lease.token) }
            restoreScreen()
            withContext(Dispatchers.Main) {
                assertThrows(VaultSessionExpired::class.java) { lifecycle.session.requireCurrent(lease.token) }
                activity.focusChanged(true)
                val fresh = lifecycle.enter(profile) {}
                lifecycle.session.requireCurrent(fresh.token)
            }
        } finally {
            try {
                withContext(Dispatchers.Main) { activity.pause() }
            } finally {
                restoreScreen()
            }
        }
    }

    private suspend fun screenCommand(command: String) = withContext(Dispatchers.IO) {
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
        Unit
    }

    private suspend fun restoreScreen() {
        screenCommand("input keyevent KEYCODE_WAKEUP")
        screenCommand("wm dismiss-keyguard")
        withTimeout(SCREEN_TIMEOUT_MS) {
            while (!power.isInteractive || keyguard.isDeviceLocked || keyguard.isKeyguardLocked) {
                delay(SCREEN_POLL_MS)
            }
        }
        requireUnlocked(false)
    }

    private companion object {
        const val SCREEN_TIMEOUT_MS = 10_000L
        const val SCREEN_POLL_MS = 100L
    }

    suspend fun seed() {
        check(!state.exists() && !context.getDatabasePath(name).exists()) { "Synthetic fixture already exists" }
        inspector.verifyScanner()
        val db = open()
        try {
            db.profiles().insert(Profile(profile.toString(), "Device fixture", true))
            db.library().insert(LibraryDocument(source.toString(), profile.toString(), sourceHash, "PDF",
                "synthetic.pdf", "Synthetic source", null, 100, 10))
            val token = session.begin(profile)
            val repo = VaultRepository(db, session)
            val notebook = repo.createNotebook(token, marker)
            val note = repo.createNote(token, notebook, payload(), source)
            val hashes = fingerprints(db, notebook, note)
            state.writeText((listOf(notebook.toString(), note.toString()) + hashes).joinToString("\n"))
            inspector.inspectLiveDatabase(context.getDatabasePath(name))
        } finally { session.invalidate(); db.close() }
        inspector.inspectFiles()
    }

    suspend fun verify() {
        check(state.isFile && context.getDatabasePath(name).isFile) { "Synthetic fixture missing" }
        val saved = state.readLines()
        check(saved.size == 5) { "Invalid fixture metadata" }
        val notebook = UUID.fromString(saved[0])
        val note = UUID.fromString(saved[1])
        val db = open()
        try {
            val token = session.begin(profile)
            val repo = VaultRepository(db, session)
            val book = checkNotNull(repo.readNotebook(token, notebook))
            val record = checkNotNull(repo.readNote(token, note))
            assertTrue("Notebook changed", book.payload.title == marker && book.identity.revision == 1L)
            assertTrue("Note routing changed", record.identity.parent == notebook && record.identity.source == source &&
                record.identity.revision == 1L && record.identity.epoch == 1)
            val encoded = VaultPayloadCodec.encode(record.payload)
            val expected = VaultPayloadCodec.encode(payload())
            try {
                assertTrue("Original synthetic payload changed", encoded.contentEquals(expected))
            } finally { encoded.fill(0); expected.fill(0) }
            assertTrue("Registered proof or ciphertext changed", saved.drop(2) == fingerprints(db, notebook, note))
            inspector.inspectLiveDatabase(context.getDatabasePath(name))
        } finally { session.invalidate(); db.close() }
        inspector.inspectFiles()
    }

    private fun payload() = VaultPayload(marker, marker, marker, marker, sourceHash, marker)

    private fun open() = Room.databaseBuilder(context, StudyDatabase::class.java, name)
        .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()

    private suspend fun fingerprints(db: StudyDatabase, notebook: UUID, note: UUID) = withContext(Dispatchers.IO) {
        val id = profile.toString()
        val registration = checkNotNull(db.vaultRegistry().registration(id))
        val book = checkNotNull(db.vaultRecords().notebook(id, notebook.toString()))
        val row = checkNotNull(db.vaultRecords().note(id, note.toString()))
        assertTrue("Registration epoch changed", registration.epoch == 1)
        listOf(registration.proof, book.envelope, row.envelope).map { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        }
    }

    fun cleanup() {
        session.invalidate()
        context.deleteDatabase(name)
        if (state.exists()) check(state.delete()) { "Fixture metadata cleanup failed" }
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry(AndroidVaultKeys.alias(profile, 1))
        org.vaachak.study.core.deleteMetadataKeys(profile.toString())
        check(!context.getDatabasePath(name).exists()) { "Fixture database cleanup failed" }
    }
}

internal class VaultCanaryInspector(private val context: Context, private val marker: String) {
    private val encodings = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE)
    private fun needles() = encodings.map { marker.toByteArray(it).toString(Charsets.ISO_8859_1) }

    fun verifyScanner() {
        val file = File.createTempFile("vault-scanner-", ".tmp", context.cacheDir)
        try {
            val control = "synthetic-scanner-control-${UUID.randomUUID()}"
            val patterns = encodings.map { control.toByteArray(it).toString(Charsets.ISO_8859_1) }
            for (encoding in encodings) {
                file.writeBytes(ByteArray(DEFAULT_BUFFER_SIZE - 5) + control.toByteArray(encoding))
                assertTrue("Scanner missed positive control", containsMarker(file, patterns))
            }
        } finally { check(file.delete()) { "Scanner control cleanup failed" } }
    }

    fun inspectLiveDatabase(database: File) {
        val path = database.path
        for (suffix in listOf("", "-wal", "-shm")) {
            assertTrue("Expected live database artifact missing", File(path + suffix).isFile)
        }
        inspectFiles()
    }

    fun inspectFiles() {
        val needles = needles()
        val roots = listOf(context.dataDir, context.createDeviceProtectedStorageContext().dataDir)
        for (root in roots.distinct()) {
            for (directory in listOf("databases", "files", "no_backup", "shared_prefs", "cache")) {
                File(root, directory).walkTopDown().filter { it.isFile }.forEach { file ->
                    assertFalse("Synthetic plaintext found in app storage", containsMarker(file, needles))
                }
            }
        }
    }
}

private fun containsMarker(file: File, needles: List<String>): Boolean = file.inputStream().use { stream ->
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    val overlap = needles.maxOf { it.length } - 1
    var tail = ""
    var found = false
    var count = stream.read(buffer)
    while (count > 0 && !found) {
        val text = tail + String(buffer, 0, count, Charsets.ISO_8859_1)
        found = needles.any { it in text }
        tail = text.takeLast(overlap)
        count = stream.read(buffer)
    }
    found
}
