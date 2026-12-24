package vn.devt.billet.feature.suggestion

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class SuggestionField(val key: String) {
    Amount("amountMinor"),
    OccurredAt("occurredAt"),
    Merchant("merchant"),
    Category("categoryId"),
}

enum class SuggestionSource(val key: String) {
    User("user"),
    Ocr("ocr"),
    PersonalRule("personal_rule"),
    DefaultRule("default_rule"),
    DecisionModel("decision_model"),
    CaptureTime("capture_time"),
}

/** Điều đã xảy ra với giá trị của một trường, ghi vào `fieldProvenance` khi lưu. */
enum class FieldOutcome(val key: String) {
    /** Máy điền sẵn và người dùng chưa động tới; khi lưu được tính là `accepted`. */
    Prefilled("prefilled"),
    Accepted("accepted"),
    Edited("edited"),
    Entered("entered"),
    Cleared("cleared"),

    /** Trường đang trống và chỉ có gợi ý để chạm; không bao giờ được lưu. */
    Suggested("suggested"),
}

data class Provenance(
    val source: SuggestionSource,
    val outcome: FieldOutcome,
    val ruleId: String? = null,
    val choiceId: String? = null,
    val confidence: Double? = null,
)

/** Giá trị đề xuất cho một trường. Mọi trường dùng chuỗi: tiền là số nguyên minor, giờ là ISO instant. */
data class Candidate(
    val id: String,
    val field: SuggestionField,
    val value: String,
    val source: SuggestionSource,
    val confidence: Double,
    val ruleId: String? = null,
    val choiceId: String? = null,
)

@Serializable
data class Thresholds(val ocrAmount: Double, val personalRule: Double, val decisionCategory: Double)

@Serializable
data class DecisionImageConfig(
    val maxEdgePx: Int,
    val quality: Double,
    val retryQuality: Double,
    val targetBytes: Long,
    val maxBytes: Long,
)

@Serializable
data class SuggestionFeatures(
    val suggestions: Boolean,
    val ruleLearning: Boolean = false,
    val location: Boolean = false,
    /** Server chưa cấu hình mô hình thì bỏ qua `POST /expense-inferences`; OCR và quy tắc vẫn chạy. */
    val decision: Boolean = true,
)

@Serializable
data class ImageType(val key: String, val label: String, val description: String? = null)

@Serializable
data class PersonalChoice(
    val id: String,
    val label: String,
    val imageType: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
)

/** Phép AND trên các điều kiện có mặt; cần ít nhất một điều kiện. */
@Serializable
data class Conditions(
    val choiceId: String? = null,
    val imageType: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
)

@Serializable
data class Actions(
    val amountMinor: String? = null,
    val currency: String? = null,
    val categoryId: String? = null,
    val merchant: String? = null,
)

@Serializable
enum class RuleOrigin {
    @SerialName("default")
    Default,

    @SerialName("learned")
    Learned,

    @SerialName("user")
    User,
}

@Serializable
data class SuggestionRule(
    val id: String,
    val origin: RuleOrigin,
    val conditions: Conditions,
    val actions: Actions,
    val confidence: Double,
    val updatedAt: String = "",
)

/** Phản hồi của `GET /suggestion-config`. */
@Serializable
data class Snapshot(
    val etag: String? = null,
    val imageTypes: List<ImageType>,
    val choices: List<PersonalChoice>,
    val rules: List<SuggestionRule>,
    val defaultRules: List<SuggestionRule>,
    val thresholds: Thresholds,
    val decisionImage: DecisionImageConfig,
    val features: SuggestionFeatures,
)

@Serializable
data class InferenceChoice(val id: String, val confidence: Double)

@Serializable
data class InferenceResult(
    val id: String,
    val status: String,
    val reason: String? = null,
    val imageType: InferenceChoice? = null,
    val category: InferenceChoice? = null,
    val personalChoice: InferenceChoice? = null,
) {
    val succeeded get() = status == "succeeded"
}

data class OcrBox(val x: Double, val y: Double, val width: Double, val height: Double)

data class OcrLine(val text: String, val box: OcrBox? = null)

private val IsoMillis = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** ISO instant luôn có đủ mili giây, để so sánh chuỗi giữa các nguồn cho kết quả đúng. */
fun Instant.toIso(): String = IsoMillis.format(this)
