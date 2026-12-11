package org.vaachak.reader.study

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Native display evidence, not a golden-image comparison. Synthetic test data only. */
internal object QaFrames {
    private const val SAMPLE_GRID = 40
    private const val CONTRAST_GRID = 160
    private const val DARK_LIMIT = 100
    private const val LIGHT_LIMIT = 175
    private const val ATTEMPTS = 8
    private const val FRAME_DELAY = 250L
    private const val MIN_INK = 3

    // AGP copies this test-only output before removing its installed APKs.
    private fun outputFile(name: String): File {
        val registry = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val runId = args.getString("vaachakQaRunId")
        if (runId == null) {
            val directory = File(registry.targetContext.filesDir, "qa")
            check(directory.isDirectory || directory.mkdirs())
            return File(directory, name)
        }
        check(runId.matches(Regex("[0-9a-f]{32}")))
        val path = checkNotNull(args.getString("additionalTestOutputDir"))
        check(path.isNotBlank())
        val directory = File(path)
        check(directory.isDirectory || directory.mkdirs())
        return File(directory, "$runId-$name")
    }

    fun recordIdentity() {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("vaachakQaRunId") == null) return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "org.vaachak.reader.study.debug")
        check(context.applicationInfo.splitSourceDirs.isNullOrEmpty())
        val digest = MessageDigest.getInstance("SHA-256")
        File(context.applicationInfo.sourceDir).inputStream().use { input ->
            val buffer = ByteArray(8192)
            var count = input.read(buffer)
            while (count != -1) {
                digest.update(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        check(hash == args.getString("vaachakQaApkSha256")) { "Installed candidate APK hash mismatch" }
        outputFile("apk-sha256.txt").writeText(hash + "\n")
    }

    fun recordDesignChecks() {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("vaachakQaRunId") == null) return
        val fingerprint = checkNotNull(args.getString("vaachakQaDesignSha256"))
        check(fingerprint.matches(Regex("[0-9a-f]{64}")))
        val checks = listOf("UX-S01-NAV", "UX-S01-TODAY", "UX-S01-SETTINGS", "UX-S01-STATES", "UX-S01-THEME")
        val report = JSONObject().put("version", "V1").put("contract_sha256", fingerprint)
            .put("checks", JSONArray(checks))
        outputFile("design-checks.json").writeText(report.toString(2) + "\n")
    }

    fun capture(name: String, light: Boolean) = captureStable(name, light)

    // Supplemental modal evidence: a dimmed background need not be predominantly bright.
    // Existing shell/theme captures still require their original majority and monochrome rules.
    fun captureModal(name: String) {
        check(name in setOf("s026-workspace", "s026-metadata"))
        captureStable(name, null)
    }

    private fun captureStable(name: String, light: Boolean?) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var previous: List<Int>? = null
        repeat(ATTEMPTS) {
            SystemClock.sleep(FRAME_DELAY)
            val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
            try {
                val samples = samples(bitmap)
                val contrast = if (light == null) samples else samples(bitmap, CONTRAST_GRID)
                val qualifies = valid(samples, contrast, light) && monochrome(bitmap)
                if (qualifies && samples == previous) {
                    save(bitmap, outputFile("$name.png"))
                    return
                }
                // Keep the final rejected frame on timeout, not a PNG encode on every poll.
                if (it == ATTEMPTS - 1) save(bitmap, outputFile("$name-rejected.png"))
                previous = if (qualifies) samples else null
            } finally {
                bitmap.recycle()
            }
        }
        error("No stable qualifying frame: $name")
    }

    private fun monochrome(bitmap: Bitmap): Boolean = (4 until SAMPLE_GRID - 4).all { y ->
        (1 until SAMPLE_GRID).all { x ->
            val pixel = bitmap.getPixel(x * bitmap.width / SAMPLE_GRID, y * bitmap.height / SAMPLE_GRID)
            val high = maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            val low = minOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
            high - low <= 3
        }
    }

    private fun samples(bitmap: Bitmap, grid: Int = SAMPLE_GRID): List<Int> = (1 until grid).flatMap { y ->
        (1 until grid).map { x ->
            val pixel = bitmap.getPixel(x * bitmap.width / grid, y * bitmap.height / grid)
            (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
        }
    }

    private fun valid(samples: List<Int>, contrast: List<Int>, light: Boolean?): Boolean {
        val dark = samples.count { it < DARK_LIMIT }
        val bright = samples.count { it > LIGHT_LIMIT }
        if (light == null) return dark >= MIN_INK && bright >= MIN_INK
        // Thin text can fall between coarse samples. Preserve the original ink fraction
        // on a denser grid, using integer arithmetic to round the minimum upward.
        val denseDark = contrast.count { it < DARK_LIMIT }
        val denseBright = contrast.count { it > LIGHT_LIMIT }
        val enoughDark = denseDark * samples.size >= MIN_INK * contrast.size
        val enoughBright = denseBright * samples.size >= MIN_INK * contrast.size
        return if (light) {
            bright > samples.size / 2 && denseBright > contrast.size / 2 && enoughDark
        } else {
            dark > samples.size / 2 && denseDark > contrast.size / 2 && enoughBright
        }
    }

    private fun save(bitmap: Bitmap, file: File) {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
