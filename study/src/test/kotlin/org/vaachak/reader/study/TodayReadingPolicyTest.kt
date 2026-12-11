package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.vaachak.study.core.LibraryDocument

class TodayReadingPolicyTest {
    @Test fun savedPositionsPrecedeNewImportsAndAreBounded() {
        val docs = listOf(doc("a", 1, "saved"), doc("b", 9), doc("c", 8), doc("d", 7))
        assertEquals(listOf("a", "b", "c"), todayReadingChoices("profile", docs).map { it.id })
    }

    @Test fun onlyEligibleDocumentsFromActiveProfile() {
        val docs = listOf(doc("a", 1).copy(profileId = "other"), doc("b", 2).copy(pendingRemoval = true),
            doc("c", 3).copy(format = "unknown"), doc("d", 4).copy(format = "EPUB"))
        assertEquals(listOf("d"), todayReadingChoices("profile", docs).map { it.id })
        assertTrue(todayReadingChoices("none", docs).isEmpty())
    }

    @Test fun equalImportTimesHaveStableOrder() {
        val docs = listOf(doc("b", 1), doc("a", 1))
        assertEquals(listOf("a", "b"), todayReadingChoices("profile", docs).map { it.id })
    }

    private fun doc(id: String, added: Long, position: String? = null) =
        LibraryDocument(id, "profile", "hash", "PDF", "$id.pdf", id, null, 1L, added, readingPosition = position)
}
