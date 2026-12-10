package org.vaachak.study.core

import org.junit.Test

class Q01AdmissionRegressionTest {
    @Test fun nodeLookupRejectsMissingAndDuplicateChildren() {
        val target = Node(OPF, "item", mutableMapOf())
        val root = Node(OPF, "manifest", mutableMapOf())
        root.content.add(" ")
        root.content.add(Node(OPF, "other", mutableMapOf()))
        root.content.add(target)
        check(root.one("item") === target)
        reject("structure") { root.one("missing") }
        root.content.add(Node(OPF, "item", mutableMapOf()))
        reject("structure") { root.one("item") }
    }

    @Test fun manifestRejectsMalformedIdsAndNonPassiveResources() {
        val invalid = listOf(
            item(id = "bad id"), item(id = "vaachak-inline-0"),
            item().apply { content.add("unexpected") }, item(href = "../chapter.xhtml"),
            item(type = "application/javascript"), item(type = "text/css", property = "nav"),
        )
        for (entry in invalid) reject("manifest-policy") { manifest(entry) }
        reject("manifest-policy") { manifest(item(), item(id = "another")) }
        check(manifest(item()).getValue("chapter") == Item("chapter.xhtml", XHTML_TYPE, false))
    }

    @Test fun spineRejectsNavigationAndStylesheetAsContent() {
        val entries = manifest(item(), item("nav", "nav.xhtml", property = "nav"),
            item("style", "book.css", "text/css"))
        check(verifySpine(spine("chapter"), entries, "3.0") == listOf("chapter.xhtml"))
        reject("spine") { verifySpine(spine("nav"), entries, "3.0") }
        reject("spine") { verifySpine(spine("style"), entries, "3.0") }
        reject("spine") { verifySpine(spine("missing"), entries, "3.0") }
    }

    @Test fun metadataPolicyRejectsUnknownElementsAndProperties() {
        metadata(meta("dcterms:modified", "2026-01-01T00:00:00Z"))
        reject("metadata-policy") { metadata(meta("dcterms:modified", "invalid")) }
        reject("metadata-policy") { metadata(meta("unknown", "value")) }
        reject("metadata-policy") { metadata(Node(DC, "unknown", mutableMapOf())) }
    }

    @Test fun metadataRefinementRequiresExactLocalIdentifierAndScheme() {
        metadata(refinement("#author"))
        for (ref in listOf("author", "#bad id", "#missing", "#book-id")) {
            reject("metadata-refines") { metadata(refinement(ref)) }
        }
        reject("metadata-refines") { metadata(refinement("#author", "invalid")) }
    }

    @Test fun routerSeparatesChapterAndSubresourceRequests() {
        val chapter = PassiveResourceRouter.Resource(XHTML_TYPE, byteArrayOf(1))
        val style = PassiveResourceRouter.Resource("text/css", byteArrayOf(2))
        val router = PassiveResourceRouter(mapOf("chapter.xhtml" to chapter, "book.css" to style))
        val url = router.chapterUrl("chapter.xhtml")
        val cssUrl = url.substringBeforeLast('/') + "/book.css"
        check(router.resolve("GET", url, true) === chapter)
        check(router.resolve("GET", cssUrl, false) === style)
        check(router.resolve("GET", url, false) == null)
        check(router.resolve("GET", cssUrl, true) == null)
        check(router.resolve("GET", url.substringBeforeLast('/') + "/missing.xhtml", true) == null)
        check(runCatching { router.chapterUrl("book.css") }.exceptionOrNull() is IllegalArgumentException)
        check(runCatching { router.chapterUrl("missing.xhtml") }.exceptionOrNull() is IllegalArgumentException)
    }
}

private const val XHTML_TYPE = "application/xhtml+xml"

private fun reject(reason: String, block: () -> Unit) {
    val failure = runCatching(block).exceptionOrNull()
    check(failure is Rejected && failure.reason == reason) { "Expected $reason, got $failure" }
}

private fun item(id: String = "chapter", href: String = "chapter.xhtml", type: String = XHTML_TYPE,
                 property: String? = null): Node = Node(OPF, "item",
    mutableMapOf("id" to id, "href" to href, "media-type" to type).apply {
        property?.let { put("properties", it) }
    })

private fun manifest(vararg entries: Node): Map<String, Item> =
    verifyManifest(Node(OPF, "manifest", mutableMapOf()).apply { content.addAll(entries) }, "3.0", "", "book.opf")

private fun spine(id: String) = Node(OPF, "spine", mutableMapOf()).apply {
    content.add(Node(OPF, "itemref", mutableMapOf("idref" to id)))
}

private fun meta(property: String, value: String) = Node(OPF, "meta", mutableMapOf("property" to property)).apply {
    content.add(value)
}

private fun refinement(ref: String, scheme: String = "marc:relators") = meta("role", "aut").apply {
    attrs["refines"] = ref
    attrs["scheme"] = scheme
}

private fun metadata(extra: Node) {
    val root = Node(OPF, "metadata", mutableMapOf()).apply {
        content.add(Node(DC, "title", mutableMapOf()).apply { content.add("Synthetic title") })
        content.add(Node(DC, "identifier", mutableMapOf("id" to "book-id")).apply { content.add("synthetic") })
        content.add(Node(DC, "creator", mutableMapOf("id" to "author")).apply { content.add("Synthetic author") })
        content.add(extra)
    }
    verifyMetadata(root, Node(OPF, "package", mutableMapOf("unique-identifier" to "book-id")))
}
