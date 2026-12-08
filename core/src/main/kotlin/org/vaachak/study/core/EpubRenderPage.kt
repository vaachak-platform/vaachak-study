package org.vaachak.study.core

import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Only actual admitted spine positions can be committed to the edition-bound store. */
data class EpubTarget(val chapter: Int, val fragment: String? = null, val progression: Double = 0.0) {
    init { require(chapter >= 0 && progression in 0.0..1.0) }
}
data class EpubContents(val label: String, val target: EpubTarget, val depth: Int)
data class EpubBookmarkItem(val id: String, val target: EpubTarget?)
data class EpubSessionState(val target: EpubTarget?, val invalid: Boolean, val bookmarks: List<EpubBookmarkItem>)
data class EpubSearchHit(val label: String, val target: EpubTarget)

/** No file URI or original markup leaves core. A renderer can request only this page's session resources. */
class EpubRenderPage internal constructor(
    private val router: PassiveResourceRouter,
    private val spine: List<String>,
    val target: EpubTarget,
    private val valid: AtomicBoolean,
    private val current: AtomicBoolean = AtomicBoolean(true),
) {
    val url: String = HybridNavigation.localUrl(router, spine[target.chapter], target.fragment)
    data class Response(val mime: String, val input: InputStream)
    fun resource(method: String, url: String, mainFrame: Boolean): Response? {
        val samePage = !mainFrame || url.substringBefore('#') == this.url.substringBefore('#')
        return if (valid.get() && current.get() && samePage) {
            router.resolve(method, url, mainFrame)?.let { Response(it.mime, it.stream()) }
        } else null
    }
    fun navigate(method: String, url: String, mainFrame: Boolean, gesture: Boolean): EpubTarget? =
        if (!valid.get() || !current.get()) null else HybridNavigation.resolve(router, spine,
            LocalNavigationRequest(method, url, mainFrame, gesture))?.let {
            EpubTarget(it.chapter, it.fragment)
        }
    companion object { const val CSP = PassiveResourceRouter.CSP }
}
