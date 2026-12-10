package org.vaachak.study.core

private const val MEDIA_TYPE = "media-type"


internal class EpubPackageAdmission(
    private val entries: LinkedHashMap<String, ByteArray>, private val checkpoint: () -> Unit,
) {
    private val containerPath = "META-INF/container.xml"

    fun verify(): List<String> {
        val container = xml(containerPath)
        val opfPath = packagePath(container)
        val folder = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val opf = xml(opfPath)
        structure(opf, OPF, "package", "metadata", "manifest", "spine")
        attributes(opf, "version", "unique-identifier", "xml:lang", "dir")
        need(opf.attrs["dir"] in listOf(null, "ltr", "rtl", "auto"), "direction")
        val version = opf.attr("version")
        need(version in setOf("2.0", "3.0"), "epub-version")
        val metadata = opf.one("metadata")
        verifyMetadata(metadata, opf)
        val manifest = opf.one("manifest")
        val items = verifyManifest(manifest, version, folder, opfPath)
        need(entries.keys == setOf("mimetype", containerPath, opfPath) + items.values.map { folder + it.href },
            "unlisted-resource")
        for (cover in metadata.children.filter { it.attrs["name"] == "cover" }) {
            need(items[cover.attr("content")]?.type in setOf("image/png", "image/jpeg"), "metadata-cover")
        }
        val spine = verifySpine(opf.one("spine"), items, version)
        val content = ContentAdmission(items.values.associateBy { it.href }, spine)
        verifyResources(folder, items.values, content)
        content.finish()
        appendStyles(folder, manifest, content.generated)
        entries[containerPath] = canonical(container)
        entries[opfPath] = canonical(opf)
        need(entries.values.sumOf { it.size.toLong() } <= MAX_EXPANDED, "canonical-total")
        return spine.map { folder + it }
    }

    private fun packagePath(container: Node): String {
        structure(container, CONTAINER, "container", "rootfiles")
        attributes(container, "version")
        need(container.attr("version") == "1.0", "container-version")
        val roots = container.one("rootfiles")
        structure(roots, CONTAINER, "rootfiles", "rootfile")
        attributes(roots)
        val root = roots.one("rootfile")
        leaf(root, CONTAINER, "rootfile")
        attributes(root, "full-path", MEDIA_TYPE)
        val opfPath = root.attr("full-path")
        need(root.text().isBlank() && root.attr(MEDIA_TYPE) == "application/oebps-package+xml", "package-path")
        need(path(opfPath) && opfPath.endsWith(".opf"), "package-path")
        return opfPath
    }

    private fun xml(path: String): Node {
        val role = when {
            path.endsWith(".xhtml") -> "xhtml"
            path.endsWith(".ncx") -> "ncx"
            path.endsWith(".opf") -> "opf"
            else -> "container"
        }
        return withXmlRole(role) {
            parse(entries[path] ?: throw Rejected("missing-resource"), role == "xhtml", checkpoint)
        }
    }

    private fun verifyResources(folder: String, items: Collection<Item>, content: ContentAdmission) {
        var pixels = 0L
        for (item in items) {
            checkpoint()
            val name = folder + item.href
            val bytes = entries.getValue(name)
            when (item.type) {
                "application/xhtml+xml" -> {
                    val n = xml(name)
                    withXmlRole("xhtml") { EpubHtmlAdmission(content, item).verify(n) }
                    entries[name] = canonical(n)
                }
                "application/x-dtbncx+xml" -> {
                    val n = xml(name)
                    withXmlRole("ncx") { EpubNcxAdmission(content, item.href).verify(n) }
                    entries[name] = canonical(n)
                }
                "text/css" -> entries[name] = css(bytes)
                "image/png" -> pixels += png(bytes, checkpoint)
                "image/jpeg" -> pixels += BoundedJpeg.pixels(bytes, checkpoint)
            }
            need(pixels <= MAX_TOTAL_IMAGE_PIXELS, "image-total")
        }
    }

    private fun appendStyles(folder: String, manifest: Node, generated: Map<String, ByteArray>) {
        for ((href, data) in generated) {
            need(folder + href !in entries, "generated-style-collision")
            entries[folder + href] = data
            manifest.content.add(Node(OPF, "item", linkedMapOf("id" to "vaachak-inline-${generated.keys.indexOf(href)}",
                "href" to href, MEDIA_TYPE to "text/css")))
        }
        need(entries.size <= MAX_ENTRIES, "entry-count")
    }
}

private fun <T> withXmlRole(role: String, block: () -> T): T = runCatching(block).getOrElse { failure ->
    throw when (failure) {
        is Rejected -> Rejected("$role-${failure.reason}", failure)
        is org.xml.sax.SAXException -> Rejected("$role-invalid-xml", failure)
        is java.nio.charset.CharacterCodingException -> Rejected("$role-invalid-utf8", failure)
        else -> failure
    }
}

internal class ContentAdmission(val resources: Map<String, Item>, private val spine: List<String>) {
    val generated = linkedMapOf<String, ByteArray>()
    val ids = mutableMapOf<String, MutableSet<String>>()
    private val references = mutableListOf<Pair<String, String>>()

    fun target(value: String, here: String) {
        val parts = value.split('#')
        need(parts.size <= 2, "link-target")
        val href = if (parts.first().isEmpty()) here else EpubLocalPath.resolve(here, parts.first())
        val fragment = parts.getOrElse(1) { "" }
        need(href in spine && (parts.size == 1 || identifier.matches(fragment)), "link-target")
        references.add(href to fragment)
    }
    fun finish() {
        for ((target, fragment) in references) need(fragment.isEmpty() || ids[target]?.contains(fragment) == true,
            "fragment")
    }
}
