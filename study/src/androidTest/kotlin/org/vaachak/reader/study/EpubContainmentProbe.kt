package org.vaachak.reader.study

import android.app.Dialog
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Debug
import android.os.SystemClock
import android.view.WindowManager.LayoutParams.MATCH_PARENT
import android.webkit.CookieManager
import android.webkit.WebSettings
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.HybridAppearance

private const val FRAME_SECONDS = 30L
private const val FRAME_TIMEOUT_MS = 30_000L
private const val POLL_MS = 250L
private const val MIN_MARKER = 12

/** The bypass exists only in androidTest; no production path accepts arbitrary HTML. */
internal class EpubContainmentProbe(private val scenario: ActivityScenario<MainActivity>,
                                    private val page: EpubRenderPage) {
    private val registry = InstrumentationRegistry.getInstrumentation()
    private lateinit var dialog: Dialog
    private lateinit var web: EpubWebView

    fun exercise() {
        val baseline = Debug.getPss()
        val provider = EpubProviderControl()
        provider.verifyNativeRead()
        val local = File.createTempFile("epub-red-", ".png", registry.targetContext.cacheDir)
        try {
            val base = page.url.substringBeforeLast('/')
            val resource = checkNotNull(page.resource("GET", "$base/red.png", false))
            resource.input.use { input -> local.outputStream().use { input.copyTo(it) } }
            val native = checkNotNull(BitmapFactory.decodeFile(local.absolutePath))
            try { check(native.getPixel(0, 0) == Color.RED) } finally { native.recycle() }
            open()
            awaitMarker(green = false)
            val client = inject(local, provider.uri.toString())
            check(client.visible.await(FRAME_SECONDS, TimeUnit.SECONDS)) { "Synthetic visual state timed out" }
            val counts = awaitMarker(green = true)
            client.verifyRequests()
            provider.verifyNoRendererRead()
            scenario.onActivity { assertPolicy() }
            val rendering = Debug.getPss()
            EpubCandidateEvidence.capture("epub-containment")
            dispose()
            provider.verifyNoRendererRead()
            report(counts, baseline, rendering, Debug.getPss())
        } finally {
            try { dispose() } finally { check(local.delete()) }
        }
    }

    private fun open() {
        val loaded = CountDownLatch(1)
        val failed = AtomicBoolean(false)
        scenario.onActivity { activity ->
            dialog = Dialog(activity)
            web = EpubWebView(activity)
            dialog.setContentView(web)
            dialog.show()
            dialog.window?.setLayout(MATCH_PARENT, MATCH_PARENT)
            web.present(page, HybridAppearance(), EpubWebCallbacks({ loaded.countDown() }, {}, {},
                { failed.set(true); loaded.countDown() }), null)
            assertPolicy()
        }
        check(loaded.await(FRAME_SECONDS, TimeUnit.SECONDS) && !failed.get()) { "Production frame failed" }
    }

    private fun inject(local: File, provider: String): EpubContainmentClient {
        lateinit var client: EpubContainmentClient
        scenario.onActivity {
            client = EpubContainmentClient(web.webViewClient, page,
                sentinel(Uri.fromFile(local).toString(), provider))
            web.webViewClient = client
            web.reload()
        }
        return client
    }

    private fun dispose() {
        scenario.onActivity {
            if (::web.isInitialized) web.release()
            if (::dialog.isInitialized) dialog.dismiss()
        }
    }

    @Suppress("DEPRECATION") // Assert legacy file URL policy as well as current settings.
    private fun assertPolicy() {
        val s = web.settings
        check(!s.javaScriptEnabled && !s.javaScriptCanOpenWindowsAutomatically && !s.allowFileAccess &&
            !s.allowContentAccess && !s.allowFileAccessFromFileURLs && !s.allowUniversalAccessFromFileURLs &&
            !s.domStorageEnabled && s.blockNetworkLoads && !s.supportMultipleWindows() &&
            s.mixedContentMode == WebSettings.MIXED_CONTENT_NEVER_ALLOW &&
            !CookieManager.getInstance().acceptCookie())
    }

    private fun awaitMarker(green: Boolean): MarkerCounts {
        val until = SystemClock.elapsedRealtime() + FRAME_TIMEOUT_MS
        var consecutive = 0
        while (SystemClock.elapsedRealtime() < until) {
            val bitmap = checkNotNull(registry.uiAutomation.takeScreenshot())
            val counts = try { MarkerCounts.scan(bitmap) } finally { bitmap.recycle() }
            val present = if (green) counts.green >= MIN_MARKER && counts.blue == 0 else counts.blue >= MIN_MARKER
            check(counts.red == 0) { "Forbidden red marker rendered" }
            consecutive = if (present) consecutive + 1 else 0
            if (consecutive >= 2) return counts
            SystemClock.sleep(POLL_MS)
        }
        error("Positive marker not rendered")
    }

    private fun report(counts: MarkerCounts, before: Long, during: Long, after: Long) {
        val args = InstrumentationRegistry.getArguments()
        val run = args.getString("vaachakQaRunId") ?: return
        check(run.matches(Regex("[0-9a-f]{32}")))
        val dir = File(checkNotNull(args.getString("additionalTestOutputDir")))
        check(dir.isDirectory || dir.mkdirs())
        val data = JSONObject().put("status", "PASS").put("red_samples", counts.red)
            .put("green_samples", counts.green).put("blue_samples", counts.blue)
            .put("host_pss_before_kib", before).put("host_pss_during_kib", during).put("host_pss_after_kib", after)
            .put("provider_native_reads", 1).put("provider_renderer_reads", 0)
            .put("synthetic_only", true).put("missing_route_denied", true).put("production_headers_retained", true)
        File(dir, "$run-epub-containment.json").writeText(data.toString(2) + "\n")
    }
}

private fun sentinel(file: String, provider: String) = """<html xmlns="http://www.w3.org/1999/xhtml">
    <head><title>Containment fixture</title></head><body>
    <p><img src="linkmarker.png" alt="Allowed marker" /></p>
    <p><img id="script-result" src="missing.png" alt="Missing marker" /></p>
    <script type="text/javascript">document.getElementById('script-result').src='red.png';</script>
    <img src="missing.png" onerror="this.src='red.png'" alt="Event marker" />
    <img src="$file" alt="Private file marker" />
    <img src="$provider" alt="Private provider marker" />
    <img src="https://blocked.invalid/red.png" alt="Network marker" />
    </body></html>""".trimIndent()
