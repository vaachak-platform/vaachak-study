package org.vaachak.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

class ProfileRulesTest {
    @Test fun validatesProfileName() {
        assertEquals("Course", ProfileRules.name(" Course "))
        assertThrows(IllegalArgumentException::class.java) { ProfileRules.name("  ") }
        assertThrows(IllegalArgumentException::class.java) { ProfileRules.name("x".repeat(61)) }
        assertThrows(IllegalArgumentException::class.java) { ProfileRules.name("a\u0000b") }
    }
    @Test fun validatesGoalAndIdentity() {
        assertEquals("", ProfileRules.goal("  "))
        assertEquals("Study", ProfileRules.goal("Study"))
        assertThrows(IllegalArgumentException::class.java) { ProfileRules.goal("x".repeat(501)) }
        val id = UUID.randomUUID().toString()
        assertEquals(id, ProfileRules.id(id))
        assertThrows(IllegalArgumentException::class.java) { ProfileRules.id("../other") }
    }
    @Test fun validatesDisplayAndNetworkPolicy() {
        DisplayMode.entries.forEach { assertEquals(it, parseDisplayMode(it.name)) }
        assertEquals(DisplayMode.SYSTEM, parseDisplayMode(null))
        assertEquals(DisplayMode.SYSTEM, parseDisplayMode("unknown"))
        assertThrows(IllegalStateException::class.java) { NetworkPolicy.requireAvailable() }
    }
}
