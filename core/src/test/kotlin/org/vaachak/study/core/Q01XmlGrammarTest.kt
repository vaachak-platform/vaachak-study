package org.vaachak.study.core

import org.junit.Test

/** Regression oracle for the pre-Q01 lexical grammar, independent of SAX's implementation. */
class Q01XmlGrammarTest {
    private val original = Regex(
        """<\?xml[ \t\r\n]+version[ \t\r\n]*=[ \t\r\n]*(['"])1\.0\1""" +
            """(?:[ \t\r\n]+encoding[ \t\r\n]*=[ \t\r\n]*(['"])[Uu][Tt][Ff]-8\2)?""" +
            """(?:[ \t\r\n]+standalone[ \t\r\n]*=[ \t\r\n]*(['"])(?:yes|no)\3)?[ \t\r\n]*\?>""",
    )

    @Test fun declarationGrammarMatchesOriginal() {
        val versions = listOf(" version='1.0'", "\tversion \r=\n\"1.0\"", "version='1.0'",
            " version='1.1'", " version='1.0\"", " VERSION='1.0'", "\u000Bversion='1.0'")
        val encodings = listOf("", " encoding='UTF-8'", "\nencoding = \"uTf-8\"", " encoding='UTF-16'",
            " encoding='UTF-8\"", "encoding='UTF-8'", " encoding='utf8'", " Encoding='UTF-8'")
        val standalones = listOf("", " standalone='yes'", "\tstandalone=\"no\"", " standalone='YES'",
            " standalone='no\"", "standalone='no'", " standalone='maybe'")
        for (version in versions) for (encoding in encodings) {
            compareSuffixes("<?xml$version$encoding", standalones)
        }
    }

    private fun compareSuffixes(prefix: String, standalones: List<String>) {
        for (standalone in standalones) for (end in listOf("?>", " \t\r\n?>", "? >", " ?>?>", "\u000B?>")) {
            compare("$prefix$standalone$end")
        }
    }

    private fun compare(prolog: String) {
        val source = "$prolog<root/>"
        val expected = original.matchAt(source, 0) != null
        val result = runCatching { PassiveXmlSyntax.prepare(source, false) {} }
        check(result.isSuccess == expected) { "Declaration grammar differs for $prolog" }
        if (expected) check(result.getOrThrow() == source)
    }

    @Test fun declarationOrderAndDuplicateFieldsRejected() {
        val fields = listOf(" standalone='yes' encoding='UTF-8'", " encoding='UTF-8' encoding='UTF-8'",
            " standalone='no' standalone='yes'", " version='1.0'", " unknown='value'")
        for (field in fields) compare("<?xml version='1.0'$field?>")
    }

    @Test fun passiveMarkupAndRejectionReasonsPreserved() {
        val xml = "<?xml version='1.0' standalone='yes'?><!-- <?test?> --><html><![CDATA[<!DOCTYPE x>]]></html>"
        check(PassiveXmlSyntax.prepare("\uFEFF$xml", true) {} == xml)
        check(PassiveXmlSyntax.prepare("<!DOCTYPE html><html/>", true) {} == "\n<html/>")
        val rejected = listOf("<!DOCTYPE html><root/>" to "xml-doctype-placement",
            "<?xml version='1.1'?><root/>" to "xml-declaration-format",
            "<?test?><root/>" to "xml-processing-instruction", "<root/>\u0000" to "xml-null",
            "<![CDATA[x]]><root/>" to "xml-cdata-placement")
        for ((input, reason) in rejected) {
            val error = runCatching { PassiveXmlSyntax.prepare(input, false) {} }.exceptionOrNull()
            check(error is EpubBoundary.Rejected && error.reason == reason)
        }
    }

    @Test fun canonicalNamespacesAndEscapingPreserved() {
        val root = Node(OPF, "package", linkedMapOf("id" to "a&b"))
        val title = Node(DC, "title", linkedMapOf()).apply { content.add("<text>") }
        val foreign = Node(XHTML, "html", linkedMapOf()).apply {
            content.add(Node(XHTML, "br", linkedMapOf()))
        }
        root.content.add(title)
        root.content.add(foreign)
        val expected = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
            "<package xmlns=\"$OPF\" xmlns:dc=\"$DC\" xmlns:epub=\"$EPUB\" xmlns:xlink=\"$XLINK\" id=\"a&amp;b\">" +
            "<dc:title>&lt;text&gt;</dc:title><html xmlns=\"$XHTML\"><br /></html></package>"
        check(canonical(root).decodeToString() == expected)
    }
}
