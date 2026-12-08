package org.vaachak.study.core


internal fun verifyHead(head: Node, item: Item, resources: Map<String, Item>) {
    attributes(head)
    need(head.text().isBlank() && head.children.count { it.name == "title" } == 1, "html-head")
    for (n in head.children) {
        leaf(n, XHTML, n.name)
        when (n.name) {
            "title" -> { attributes(n); need(n.text().length <= MAX_XML_VALUE_LENGTH, "title") }
            "link" -> verifyHeadLink(n, head, item, resources)
            "meta" -> verifyHtmlMeta(n)
            else -> throw Rejected("html-head")
        }
    }
}

private fun verifyHeadLink(n: Node, head: Node, item: Item, resources: Map<String, Item>) {
    attributes(n, "rel", "type", "href", "id")
    val resource = resources[EpubLocalPath.resolve(item.href, n.attr("href"))]
    if (n.attr("rel") == "icon") {
        need(n.text().isBlank() && n.attrs["type"] == "image/x-cover", "cover-icon")
        need(resource?.type in setOf("image/png", "image/jpeg") && identifier.matches(n.attr("id")), "cover-icon")
        head.content.remove(n)
    } else {
        need(n.text().isBlank() && n.attr("rel") == "stylesheet", "stylesheet")
        need(n.attrs["type"] in listOf(null, "text/css") && resource?.type == "text/css", "stylesheet")
    }
}

private fun verifyHtmlMeta(n: Node) {
    if ("charset" in n.attrs) {
        attributes(n, "charset")
        need(n.text().isBlank() && n.attr("charset").equals("utf-8", ignoreCase = true), "html-meta")
    } else {
        attributes(n, "name", "content")
        val names = setOf("generator", "dtb:uid", "dtb:depth", "dtb:generator", "dtb:totalPageCount",
            "dtb:maxPageNumber")
        val valid = n.attr("name") in names || n.attr("name") == "viewport" &&
            n.attr("content") == "width=device-width, initial-scale=1"
        need(n.text().isBlank() && valid, "html-meta")
    }
}
