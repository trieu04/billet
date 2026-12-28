package vn.devt.billet.feature.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val context = RuleContext(choiceId = "choice-a", placeKey = "w3gvk1c")
    private val amountOnly = Actions(amountMinor = "1000", currency = "VND")

    private fun rule(
        id: String,
        origin: RuleOrigin = RuleOrigin.Learned,
        conditions: Conditions = Conditions(choiceId = "choice-a"),
        actions: Actions = Actions(amountMinor = "5000", currency = "VND", categoryId = "transport"),
        confidence: Double = 0.8,
        updatedAt: String = "2026-10-01T00:00:00.000Z",
    ) = SuggestionRule(id, origin, conditions, actions, confidence, updatedAt)

    @Test
    fun everyConditionMustMatch() {
        val parking = rule("r", conditions = Conditions(imageType = "parking_ticket", placeKey = "w3gvk1c"))
        assertTrue(ruleMatches(parking, RuleContext(imageType = "parking_ticket", placeKey = "w3gvk1c")))
        assertFalse(ruleMatches(parking, RuleContext(imageType = "parking_ticket", placeKey = "w3gvk1d")))
        assertFalse(ruleMatches(parking, RuleContext(imageType = "parking_ticket")))
        assertFalse(ruleMatches(rule("r", conditions = Conditions()), context))
    }

    @Test
    fun returnsOneCandidatePerFilledField() {
        val expected = Candidate(
            "rule:r1:amountMinor", SuggestionField.Amount, "5000", SuggestionSource.PersonalRule, 0.8, "r1", "choice-a",
        )
        assertEquals(
            listOf(
                expected,
                expected.copy(id = "rule:r1:categoryId", field = SuggestionField.Category, value = "transport"),
            ),
            evaluateRules(listOf(rule("r1")), context),
        )
        assertTrue(evaluateRules(listOf(rule("r1")), RuleContext(choiceId = "other")).isEmpty())
    }

    @Test
    fun strongerRulesWinWhateverTheOrder() {
        fun winner(vararg rules: SuggestionRule): String? {
            val ids = listOf(rules.toList(), rules.reversed()).map { evaluateRules(it, context).first().ruleId }
            assertEquals(ids[0], ids[1])
            return ids[0]
        }
        val specific = Conditions(choiceId = "choice-a", placeKey = "w3gvk1c")
        assertEquals(
            "specific",
            winner(rule("general", RuleOrigin.User, confidence = 1.0), rule("specific", conditions = specific, confidence = 0.6)),
        )
        assertEquals(
            "user",
            winner(rule("learned", confidence = 0.99), rule("user", RuleOrigin.User, confidence = 0.5)),
        )
        assertEquals("high", winner(rule("high", confidence = 0.9), rule("low", confidence = 0.7)))
        assertEquals(
            "newer",
            winner(rule("older", updatedAt = "2026-10-10T00:00:00Z"), rule("newer", updatedAt = "2026-10-20T00:00:00Z")),
        )
        assertEquals("a", winner(rule("a"), rule("b")))
    }

    @Test
    fun picksEachFieldIndependently() {
        val place = rule("amount", conditions = Conditions("choice-a", placeKey = "w3gvk1c"), actions = amountOnly)
        val category = rule("category", RuleOrigin.User, actions = Actions(categoryId = "transport"))
        assertEquals(
            listOf(SuggestionField.Amount to "amount", SuggestionField.Category to "category"),
            evaluateRules(listOf(place, category), context).map { it.field to it.ruleId },
        )
    }

    @Test
    fun defaultRulesOnlySuggestACategory() {
        val conditions = Conditions(imageType = "parking_ticket")
        val fallback = rule(
            "default", RuleOrigin.Default, conditions, Actions("9999", "VND", "transport", "Bãi xe"), 1.0,
        )
        val parking = RuleContext(imageType = "parking_ticket")
        val candidate = evaluateRules(listOf(fallback), parking).single()
        assertEquals(SuggestionSource.DefaultRule, candidate.source)
        assertEquals("transport", candidate.value)
        assertNull(candidate.choiceId)

        val learned = rule("learned", conditions = conditions, actions = Actions(categoryId = "other"), confidence = 0.7)
        assertEquals("learned", evaluateRules(listOf(fallback, learned), parking).single().ruleId)
    }

    @Test
    fun ignoresAmountsItCannotTrust() {
        listOf(Actions("5.000", "VND"), Actions("5000"), Actions("5000", "USD")).forEach {
            assertTrue(evaluateRules(listOf(rule("bad", actions = it)), context).isEmpty())
        }
        val merchant = rule("m", actions = Actions("58000", "VND", merchant = " Highlands Coffee "))
        assertEquals(listOf("58000", "Highlands Coffee"), evaluateRules(listOf(merchant), context).map { it.value })
    }
}
