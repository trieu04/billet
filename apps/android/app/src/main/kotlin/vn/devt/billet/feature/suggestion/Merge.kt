package vn.devt.billet.feature.suggestion

import java.time.Duration
import java.time.Instant
import vn.devt.billet.core.format.parseInstant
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

// Bộ trộn thuần cho bản nháp khoản chi: mọi hàm trả về bản nháp mới và không sửa đầu vào.

/** Nguồn ưu tiên theo trường, mạnh nhất đứng trước. Nguồn vắng mặt không bao giờ điền trường đó. */
val FieldPriority: Map<SuggestionField, List<SuggestionSource>> = mapOf(
    Amount to listOf(User, Ocr, PersonalRule, DefaultRule),
    OccurredAt to listOf(User, Ocr, CaptureTime),
    Merchant to listOf(User, Ocr, PersonalRule),
    Category to listOf(User, PersonalRule, DecisionModel, DefaultRule),
)

private const val OCR_DATE_THRESHOLD = 0.6
private const val OCR_MERCHANT_THRESHOLD = 0.6
private val OcrDateWindow: Duration = Duration.ofDays(30)
private val PositiveInteger = Regex("""[1-9]\d*""")

/** Giá trị máy đưa ra để chạm áp dụng, chưa ghi vào bản nháp. */
data class PendingSuggestion(
    val candidateId: String,
    val source: SuggestionSource,
    val value: String,
    val confidence: Double,
    val ruleId: String? = null,
    val choiceId: String? = null,
)

data class Draft(
    val captureTime: Instant,
    /** Bật từ lần sửa, xoá hay chọn đầu tiên. Chỉ focus thì không khoá. */
    val locked: Boolean = false,
    val values: Map<SuggestionField, String> = mapOf(OccurredAt to captureTime.toIso()),
    val provenance: Map<SuggestionField, Provenance> =
        mapOf(OccurredAt to Provenance(CaptureTime, FieldOutcome.Prefilled)),
    val suggestions: Map<SuggestionField, List<PendingSuggestion>> = emptyMap(),
    val processed: Set<String> = emptySet(),
) {
    fun pending(field: SuggestionField): List<PendingSuggestion> = suggestions[field].orEmpty()
}

/** Số lớn hơn là mạnh hơn; `-1` khi nguồn không được điền trường này. */
fun priorityOf(field: SuggestionField, source: SuggestionSource): Int {
    val order = FieldPriority.getValue(field)
    val index = order.indexOf(source)
    return if (index == -1) -1 else order.size - index
}

fun thresholdFor(field: SuggestionField, source: SuggestionSource, thresholds: Thresholds): Double = when (source) {
    Ocr -> when (field) {
        Amount -> thresholds.ocrAmount
        OccurredAt -> OCR_DATE_THRESHOLD
        else -> OCR_MERCHANT_THRESHOLD
    }
    PersonalRule -> thresholds.personalRule
    DecisionModel -> thresholds.decisionCategory
    DefaultRule, CaptureTime, User -> 0.0
}

fun merge(draft: Draft, candidates: List<Candidate>, thresholds: Thresholds): Draft =
    candidates.fold(draft) { current, candidate -> applyCandidate(current, candidate, thresholds) }

/** Người dùng gõ, xoá hoặc chọn giá trị. Chuỗi trống nghĩa là xoá trường. */
fun userEdit(draft: Draft, field: SuggestionField, value: String?): Draft {
    val text = value?.trim().orEmpty()
    val current = draft.values[field]
    val previous = draft.provenance[field]
    val hadMachineValue = current != null && previous != null && previous.source != User

    val provenance = when {
        text.isEmpty() -> if (current == null) previous else Provenance(User, FieldOutcome.Cleared)
        hadMachineValue && text == current -> previous.copy(outcome = FieldOutcome.Accepted)
        hadMachineValue || (previous?.source == User && previous.outcome == FieldOutcome.Edited) ->
            Provenance(User, FieldOutcome.Edited)
        else -> Provenance(User, FieldOutcome.Entered)
    }
    return draft.copy(
        locked = true,
        values = if (text.isEmpty()) draft.values - field else draft.values + (field to text),
        provenance = if (provenance == null) draft.provenance else draft.provenance + (field to provenance),
        suggestions = draft.suggestions + (field to draft.pending(field).filter { it.value != text }),
    ).withSuggestedProvenance()
}

/** Người dùng chạm một gợi ý. Gợi ý không còn thì bản nháp giữ nguyên. */
fun applySuggestion(draft: Draft, field: SuggestionField, candidateId: String): Draft {
    val pending = draft.pending(field).find { it.candidateId == candidateId } ?: return draft
    return draft.copy(
        locked = true,
        values = draft.values + (field to pending.value),
        provenance = draft.provenance + (field to pending.provenance(FieldOutcome.Accepted)),
        suggestions = draft.suggestions + (field to draft.pending(field).filter { it.value != pending.value }),
    ).withSuggestedProvenance()
}

/** Nguồn gốc gửi khi lưu: giá trị máy điền mà người dùng để nguyên được tính là `accepted`. */
fun finalizeProvenance(draft: Draft): Map<SuggestionField, Provenance> = draft.provenance
    .filterValues { it.outcome != FieldOutcome.Suggested }
    .mapValues { (_, entry) ->
        if (entry.outcome == FieldOutcome.Prefilled) entry.copy(outcome = FieldOutcome.Accepted) else entry
    }

private fun applyCandidate(draft: Draft, candidate: Candidate, thresholds: Thresholds): Draft {
    val (id, field, _, source) = candidate
    if (id in draft.processed) return draft
    val priority = priorityOf(field, source)
    if (priority < 0 || !candidate.confidence.isFinite()) return draft
    val value = normalizeValue(field, candidate.value) ?: return draft

    val seen = draft.copy(processed = draft.processed + id)
    val current = draft.values[field]
    val currentSource = if (current == null) null else draft.provenance[field]?.source

    // Khi người dùng đã động vào bản nháp, giá trị máy chỉ được đề nghị chứ không tự điền.
    if (draft.locked || currentSource == User) return suggest(seen, candidate, value)

    val currentPriority = currentSource?.let { priorityOf(field, it) } ?: -1
    if (priority < currentPriority) return seen

    val qualifies = candidate.confidence >= thresholdFor(field, source, thresholds) &&
        isOcrDateAllowed(candidate, value, draft.captureTime)
    return when {
        value == current && (!qualifies || priority == currentPriority) -> seen
        !qualifies -> suggest(seen, candidate, value)
        current == null || priority > currentPriority -> prefill(seen, candidate, value, priority)
        else -> suggest(seen, candidate, value)
    }
}

private fun normalizeValue(field: SuggestionField, raw: String): String? {
    val value = raw.trim()
    return when (field) {
        Amount -> value.takeIf(PositiveInteger::matches)
        OccurredAt -> parseInstant(value)?.toIso()
        else -> value.ifEmpty { null }
    }
}

private fun isOcrDateAllowed(candidate: Candidate, value: String, captureTime: Instant): Boolean {
    if (candidate.field != OccurredAt || candidate.source != Ocr) return true
    val time = parseInstant(value) ?: return false
    return time <= captureTime && time >= captureTime - OcrDateWindow
}

private fun PendingSuggestion.provenance(outcome: FieldOutcome) =
    Provenance(source, outcome, ruleId, choiceId, confidence)

private fun Candidate.pending(value: String) =
    PendingSuggestion(id, source, value, confidence, ruleId, choiceId)

private fun prefill(draft: Draft, candidate: Candidate, value: String, priority: Int): Draft {
    val field = candidate.field
    // Lựa chọn yếu hơn giá trị mới chỉ gây nhiễu; lựa chọn mạnh hơn vẫn để lại cho người dùng chạm.
    val kept = draft.pending(field).filter { it.value != value && priorityOf(field, it.source) > priority }
    return draft.copy(
        values = draft.values + (field to value),
        provenance = draft.provenance +
            (field to candidate.pending(value).provenance(FieldOutcome.Prefilled)),
        suggestions = draft.suggestions + (field to kept),
    ).withSuggestedProvenance()
}

private fun suggest(draft: Draft, candidate: Candidate, value: String): Draft {
    val field = candidate.field
    if (draft.values[field] == value) return draft
    val existing = draft.pending(field)
    val duplicate = existing.find { it.value == value }
    if (duplicate != null && priorityOf(field, duplicate.source) >= priorityOf(field, candidate.source)) return draft
    val list = (existing.filter { it.value != value } + candidate.pending(value)).sortedWith(
        compareByDescending<PendingSuggestion> { priorityOf(field, it.source) }.thenByDescending { it.confidence },
    )
    return draft.copy(suggestions = draft.suggestions + (field to list)).withSuggestedProvenance()
}

/** Trường trống có gợi ý chờ thì mang trạng thái `suggested`; mọi trạng thái khác được giữ. */
private fun Draft.withSuggestedProvenance(): Draft {
    val next = provenance.toMutableMap()
    for (field in SuggestionField.entries) {
        if (field in values) continue
        val entry = next[field]
        if (entry != null && entry.outcome != FieldOutcome.Suggested) continue
        val best = pending(field).firstOrNull()
        if (best != null) next[field] = best.provenance(FieldOutcome.Suggested) else next.remove(field)
    }
    return copy(provenance = next)
}
