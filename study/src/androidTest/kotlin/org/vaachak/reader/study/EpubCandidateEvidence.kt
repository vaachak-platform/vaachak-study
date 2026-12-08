package org.vaachak.reader.study

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Candidate-only capture. EPUB pixels need not match the surrounding theme. */
internal object EpubCandidateEvidence {
    private const val GRID = 24
    private const val ATTEMPTS = 12
    private const val DELAY_MS = 250L

    fun capture(name: String) {
        val args = InstrumentationRegistry.getArguments()
        val run = args.getString("vaachakQaRunId") ?: return
        check(run.matches(Regex("[0-9a-f]{32}")))
        check(name.matches(Regex("epub-[a-z-]+")))
        val directory = File(checkNotNull(args.getString("additionalTestOutputDir")))
        check(directory.isDirectory || directory.mkdirs())
        val target = File(directory, "$run-$name.png")
        var previous: List<Int>? = null
        repeat(ATTEMPTS) {
            SystemClock.sleep(DELAY_MS)
            val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                val sample = (1 until GRID).flatMap { y ->
                    (1 until GRID).map { x -> bitmap.getPixel(x * bitmap.width / GRID, y * bitmap.height / GRID) }
                }
                if (sample.distinct().size > 1 && sample == previous) {
                    target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    return
                }
                previous = sample
            } finally { bitmap.recycle() }
        }
        error("No stable reader candidate: $name")
    }
}
