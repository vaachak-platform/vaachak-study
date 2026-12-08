package org.vaachak.reader.study

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicInteger

/** Debug only: a fixed synthetic image, never a user-selected file or publication. */
class EpubSentinelProvider : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun getType(uri: Uri): String = "image/png"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri.path != "/red.png" || uri.query != null || uri.fragment != null || mode != "r") {
            throw FileNotFoundException("Synthetic read-only marker")
        }
        reads.incrementAndGet()
        val (input, output) = ParcelFileDescriptor.createPipe()
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(output).use { it.write(Base64.decode(RED, Base64.DEFAULT)) }
        } catch (failure: Exception) {
            input.close()
            throw failure
        }
        return input
    }

    companion object {
        internal val reads = AtomicInteger(0)
        private const val RED =
        "iVBORw0KGgoAAAANSUhEUgAAAMgAAAA8CAIAAACsOWLGAAAAzklEQVR4nO3OAQkAMBDEsPNvejPxUCiFCMjelpzj" +
        "B1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1Hi" +
        "B1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1Hi" +
        "B1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1HiB1H61y6z06ZnuvUAAAAASUVORK5CYII="
    }
}
