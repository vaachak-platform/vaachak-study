package org.vaachak.study.core

import java.io.File

internal suspend fun recoverLibrary(dao: LibraryDao, directory: File, profile: String) {
    val known = dao.ids(profile).toSet()
    val files = directory.listFiles() ?: throw ImportFailure("Local library storage is unavailable.")
    files.forEach { file ->
        val id = file.name.substringBeforeLast('.')
        val managed = runCatching { ProfileRules.id(id) }.isSuccess
        val abandoned = file.name.endsWith(".part") || (file.name.endsWith(".document") && id !in known)
        if (managed && abandoned && !file.delete()) {
            throw ImportFailure("Local library cleanup failed. Retry import.")
        }
    }
}
