package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyLayoutTest {
    @Test fun wideThresholdRespectsFontScale() {
        assertFalse(StudyLayout.wide(411f, 1f))
        assertFalse(StudyLayout.wide(719f, 1f))
        assertTrue(StudyLayout.wide(720f, 1f))
        assertTrue(StudyLayout.wide(802f, 1f))
        assertFalse(StudyLayout.wide(802f, 1.3f))
        assertFalse(StudyLayout.wide(919f, 2f))
        assertTrue(StudyLayout.wide(920f, 2f))
    }

    @Test fun approvedDestinationsAndSettingsCategories() {
        assertEquals(listOf("Today", "Library", "Notes", "Tutor", "Practice"), primaryDestinations.map { it.label })
        assertEquals(8, SettingsCategory.entries.size)
        assertEquals(8, SettingsCategory.entries.map { it.label }.distinct().size)
    }
}
