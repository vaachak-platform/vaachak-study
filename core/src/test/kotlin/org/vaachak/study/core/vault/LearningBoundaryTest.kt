package org.vaachak.study.core.vault

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningBoundaryTest {
    @Test fun cardImportRejectsMalformedSyntaxAndInvalidFields() {
        val bad = listOf("", "{}", "[", "[1]", "[{}]", "[{}]x", "[{} {}]",
            """[{"front":1,"back":"B"}]""", """[{"front":[],"back":"B"}]""",
            """[{"front":" ","back":"B"}]""", """[{"front":"F","back":""}]""",
            """[{"front":"F","back":"B\x"}]""", """[{"front":"F","back":"B\u123"}]""",
            """[{"front":"F","back":"B\uZ000"}]""", """[{"front":"F","back":"B"""",
            "[{\"front\":\"F\",\"back\":\"B\nC\"}]",
            """[{"front":"F","back":"${"B".repeat(LearningLimits.TEXT + 1)}"}]""")
        bad.forEach { text -> assertThrows(IllegalArgumentException::class.java) { cards(text) } }
        val escaped = cards(""" [ { "front":"F\uAbCd", "back":"B\t\b\f\r\n\"\\\/" } ] """).single()
        assertEquals("F\uabcd", escaped.front)
        // Trimming is part of the import contract; interior control escapes remain intact.
        assertEquals("B\t\b\u000c\r\n\"\\/", escaped.back)
    }

    @Test fun streamFailuresAreNotSilentlyAccepted() {
        val stalled = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int) = 0
        }
        assertThrows(IllegalArgumentException::class.java) { LearningImport.cards(stalled) }
        assertThrows(CharacterCodingException::class.java) {
            LearningImport.cards(byteArrayOf(0xc3.toByte(), 0x28).inputStream())
        }
        assertThrows(IllegalArgumentException::class.java) { cards("""[{"front":"F\u0000","back":"B"}]""") }
        assertThrows(IllegalArgumentException::class.java) {
            cards("""[{"front":"F","back":"${"é".repeat(2050)}"}]""")
        }
    }

    @Test fun questionImportChecksTypesShapeAndEveryKey() {
        val single = jsonQuestion("single", "[\"A\",\"B\"]", "[0]")
        val bool = jsonQuestion("boolean", "[\"True\",\"False\"]", "[1]")
        assertEquals(QuestionType.SINGLE, questions(single).single().type)
        assertEquals(QuestionType.TRUE_FALSE, questions(bool).single().type)
        val invalid = listOf(jsonQuestion("free", "[\"A\",\"B\"]", "[0]"),
            jsonQuestion("single", "[\"A\"]", "[0]"), jsonQuestion("single", "[\"A\",\"B\"]", "[]"),
            jsonQuestion("single", "[1,2]", "[0]"), jsonQuestion("multi", "[\"A\",\"B\"]", "[\"0\"]"),
            jsonQuestion("single", "[\"A\",\"B\"]", "[0,1]"), jsonQuestion("boolean", "[\"True\",\"False\"]", "[0,1]"),
            jsonQuestion("single", "[\"A\",\"B\"]", "[999999999999999]"),
            jsonQuestion("single", "[\"A\",\"B\"]", "[-1]"),
            single.replace("\"options\":[\"A\",\"B\"]", "\"options\":0"),
            single.replace("\"topic\":\"T\",", ""),
            single.replace("\"explain\":\"E\"", "\"explain\":\"E\",\"extra\":0"),
            single.dropLast(1) + "," + single.drop(1))
        invalid.forEach { assertThrows(IllegalArgumentException::class.java) { questions(it) } }
    }

    @Test fun textScheduleSelectionAndEntryBoundaries() {
        assertEquals("x", LearningRules.text(" x ", 1))
        for (bad in listOf("", "ab", "é", "\u0000")) {
            assertThrows(IllegalArgumentException::class.java) { LearningRules.text(bad, 1) }
        }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(-1) }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(1, -1) }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(1, 366, 0) }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(1, 1) }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(1, 1, 2) }
        assertThrows(IllegalArgumentException::class.java) { CardSchedule(1, 1, -1) }
        assertThrows(IllegalArgumentException::class.java) { LearningEntry(UUID(0, 0), 1, LearningDeck("D")) }
        assertThrows(IllegalArgumentException::class.java) { LearningEntry(UUID.randomUUID(), 0, LearningDeck("D")) }
        val q = draft()
        LearningRules.selection(q, emptySet())
        assertThrows(IllegalArgumentException::class.java) { LearningRules.selection(q, setOf(0, 1)) }
        assertThrows(IllegalArgumentException::class.java) { LearningRules.selection(q, setOf(-1)) }
    }

    @Test fun deckRenamesCardMovesAndStaleOperations() {
        val ledger = LearningLedger(emptyList())
        ledger.deck("First")
        ledger.deck("Second")
        val first = ledger.snapshot.decks.single { (it.content as LearningDeck).name == "First" }
        val second = ledger.snapshot.decks.single { it.id != first.id }
        ledger.deck(" First ", first)
        assertThrows(VaultConflict::class.java) { ledger.deck("Stale", first) }
        assertThrows(IllegalArgumentException::class.java) { ledger.deck("Second", ledger.get(first.id, 2)) }
        ledger.card(first.id, CardDraft("Front", "Back"), 10)
        ledger.card(second.id, CardDraft("Front", "Other"), 10)
        val card = ledger.snapshot.cards.single { (it.content as LearningCard).deck == first.id }
        assertEquals(listOf(card.id), ledger.snapshot.due(10, first.id).map { it.id })
        assertThrows(IllegalArgumentException::class.java) {
            ledger.card(second.id, CardDraft("Front", "Back"), 10, card)
        }
        ledger.card(second.id, CardDraft("Moved", "Back"), 11, card)
        assertTrue(ledger.snapshot.due(11, first.id).isEmpty())
        ledger.delete(first.id, 2)
        assertEquals(1, ledger.snapshot.decks.size)
        assertThrows(IllegalArgumentException::class.java) { ledger.card(first.id, CardDraft("Lost", "B"), 12) }
        assertThrows(VaultReferenceUnavailable::class.java) { ledger.get(first.id, 2) }
    }

    @Test fun invalidRevisionAndRecordKindsCannotBeMutated() {
        val ledger = LearningLedger(emptyList())
        ledger.deck("D")
        val deck = ledger.snapshot.decks.single()
        ledger.question(draft())
        val question = ledger.snapshot.questions.single()
        assertThrows(IllegalArgumentException::class.java) { ledger.deck("Wrong", question) }
        assertThrows(VaultReferenceUnavailable::class.java) { ledger.card(deck.id, CardDraft("Q", "A"), 0, question) }
        assertThrows(VaultReferenceUnavailable::class.java) { ledger.question(draft("Other"), deck) }
        assertThrows(VaultReferenceUnavailable::class.java) { ledger.rate(question.id, 1, CardRating.GOOD, 0) }
        assertThrows(IllegalArgumentException::class.java) { ledger.question(draft(" q ")) }
        assertThrows(VaultConflict::class.java) { ledger.delete(question.id, 2) }
        assertThrows(VaultReferenceUnavailable::class.java) { ledger.deleteAttempt(UUID.randomUUID()) }
        val id = UUID.randomUUID()
        ledger.finish(id, listOf(question), listOf(setOf(0)), 0)
        val history = ledger.snapshot.attempts.getValue(id).single()
        assertThrows(IllegalArgumentException::class.java) { ledger.delete(history.id, history.revision) }
        ledger.delete(question.id, 1)
        assertEquals("Q", (ledger.snapshot.attempts.getValue(id).single().content as PracticeItem).question.prompt)
    }

    @Test fun incompleteAndMalformedAttemptsRejectBeforePublication() {
        val ledger = LearningLedger(emptyList())
        ledger.deck("D")
        ledger.question(draft())
        val q = ledger.snapshot.questions.single()
        val id = UUID.randomUUID()
        assertThrows(IllegalArgumentException::class.java) { ledger.finish(id, emptyList(), emptyList(), 0) }
        assertThrows(IllegalArgumentException::class.java) { ledger.finish(id, listOf(q), emptyList(), 0) }
        assertThrows(IllegalArgumentException::class.java) {
            ledger.finish(id, listOf(q, q), listOf(setOf(0), setOf(0)), 0)
        }
        assertThrows(IllegalArgumentException::class.java) { ledger.finish(id, listOf(q), listOf(emptySet()), 0) }
        assertThrows(VaultReferenceUnavailable::class.java) {
            ledger.finish(id, ledger.snapshot.decks, listOf(setOf(0)), 0)
        }
        assertTrue(ledger.snapshot.attempts.isEmpty())
    }

    @Test fun wireRejectsInvalidVersionTagAndTextLength() {
        val raw = LearningWire.encode(LearningDeck("Synthetic"))
        for ((offset, value) in listOf(0 to 2, 4 to 999, 8 to -1, 8 to Int.MAX_VALUE)) {
            val bad = raw.copyOf().also { ByteBuffer.wrap(it).putInt(offset, value) }
            assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(bad) }
        }
        assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(byteArrayOf()) }
        assertThrows(IllegalArgumentException::class.java) {
            LearningWire.decode(ByteArray(LearningLimits.MAX_RECORD_BYTES + 1))
        }
        val id = UUID.randomUUID()
        val card = LearningWire.encode(LearningCard(id, CardDraft("Q", "A"), CardSchedule(0)))
        val zero = card.copyOf().also { ByteBuffer.wrap(it).putLong(8, 0).putLong(16, 0) }
        assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(zero) }
        val invalidSource = card.copyOf().also { ByteBuffer.wrap(it).putInt(34, 2) }
        assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(invalidSource) }
        val invalidTime = card.copyOf().also { ByteBuffer.wrap(it).putLong(it.size - 8, -2) }
        assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(invalidTime) }
    }

    @Test fun wireRejectsInconsistentReviewAndPracticeSnapshots() {
        val id = UUID.randomUUID()
        val review = LearningReview(id, 1, CardRating.GOOD, 0, CardSchedule(0), CardSchedule(0))
        assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(LearningWire.encode(review)) }
        val entry = LearningEntry(id, 1, draft())
        val invalid = listOf(PracticeItem(id, -1, 1, entry, setOf(0), 0),
            PracticeItem(id, 0, 0, entry, setOf(0), 0), PracticeItem(id, 0, 1, entry, emptySet(), 0),
            PracticeItem(id, 0, 1, entry, setOf(0), -1))
        invalid.forEach {
            assertThrows(IllegalArgumentException::class.java) { LearningWire.decode(LearningWire.encode(it)) }
        }
        val saved = PracticeItem(id, 0, 1, entry, setOf(1), 0)
        assertFalse((LearningWire.decode(LearningWire.encode(saved)) as PracticeItem).correct)
    }

    private fun cards(text: String) = LearningImport.cards(text.byteInputStream())
    private fun questions(text: String) = LearningImport.questions(text.byteInputStream())
    private fun jsonQuestion(type: String, options: String, correct: String) =
        """[{"topic":"T","type":"$type","prompt":"Q","options":$options,"correct":$correct,"explain":"E"}]"""
    private fun draft(prompt: String = "Q") = QuestionDraft("T", QuestionType.SINGLE, prompt,
        QuestionChoices(listOf("A", "B"), setOf(0)), "E")
}
