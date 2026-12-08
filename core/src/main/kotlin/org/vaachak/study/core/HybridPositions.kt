package org.vaachak.study.core

import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

internal class HybridPositions(
    private val chapters: List<HybridChapter>, private val positions: List<List<EpubLocation>>,
) {
    fun target(resume: EpubResume): EpubTarget? {
        if (resume !is EpubResume.Saved) return null
        val actual = Locator.fromJSON(JSONObject(resume.location.json))
        val chapter = chapters.indexOfFirst { it.href == resume.location.href }
        val location = if (chapter >= 0 && actual != null) {
            positions[chapter].firstOrNull { Locator.fromJSON(JSONObject(it.json)) == actual }
        } else null
        return location?.let { EpubTarget(chapter, progression = progression(it)) }
    }

    fun nearest(target: EpubTarget): EpubLocation = positions[target.chapter].minBy {
        kotlin.math.abs(progression(it) - target.progression)
    }

    private fun progression(location: EpubLocation): Double =
        JSONObject(location.json).getJSONObject("locations").getDouble("progression")

}
