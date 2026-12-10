package org.vaachak.study.core

private const val SVG_COVER = "svg-cover"
private const val EPUB_TYPE = "epub:type"
private const val XML_LANG = "xml:lang"


internal class EpubHtmlAdmission(private val content: ContentAdmission, private val item: Item) {
    private val knownIds = mutableSetOf<String>()
    private var tocLinks = 0
    private val inline = StringBuilder()
    private var inlineCount = 0
    private val common = setOf("id", "class", "title", XML_LANG, "lang", "dir", "style", "role",
        "aria-label", "aria-labelledby", "data-summary")

    fun verify(root: Node) {
        structure(root, XHTML, "html", "head", "body")
        attributes(root, XML_LANG, "lang", "dir")
        need(root.attrs["dir"] in listOf(null, "ltr", "rtl", "auto"), "direction")
        val head = root.one("head")
        verifyHead(head, item, content.resources)
        content.ids[item.href] = knownIds
        val body = root.one("body")
        attributes(body, "id", "class", "title", XML_LANG, "lang", "dir", EPUB_TYPE)
        need(body.attrs[EPUB_TYPE] in listOf(null, "frontmatter"), "body-type")
        verifyIdAndDirection(body)
        for (child in body.children) visit(child)
        if (inline.isNotEmpty()) appendStyle(head)
        if (item.nav) need(body.children.count {
            it.name == "nav" && it.attrs[EPUB_TYPE] == "toc"
        } == 1 && tocLinks > 0, "navigation")
    }

    private fun visit(n: Node) {
        if (n.ns == SVG) {
            verifySvgCover(n, item, content.resources)
        } else {
            need(n.ns == XHTML && n.name in htmlBody, "html-element")
            need(n.attrs["class"]?.contains("vaachak-inline-") != true &&
                n.attrs["id"]?.contains("vaachak-inline-") != true, "reserved-style")
            need(n.attrs["role"] in listOf(null, "figure", "doc-toc"), "html-role")
            verifyElement(n)
            liftStyle(n)
            verifyIdAndDirection(n)
            if (n.name in voids) need(n.children.isEmpty() && n.text().isBlank(), "void-element")
            for (child in n.children) visit(child)
        }
    }

    private fun verifyElement(n: Node) {
        val extra = when (n.name) {
            "a" -> setOf("href", EPUB_TYPE)
            "img" -> setOf("src", "alt")
            "nav" -> setOf(EPUB_TYPE)
            else -> emptySet()
        }
        need(n.attrs.keys.all { it in common || it in extra }, "attribute-policy")
        when (n.name) {
            "a" -> verifyLink(n)
            "img" -> need(content.resources[EpubLocalPath.resolve(item.href, n.attr("src"))]?.type in
                setOf("image/png", "image/jpeg") && "alt" in n.attrs, "image-reference")
            "nav" -> need(item.nav && n.attr(EPUB_TYPE) in setOf("toc", "landmarks", "page-list"), "navigation")
        }
    }

    private fun verifyLink(n: Node) {
        need(n.attrs[EPUB_TYPE] in listOf(null, "normal", "frontmatter"), "link-type")
        val href = n.attrs["href"]
        if (href != null && href.startsWith("https://") && !item.nav) {
            val uri = try { java.net.URI(href) } catch (failure: java.net.URISyntaxException) {
                throw Rejected("external-link", failure)
            }
            need(uri.host != null && uri.rawUserInfo == null && uri.port == -1, "external-link")
            n.attrs.remove("href")
        } else if (href != null) {
            content.target(href, item.href)
            if (item.nav) tocLinks++
        } else need(!item.nav && "id" in n.attrs, "anchor")
    }

    private fun verifyIdAndDirection(n: Node) {
        n.attrs["id"]?.let { need(identifier.matches(it) && knownIds.add(it), "element-id") }
        need(n.attrs["dir"] in listOf(null, "ltr", "rtl", "auto"), "direction")
    }

    private fun liftStyle(n: Node) {
        n.attrs["style"]?.let { style ->
            val declarations = cssDeclarations(style)
            val name = "vaachak-inline-${content.generated.size}-${inlineCount++}"
            n.attrs.remove("style")
            n.attrs["class"] = (n.attrs["class"].orEmpty() + " " + name).trim()
            inline.append(".$name { $declarations }\n")
            need(inline.length <= MAX_CSS_BYTES, "inline-css-limit")
        }
    }

    private fun appendStyle(head: Node) {
        val file = "vaachak-inline-${content.generated.size}.css"
        val folder = item.href.substringBeforeLast('/', "")
        val href = if (folder.isEmpty()) file else "$folder/$file"
        need(href !in content.resources && content.generated.put(href, inline.toString().toByteArray()) == null,
            "generated-style-collision")
        head.content.add(Node(XHTML, "link", linkedMapOf("rel" to "stylesheet", "href" to file)))
    }
}

private fun verifySvgCover(n: Node, item: Item, resources: Map<String, Item>) {
    need(n.name == "svg" && n.children.size == 1 && n.text().isBlank() && !item.nav, SVG_COVER)
    attributes(n, "height", "width", "preserveAspectRatio", "version", "viewBox")
    val image = n.children.single()
    leaf(image, SVG, "image")
    attributes(image, "width", "height", "xlink:href")
    val w = image.attr("width").toIntOrNull() ?: 0
    val h = image.attr("height").toIntOrNull() ?: 0
    need(w in 1..MAX_IMAGE_DIMENSION && h in 1..MAX_IMAGE_DIMENSION && w.toLong() * h <= MAX_IMAGE_PIXELS,
        SVG_COVER)
    need(n.attr("viewBox") == "0 0 $w $h" && n.attr("height") == "100%" && n.attr("width") == "100%", SVG_COVER)
    need(n.attr("version") == "1.1" && n.attr("preserveAspectRatio") == "xMidYMid meet", SVG_COVER)
    need(image.text().isBlank() && resources[EpubLocalPath.resolve(item.href, image.attr("xlink:href"))]?.type in
        setOf("image/png", "image/jpeg"), SVG_COVER)
}
