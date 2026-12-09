package org.vaachak.study.core

import java.security.MessageDigest

private const val MAX_EXCERPT = 4096
private const val HASH_MASK = 255

/** UTF-16 offsets in the complete extracted page text, not raster coordinates or native PDF indices. */
data class PdfTextRangeAnchor(
    val source: ReaderSourceAnchor.Pdf,
    val start: Int,
    val endExclusive: Int,
    val pageTextSha256: String,
) {
    init {
        require(start >= 0 && endExclusive > start && endExclusive - start <= MAX_EXCERPT)
        require(Regex("[0-9a-f]{64}").matches(pageTextSha256))
    }
}

class PdfTextRanges internal constructor(private val session: PdfReaderSession) {
    suspend fun capture(observed: PdfPageText, start: Int, endExclusive: Int): PdfTextRangeAnchor {
        val source = session.anchor(observed.page)
        val range = captureTextRange(source, observed, start, endExclusive)
        resolveTextRange(range, session.pageText(observed.page))
        session.resolve(source)
        return range
    }

    suspend fun resolve(anchor: PdfTextRangeAnchor): String {
        val page = session.resolve(anchor.source)
        val text = session.pageText(page)
        val selected = resolveTextRange(anchor, text)
        session.resolve(anchor.source)
        return selected
    }
}

internal fun captureTextRange(source: ReaderSourceAnchor.Pdf, page: PdfPageText,
                              start: Int, endExclusive: Int): PdfTextRangeAnchor {
    require(page.text.length <= PDF_TEXT_CHAR_LIMIT) { "Source text exceeds supported limit." }
    val anchor = PdfTextRangeAnchor(source, start, endExclusive, textFingerprint(page.text))
    resolveTextRange(anchor, page)
    return anchor
}

internal fun resolveTextRange(anchor: PdfTextRangeAnchor, page: PdfPageText): String {
    require(page.page == anchor.source.page && !page.truncated) { "Complete source text required." }
    require(page.text.length in anchor.endExclusive..PDF_TEXT_CHAR_LIMIT &&
        textFingerprint(page.text) == anchor.pageTextSha256) {
        "Extracted text changed. Re-select the source."
    }
    require(validBoundary(page.text, anchor.start) && validBoundary(page.text, anchor.endExclusive)) {
        "Selection splits a Unicode character."
    }
    val selection = page.text.substring(anchor.start, anchor.endExclusive)
    require(selection.isNotBlank()) { "Select nonblank text." }
    return selection
}

private fun validBoundary(text: String, index: Int): Boolean = index == 0 || index == text.length ||
    !(text[index].isLowSurrogate() && text[index - 1].isHighSurrogate())

// Hash UTF-16 code units losslessly, including malformed surrogate input; no normalization or fuzzy matching.
private fun textFingerprint(text: String): String {
    val bytes = ByteArray(text.length * Char.SIZE_BYTES)
    text.forEachIndexed { index, char ->
        bytes[index * Char.SIZE_BYTES] = (char.code ushr Byte.SIZE_BITS).toByte()
        bytes[index * Char.SIZE_BYTES + 1] = char.code.toByte()
    }
    return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
        "%02x".format(it.toInt() and HASH_MASK)
    }
}
