package org.vaachak.reader.study

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.vaachak.study.core.ImportFailure
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository

internal data class LibraryOperation(
    val profile: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

internal class LibraryActions(private val repository: LibraryRepository, private val scope: CoroutineScope) {
    private val mutableOperation = MutableStateFlow(LibraryOperation())
    val operation = mutableOperation.asStateFlow()
    val management = LibraryManagementActions(repository, ::perform)
    private var job: Job? = null

    fun documents(profile: String) = repository.observe(profile)

    fun reader(document: org.vaachak.study.core.LibraryDocument) = PdfReaderController(scope, Dispatchers.IO) {
        repository.openPdf(document.profileId, document.id)
    }

    suspend fun epub(document: org.vaachak.study.core.LibraryDocument) = repository.openEpub(document)

    fun importDocument(profile: String, uri: Uri) = perform(profile) {
        when (val result = repository.importUri(profile, uri)) {
            is ImportResult.Added -> "Document imported: ${result.document.title}"
            is ImportResult.Duplicate -> "Already in your library: ${result.document.title}"
        }
    }

    fun remove(profile: String, id: String) = perform(profile) {
        repository.remove(profile, id)
        "Document removed"
    }

    fun dismiss() { mutableOperation.value = mutableOperation.value.copy(message = null) }
    fun cancel() { job?.cancel() }

    private fun perform(profile: String, block: suspend () -> String) {
        if (mutableOperation.value.busy) return
        mutableOperation.value = LibraryOperation(profile, busy = true)
        job = scope.launch {
            var message: String? = null
            try {
                message = block()
            } catch (cancelled: CancellationException) {
                // The commit is non-cancellable; the observed library remains authoritative.
                message = "Operation stopped. Check the library for its final state."
                throw cancelled
            } catch (failure: ImportFailure) {
                message = failure.message
            } catch (_: Exception) {
                message = "Operation failed. Check file validity, permissions or free storage, then retry."
            } finally {
                mutableOperation.value = LibraryOperation(profile, message = message)
            }
        }
    }
}
