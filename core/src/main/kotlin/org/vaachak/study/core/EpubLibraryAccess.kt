package org.vaachak.study.core

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

private val epubWorkspaceLease = Mutex()

/** Process-wide lease. No caller-provided private source or temporary directory. */
internal class EpubLibraryAccess(
    private val app: Context,
    private val db: StudyDatabase,
    private val store: EpubReadingStore,
    private val root: File, private val io: CoroutineDispatcher,
) {
    suspend fun open(document: LibraryDocument): EpubSession {
        check(epubWorkspaceLease.tryLock()) { "Close the existing EPUB first" }
        var book: HybridBook? = null
        var workspace: File? = null
        var session: EpubSession? = null
        var transferred = false
        try {
            val result = withContext(io) {
                val dir = EpubWorkspace.create(app.cacheDir)
                workspace = dir
                val opened = HybridBookOpener(app, store, root, dir, io).open(document)
                book = opened
                val validity = combine(db.profiles().observe(), db.library().observe(document.profileId)) { profiles,
                    docs ->
                    profiles.singleOrNull { it.active }?.id == document.profileId && docs.any {
                        it.id == document.id && it.sha256 == document.sha256 && !it.pendingRemoval &&
                            it.format == "EPUB"
                    }
                }.distinctUntilChanged()
                EpubSession(opened, EpubDisplayPreferences(app, document.profileId), validity, io) {
                    try { EpubWorkspace.remove(dir) } finally { epubWorkspaceLease.unlock() }
                }.also { session = it }
            }
            transferred = true
            return result
        } finally {
            if (!transferred) withContext(NonCancellable + io) {
                val result = session
                if (result != null) result.close() else {
                    try { book?.close() } finally {
                        try { workspace?.let(EpubWorkspace::remove) } finally { epubWorkspaceLease.unlock() }
                    }
                }
            }
        }
    }
}
