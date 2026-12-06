package org.vaachak.study.core

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Xml
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.zip.CRC32
import org.xmlpull.v1.XmlPullParserException
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import org.xmlpull.v1.XmlPullParser

internal data class DocumentMetadata(val format: String, val title: String?, val author: String?)

internal object DocumentValidation {
    private const val MAX_ENTRIES = 10_000
    private const val MAX_XML = 1024L * 1024
    private const val MAX_HEADER = 1024
    private const val EPUB_MIME = "application/epub+zip"

    fun inspect(file: File): DocumentMetadata = try {
        inspectFormat(file)
    } catch (failure: ImportFailure) {
        throw failure
    } catch (_: IOException) {
        throw ImportFailure("The selected document is invalid or unreadable.")
    } catch (_: XmlPullParserException) {
        throw ImportFailure("The EPUB metadata is invalid.")
    }

    private fun inspectFormat(file: File): DocumentMetadata {
        val header = file.inputStream().use { readBounded(it, MAX_HEADER) }
        return when {
            header.decodeToString().startsWith("%PDF-") -> pdf(file)
            isZip(header) -> epub(file)
            else -> throw ImportFailure("Choose a valid PDF or EPUB file.")
        }
    }

    private fun pdf(file: File): DocumentMetadata {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = openRenderer(descriptor)
        renderer.use { ensureImport(it.pageCount > 0, "The PDF has no pages.") }
        return DocumentMetadata("PDF", null, null)
    }

    private fun openRenderer(descriptor: ParcelFileDescriptor): PdfRenderer {
        var transferred = false
        try {
            return PdfRenderer(descriptor).also { transferred = true }
        } catch (_: SecurityException) {
            throw ImportFailure("Password-protected PDF import is not available yet.")
        } finally {
            // PdfRenderer owns the descriptor only after successful construction.
            if (!transferred) descriptor.close()
        }
    }

    private fun epub(file: File): DocumentMetadata = ZipFile(file).use { zip ->
        validateEntries(zip)
        val mime = zip.getEntry("mimetype") ?: throw ImportFailure("Missing EPUB mimetype.")
        if (mime.method != ZipEntry.STORED || mime.size != EPUB_MIME.length.toLong() ||
            zip.getInputStream(mime).use { readBounded(it, EPUB_MIME.length + 1).decodeToString() } != EPUB_MIME) {
            throw ImportFailure("Invalid EPUB mimetype.")
        }
        val container = parseXml(zip, "META-INF/container.xml", "container", CONTAINER_NS)
        val packagePath = container.path ?: throw ImportFailure("Missing EPUB package path.")
        ensureImport(safeEntry(packagePath), "Unsafe EPUB package path.")
        val metadata = parseXml(zip, packagePath, "package", OPF_NS)
        validateSpine(zip, packagePath, metadata)
        DocumentMetadata("EPUB", metadata.title, metadata.author)
    }

    private fun validateSpine(zip: ZipFile, packagePath: String, metadata: EpubXml) {
        ensureImport(metadata.spine.isNotEmpty(), "Incomplete EPUB reading order.")
        val base = packagePath.substringBeforeLast('/', "")
        for (id in metadata.spine) {
            val href = metadata.manifest[id] ?: throw ImportFailure("Missing EPUB reading item.")
            val path = readingPath(href)
            val entryName = if (base.isEmpty()) path else "$base/$path"
            ensureImport(zip.getEntry(entryName)?.isDirectory == false, "Missing EPUB reading item.")
        }
    }

    private fun readingPath(href: String): String {
        val uri = try { URI(href) } catch (_: java.net.URISyntaxException) {
            throw ImportFailure("Invalid EPUB reading item path.")
        }
        val path = uri.path ?: throw ImportFailure("Invalid EPUB reading item path.")
        ensureImport(!uri.isAbsolute && uri.authority == null && safeEntry(path), "Unsafe EPUB reading item path.")
        return path
    }

    private fun validateEntries(zip: ZipFile) {
        ensureImport(zip.size() in 1..MAX_ENTRIES, "EPUB archive entry limit exceeded.")
        val names = mutableSetOf<String>()
        var total = 0L
        val entries = zip.entries()
        ensureImport(entries.hasMoreElements() && entries.nextElement().name == "mimetype",
            "EPUB mimetype must be first.")
        val all = zip.entries()
        while (all.hasMoreElements()) {
            val entry = all.nextElement()
            ensureImport(safeEntry(entry.name) && names.add(entry.name) && entry.size in 0..LibraryRules.MAX_BYTES,
                "Unsafe EPUB archive entry.")
            total += entry.size
            ensureImport(total <= LibraryRules.MAX_BYTES, "EPUB expanded size limit exceeded.")
        }
    }

    private fun parseXml(zip: ZipFile, path: String, root: String, namespace: String): EpubXml {
        val entry = zip.getEntry(path) ?: throw ImportFailure("Missing EPUB structure.")
        ensureImport(entry.size in 1..MAX_XML, "EPUB metadata size limit exceeded.")
        val data = zip.getInputStream(entry).use { readBounded(it, (MAX_XML + 1).toInt()) }
        ensureImport(data.size.toLong() == entry.size && CRC32().apply { update(data) }.value == entry.crc,
            "Invalid EPUB metadata checksum.")
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            setInput(data.inputStream(), null)
        }
        return readXml(parser, root, namespace)
    }

    private fun readXml(parser: XmlPullParser, root: String, namespace: String): EpubXml {
        val data = EpubXml()
        val capture = MetadataCapture(data)
        var validRoot = false
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.DOCDECL -> throw ImportFailure("EPUB metadata DTD is not supported.")
                XmlPullParser.START_TAG -> {
                    if (parser.depth == 1) validRoot = parser.name == root && parser.namespace == namespace
                    ensureImport(parser.depth <= MAX_DEPTH, "EPUB metadata nesting limit exceeded.")
                    data.tag(parser)
                    capture.start(parser)
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> capture.append(parser.text)
                XmlPullParser.END_TAG -> capture.end(parser)
            }
            parser.nextToken()
        }
        ensureImport(validRoot, "Invalid EPUB XML root.")
        return data
    }

    private class MetadataCapture(private val data: EpubXml) {
        private var field: String? = null
        private val text = StringBuilder()

        fun start(parser: XmlPullParser) {
            if (parser.namespace == DC_NS && parser.name in listOf("title", "creator")) {
                field = parser.name
                text.clear()
            }
        }

        fun append(value: String?) {
            if (field != null && text.length < LibraryRules.MAX_NAME) {
                text.append(value.orEmpty().take(LibraryRules.MAX_NAME - text.length))
            }
        }

        fun end(parser: XmlPullParser) {
            if (field == parser.name && parser.namespace == DC_NS) {
                data.metadata(field, LibraryRules.clean(text.toString()))
                field = null
            }
        }
    }

    private class EpubXml {
        var path: String? = null
        var title: String? = null
        var author: String? = null
        val manifest = mutableMapOf<String, String>()
        val spine = mutableListOf<String>()

        fun tag(parser: XmlPullParser) {
            if (parser.namespace == CONTAINER_NS && parser.name == "rootfile" && path == null) {
                path = parser.getAttributeValue(null, "full-path")
            }
            if (parser.namespace == OPF_NS && parser.depth == ITEM_DEPTH) {
                when (parser.name) {
                    "item" -> addItem(parser)
                    "itemref" -> spine.add(parser.getAttributeValue(null, "idref")
                        ?: throw ImportFailure("Missing EPUB reading item ID."))
                }
            }
        }

        private fun addItem(parser: XmlPullParser) {
            val id = parser.getAttributeValue(null, "id") ?: throw ImportFailure("Missing EPUB item ID.")
            val href = parser.getAttributeValue(null, "href") ?: throw ImportFailure("Missing EPUB item path.")
            ensureImport(manifest.put(id, href) == null, "Duplicate EPUB item ID.")
        }

        fun metadata(field: String?, value: String?) {
            if (field == "title" && title == null) title = value
            if (field == "creator" && author == null) author = value
        }
    }

    private const val ITEM_DEPTH = 3
    private const val MAX_DEPTH = 64
    private const val CONTAINER_NS = "urn:oasis:names:tc:opendocument:xmlns:container"
    private const val OPF_NS = "http://www.idpf.org/2007/opf"
    private const val DC_NS = "http://purl.org/dc/elements/1.1/"
}

private const val ZIP_HEADER_SIZE = 4

private fun isZip(header: ByteArray): Boolean = header.size >= ZIP_HEADER_SIZE &&
    header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()

private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var offset = 0
    while (offset < limit) {
        val count = input.read(buffer, offset, limit - offset)
        if (count == -1) break
        if (count == 0) throw ImportFailure("File returned no data.")
        offset += count
    }
    return buffer.copyOf(offset)
}

private fun safeEntry(name: String): Boolean = name.isNotBlank() && !name.startsWith('/') &&
    '\\' !in name && ':' !in name && name.trimEnd('/').split('/').none { it in listOf("", ".", "..") } &&
    name.none { it.isISOControl() }
