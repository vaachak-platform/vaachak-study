package org.vaachak.study.core

/** Lexical gate before SAX. The parser never receives an operative DTD or PI.
 * Comments and CDATA remain intact for XML well-formedness checking and text semantics.
 */
internal object PassiveXmlSyntax {
    private val version = Regex("""<\?xml[ \t\r\n]+version[ \t\r\n]*=[ \t\r\n]*(['"])1\.0\1""")
    private val encoding = Regex("""[ \t\r\n]+encoding[ \t\r\n]*=[ \t\r\n]*(['"])[Uu][Tt][Ff]-8\1""")
    private val standalone = Regex("""[ \t\r\n]+standalone[ \t\r\n]*=[ \t\r\n]*(['"])(?:yes|no)\1""")
    private val declarationClose = Regex("""[ \t\r\n]*\?>""")

    private fun declarationEnd(text: String): Int {
        val first = version.matchAt(text, 0) ?: reject("xml-declaration-format")
        var end = first.range.last + 1
        encoding.matchAt(text, end)?.let { end = it.range.last + 1 }
        standalone.matchAt(text, end)?.let { end = it.range.last + 1 }
        val close = declarationClose.matchAt(text, end) ?: reject("xml-declaration-format")
        return close.range.last + 1
    }
    private val htmlDoctype = Regex("""<!DOCTYPE[ \t\r\n]+html[ \t\r\n]*>""")
    private fun reject(reason: String): Nothing = throw EpubBoundary.Rejected(reason)
    private fun space(c: Char) = c == ' ' || c == '\t' || c == '\r' || c == '\n'

    fun prepare(raw: String, xhtml: Boolean, checkpoint: () -> Unit): String {
        if ('\u0000' in raw) reject("xml-null")
        return Scanner(raw.removePrefix("\uFEFF"), xhtml, checkpoint).scan()
    }

    private class Scanner(private val text: String, private val xhtml: Boolean, private val checkpoint: () -> Unit) {
        private var at = 0
        private var doctypeStart = -1
        private var doctypeEnd = -1
        private var prolog = true

        fun scan(): String {
            if (text.startsWith("<?xml") && text.getOrNull("<?xml".length)?.let(::space) == true) {
                at = declarationEnd(text)
            }
            while (at < text.length) {
                checkpoint()
                when {
                    text.startsWith("<!--", at) -> comment()
                    text.startsWith("<![CDATA[", at) -> cdata()
                    text.startsWith("<!DOCTYPE", at) -> doctype()
                    text.startsWith("<!", at) -> reject("xml-markup-declaration")
                    text.startsWith("<?", at) -> reject("xml-processing-instruction")
                    else -> characterRun()
                }
            }
            return if (doctypeStart < 0) text else text.substring(0, doctypeStart) + "\n" + text.substring(doctypeEnd)
        }

        private fun comment() {
            val start = at + "<!--".length
            val end = text.indexOf("-->", start)
            if (end < 0 || text.indexOf("--", start) != end) reject("xml-comment")
            at = end + "-->".length
        }

        private fun cdata() {
            if (prolog) reject("xml-cdata-placement")
            val end = text.indexOf("]]>", at + "<![CDATA[".length)
            if (end < 0) reject("xml-cdata")
            at = end + "]]>".length
        }

        private fun doctype() {
            if (!xhtml || !prolog || doctypeStart >= 0) reject("xml-doctype-placement")
            val match = htmlDoctype.matchAt(text, at) ?: reject("xml-doctype-policy")
            doctypeStart = at
            doctypeEnd = match.range.last + 1
            at = doctypeEnd
        }

        private fun characterRun() {
            if (!space(text[at])) prolog = false
            val start = at++
            while (at < text.length && text[at] != '<') {
                if (prolog && !space(text[at])) prolog = false
                at++
            }
            check(at > start)
        }
    }
}
