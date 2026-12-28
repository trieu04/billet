package vn.devt.billet.feature.suggestion

import vn.devt.billet.core.format.parseInstant

/** Điều đã biết về ảnh hiện tại; giá trị vắng mặt không bao giờ khớp điều kiện. */
data class RuleContext(
    val choiceId: String? = null,
    val imageType: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
)

private const val RULE_CURRENCY = "VND"
private val RuleFields = listOf(SuggestionField.Amount, SuggestionField.Category, SuggestionField.Merchant)
private val AmountPattern = Regex("""[1-9]\d*""")

private val Conditions.count get() = listOfNotNull(choiceId, imageType, placeKey, merchantKey).size

fun ruleMatches(rule: SuggestionRule, context: RuleContext): Boolean {
    val conditions = rule.conditions
    fun ok(expected: String?, actual: String?) = expected == null || expected == actual
    return conditions.count > 0 &&
        ok(conditions.choiceId, context.choiceId) &&
        ok(conditions.imageType, context.imageType) &&
        ok(conditions.placeKey, context.placeKey) &&
        ok(conditions.merchantKey, context.merchantKey)
}

/** Quy tắc lớn hơn thắng: nhiều điều kiện hơn, nguồn gốc, độ tin cậy, rồi mới hơn. */
val RuleStrength: Comparator<SuggestionRule> = compareBy<SuggestionRule> { it.conditions.count }
    .thenBy { it.origin.ordinal }
    .thenBy { it.confidence }
    .thenBy { parseInstant(it.updatedAt)?.toEpochMilli() ?: 0 }
    // Phân định cuối cùng ổn định để kết quả không phụ thuộc thứ tự đầu vào.
    .thenByDescending { it.id }

private fun SuggestionRule.valueFor(field: SuggestionField): String? = when (field) {
    SuggestionField.Amount -> actions.amountMinor?.takeIf {
        origin != RuleOrigin.Default && actions.currency == RULE_CURRENCY && AmountPattern.matches(it)
    }
    SuggestionField.Category -> actions.categoryId?.ifEmpty { null }
    SuggestionField.Merchant -> actions.merchant?.trim()?.ifEmpty { null }?.takeIf { origin != RuleOrigin.Default }
    SuggestionField.OccurredAt -> null
}

/** Quy tắc thắng cho từng trường trong số các quy tắc khớp ngữ cảnh. */
fun evaluateRules(rules: List<SuggestionRule>, context: RuleContext): List<Candidate> {
    val matched = rules.filter { ruleMatches(it, context) }
    return RuleFields.mapNotNull { field ->
        val winner = matched.filter { it.valueFor(field) != null }.maxWithOrNull(RuleStrength) ?: return@mapNotNull null
        Candidate(
            id = "rule:${winner.id}:${field.key}",
            field = field,
            value = winner.valueFor(field)!!,
            source = if (winner.origin == RuleOrigin.Default) SuggestionSource.DefaultRule else SuggestionSource.PersonalRule,
            confidence = winner.confidence,
            ruleId = winner.id,
            choiceId = winner.conditions.choiceId,
        )
    }
}
