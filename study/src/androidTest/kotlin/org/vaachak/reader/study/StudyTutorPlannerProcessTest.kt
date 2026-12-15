package org.vaachak.reader.study

import android.os.Process
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The host stops the live synthetic app after publication of a committed selected response. */
@RunWith(AndroidJUnit4::class)
class StudyTutorPlannerProcessTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun acceptedPlanProcessRecovery() {
        val args = InstrumentationRegistry.getArguments()
        val ui = NotesExercise(rule)
        when (args.getString("vaachakProcessPhase")) {
            null -> withNotesProfile(rule) {
                prepare(ui)
                ui.click("tutor-save-leave")
                ui.awaitTag("screen-today")
                rule.activityRule.scenario.recreate()
                recover(ui)
            }
            "seed" -> seed(ui)
            "recover" -> recoverProbe(ui)
            else -> error("Unknown synthetic planner probe phase")
        }
    }

    private fun seed(ui: NotesExercise) {
        val nonce = nonce()
        val marker = marker(nonce)
        check(!marker.exists())
        awaitStudyText(rule, "Save goal")
        prepare(ui)
        val temp = File(marker.parentFile, marker.name + ".tmp")
        temp.writeText("$nonce plan ${Process.myPid()}\n")
        check(temp.renameTo(marker))
        check(CountDownLatch(1).await(KILL_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            "Host did not terminate the live synthetic planner process"
        }
    }

    private fun recoverProbe(ui: NotesExercise) {
        val nonce = nonce()
        val marker = marker(nonce)
        val fields = marker.readText().trim().split(" ")
        check(fields.size == 3 && fields[0] == nonce && fields[1] == "plan")
        check(fields[2].toInt() != Process.myPid())
        recover(ui)
        marker.writeText("$nonce plan ${fields[2]} ${Process.myPid()}\n")
    }

    private fun nonce() = checkNotNull(InstrumentationRegistry.getArguments()
        .getString("vaachakProcessNonce")).also { check(it.matches(Regex("[0-9a-f]{32}"))) }

    private fun marker(nonce: String) = File(InstrumentationRegistry.getInstrumentation().targetContext
        .noBackupFilesDir, "s05-process-$nonce.txt")

    private fun prepare(ui: NotesExercise) {
        createDiagnosticTopic(rule, ui)
        ui.click("tutor-planner")
        ui.type("tutor-plan-minutes", "5")
        ui.click("tutor-plan-preview")
        ui.click("tutor-plan-accept")
        ui.awaitText("0 / 1 tasks complete · 0 estimated minutes")
        ui.click("tutor-plan-start-0")
        ui.awaitText("Diagnostic · 1 of 1")
        ui.click("tutor-diagnostic-answer-0")
        ui.awaitText("Selected: A")
        assertTutorTransitionRedacted(rule, "planner-process")
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
    }

    private fun recover(ui: NotesExercise) {
        ui.awaitTag("nav-tutor")
        navigateTutorQa(rule, ui, "tutor")
        ui.awaitTag("tutor-enter")
        rule.onNodeWithText("Synthetic prompt").assertDoesNotExist()
        rule.onNodeWithText("Selected: A").assertDoesNotExist()
        ui.click("tutor-enter")
        ui.awaitText("Diagnostic · 1 of 1")
        ui.awaitText("Selected: A")
        assertTutorTransitionRedacted(rule, "planner-process")
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        ui.click("tutor-diagnostic-submit")
        ui.click("tutor-diagnostic-confirm")
        ui.awaitText("Diagnostic submitted · 1 correct / 1")
        ui.click("tutor-diagnostic-done")
        ui.click("tutor-planner")
        ui.awaitText("1 / 1 tasks complete · 2 estimated minutes")
        ui.click("tutor-plan-save-progress")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    private companion object { const val KILL_TIMEOUT_SECONDS = 180L }
}
