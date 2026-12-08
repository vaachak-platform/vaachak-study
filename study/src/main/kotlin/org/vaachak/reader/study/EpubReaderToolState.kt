package org.vaachak.reader.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.EpubBookmarkItem
import org.vaachak.study.core.EpubSearchHit
import org.vaachak.study.core.EpubSession
import org.vaachak.study.core.EpubTarget

internal class EpubReaderToolState(private val session: EpubSession, private val action: (suspend () -> Unit) -> Unit) {
    var bookmarks by mutableStateOf<List<EpubBookmarkItem>>(emptyList())
        private set
    var hits by mutableStateOf<List<EpubSearchHit>?>(null)
        private set
    var searchedQuery by mutableStateOf("")
        private set

    fun replaceBookmarks(items: List<EpubBookmarkItem>) { bookmarks = items }
    fun search(query: String) = action {
        hits = null
        searchedQuery = query
        hits = session.search(query)
    }
    fun addBookmark(target: EpubTarget?) = action {
        if (target != null) {
            session.bookmark(target)
            bookmarks = session.state().bookmarks
        }
    }
    fun removeBookmark(id: String) = action {
        session.remove(id)
        bookmarks = session.state().bookmarks
    }
}
