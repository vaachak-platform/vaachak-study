package org.vaachak.study.core

import android.os.Message

/** Release contains no agent lookup or coverage-data export. */
internal object PdfWorkerCoverage : PdfCoverageObserver {
    override fun attach(request: Message, reply: Message, authorized: Boolean) = Unit
}
