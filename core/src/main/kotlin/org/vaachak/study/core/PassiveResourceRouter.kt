package org.vaachak.study.core

import java.net.URI
import java.util.UUID

private const val XHTML_MIME = "application/xhtml+xml"

/** Only an in-memory, admitted publication is addressable; never a filesystem path. */
internal class PassiveResourceRouter(entries: Map<String, Resource>, val token: String = UUID.randomUUID().toString()) {
    class Resource(val mime: String, bytes: ByteArray) {
        private val content = bytes.copyOf()
        fun stream() = content.inputStream()
        val size: Int get() = content.size
    }

    private val resources = entries.toMap()
    private val host = "book-$token.invalid"
    private val pathPattern = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,79}")
    private val allowedTypes = setOf(XHTML_MIME, "text/css", "image/png", "image/jpeg")

    init {
        require(UUID.fromString(token).toString() == token)
        require(resources.isNotEmpty() && resources.size <= MAX_ENTRIES)
        require(resources.values.sumOf { it.size.toLong() } <= MAX_EXPANDED.toLong())
        require(resources.all { (path, resource) ->
            validPath(path) && resource.mime in allowedTypes && resource.size in 1..MAX_ENTRY
        })
    }

    private fun validPath(path: String): Boolean = path.length <= MAX_PATH_LENGTH &&
        path.split('/').all { it != "." && it != ".." && pathPattern.matches(it) }

    fun chapterUrl(path: String): String {
        require(resources[path]?.mime == XHTML_MIME) { "Unknown chapter" }
        return "https://$host/$path"
    }

    fun resolve(method: String, url: String, mainFrame: Boolean): Resource? {
        val uri = if (method == "GET" && url.length <= MAX_REQUEST_URL) parseUri(url) else null
        return uri?.takeIf(::localOrigin)?.let { localResource(it, mainFrame) }
    }

    private fun localOrigin(uri: URI): Boolean =
        uri.scheme == "https" && uri.rawAuthority == host && uri.rawQuery == null && noExtras(uri)

    private fun noExtras(uri: URI): Boolean =
        uri.rawFragment == null && uri.rawUserInfo == null && uri.port == -1

    private fun localResource(uri: URI, mainFrame: Boolean): Resource? {
        val raw = uri.rawPath.orEmpty()
        val resource = if (raw.startsWith('/') && validPath(raw.drop(1))) resources[raw.drop(1)] else null
        return resource?.takeIf { mainFrame == (it.mime == XHTML_MIME) }
    }

    companion object {
        const val CSP = "default-src 'none'; img-src 'self'; style-src 'self'; " +
            "script-src 'none'; connect-src 'none'; font-src 'none'; object-src 'none'; " +
            "frame-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
    }
}

internal fun parseUri(url: String): URI? = try { URI(url) } catch (_: java.net.URISyntaxException) { null }
