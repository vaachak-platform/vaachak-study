package org.vaachak.study.core

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.file.Files
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProductionEpubBoundaryTest {
    @Test fun admittedAndHostileFixtures() {
        val registry = InstrumentationRegistry.getInstrumentation()
        val scratch = Files.createTempDirectory(registry.targetContext.cacheDir.toPath(), "epub-boundary-").toFile()
        try {
            val result = BoundaryExercise.run(scratch) { registry.context.assets.open("s024d/$it") }
            check(result.size == 118 && result.distinct().size == 118)
        } finally { check(scratch.deleteRecursively()) }
    }
}
