package org.vaachak.study.core

internal const val PDF_TEXT_QUERY_LIMIT = 100
internal const val PDF_TEXT_CHAR_LIMIT = 16_384
internal const val PDF_SEARCH_BATCH = 8
private const val PDF_SEARCH_MAX_PAGES = 64

internal data class PdfTextRequest(val first: Int, val limit: Int, val query: String?) {
    init {
        require(first >= 0 && limit in 1..PDF_SEARCH_BATCH)
        require(if (query == null) limit == 1 else query.isNotBlank() && query.length <= PDF_TEXT_QUERY_LIMIT)
    }
    fun range(count: Int): IntRange {
        require(first in 0 until count)
        return first until (first + minOf(limit, count - first))
    }
}

internal data class PdfTextReply(val first: Int, val scanned: Int, val matches: List<Int>,
                                val text: String?, val truncated: Boolean = false) {
    fun requireMatches(request: PdfTextRequest, count: Int) {
        val range = request.range(count)
        require(first == request.first && scanned == range.count())
        require(matches == matches.distinct().sorted() && matches.all { it in range })
        if (request.query == null) {
            require(matches.isEmpty() && text != null && text.length <= PDF_TEXT_CHAR_LIMIT)
        } else require(text == null && !truncated)
    }
}

internal data class BoundedPageText(val text: String, val truncated: Boolean)

internal fun boundedPageText(parts: Sequence<String>): BoundedPageText {
    val content = StringBuilder()
    var truncated = false
    for (part in parts) {
        if (content.length == PDF_TEXT_CHAR_LIMIT) {
            truncated = true
        } else {
            if (content.isNotEmpty()) content.append('\n')
            val room = PDF_TEXT_CHAR_LIMIT - content.length
            content.append(part.take(room))
            truncated = part.length > room
        }
        if (truncated) break
    }
    return BoundedPageText(content.toString(), truncated)
}

data class PdfPageText(val page: Int, val text: String, val truncated: Boolean)
data class PdfSearchResult(val firstPage: Int, val nextPage: Int, val matchingPages: List<Int>)

internal suspend fun searchPdfWindow(query: String, start: Int, count: Int,
                                     read: suspend (PdfTextRequest) -> PdfTextReply): PdfSearchResult {
    require(start in 0 until count)
    val end = start + minOf(PDF_SEARCH_MAX_PAGES, count - start)
    val pages = mutableListOf<Int>()
    var next = start
    while (next < end) {
        val request = PdfTextRequest(next, minOf(PDF_SEARCH_BATCH, end - next), query)
        val reply = read(request)
        reply.requireMatches(request, count)
        pages.addAll(reply.matches)
        next += reply.scanned
    }
    return PdfSearchResult(start, next, pages)
}
