package vn.devt.billet.feature.suggestion

import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Ngân sách tính từ lúc có ảnh tới khi phiên ngừng nhận kết quả. */
const val SUGGESTION_BUDGET_MS = 8_000L

/** Dưới mức này server không gọi mô hình nữa, nên app không gửi ảnh đi. */
const val MIN_DECISION_BUDGET_MS = 1_000L

/** Thời gian chờ mã địa điểm trước khi gửi yêu cầu không kèm nó. */
const val PLACE_KEY_TIMEOUT_MS = 1_500L

/** Quy tắc có thể đổi cửa hàng, làm ngữ cảnh đổi theo; dừng sau số lượt này. */
private const val MAX_RULE_PASSES = 3
private val DefaultThresholds = Thresholds(ocrAmount = 0.8, personalRule = 0.7, decisionCategory = 0.6)

data class DecisionRequest(val image: File, val placeKey: String?, val deadlineMs: Long)

/** Phần chạm tới thiết bị và mạng; test thay bằng bản giả. */
interface PhotoSessionDeps {
    /** `null` khi OCR hỏng. */
    suspend fun recognizeText(photo: File): List<OcrLine>?

    /** `null` khi không ép được ảnh xuống dưới `maxBytes`. */
    suspend fun compress(photo: File, config: DecisionImageConfig): File?

    /** `null` khi lỗi; phiên không bao giờ thử lại. */
    suspend fun requestDecision(request: DecisionRequest): InferenceResult?

    /** `null` nếu chưa được cấp quyền vị trí từ trước hoặc chưa có vị trí. */
    suspend fun readPlaceKey(): String?
    fun now(): Instant
}

enum class Branch { Idle, Pending, Done, Failed, Skipped }

data class PhotoSessionState(
    val draft: Draft,
    val live: Boolean = true,
    val inference: InferenceResult? = null,
    val placeKey: String? = null,
    val ocr: Branch = Branch.Idle,
    val decision: Branch = Branch.Idle,
    val location: Branch = Branch.Idle,
) {
    val pending get() = live && (ocr == Branch.Pending || decision == Branch.Pending)
}

/**
 * Một lượt gợi ý cho một ảnh: OCR, nén ảnh → mô hình và mã địa điểm chạy song song, kết quả trộn vào
 * một bản nháp. Mọi thay đổi trạng thái diễn ra trên một luồng (dispatcher của [scope]).
 */
class PhotoSession(
    private val scope: CoroutineScope,
    private val deps: PhotoSessionDeps?,
    /** `null` khi nhập tay: bản nháp vẫn dùng được nhưng không nhánh nào chạy. */
    private val photo: File?,
    private val capturedAt: Instant,
    /** Thiếu snapshot nghĩa là chưa biết cài đặt của tài khoản, nên không chạy gì. */
    private val snapshot: Snapshot?,
) {
    private val thresholds = snapshot?.thresholds ?: DefaultThresholds
    private val rules = snapshot?.let { it.rules + it.defaultRules }.orEmpty()
    private val mutable = MutableStateFlow(PhotoSessionState(Draft(capturedAt)))
    val state: StateFlow<PhotoSessionState> = mutable.asStateFlow()

    private var work: Job? = null
    private var lastContext: RuleContext? = null
    val isPhoto get() = photo != null
    val choices get() = snapshot?.choices.orEmpty()

    private val live get() = mutable.value.live

    /** Chạy các nhánh. Gọi lại hoặc gọi sau khi phiên dừng không có tác dụng. */
    fun start() {
        if (work != null || !live) return
        val remaining = deps?.let { SUGGESTION_BUDGET_MS - elapsed(it) } ?: 0
        if (deps == null || photo == null || snapshot?.features?.suggestions != true || remaining <= 0) {
            stop()
            return
        }
        mutable.update { it.copy(draft = applyRules(it.draft)) }
        work = scope.launch {
            withTimeoutOrNull(remaining) {
                launch { runOcr(deps, photo) }
                val place = async { runLocation(deps, snapshot) }
                launch { runDecision(deps, photo, snapshot, place) }
            }
            stop()
        }
    }

    fun edit(field: SuggestionField, value: String?) = mutable.update {
        val edited = userEdit(it.draft, field, value)
        it.copy(draft = if (it.live) applyRules(edited) else edited)
    }

    fun apply(field: SuggestionField, candidateId: String) = mutable.update {
        val applied = applySuggestion(it.draft, field, candidateId)
        it.copy(draft = if (it.live && applied !== it.draft) applyRules(applied) else applied)
    }

    /** Dừng nhận kết quả: đã lưu, chụp lại, huỷ hoặc đăng xuất. */
    fun stop() {
        if (!live) return
        fun settle(branch: Branch) = if (branch == Branch.Pending || branch == Branch.Idle) Branch.Skipped else branch
        mutable.update {
            it.copy(live = false, ocr = settle(it.ocr), decision = settle(it.decision), location = settle(it.location))
        }
        work?.cancel()
    }

    /** Nhãn nguồn của giá trị máy đã điền, ví dụ "Từ hóa đơn". */
    fun sourceLabel(field: SuggestionField): String? {
        val draft = mutable.value.draft
        val entry = draft.provenance[field]?.takeIf { field in draft.values } ?: return null
        if (entry.outcome != FieldOutcome.Prefilled && entry.outcome != FieldOutcome.Accepted) return null
        return describeSource(entry.source, entry.choiceId, choices)
    }

    /** Trường bổ sung cho `POST /expenses`. [omitCategory] khi danh mục lưu không phải giá trị nháp. */
    fun writePayload(target: JsonObjectBuilder, omitCategory: Boolean) = with(target) {
        val current = mutable.value
        current.inference?.takeIf { it.succeeded }?.let { inference ->
            put("inferenceId", inference.id)
            inference.imageType?.let { put("imageType", it.id) }
            inference.personalChoice?.let { put("personalChoiceId", it.id) }
        }
        current.placeKey?.let { put("placeKey", it) }
        toMerchantKey(current.draft.values[SuggestionField.Merchant])?.let { put("merchantKey", it) }
        putJsonObject("fieldProvenance") {
            finalizeProvenance(current.draft).forEach { (field, entry) ->
                if (field == SuggestionField.Category && omitCategory) return@forEach
                putJsonObject(field.key) {
                    put("source", entry.source.key)
                    put("outcome", entry.outcome.key)
                    entry.ruleId?.let { put("ruleId", it) }
                    entry.choiceId?.let { put("choiceId", it) }
                    entry.confidence?.let { put("confidence", it) }
                }
            }
        }
        Unit
    }

    private fun elapsed(deps: PhotoSessionDeps) = Duration.between(capturedAt, deps.now()).toMillis()

    /** Quy tắc phụ thuộc lựa chọn, loại ảnh, địa điểm và cửa hàng; chỉ chạy lại khi chúng đổi. */
    private fun applyRules(draft: Draft): Draft {
        if (rules.isEmpty()) return draft
        var next = draft
        repeat(MAX_RULE_PASSES) {
            val inference = mutable.value.inference?.takeIf { it.succeeded }
            val context = RuleContext(
                choiceId = inference?.personalChoice?.id,
                imageType = inference?.imageType?.id,
                placeKey = mutable.value.placeKey,
                merchantKey = toMerchantKey(next.values[SuggestionField.Merchant]),
            )
            if (context == lastContext) return next
            lastContext = context
            next = merge(next, evaluateRules(rules, context), thresholds)
        }
        return next
    }

    private suspend fun runOcr(deps: PhotoSessionDeps, photo: File) {
        mutable.update { it.copy(ocr = Branch.Pending) }
        val lines = attempt { deps.recognizeText(photo) }
        if (lines == null) {
            mutable.update { it.copy(ocr = Branch.Failed) }
            return
        }
        val found = parseReceipt(lines, capturedAt).toCandidates()
        mutable.update { it.copy(draft = applyRules(merge(it.draft, found, thresholds)), ocr = Branch.Done) }
    }

    private suspend fun runLocation(deps: PhotoSessionDeps, snapshot: Snapshot): String? {
        if (!snapshot.features.location) {
            mutable.update { it.copy(location = Branch.Skipped) }
            return null
        }
        mutable.update { it.copy(location = Branch.Pending) }
        val placeKey = attempt { deps.readPlaceKey() }
        mutable.update {
            it.copy(placeKey = placeKey, location = if (placeKey == null) Branch.Failed else Branch.Done)
        }
        if (placeKey != null) mutable.update { it.copy(draft = applyRules(it.draft)) }
        return placeKey
    }

    private suspend fun runDecision(
        deps: PhotoSessionDeps,
        photo: File,
        snapshot: Snapshot,
        place: Deferred<String?>,
    ) {
        if (!snapshot.features.decision) {
            mutable.update { it.copy(decision = Branch.Skipped) }
            return
        }
        mutable.update { it.copy(decision = Branch.Pending) }
        var image: File? = null
        val result = try {
            image = attempt { deps.compress(photo, snapshot.decisionImage) }
            val placeKey = withTimeoutOrNull(PLACE_KEY_TIMEOUT_MS) { place.await() }
            val deadline = SUGGESTION_BUDGET_MS - elapsed(deps)
            if (image == null || deadline < MIN_DECISION_BUDGET_MS) {
                null
            } else {
                attempt { deps.requestDecision(DecisionRequest(image, placeKey, deadline)) }
            }
        } finally {
            image?.delete()
        }
        if (result?.succeeded != true) {
            mutable.update { it.copy(inference = result, decision = Branch.Failed) }
            return
        }
        mutable.update { it.copy(inference = result) }
        val category = result.category?.let {
            Candidate(
                id = "decision:${result.id}:categoryId",
                field = SuggestionField.Category,
                value = it.id,
                source = SuggestionSource.DecisionModel,
                confidence = it.confidence,
            )
        }
        mutable.update {
            it.copy(
                draft = applyRules(merge(it.draft, listOfNotNull(category), thresholds)),
                decision = Branch.Done,
            )
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}

/** Nhãn cạnh giá trị do máy đưa ra; `null` cho giá trị người dùng nhập và giờ chụp. */
fun describeSource(source: SuggestionSource, choiceId: String?, choices: List<PersonalChoice>): String? =
    when (source) {
        SuggestionSource.Ocr -> "Từ hóa đơn"
        SuggestionSource.PersonalRule ->
            choices.find { it.id == choiceId }?.let { "Như lần trước: ${it.label}" } ?: "Như lần trước"
        SuggestionSource.DefaultRule -> "Gợi ý mặc định"
        SuggestionSource.DecisionModel -> "Gợi ý"
        SuggestionSource.User, SuggestionSource.CaptureTime -> null
    }
