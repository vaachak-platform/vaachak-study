package org.vaachak.study.core.vault
import java.util.ArrayDeque

/** One transaction per completed gesture. Intermediate previews never enter the history. */
class InkHistory(initial: InkPage) {
    private val undo = ArrayDeque<InkPage>()
    private val redo = ArrayDeque<InkPage>()
    var page = initial
        private set
    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()

    fun commit(next: InkPage): InkPage {
        if (page != next) {
            if (undo.size == InkLimits.HISTORY) undo.removeFirst()
            undo.addLast(page)
            redo.clear()
            page = next
        }
        return page
    }

    fun undo(): InkPage {
        if (canUndo) { redo.addLast(page); page = undo.removeLast() }
        return page
    }

    fun redo(): InkPage {
        if (canRedo) { undo.addLast(page); page = redo.removeLast() }
        return page
    }
}
