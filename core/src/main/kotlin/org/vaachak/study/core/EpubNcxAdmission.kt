package org.vaachak.study.core

private const val NCX_PAGES = "ncx-pages"


internal class EpubNcxAdmission(private val content: ContentAdmission, private val here: String) {
    fun verify(root: Node) {
        if (root.children.any { it.name == "pageList" }) {
            structure(root, NCX, "ncx", "head", "docTitle", "navMap", "pageList")
        } else structure(root, NCX, "ncx", "head", "docTitle", "navMap")
        attributes(root, "version", "xml:lang")
        need(root.attr("version") == "2005-1", "ncx")
        verifyHead(root.one("head"))
        label(root.one("docTitle"), "docTitle")
        val map = root.one("navMap")
        attributes(map)
        need(map.text().isBlank() && map.children.isNotEmpty(), "ncx")
        for (n in map.children) point(n)
        root.children.singleOrNull { it.name == "pageList" }?.let(::pages)
    }

    private fun verifyHead(head: Node) {
        attributes(head)
        need(head.text().isBlank(), "ncx")
        for (n in head.children) {
            leaf(n, NCX, "meta")
            attributes(n, "name", "content")
            need(n.text().isBlank() && n.attr("name") in setOf("dtb:uid", "dtb:depth", "dtb:totalPageCount",
                "dtb:maxPageNumber", "dtb:generator"), "ncx")
        }
    }

    private fun label(n: Node, name: String) {
        structure(n, NCX, name, "text")
        attributes(n)
        val t = n.one("text")
        leaf(t, NCX, "text")
        attributes(t)
        need(t.text().isNotBlank(), "ncx")
    }

    private fun link(c: Node, reason: String) {
        leaf(c, NCX, "content")
        attributes(c, "src")
        need(c.text().isBlank(), reason)
        content.target(c.attr("src"), here)
    }

    private fun point(n: Node) {
        need(n.ns == NCX && n.name == "navPoint" && n.text().isBlank() && n.children.size >= 2, "ncx")
        need(n.children[0].name == "navLabel" && n.children[1].name == "content", "ncx")
        attributes(n, "id", "playOrder")
        need(identifier.matches(n.attr("id")) && n.attrs["playOrder"]?.all { it.isDigit() } != false, "ncx")
        label(n.children[0], "navLabel")
        link(n.children[1], "ncx")
        for (child in n.children.drop(2)) point(child)
    }

    private fun pages(pages: Node) {
        attributes(pages, "id", "class")
        need(pages.text().isBlank(), NCX_PAGES)
        val children = pages.children
        val targets = if (children.firstOrNull()?.name == "navLabel") {
            label(children.first(), "navLabel")
            children.drop(1)
        } else children
        need(targets.isNotEmpty(), NCX_PAGES)
        for (page in targets) {
            structure(page, NCX, "pageTarget", "navLabel", "content")
            attributes(page, "id", "value", "type", "playOrder")
            need(identifier.matches(page.attr("id")) && page.attr("type") in setOf("normal", "front", "special"),
                NCX_PAGES)
            need(page.attr("value").all { it.isDigit() } && page.attr("playOrder").all { it.isDigit() }, NCX_PAGES)
            label(page.one("navLabel"), "navLabel")
            link(page.one("content"), NCX_PAGES)
        }
    }
}
