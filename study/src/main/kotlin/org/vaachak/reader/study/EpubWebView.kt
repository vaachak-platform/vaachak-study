package org.vaachak.reader.study

import android.content.Context
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.graphics.toColorInt
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.HybridAppearance

private const val HTTP_FORBIDDEN = 403
private const val HTTP_OK = 200
private const val RESTORE_SAMPLE_DELAY_MS = 50L
private val EpubTarget.needsRestore get() = fragment == null && progression > 0.0

/** A fresh presentation surface for each navigation; no callbacks from a released view are accepted. */
internal class EpubWebView(context: Context) : WebView(context) {
    @Volatile private var released = false
    private var ready = false
    private var frameRequested = false
    private var initializationFailed = false
    private var progress: (Double) -> Unit = {}
    val viewportSnapshot: EpubViewport
        get() = EpubViewport(width, height, (computeVerticalScrollRange() - height).coerceAtLeast(0), scrollY)

    @Suppress("DEPRECATION") // Explicitly disable the legacy file-URL capabilities before loading.
    private fun configure(appearance: HybridAppearance) {
        WebView.setWebContentsDebuggingEnabled(false)
        settings.apply {
            javaScriptEnabled = false
            javaScriptCanOpenWindowsAutomatically = false
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            domStorageEnabled = false
            blockNetworkLoads = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            textZoom = appearance.zoom
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(false)
            setAcceptThirdPartyCookies(this@EpubWebView, false)
        }
        setBackgroundColor(appearance.paper.paper.toColorInt())
        checkPolicy()
    }

    @Suppress("DEPRECATION")
    private fun checkPolicy() {
        check(!settings.javaScriptEnabled && !settings.javaScriptCanOpenWindowsAutomatically &&
            !settings.allowFileAccess && !settings.allowContentAccess && !settings.allowFileAccessFromFileURLs &&
            !settings.allowUniversalAccessFromFileURLs && !settings.domStorageEnabled && settings.blockNetworkLoads &&
            settings.mixedContentMode == WebSettings.MIXED_CONTENT_NEVER_ALLOW && !settings.supportMultipleWindows() &&
            !CookieManager.getInstance().acceptCookie()) { "EPUB renderer policy changed" }
    }

    fun present(page: EpubRenderPage, appearance: HybridAppearance, callbacks: EpubWebCallbacks, query: String?) {
        configure(appearance)
        progress = callbacks.progress
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!released && ready) page.navigate(request.method, request.url.toString(),
                    request.isForMainFrame, request.hasGesture())?.let(callbacks.navigate)
                return true
            }
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                response(page, request)
            override fun onPageCommitVisible(view: WebView, url: String) {
                if (!page.target.needsRestore) requestFrame(url, page, callbacks, query)
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (page.target.needsRestore) requestFrame(url, page, callbacks, query)
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) fail(callbacks)
            }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (!released) {
                    val notify = !initializationFailed
                    release(rendererGone = true)
                    if (notify) callbacks.failed()
                }
                return true
            }
        }
        loadUrl(page.url)
    }

    private fun requestFrame(url: String, page: EpubRenderPage, callbacks: EpubWebCallbacks, query: String?) {
        val frameUnavailable = released || initializationFailed || frameRequested
        if (frameUnavailable || url.substringBefore('#') != page.url.substringBefore('#')) return
        frameRequested = true
        postVisualStateCallback(1L, object : VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (!released && !initializationFailed) {
                    checkPolicy()
                    if (page.target.needsRestore) {
                        restoreStep(EpubViewportRestore(page.target.progression), callbacks, query)
                    } else {
                        if (page.target.fragment == null) scrollTo(0, 0)
                        completeFrame(callbacks, query)
                    }
                }
            }
        })
    }

    private fun restoreStep(restore: EpubViewportRestore, callbacks: EpubWebCallbacks, query: String?) {
        if (released || initializationFailed) return
        val action = restore.observe(viewportSnapshot)
        when (action) {
            EpubRestoreAction.Ready -> completeFrame(callbacks, query)
            EpubRestoreAction.Failed -> fail(callbacks)
            else -> {
                if (action is EpubRestoreAction.Scroll) scrollTo(0, action.offset)
                postDelayed({ restoreStep(restore, callbacks, query) }, RESTORE_SAMPLE_DELAY_MS)
            }
        }
    }

    private fun completeFrame(callbacks: EpubWebCallbacks, query: String?) {
        checkPolicy()
        ready = true
        callbacks.visible(viewportSnapshot.fraction)
        if (!released && !initializationFailed) query?.let { findAllAsync(it) }
    }

    private fun fail(callbacks: EpubWebCallbacks) {
        if (!released && !initializationFailed) {
            initializationFailed = true
            ready = false
            callbacks.failed()
        }
    }

    private fun response(page: EpubRenderPage, request: WebResourceRequest): WebResourceResponse {
        val headers = mapOf("Content-Security-Policy" to EpubRenderPage.CSP,
            "X-Content-Type-Options" to "nosniff", "Cache-Control" to "no-store")
        val item = if (released) null else page.resource(request.method, request.url.toString(), request.isForMainFrame)
        return if (item == null) WebResourceResponse("text/plain", "UTF-8", HTTP_FORBIDDEN, "Forbidden", headers,
            byteArrayOf().inputStream()) else WebResourceResponse(item.mime,
            if (item.mime.startsWith("image/")) null else "UTF-8", HTTP_OK, "OK", headers, item.input)
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (ready && !released) progress(viewportSnapshot.fraction)
    }

    fun release(rendererGone: Boolean = false) {
        if (released) return
        released = true
        ready = false
        progress = {}
        if (!rendererGone) stopLoading()
        (parent as? android.view.ViewGroup)?.removeView(this)
        destroy()
    }
}

internal data class EpubWebCallbacks(
    val visible: (Double) -> Unit,
    val progress: (Double) -> Unit,
    val navigate: (EpubTarget) -> Unit,
    val failed: () -> Unit,
)
