package org.vaachak.study.core

import java.io.DataInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

private const val HEAD_END = "</head>"

private const val DISPLAY_NAME = "__vaachak_display.css"

/** Only admitted publication resources are loaded into the page router. */
internal fun passiveRouter(
    prepared: EpubBoundary.Prepared, appearance: HybridAppearance? = null,
): PassiveResourceRouter {
    val resources = linkedMapOf<String, PassiveResourceRouter.Resource>()
    val stylePaths = prepared.spine.map { displayPath(it) }.toSet()
    var total = 0L
    ZipFile(prepared.file).use { zip ->
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val mime = resourceMime(entry.name, prepared.spine) ?: continue
            require(appearance == null || entry.name !in stylePaths) { "Reserved display resource" }
            val bytes = resourceBytes(zip, entry)
            val served = if (appearance != null && mime == "application/xhtml+xml") displayMarkup(bytes) else bytes
            total += served.size
            require(total <= MAX_EXPANDED.toLong())
            check(resources.put(entry.name, PassiveResourceRouter.Resource(mime, served)) == null)
        }
    }
    if (appearance != null) for (path in stylePaths) {
        check(resources.put(path, PassiveResourceRouter.Resource("text/css", appearance.css())) == null)
    }
    val router = PassiveResourceRouter(resources)
    prepared.spine.forEach { router.chapterUrl(it) }
    return router
}

private fun displayPath(path: String): String {
    val folder = path.substringBeforeLast('/', "")
    return if (folder.isEmpty()) DISPLAY_NAME else "$folder/$DISPLAY_NAME"
}

private fun resourceMime(name: String, spine: List<String>): String? = when {
    name in spine -> "application/xhtml+xml"
    name.endsWith(".css") -> "text/css"
    name.endsWith(".png") -> "image/png"
    name.endsWith(".jpg") || name.endsWith(".jpeg") -> "image/jpeg"
    else -> null
}

private fun resourceBytes(zip: ZipFile, entry: ZipEntry): ByteArray {
    require(entry.size in 1..MAX_ENTRY.toLong())
    val bytes = ByteArray(entry.size.toInt())
    DataInputStream(zip.getInputStream(entry)).use { input ->
        input.readFully(bytes)
        require(input.read() == -1)
    }
    return bytes
}

private fun displayMarkup(bytes: ByteArray): ByteArray {
    val markup = bytes.toString(Charsets.UTF_8)
    require(markup.indexOf(HEAD_END) >= 0 && markup.indexOf(HEAD_END) == markup.lastIndexOf(HEAD_END))
    return markup.replace(HEAD_END, "<link rel=\"stylesheet\" href=\"$DISPLAY_NAME\" /></head>")
        .toByteArray(Charsets.UTF_8)
}
