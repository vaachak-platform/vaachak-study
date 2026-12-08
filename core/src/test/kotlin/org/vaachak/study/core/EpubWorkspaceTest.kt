package org.vaachak.study.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubWorkspaceTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun trustedAliasAndStaleWorkspace() {
        val cache = temporary.newFolder("cache").canonicalFile
        val alias = File(temporary.root, "alias")
        Files.createSymbolicLink(alias.toPath(), cache.toPath())
        val workspace = EpubWorkspace.create(alias)
        assertEquals(File(cache, EpubWorkspace.NAME), workspace)
        val outside = temporary.newFolder("outside")
        val marker = File(outside, "marker").apply { writeText("keep") }
        Files.createSymbolicLink(File(workspace, "link").toPath(), outside.toPath())
        File(workspace, "old.epub").writeText("stale")
        assertEquals(workspace, EpubWorkspace.create(alias))
        assertTrue(workspace.list().orEmpty().isEmpty())
        assertEquals("keep", marker.readText())
        EpubWorkspace.remove(workspace)
        EpubWorkspace.remove(workspace)
        assertFalse(workspace.exists())
        Files.delete(alias.toPath())
    }

    @Test fun rejectsTopLevelSymlinksAndNonDirectory() {
        val cache = temporary.newFolder("cache").canonicalFile
        val workspace = File(cache, EpubWorkspace.NAME)
        val outside = temporary.newFolder("outside")
        Files.createSymbolicLink(workspace.toPath(), outside.toPath())
        assertTrue(runCatching { EpubWorkspace.create(cache) }.isFailure)
        assertTrue(runCatching { EpubWorkspace.remove(workspace) }.isFailure)
        assertTrue(Files.isSymbolicLink(workspace.toPath()))
        Files.delete(workspace.toPath())
        Files.createSymbolicLink(workspace.toPath(), File(cache, "missing").toPath())
        assertTrue(runCatching { EpubWorkspace.create(cache) }.isFailure)
        Files.delete(workspace.toPath())
        workspace.writeText("keep")
        assertTrue(runCatching { EpubWorkspace.create(cache) }.isFailure)
        assertEquals("keep", workspace.readText())
    }
}
