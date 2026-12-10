package org.vaachak.study.core

private const val XHTML_MIME = "application/xhtml+xml"
private const val MANIFEST_POLICY = "manifest-policy"


internal fun verifyManifest(manifest: Node, version: String, folder: String, opfPath: String): Map<String, Item> {
    attributes(manifest)
    need(manifest.text().isBlank(), "manifest")
    val items = linkedMapOf<String, Item>()
    val hrefs = mutableSetOf<String>()
    for (n in manifest.children) {
        leaf(n, OPF, "item")
        attributes(n, "id", "href", "media-type", "properties")
        val id = n.attr("id")
        val href = n.attr("href")
        val type = n.attr("media-type")
        val nav = n.attrs["properties"] == "nav"
        need(n.text().isBlank() && identifier.matches(id) && !id.startsWith("vaachak-inline-"), MANIFEST_POLICY)
        need(path(href) && hrefs.add(href) && type in types, MANIFEST_POLICY)
        need(validProperty(n.attrs["properties"], type, version), MANIFEST_POLICY)
        need(href.endsWith(extension(type, href)) && folder + href != opfPath, "manifest-item")
        need(items.put(id, Item(href, type, nav)) == null, "manifest-item")
    }
    need(manifest.children.count { it.attrs["properties"] == "cover-image" } <= 1, "cover-count")
    return items
}

private fun extension(type: String, href: String) = when (type) {
    XHTML_MIME -> ".xhtml"
    "text/css" -> ".css"
    "image/png" -> ".png"
    "image/jpeg" -> if (href.endsWith(".jpeg")) ".jpeg" else ".jpg"
    else -> ".ncx"
}

private fun validProperty(property: String?, type: String, version: String): Boolean = when {
    property == null -> true
    version != "3.0" -> false
    property in setOf("nav", "svg") -> type == XHTML_MIME
    property == "cover-image" -> type in setOf("image/png", "image/jpeg")
    else -> false
}

internal fun verifySpine(spineNode: Node, items: Map<String, Item>, version: String): List<String> {
    attributes(spineNode, "toc")
    need(spineNode.text().isBlank(), "spine")
    val spine = spineNode.children.map { n ->
        leaf(n, OPF, "itemref")
        attributes(n, "idref")
        need(n.text().isBlank(), "spine")
        val item = items[n.attr("idref")] ?: throw Rejected("spine")
        need(item.type == XHTML_MIME && !item.nav, "spine")
        item.href
    }
    need(spine.isNotEmpty() && spine.toSet().size == spine.size && spine.size <= MAX_SPINE_ITEMS, "spine")
    verifyNavigation(spineNode, items, version)
    need(items.values.filter { it.type == XHTML_MIME && !it.nav }.map { it.href }.toSet() ==
        spine.toSet(), "non-spine-xhtml")
    return spine
}

private fun verifyNavigation(spineNode: Node, items: Map<String, Item>, version: String) {
    val navs = items.values.filter { it.nav }
    val ncxs = items.values.filter { it.type == "application/x-dtbncx+xml" }
    val valid = if (version == "2.0") {
        navs.isEmpty() && ncxs.size == 1 && items[spineNode.attr("toc")] == ncxs.single()
    } else {
        navs.size == 1 && ncxs.size <= 1 &&
            ("toc" !in spineNode.attrs || ncxs.size == 1 && items[spineNode.attr("toc")] == ncxs.single())
    }
    need(valid, "navigation")
}
