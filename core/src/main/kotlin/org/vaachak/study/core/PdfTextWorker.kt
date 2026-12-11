package org.vaachak.study.core

import android.graphics.pdf.PdfRenderer
import android.os.Build
import androidx.annotation.RequiresApi

/** Runs only in the existing isolated PDF worker; no source path or renderer crosses Binder. */
@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
internal object PdfTextWorker {
    fun read(renderer: PdfRenderer, request: PdfTextRequest): PdfTextReply {
        val pages = request.range(renderer.pageCount)
        val query = request.query
        if (query != null) {
            val matches = pages.filter { index ->
                renderer.openPage(index).use { it.searchText(query).isNotEmpty() }
            }
            return PdfTextReply(request.first, pages.count(), matches, null)
        }
        return renderer.openPage(request.first).use { page ->
            val content = boundedPageText(page.textContents.asSequence().map { it.text })
            PdfTextReply(request.first, 1, emptyList(), content.text, content.truncated)
        }
    }
}
