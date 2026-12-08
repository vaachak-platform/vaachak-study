package org.vaachak.study.core

internal data class HybridDestination(val chapter: Int, val fragment: String?)

/** Only a URL issued for a current-session chapter can become a navigation command. */
internal object HybridNavigation {
    private val fragmentPattern = Regex("[A-Za-z_][A-Za-z0-9_.-]{0,79}")
    private val ids = Regex(" id=\"([A-Za-z_][A-Za-z0-9_.-]{0,79})\"")

    fun localUrl(router: PassiveResourceRouter, href: String, fragment: String?): String {
        val url = router.chapterUrl(href)
        if (fragment == null) return url
        require(fragmentPattern.matches(fragment)) { "Invalid local fragment" }
        val resource = checkNotNull(router.resolve("GET", url, true))
        val xml = resource.stream().bufferedReader(Charsets.UTF_8).use { it.readText() }
        require(ids.findAll(xml).any { it.groupValues[1] == fragment }) { "Unknown local fragment" }
        return "$url#$fragment"
    }

    fun resolve(router: PassiveResourceRouter, spine: List<String>,
        request: LocalNavigationRequest): HybridDestination? {
        val uri = if (request.isUserNavigation) parseUri(request.url) else null
        return uri?.let { resolveLocal(router, spine, request.url, it.rawFragment) }
    }

    private fun resolveLocal(router: PassiveResourceRouter, spine: List<String>, url: String,
                             fragment: String?): HybridDestination? {
        val base = url.substringBefore('#')
        val index = spine.indexOfFirst { router.chapterUrl(it) == base }
        return if (index < 0) null else try {
            if (localUrl(router, spine[index], fragment) != url) null else HybridDestination(index, fragment)
        } catch (_: IllegalArgumentException) { null }
    }
}

internal data class LocalNavigationRequest(
    val method: String, val url: String, val mainFrame: Boolean, val gesture: Boolean,
) {
    val isUserNavigation: Boolean
        get() = method == "GET" && url.length <= MAX_REQUEST_URL && userMainFrame
    private val userMainFrame get() = mainFrame && gesture
}
