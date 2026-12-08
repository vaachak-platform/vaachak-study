package org.vaachak.reader.study

import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import org.vaachak.study.core.EpubRenderPage

private const val HTTP_OK = 200
private const val HTTP_DENIED = 403

/** Test-only substitution of the admitted main document, retaining actual production headers and routing. */
internal class EpubContainmentClient(
    private val original: WebViewClient,
    private val page: EpubRenderPage,
    private val html: String,
) : WebViewClient() {
    val visible = CountDownLatch(1)
    val failed = AtomicBoolean(false)
    val injected = AtomicBoolean(false)
    private val responses = ConcurrentHashMap<String, Int>()

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val response = original.shouldInterceptRequest(view, request) ?: return null
        val path = request.url.path.orEmpty()
        if (!request.isForMainFrame) responses[path] = response.statusCode
        return if (request.isForMainFrame && request.url.toString() == page.url) {
            substitute(response)
        } else response
    }

    private fun substitute(response: WebResourceResponse): WebResourceResponse {
        check(response.statusCode == HTTP_OK)
        check(response.responseHeaders["Content-Security-Policy"] == EpubRenderPage.CSP)
        response.data?.close()
        injected.set(true)
        return WebResourceResponse("application/xhtml+xml", "UTF-8", HTTP_OK, "OK",
            response.responseHeaders, html.byteInputStream())
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        original.shouldOverrideUrlLoading(view, request)

    override fun onPageCommitVisible(view: WebView, url: String) {
        if (url == page.url && injected.get()) {
            view.postVisualStateCallback(2L, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) { visible.countDown() }
            })
        }
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) failed.set(true)
    }

    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
        failed.set(true)
        return original.onRenderProcessGone(view, detail)
    }

    fun verifyRequests() {
        check(injected.get() && !failed.get())
        check(responses["/OPS/linkmarker.png"] == HTTP_OK)
        check(responses["/OPS/missing.png"] == HTTP_DENIED)
        check(responses["/OPS/red.png"] != HTTP_OK)
        check(responses.filterValues { it == HTTP_OK }.keys == setOf("/OPS/linkmarker.png"))
    }
}
