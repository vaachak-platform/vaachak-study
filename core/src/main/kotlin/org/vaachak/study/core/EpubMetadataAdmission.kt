package org.vaachak.study.core

private const val REFINES = "metadata-refines"
private const val METADATA_POLICY = "metadata-policy"


internal fun verifyMetadata(metadata: Node, opf: Node) {
    attributes(metadata)
    need(metadata.text().isBlank(), "metadata")
    for (n in metadata.children) {
        need(n.children.isEmpty() && n.text().length <= MAX_XML_VALUE_LENGTH, "metadata")
        when {
            n.ns == DC && n.name in dcFields -> attributes(n, "id", "xml:lang")
            n.ns == OPF && n.name == "meta" -> verifyMeta(n, metadata)
            else -> throw Rejected(METADATA_POLICY)
        }
    }
    need(metadata.children.count { it.ns == DC && it.name == "title" } == 1, "metadata")
    need(metadata.children.count {
        it.ns == DC && it.name == "identifier" && it.attrs["id"] == opf.attr("unique-identifier")
    } == 1, "metadata")
}

private val dcFields = setOf("identifier", "title", "creator", "language", "publisher", "subject",
    "description", "rights", "date", "source", "contributor", "format", "type", "relation", "coverage")

private fun verifyMeta(n: Node, metadata: Node) {
    when (n.attrs["property"]) {
        "dcterms:modified" -> {
            attributes(n, "property")
            need(Regex("[0-9TZ:.-]{1,40}").matches(n.text()), METADATA_POLICY)
        }
        "file-as", "role" -> verifyRefinement(n, metadata)
        "schema:accessMode", "schema:accessibilityFeature", "schema:accessibilityHazard",
        "schema:accessModeSufficient", "schema:accessibilitySummary" -> attributes(n, "property")
        null -> {
            attributes(n, "name", "content")
            need(n.attr("name") == "cover" && identifier.matches(n.attr("content")) && n.text().isBlank(),
                "metadata-cover")
        }
        else -> throw Rejected(METADATA_POLICY)
    }
}

private fun verifyRefinement(n: Node, metadata: Node) {
    attributes(n, "property", "refines", "scheme")
    val ref = n.attr("refines").removePrefix("#")
    need(n.attr("refines") == "#$ref" && identifier.matches(ref), REFINES)
    need(metadata.children.count {
        it.ns == DC && it.attrs["id"] == ref && it.name in setOf("creator", "contributor")
    } == 1, REFINES)
    val validScheme = if (n.attr("property") == "role") {
        n.attrs["scheme"] == "marc:relators" && Regex("[a-z]{3}").matches(n.text())
    } else "scheme" !in n.attrs
    need(validScheme, REFINES)
}
