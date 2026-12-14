package org.vaachak.reader.study

import android.os.Process
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.vault.TutorBlockKind

/** Host-directed seed is deliberately killed. Ordinary CI uses the self-contained Activity control. */
@RunWith(AndroidJUnit4::class)
class StudyTutorProcessProbeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun lessonProcessRecovery() = probe("lesson")
    @Test fun diagnosticProcessRecovery() = probe("diagnostic")

    private fun probe(kind: String) {
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("vaachakProcessPhase")
        val ui = NotesExercise(rule)
        when (phase) {
            null -> withNotesProfile(rule) {
                prepare(ui, kind)
                ui.click("tutor-save-leave")
                ui.awaitTag("screen-today")
                rule.activityRule.scenario.recreate()
                verifyRecovered(ui, kind)
            }
            "seed" -> {
                val nonce = nonce()
                val marker = marker(nonce)
                check(!marker.exists())
                awaitStudyText(rule, "Save goal")
                prepare(ui, kind)
                // Published selection is a post-commit view. Do not leave, lock or close the Activity.
                val temp = File(marker.parentFile, marker.name + ".tmp")
                temp.writeText("$nonce $kind ${Process.myPid()}\n")
                check(temp.renameTo(marker))
                check(CountDownLatch(1).await(KILL_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    "Host did not terminate the live synthetic process"
                }
            }
            "recover" -> {
                val nonce = nonce()
                val marker = marker(nonce)
                val fields = marker.readText().trim().split(" ")
                check(fields.size == 3 && fields[0] == nonce && fields[1] == kind)
                check(fields[2].toInt() != Process.myPid()) { "Process was not replaced" }
                verifyRecovered(ui, kind)
                // Retain only the new PID/nonce witness, not protected payloads.
                marker.writeText("$nonce $kind ${fields[2]} ${Process.myPid()}\n")
            }
            else -> error("Unknown synthetic probe phase")
        }
    }

    private fun nonce(): String = checkNotNull(InstrumentationRegistry.getArguments()
        .getString("vaachakProcessNonce")).also { check(it.matches(Regex("[0-9a-f]{32}"))) }

    private fun marker(nonce: String) = File(InstrumentationRegistry.getInstrumentation().targetContext
        .noBackupFilesDir, "s05-process-$nonce.txt")

    private fun prepare(ui: NotesExercise, kind: String) {
        createDiagnosticTopic(rule, ui)
        if (kind == "lesson") {
            authorLesson(ui)
            ui.click("tutor-lessons")
            ui.clickText("Synthetic topic")
            ui.click("tutor-start-lesson")
            ui.awaitText("Lesson · 1 of 1 · frozen revision 1")
            ui.click("tutor-lesson-answer-0")
        } else {
            ui.click("tutor-diagnostic")
            ui.clickText("Synthetic topic")
            ui.click("tutor-start-diagnostic")
            ui.awaitText("Diagnostic · 1 of 1")
            ui.click("tutor-diagnostic-answer-0")
        }
        ui.awaitText("Selected: A")
        assertRedacted(ui)
    }

    private fun authorLesson(ui: NotesExercise) {
        ui.click("tutor-lessons")
        ui.clickText("Synthetic topic")
        ui.click("tutor-edit-lesson")
        ui.click("tutor-block-0-kind-${TutorBlockKind.QUESTION.ordinal}")
        ui.type("tutor-block-0-text", "Synthetic review")
        ui.clickText("Synthetic prompt")
        ui.click("tutor-save-lesson")
        ui.awaitTag("tutor-lessons")
    }

    private fun assertRedacted(ui: NotesExercise) {
        ui.assertProtected()
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        rule.onNodeWithText("Correct: A").assertDoesNotExist()
    }

    private fun verifyRecovered(ui: NotesExercise, kind: String) {
        ui.awaitTag("nav-tutor")
        navigateTutorQa(rule, ui, "tutor")
        ui.awaitTag("tutor-enter")
        rule.onNodeWithText("Selected: A").assertDoesNotExist()
        rule.onNodeWithText("Synthetic prompt").assertDoesNotExist()
        ui.click("tutor-enter")
        ui.awaitText(if (kind == "lesson") "Lesson · 1 of 1 · frozen revision 1" else "Diagnostic · 1 of 1")
        ui.awaitText("Selected: A")
        assertRedacted(ui)
        if (kind == "lesson") finishLesson(ui) else finishDiagnostic(ui)
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    private fun finishLesson(ui: NotesExercise) {
        rule.onNodeWithTag("tutor-lesson-finish").assertIsNotEnabled()
        ui.click("tutor-lesson-check")
        ui.awaitText("Correct: A")
        ui.click("tutor-lesson-ack")
        ui.awaitText("Block acknowledged")
        ui.click("tutor-lesson-finish")
        ui.awaitText("Lesson completed · objectives acknowledged, not mastery")
        ui.click("tutor-completed")
        ui.awaitTag("tutor-lock")
    }

    private fun finishDiagnostic(ui: NotesExercise) {
        ui.click("tutor-diagnostic-submit")
        ui.click("tutor-diagnostic-confirm")
        ui.awaitText("Diagnostic submitted · 1 correct / 1")
        ui.click("tutor-diagnostic-done")
        ui.awaitTag("tutor-lock")
    }

    private companion object { const val KILL_TIMEOUT_SECONDS = 180L }
}
