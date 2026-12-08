package org.vaachak.study.core

/** Relative references are resolved only within the OPF's directory tree. No disk access. */
internal object EpubLocalPath {
    private val segment = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,79}")
    fun resolve(here: String, reference: String): String {
        if (reference.isEmpty() || reference.length > MAX_PATH_LENGTH) reject()
        val parts = here.split('/').dropLast(1).toMutableList()
        for (piece in reference.split('/')) {
            when {
                piece == "." -> Unit
                piece == ".." -> if (parts.isEmpty()) reject() else parts.removeAt(parts.lastIndex)
                segment.matches(piece) -> parts.add(piece)
                else -> reject()
            }
        }
        val result = parts.joinToString("/")
        if (result.isEmpty() || result.length > MAX_PATH_LENGTH || reference.substringAfterLast('/') in setOf(".",
            "..")) reject()
        return result
    }
    private fun reject(): Nothing = throw EpubBoundary.Rejected("relative-resource-path")
}

/** CSS comments become whitespace, never concatenated tokens. Unclosed/nested comments fail. */
internal object PassiveCssComments {
    fun remove(text: String): String {
        val output = StringBuilder(text.length)
        var at = 0
        while (at < text.length) {
            if (text.startsWith("/*", at)) {
                val end = commentEnd(text, at)
                output.append(' ')
                at = end + 2
            } else {
                output.append(text[at++])
            }
        }
        return output.toString().trim()
    }

    private fun commentEnd(text: String, at: Int): Int {
        val end = text.indexOf("*/", at + 2)
        val nested = text.indexOf("/*", at + 2)
        if (end < 0 || nested >= 0 && nested < end) throw EpubBoundary.Rejected("css-comment")
        val before = at == 0 || text[at - 1].isWhitespace()
        val after = end + 2 == text.length || text[end + 2].isWhitespace()
        if (!before && !after) throw EpubBoundary.Rejected("css-comment-boundary")
        return end
    }
}
