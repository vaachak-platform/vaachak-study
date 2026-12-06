package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationTest {
    @Test fun uniqueLabelsAndDescriptions() {
        assertEquals(6, Destination.entries.size)
        assertEquals(6, Destination.entries.map { it.label }.toSet().size)
        assertTrue(Destination.entries.all { it.description.isNotBlank() })
        assertEquals("Tutor", Destination.TUTOR.label)
    }
}
