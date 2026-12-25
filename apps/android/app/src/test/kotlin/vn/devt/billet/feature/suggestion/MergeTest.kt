package vn.devt.billet.feature.suggestion

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.devt.billet.feature.suggestion.SuggestionField.Amount
import vn.devt.billet.feature.suggestion.SuggestionField.Category
import vn.devt.billet.feature.suggestion.SuggestionField.Merchant
import vn.devt.billet.feature.suggestion.SuggestionField.OccurredAt
import vn.devt.billet.feature.suggestion.SuggestionSource.CaptureTime
import vn.devt.billet.feature.suggestion.SuggestionSource.DecisionModel
import vn.devt.billet.feature.suggestion.SuggestionSource.DefaultRule
import vn.devt.billet.feature.suggestion.SuggestionSource.Ocr
import vn.devt.billet.feature.suggestion.SuggestionSource.PersonalRule
import vn.devt.billet.feature.suggestion.SuggestionSource.User

class MergeTest {
    private val thresholds = Thresholds(ocrAmount = 0.8, personalRule = 0.7, decisionCategory = 0.6)
    private val draft = Draft(CaptureInstant)
    private var counter = 0

    private fun candidate(
        field: SuggestionField,
        source: SuggestionSource,
        value: String,
        confidence: Double = 0.95,
        ruleId: String? = null,
        choiceId: String? = null,
    ) = Candidate("c${++counter}", field, value, source, confidence, ruleId, choiceId)

    private fun Draft.with(vararg candidates: Candidate) = merge(this, candidates.toList(), thresholds)
    private fun Draft.pendingValues(field: SuggestionField) = pending(field).map { it.value }

    private val fillable = mapOf(
        Amount to listOf(Ocr, PersonalRule, DefaultRule),
        Merchant to listOf(Ocr, PersonalRule),
        Category to listOf(PersonalRule, DecisionModel, DefaultRule),
    )

    private fun valueFor(field: SuggestionField, index: Int) = if (field == Amount) "${index + 1}000" else "v$index"

    @Test
    fun startsWithTheCaptureTime() {
        assertEquals(mapOf(OccurredAt to CaptureInstant.toIso()), draft.values)
        assertEquals(Provenance(CaptureTime, FieldOutcome.Prefilled), draft.provenance[OccurredAt])
        assertFalse(draft.locked)
    }

    @Test
    fun strongerSourcesReplaceWeakerOnesOnly() = fillable.forEach { (field, sources) ->
        val rising = sources.reversed().foldIndexed(draft) { index, state, source ->
            state.with(candidate(field, source, valueFor(field, index)))
        }
        assertEquals(sources.first(), rising.provenance[field]?.source)
        assertEquals(valueFor(field, sources.lastIndex), rising.values[field])

        val falling = sources.foldIndexed(draft) { index, state, source ->
            state.with(candidate(field, source, valueFor(field, index)))
        }
        assertEquals(sources.first(), falling.provenance[field]?.source)
        assertEquals(valueFor(field, 0), falling.values[field])
        assertTrue(falling.pending(field).isEmpty())
    }

    @Test
    fun rejectsSourcesThatCannotFillAField() {
        assertEquals(-1, priorityOf(Amount, DecisionModel))
        val state = draft.with(candidate(Amount, DecisionModel, "5000"), candidate(Merchant, DefaultRule, "Quán A"))
        assertSame(draft, state)
    }

    @Test
    fun equalSourcesOfferAnAlternative() {
        val state = draft.with(candidate(Category, PersonalRule, "food", 0.9), candidate(Category, PersonalRule, "transport"))
        assertEquals("food", state.values[Category])
        assertEquals(listOf("transport"), state.pendingValues(Category))
    }

    @Test
    fun sameValueFromAStrongerSourceUpgradesProvenance() {
        val state = draft.with(
            candidate(Category, DefaultRule, "food", 0.5, "d1"),
            candidate(Category, PersonalRule, "food", 0.9, "p1"),
        )
        assertEquals(Provenance(PersonalRule, FieldOutcome.Prefilled, "p1", confidence = 0.9), state.provenance[Category])
    }

    @Test
    fun thresholdsDecidePrefillOrSuggest() = listOf(
        Triple(Amount, Ocr, 0.8),
        Triple(Amount, PersonalRule, 0.7),
        Triple(Category, PersonalRule, 0.7),
        Triple(Category, DecisionModel, 0.6),
    ).forEach { (field, source, threshold) ->
        val at = draft.with(candidate(field, source, "5000", threshold))
        assertEquals("5000", at.values[field])
        assertEquals(FieldOutcome.Prefilled, at.provenance[field]?.outcome)

        val below = draft.with(candidate(field, source, "5000", threshold - 0.01))
        assertNull(below.values[field])
        assertEquals(listOf("5000"), below.pendingValues(field))
        assertEquals(FieldOutcome.Suggested, below.provenance[field]?.outcome)
    }

    @Test
    fun pendingAlternativesFollowTheirStrength() {
        val kept = draft.with(candidate(Amount, Ocr, "60000", 0.5), candidate(Amount, PersonalRule, "5000", 0.8))
        assertEquals("5000", kept.values[Amount])
        assertEquals(listOf("60000"), kept.pendingValues(Amount))

        val dropped = draft.with(candidate(Amount, PersonalRule, "5000", 0.5), candidate(Amount, Ocr, "58000", 0.9))
        assertEquals("58000", dropped.values[Amount])
        assertTrue(dropped.pending(Amount).isEmpty())
    }

    @Test
    fun receiptDateMustBeWithinThirtyDaysBeforeCapture() {
        fun at(offset: Duration) =
            draft.with(candidate(OccurredAt, Ocr, CaptureInstant.plus(offset).toIso(), 0.9))
        listOf(Duration.ZERO, Duration.ofDays(-2), Duration.ofDays(-30)).forEach {
            assertEquals(CaptureInstant.plus(it).toIso(), at(it).values[OccurredAt])
            assertEquals(Ocr, at(it).provenance[OccurredAt]?.source)
        }
        listOf(Duration.ofMinutes(1), Duration.ofDays(-30).minusMillis(1), Duration.ofDays(-90)).forEach {
            assertEquals(CaptureInstant.toIso(), at(it).values[OccurredAt])
            assertEquals(Ocr, at(it).pending(OccurredAt).single().source)
        }
        assertSame(draft, draft.with(candidate(OccurredAt, Ocr, "tomorrow", 0.9)))
    }

    @Test
    fun touchingTheDraftStopsAutofill() {
        assertTrue(userEdit(draft, Amount, "").locked)
        val prefilled = draft.with(candidate(Amount, PersonalRule, "5000", 0.8))
        assertFalse(prefilled.locked)
        val state = userEdit(prefilled, Merchant, "Quán A").with(
            candidate(Amount, Ocr, "58000", 0.99),
            candidate(Category, PersonalRule, "food", 0.99),
            candidate(Merchant, Ocr, "Highlands", 0.99),
        )
        assertEquals(mapOf(OccurredAt to CaptureInstant.toIso(), Merchant to "Quán A", Amount to "5000"), state.values)
        assertEquals(listOf("58000"), state.pendingValues(Amount))
        assertEquals(listOf("food"), state.pendingValues(Category))
        assertEquals(listOf("Highlands"), state.pendingValues(Merchant))
    }

    @Test
    fun applyingASuggestionAcceptsIt() {
        val pending = draft.with(candidate(Category, PersonalRule, "food", 0.5, "r1"))
        val state = applySuggestion(pending, Category, pending.pending(Category).single().candidateId)
        assertEquals("food", state.values[Category])
        assertEquals(Provenance(PersonalRule, FieldOutcome.Accepted, "r1", confidence = 0.5), state.provenance[Category])
        assertTrue(state.pending(Category).isEmpty() && state.locked)
        assertSame(draft, applySuggestion(draft, Category, "missing"))

        val two = userEdit(draft, Merchant, "x")
            .with(candidate(Amount, Ocr, "58000", 0.9), candidate(Amount, PersonalRule, "5000", 0.8))
        val applied = applySuggestion(two, Amount, two.pending(Amount).first().candidateId)
        assertEquals("58000", applied.values[Amount])
        assertEquals(listOf("5000"), applied.pendingValues(Amount))
    }

    @Test
    fun recordsWhatTheUserDid() {
        val machine = draft.with(candidate(Amount, Ocr, "58000", 0.9))
        val edited = userEdit(machine, Amount, "60000")
        assertEquals(Provenance(User, FieldOutcome.Edited), edited.provenance[Amount])
        assertEquals(FieldOutcome.Edited, userEdit(edited, Amount, "61000").provenance[Amount]?.outcome)
        assertEquals(Provenance(User, FieldOutcome.Cleared), userEdit(machine, Amount, "  ").provenance[Amount])
        assertEquals(FieldOutcome.Accepted, userEdit(machine, Amount, "58000").provenance[Amount]?.outcome)

        val entered = userEdit(draft, Amount, " 45000 ")
        assertEquals("45000", entered.values[Amount])
        assertEquals(Provenance(User, FieldOutcome.Entered), entered.provenance[Amount])

        val untouched = userEdit(draft, Merchant, null)
        assertTrue(untouched.locked)
        assertNull(untouched.provenance[Merchant])

        val suggested = draft.with(candidate(Amount, Ocr, "58000", 0.5))
        assertNull(finalizeProvenance(suggested)[Amount])
        assertTrue(userEdit(suggested, Amount, "58000").pending(Amount).isEmpty())
    }

    @Test
    fun eachCandidateIsProcessedOnce() {
        val first = candidate(Amount, Ocr, "58000", 0.9)
        val once = draft.with(first)
        assertSame(once, once.with(first))
        val edited = userEdit(once, Amount, "60000")
        assertSame(edited, edited.with(first))
    }

    @Test
    fun ignoresInvalidValues() = assertSame(
        draft,
        draft.with(
            candidate(Amount, Ocr, "58.000"),
            candidate(Amount, Ocr, "-5"),
            candidate(Amount, Ocr, "0"),
            candidate(Merchant, Ocr, "   "),
            candidate(Category, PersonalRule, "food", Double.NaN),
        ),
    )

    @Test
    fun finalProvenanceCountsKeptMachineValuesAsAccepted() {
        val state = userEdit(
            draft.with(candidate(Amount, Ocr, "58000", 0.9), candidate(Category, PersonalRule, "food", 0.9)),
            Category,
            "drink",
        )
        assertEquals(
            mapOf(
                Amount to Provenance(Ocr, FieldOutcome.Accepted, confidence = 0.9),
                OccurredAt to Provenance(CaptureTime, FieldOutcome.Accepted),
                Category to Provenance(User, FieldOutcome.Edited),
            ),
            finalizeProvenance(state),
        )
    }
}
