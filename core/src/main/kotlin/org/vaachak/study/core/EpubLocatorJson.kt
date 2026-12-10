package org.vaachak.study.core

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** Only the observed Readium locator subset is accepted until the renderer adapter is qualified. */
internal object EpubLocatorJson {
    private const val MAX_DEPTH = 32

    fun validate(location: EpubLocation) {
        checkDepth(location.json)
        val json = try {
            val tokenizer = JSONTokener(location.json)
            val value = tokenizer.nextValue() as? JSONObject
            require(value != null && tokenizer.nextClean() == '\u0000') { "Invalid EPUB locator JSON" }
            value
        } catch (_: JSONException) {
            throw IllegalArgumentException("Invalid EPUB locator JSON")
        }
        require(json.opt("href") == location.href && json.opt("type") == "application/xhtml+xml") {
            "Invalid EPUB locator resource"
        }
        val locations = json.optJSONObject("locations") ?: throw IllegalArgumentException("Missing EPUB locations")
        val position = (locations.opt("position") as? Number)?.toDouble()
        require(position != null && position in 1.0..Int.MAX_VALUE.toDouble() && position % 1.0 == 0.0) {
            "Invalid EPUB locator position"
        }
        for (field in listOf("progression", "totalProgression")) {
            val value = (locations.opt(field) as? Number)?.toDouble()
            require(value != null && value in 0.0..1.0) { "Invalid EPUB progression" }
        }
    }

    // Bound parser recursion before invoking Android JSONTokener. Quoted braces do not count.
    private fun checkDepth(text: String) {
        var quoted = false
        var escaped = false
        var depth = 0
        for (char in text) {
            if (quoted) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> quoted = false
                }
            } else {
                when (char) {
                    '"' -> quoted = true
                    '{', '[' -> depth++
                    '}', ']' -> depth--
                    '\'', '/', '#', '\\', '=', ';' -> throw IllegalArgumentException("Invalid EPUB locator JSON")
                }
                require(depth in 0..MAX_DEPTH) { "Invalid EPUB locator JSON depth" }
            }
        }
        require(!quoted && depth == 0) { "Invalid EPUB locator JSON" }
    }
}
