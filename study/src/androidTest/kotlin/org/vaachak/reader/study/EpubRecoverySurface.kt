package org.vaachak.reader.study

import android.app.Dialog
import android.view.ViewGroup.LayoutParams
import android.view.WindowManager.LayoutParams.MATCH_PARENT
import androidx.test.core.app.ActivityScenario
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.HybridAppearance

private const val RECOVERY_WAIT_SECONDS = 30L

internal data class EpubRecoveryMeasurement(val reported: Double, val viewport: EpubViewport)

/** Exercise the original WebViewClient, including onRenderProcessGone. */
internal class EpubRecoverySurface(private val scenario: ActivityScenario<MainActivity>) {
    private var dialog: Dialog? = null
    private var web: EpubWebView? = null
    private val visible = CountDownLatch(1)
    private val failed = CountDownLatch(1)
    private val position = AtomicReference<Double?>(null)
    private val terminating = AtomicBoolean(false)
    private val failureViewport = AtomicReference<EpubViewport?>(null)

    fun open(page: EpubRenderPage, appearance: HybridAppearance): EpubRecoveryMeasurement {
        scenario.onActivity { activity ->
            val view = EpubWebView(activity)
            web = view
            dialog = Dialog(activity).apply {
                setContentView(view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
                show()
                window?.setLayout(MATCH_PARENT, MATCH_PARENT)
            }
            view.present(page, appearance, EpubWebCallbacks({ position.set(it); visible.countDown() }, {}, {}, {
                if (view.parent != null) failureViewport.set(view.viewportSnapshot)
                failed.countDown()
                visible.countDown()
            }), null)
        }
        check(visible.await(RECOVERY_WAIT_SECONDS, TimeUnit.SECONDS) && failed.count == 1L) {
            "No restored frame: requested=${page.target.progression}, viewport=${failureViewport.get()}"
        }
        val measured = AtomicReference<EpubViewport?>(null)
        scenario.onActivity { measured.set(checkNotNull(web).viewportSnapshot) }
        return EpubRecoveryMeasurement(checkNotNull(position.get()), checkNotNull(measured.get()))
    }

    fun terminateRenderer() {
        scenario.onActivity {
            val process = checkNotNull(checkNotNull(web).webViewRenderProcess)
            terminating.set(true)
            check(process.terminate()) { "Renderer termination not available" }
        }
        check(failed.await(RECOVERY_WAIT_SECONDS, TimeUnit.SECONDS)) { "No renderer failure callback" }
        scenario.onActivity { check(terminating.get() && checkNotNull(web).parent == null) }
    }

    fun close() {
        scenario.onActivity {
            web?.release()
            web = null
            dialog?.dismiss()
            dialog = null
        }
    }
}
