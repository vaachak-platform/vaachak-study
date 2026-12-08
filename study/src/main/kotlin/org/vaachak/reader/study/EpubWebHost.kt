package org.vaachak.reader.study

import android.content.Context
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.HybridAppearance

/** Compose owns the host; only the host owns and replaces the chapter WebView. */
internal class EpubWebHost(context: Context) : FrameLayout(context) {
    private var currentPage: EpubRenderPage? = null
    private var child: EpubWebView? = null

    fun render(page: EpubRenderPage?, appearance: HybridAppearance, query: String?,
               callbacks: (EpubRenderPage) -> EpubWebCallbacks) {
        if (currentPage === page) return
        release()
        if (page != null) {
            val view = EpubWebView(context)
            currentPage = page
            child = view
            addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            view.present(page, appearance, callbacks(page), query)
        }
    }

    fun release() {
        val previous = child
        child = null
        currentPage = null
        previous?.release()
    }
}
