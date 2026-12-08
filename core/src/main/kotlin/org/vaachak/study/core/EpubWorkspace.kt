package org.vaachak.study.core

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Resolve only the trusted cache parent; never follow a workspace or descendant symlink. */
internal object EpubWorkspace {
    const val NAME = "study-epub-session-v1"

    fun create(cache: File): File {
        val parent = cache.canonicalFile
        check(parent.isDirectory) { "EPUB cache unavailable" }
        val dir = File(parent, NAME)
        remove(dir)
        Files.createDirectory(dir.toPath())
        return dir
    }

    fun remove(dir: File) {
        check(dir.name == NAME && dir.parentFile == dir.parentFile.canonicalFile) { "Invalid EPUB workspace" }
        val path = dir.toPath()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        check(Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) { "Invalid EPUB workspace entry" }
        // Files.walk does not follow symbolic links unless FOLLOW_LINKS is supplied.
        Files.walk(path).use { entries ->
            entries.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
        }
    }
}
