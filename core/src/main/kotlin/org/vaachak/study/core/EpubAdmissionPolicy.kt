package org.vaachak.study.core


internal const val MAX_ARCHIVE = 16 * 1024 * 1024
internal const val MAX_EXPANDED = 32 * 1024 * 1024
internal const val MAX_ENTRY = 2 * 1024 * 1024
internal const val MAX_XML = 512 * 1024
internal const val MAX_ENTRIES = 256
internal const val MAX_NODES = 20_000
internal const val MAX_DEPTH = 40
internal const val XHTML = "http://www.w3.org/1999/xhtml"
internal const val OPF = "http://www.idpf.org/2007/opf"
internal const val DC = "http://purl.org/dc/elements/1.1/"
internal const val EPUB = "http://www.idpf.org/2007/ops"
internal const val CONTAINER = "urn:oasis:names:tc:opendocument:xmlns:container"
internal const val NCX = "http://www.daisy.org/z3986/2005/ncx/"
internal const val SVG = "http://www.w3.org/2000/svg"
internal const val XLINK = "http://www.w3.org/1999/xlink"
internal const val XML = "http://www.w3.org/XML/1998/namespace"
internal const val MIME = "application/epub+zip"
internal val segment = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,79}")
internal val identifier = Regex("[A-Za-z_][A-Za-z0-9_.-]{0,79}")
internal val digestPattern = Regex("[0-9a-f]{64}")
internal val subject = Regex("[A-Za-z0-9_-]{1,80}")
internal val htmlBody = setOf("p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6", "span", "em",
    "strong", "b", "i", "u", "s", "small", "sub", "sup", "br", "hr", "ul", "ol", "li", "dl", "dt", "dd",
    "blockquote", "pre", "code", "table", "thead", "tbody", "tfoot", "tr", "th", "td", "caption", "img", "a", "nav",
    "figure", "figcaption", "q", "cite", "abbr", "address", "header", "footer", "main", "aside", "ins")
internal val voids = setOf("img", "br", "hr", "link", "meta")
internal val types = setOf("application/xhtml+xml", "text/css", "image/png", "image/jpeg", "application/x-dtbncx+xml")

internal const val MAX_PATH_LENGTH = 240
internal const val MAX_XML_ATTRIBUTES = 16
internal const val MAX_XML_VALUE_LENGTH = 4096
internal const val MAX_SPINE_ITEMS = 128
internal const val MAX_IMAGE_DIMENSION = 2048
internal const val MAX_IMAGE_PIXELS = 2_000_000L
internal const val MAX_TOTAL_IMAGE_PIXELS = 8_000_000L
internal const val MAX_CSS_BYTES = 32 * 1024
internal const val MAX_CSS_RULES = 512
internal const val MAX_CSS_VALUE_LENGTH = 240
internal const val MAX_REQUEST_URL = 512
internal const val EPUB_BUFFER_SIZE = 8192
internal const val UNSIGNED_BYTE_MASK = 255
internal const val EPUB_ZIP_TIMESTAMP = 946684800000L

internal typealias Rejected = EpubBoundary.Rejected
internal fun need(ok: Boolean, code: String) { if (!ok) throw Rejected(code) }
internal fun path(name: String): Boolean = name.length <= MAX_PATH_LENGTH && name.split('/').all {
    segment.matches(it) && it != "." && it != ".." }
