package org.vaachak.study.core

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Test

class MetadataIoTest {
    @Test fun acceptsInjectedDispatcher() = runTest {
        val owner = Thread.currentThread()
        val actual = metadataIo(StandardTestDispatcher(testScheduler)) { Thread.currentThread() }
        assertSame(owner, actual)
    }
}
