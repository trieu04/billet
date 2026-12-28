package vn.devt.billet.feature.suggestion

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import vn.devt.billet.core.api.ApiClient
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.DecisionChoice
import vn.devt.billet.core.model.ExpenseRule
import vn.devt.billet.core.model.RuleActions
import vn.devt.billet.core.model.RuleConditions

/** Lựa chọn và quy tắc của tài khoản. Bản sửa mang theo `version`; version cũ nhận 409. */
class SuggestionRepository(private val api: ApiClient) {
    suspend fun choices(): List<DecisionChoice> = api.get("/decision-choices")
    suspend fun rules(): List<ExpenseRule> = api.get("/expense-rules")

    suspend fun saveChoice(current: DecisionChoice?, fields: JsonObjectBuilder.() -> Unit): DecisionChoice =
        save("/decision-choices", current?.id, current?.version, fields) { path, body, create ->
            if (create) api.post(path, body) else api.patch(path, body)
        }

    suspend fun saveRule(current: ExpenseRule?, fields: JsonObjectBuilder.() -> Unit): ExpenseRule =
        save("/expense-rules", current?.id, current?.version, fields) { path, body, create ->
            if (create) api.post(path, body) else api.patch(path, body)
        }

    suspend fun deleteChoice(id: String) = api.delete("/decision-choices/$id")
    suspend fun deleteRule(id: String) = api.delete("/expense-rules/$id")

    private suspend fun <T> save(
        path: String,
        id: String?,
        version: Int?,
        fields: JsonObjectBuilder.() -> Unit,
        send: suspend (String, JsonObject, Boolean) -> T,
    ): T {
        val body = buildJsonObject {
            fields()
            if (id != null) put("version", version)
        }
        return send(if (id == null) path else "$path/$id", body, id == null)
    }
}

val ImageTypeLabels = linkedMapOf(
    "receipt" to "Hóa đơn",
    "invoice" to "Hóa đơn VAT",
    "parking_ticket" to "Vé gửi xe",
    "transport_ticket" to "Vé di chuyển",
    "payment_screenshot" to "Ảnh chụp thanh toán",
    "food" to "Đồ ăn",
    "product" to "Sản phẩm",
    "other" to "Khác",
)

fun originLabel(origin: String) = when (origin) {
    "learned" -> "Học từ lịch sử"
    "user" -> "Bạn tạo"
    else -> "Mặc định"
}

/** Nhãn loại ảnh, ưu tiên danh sách của server khi có. */
fun imageTypeLabel(key: String, imageTypes: List<DecisionChoice> = emptyList()): String =
    imageTypes.find { it.key == key }?.label ?: ImageTypeLabels[key] ?: key

fun imageTypeOptions(imageTypes: List<DecisionChoice>): List<Pair<String, String>> =
    imageTypes.mapNotNull { item -> item.key?.let { it to item.label } }.ifEmpty { ImageTypeLabels.toList() }

fun describeConditions(
    conditions: RuleConditions,
    choices: List<DecisionChoice>,
    imageTypes: List<DecisionChoice>,
): String {
    val parts = listOfNotNull(
        conditions.choiceId?.let { id -> choices.find { it.id == id }?.let { "“${it.label}”" } ?: "Lựa chọn đã xóa" },
        conditions.imageType?.let { imageTypeLabel(it, imageTypes) },
        conditions.merchantKey?.let { "cửa hàng “$it”" },
        conditions.placeKey?.let { "tại một địa điểm" },
    )
    return if (parts.isEmpty()) "Không có điều kiện" else "Khi ${parts.joinToString(" · ")}"
}

fun describeActions(actions: RuleActions, categories: List<Category>): String {
    val parts = listOfNotNull(
        actions.amountMinor?.let { formatMoney(it, actions.currency ?: "VND") },
        actions.categoryId?.let { id -> categories.find { it.id == id }?.name ?: "Danh mục khác" },
        actions.merchant,
    )
    return if (parts.isEmpty()) "Không điền gì" else "Điền ${parts.joinToString(" · ")}"
}

data class RuleForm(
    val choiceId: String? = null,
    val imageType: String? = null,
    val merchantKey: String = "",
    /** Giữ từ quy tắc đang sửa; mã địa điểm không gõ tay được. */
    val placeKey: String? = null,
    val amount: String = "",
    val categoryId: String? = null,
    val merchant: String = "",
)

fun ExpenseRule?.toForm() = RuleForm(
    choiceId = this?.conditions?.choiceId,
    imageType = this?.conditions?.imageType,
    merchantKey = this?.conditions?.merchantKey.orEmpty(),
    placeKey = this?.conditions?.placeKey,
    amount = this?.actions?.amountMinor?.toString().orEmpty(),
    categoryId = this?.actions?.categoryId,
    merchant = this?.actions?.merchant.orEmpty(),
)

sealed interface RuleInput {
    data class Valid(val conditions: RuleConditions, val actions: RuleActions) : RuleInput
    data class Invalid(val error: String) : RuleInput
}

private val Separators = Regex("""[.,\s]""")
private val Digits = Regex("""[1-9]\d{0,17}""")

/** Body hợp lệ cho API, hoặc thông báo lỗi cho form. */
fun RuleForm.toInput(currency: String = "VND"): RuleInput {
    val conditions = RuleConditions(
        choiceId = choiceId,
        imageType = imageType,
        placeKey = placeKey,
        merchantKey = merchantKey.trim().ifEmpty { null },
    )
    if (conditions == RuleConditions()) return RuleInput.Invalid("Chọn ít nhất một điều kiện.")
    val digits = amount.replace(Separators, "")
    if (digits.isNotEmpty() && !Digits.matches(digits)) {
        return RuleInput.Invalid("Số tiền chỉ gồm chữ số và lớn hơn 0.")
    }
    val actions = RuleActions(
        amountMinor = digits.toLongOrNull(),
        currency = currency.takeIf { digits.isNotEmpty() },
        categoryId = categoryId,
        merchant = merchant.trim().ifEmpty { null },
    )
    if (actions == RuleActions()) return RuleInput.Invalid("Chọn ít nhất một giá trị để điền.")
    return RuleInput.Valid(conditions, actions)
}

/** API nhận điều kiện và giá trị dạng object, chỉ gồm những khoá có giá trị. */
fun RuleInput.Valid.write(builder: JsonObjectBuilder) = with(builder) {
    put(
        "conditions",
        buildJsonObject {
            conditions.choiceId?.let { put("choiceId", it) }
            conditions.imageType?.let { put("imageType", it) }
            conditions.placeKey?.let { put("placeKey", it) }
            conditions.merchantKey?.let { put("merchantKey", it) }
        },
    )
    put(
        "actions",
        buildJsonObject {
            actions.amountMinor?.let { put("amountMinor", it.toString()) }
            actions.currency?.let { put("currency", it) }
            actions.categoryId?.let { put("categoryId", it) }
            actions.merchant?.let { put("merchant", it) }
        },
    )
    Unit
}

internal fun JsonObjectBuilder.putOrNull(key: String, value: String?) {
    if (value == null) put(key, JsonNull) else put(key, value)
}
