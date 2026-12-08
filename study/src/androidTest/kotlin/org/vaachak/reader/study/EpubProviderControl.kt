package org.vaachak.reader.study

import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry

/** A real native read is the positive control for a private debug-only provider. */
internal class EpubProviderControl {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    val uri: Uri = Uri.parse("content://${context.packageName}.epub-sentinel/red.png")
    private var baseline = 0

    fun verifyNativeRead() {
        val before = EpubSentinelProvider.reads.get()
        val bitmap = checkNotNull(context.contentResolver.openInputStream(uri)).use {
            checkNotNull(BitmapFactory.decodeStream(it))
        }
        try { check(bitmap.getPixel(0, 0) == Color.RED) } finally { bitmap.recycle() }
        baseline = EpubSentinelProvider.reads.get()
        check(baseline == before + 1) { "Native provider positive control failed" }
    }

    fun verifyNoRendererRead() {
        check(EpubSentinelProvider.reads.get() == baseline) { "Renderer accessed private provider" }
    }
}
