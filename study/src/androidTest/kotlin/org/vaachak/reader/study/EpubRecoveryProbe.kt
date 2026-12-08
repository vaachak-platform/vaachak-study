package org.vaachak.reader.study

import android.os.Debug
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository

private const val REQUESTED = 0.75
private const val CYCLES = 3
private const val VIEWPORT_TOLERANCE = 0.05

/** Real renderer termination followed by fresh Room-backed sessions, no production bypass. */
internal class EpubRecoveryProbe(private val repository: LibraryRepository, private val doc: LibraryDocument) {
    private data class PssSample(val before: Long, val during: Long, val after: Long)

    suspend fun exercise() {
        val samples = JSONArray()
        val initial = repository.openEpub(doc)
        try { initial.save(EpubTarget(0, progression = REQUESTED)) } finally { initial.close() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            repeat(CYCLES) { cycle -> samples.put(renderSession(scenario, cycle == 0)) }
        }
        report(samples)
    }

    private suspend fun renderSession(scenario: ActivityScenario<MainActivity>, terminate: Boolean): JSONObject {
        val before = Debug.getPss()
        val session = repository.openEpub(doc)
        val probe = EpubRecoverySurface(scenario)
        try {
            val target = checkNotNull(session.state().target)
            check(target.chapter == 0 && target.progression > 0.0 && target.progression < 1.0)
            val appearance = session.appearance()
            val page = session.page(target, appearance)
            val measurement = probe.open(page, appearance)
            verifyViewport(target.progression, measurement)
            val during = Debug.getPss()
            if (terminate) probe.terminateRenderer()
            probe.close()
            check(finishEpubReader(null, session))
            check(page.resource("GET", page.url, true) == null)
            return sample(target.progression, measurement, terminate, PssSample(before, during, Debug.getPss()))
        } finally {
            try { probe.close() } finally { session.close() }
        }
    }

    private fun verifyViewport(saved: Double, measurement: EpubRecoveryMeasurement) {
        val viewport = measurement.viewport
        check(viewport.range > 0 && viewport.offset in 1 until viewport.range &&
            abs(viewport.fraction - saved) <= VIEWPORT_TOLERANCE &&
            abs(measurement.reported - viewport.fraction) <= VIEWPORT_TOLERANCE) {
            "Viewport restoration differs: saved=$saved reported=${measurement.reported} viewport=$viewport"
        }
    }

    private fun sample(saved: Double, measurement: EpubRecoveryMeasurement, terminated: Boolean,
                       memory: PssSample): JSONObject =
        JSONObject().put("requested", REQUESTED).put("saved", saved)
        .put("actual", measurement.viewport.fraction).put("reported", measurement.reported)
        .put("viewport_width", measurement.viewport.width).put("viewport_height", measurement.viewport.height)
        .put("scroll_range", measurement.viewport.range).put("scroll_offset", measurement.viewport.offset)
        .put("renderer_terminated", terminated).put("closed_page_denied", true)
        .put("host_pss_before_kib", memory.before).put("host_pss_during_kib", memory.during)
        .put("host_pss_after_kib", memory.after)

    private fun report(samples: JSONArray) {
        val args = InstrumentationRegistry.getArguments()
        val run = args.getString("vaachakQaRunId") ?: return
        check(run.matches(Regex("[0-9a-f]{32}")))
        val dir = File(checkNotNull(args.getString("additionalTestOutputDir")))
        check(dir.isDirectory || dir.mkdirs())
        val data = JSONObject().put("status", "PASS").put("samples", samples)
        File(dir, "$run-epub-recovery.json").writeText(data.toString(2) + "\n")
    }
}
