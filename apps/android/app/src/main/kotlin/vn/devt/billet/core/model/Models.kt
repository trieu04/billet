package vn.devt.billet.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** API trả tiền theo đơn vị nhỏ nhất dưới dạng chuỗi để không mất độ chính xác ở client JavaScript. */
object MinorSerializer : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("Minor", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder) = decoder.decodeString().toLong()
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(value.toString())
}

typealias Minor = @Serializable(with = MinorSerializer::class) Long

@Serializable
data class User(
    val id: String,
    val username: String = "",
    val email: String = "",
    val displayName: String = "",
)

@Serializable
data class AuthResponse(
    val accessToken: String = "",
    val refreshToken: String? = null,
    val user: User? = null,
    val requiresMfa: Boolean = false,
)

@Serializable
data class Category(
    val id: String,
    val code: String = "",
    val name: String,
    val color: String = "#E6DFD4",
    val icon: String = "",
    val sortOrder: Int = 0,
    val usageCount: Int = 0,
    val isCustom: Boolean = false,
)

@Serializable
data class FieldProvenance(
    val source: String,
    val ruleId: String? = null,
    val choiceId: String? = null,
    val confidence: Double? = null,
    val outcome: String = "accepted",
)

@Serializable
data class Expense(
    val id: String,
    val amountMinor: Minor,
    val currency: String,
    val occurredAt: String,
    val occurredTimezone: String = "Asia/Ho_Chi_Minh",
    val categoryId: String,
    val mediaAssetId: String? = null,
    val caption: String? = null,
    val merchant: String? = null,
    val location: String? = null,
    val inferenceId: String? = null,
    val imageType: String? = null,
    val personalChoiceId: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
    val fieldProvenance: Map<String, FieldProvenance>? = null,
    val version: Int = 1,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class CurrencyTotal(val currency: String, val totalMinor: Minor, val count: Int)

@Serializable
data class ExpenseList(
    val data: List<Expense>,
    val nextCursor: String? = null,
    val totals: List<CurrencyTotal> = emptyList(),
)

@Serializable
data class CalendarDay(
    val date: String,
    val totalMinor: Minor,
    val count: Int,
    val representativeMediaId: String? = null,
    val mediaAssetIds: List<String> = emptyList(),
)

@Serializable
data class CalendarMonth(
    val month: String,
    val currency: String,
    val totalMinor: Minor,
    val count: Int,
    val days: List<CalendarDay> = emptyList(),
)

@Serializable
data class CalendarHistory(val months: List<CalendarMonth>)

@Serializable
data class ReportComparison(
    val from: String = "",
    val to: String = "",
    val totalMinor: Minor = 0,
    val count: Int = 0,
    val changePercent: Double? = null,
)

@Serializable
data class ReportBucket(val bucket: String, val totalMinor: Minor, val count: Int = 0)

@Serializable
data class ReportCategory(
    val categoryId: String,
    val code: String = "",
    val name: String,
    val totalMinor: Minor,
    val count: Int = 0,
    val sharePercent: Double? = null,
)

@Serializable
data class ReportInsight(val type: String, val date: String = "", val amountMinor: Minor = 0)

@Serializable
data class SpendingReport(
    val currency: String,
    val totalMinor: Minor,
    val count: Int,
    val comparison: ReportComparison = ReportComparison(),
    val series: List<ReportBucket> = emptyList(),
    val categories: List<ReportCategory> = emptyList(),
    val insights: List<ReportInsight> = emptyList(),
)

@Serializable
data class Settings(
    val id: String = "",
    val defaultCurrency: String = "VND",
    val timezone: String = "Asia/Ho_Chi_Minh",
    val locale: String = "vi-VN",
    val appearance: String = "system",
    val reminderEnabled: Boolean = false,
    val reminderTime: String? = null,
    val suggestionsEnabled: Boolean = true,
    val ruleLearningEnabled: Boolean = true,
    val suggestionLocationEnabled: Boolean = false,
    val budgetCycleStartDay: Int = 1,
    val budgetAlertsEnabled: Boolean = false,
    val introCompletedAt: String? = null,
    val checklistDismissedAt: String? = null,
    val summaryEnabled: Boolean = false,
    val notificationAmountsHidden: Boolean = false,
)

@Serializable
data class SettingsOptions(
    val currencies: List<String> = listOf("VND"),
    val appearances: List<String> = listOf("system", "light", "dark"),
)

@Serializable
data class Profile(
    val id: String,
    val username: String = "",
    val email: String = "",
    val displayName: String = "",
    val expenseCount: Int = 0,
    val settings: Settings = Settings(),
)

@Serializable
data class BudgetCycle(
    val key: String,
    val startDay: Int = 1,
    val timezone: String = "",
    val startDate: String,
    val endDate: String,
    val from: String = "",
    val to: String = "",
)

@Serializable
enum class BudgetState {
    @SerialName("within")
    Within,

    @SerialName("near")
    Near,

    @SerialName("over")
    Over,
}

@Serializable
data class BudgetToday(
    val date: String,
    val daysLeft: Int,
    val spentMinor: Minor = 0,
    val spentBeforeTodayMinor: Minor = 0,
    val allowanceMinor: Minor? = null,
    val overMinor: Minor? = null,
    val state: BudgetState? = null,
)

@Serializable
data class BudgetCategoryLimit(
    val categoryId: String,
    val limitMinor: Minor,
    val effectiveFrom: String = "",
    val spentMinor: Minor = 0,
    val remainingMinor: Minor = 0,
)

@Serializable
data class Budget(
    val month: String = "",
    val currency: String = "VND",
    val isSet: Boolean = false,
    val limitMinor: Minor? = null,
    val effectiveFrom: String? = null,
    val spentMinor: Minor = 0,
    val remainingMinor: Minor? = null,
    val cycle: BudgetCycle? = null,
    val today: BudgetToday? = null,
    val categories: List<BudgetCategoryLimit> = emptyList(),
)

@Serializable
data class ExportJob(
    val id: String,
    val status: String,
    val from: String? = null,
    val to: String? = null,
    val currency: String? = null,
    val snapshotAt: String? = null,
    val downloadExpiresAt: String? = null,
    val failureReason: String? = null,
    val createdAt: String = "",
)

@Serializable
data class MediaReservation(
    val id: String,
    val mimeType: String = "image/jpeg",
    val status: String = "",
    val uploadUrl: String,
)

@Serializable
data class DecisionChoice(
    val id: String,
    val kind: String,
    val key: String? = null,
    val label: String,
    val description: String? = null,
    val imageType: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
    val origin: String = "user",
    val status: String = "enabled",
    val support: Int = 0,
    val lastSelectedAt: String? = null,
    val version: Int = 1,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class RuleConditions(
    val choiceId: String? = null,
    val imageType: String? = null,
    val placeKey: String? = null,
    val merchantKey: String? = null,
)

@Serializable
data class RuleActions(
    val amountMinor: Minor? = null,
    val currency: String? = null,
    val categoryId: String? = null,
    val merchant: String? = null,
)

@Serializable
data class ExpenseRule(
    val id: String,
    val origin: String = "user",
    val status: String = "enabled",
    val conditions: RuleConditions = RuleConditions(),
    val actions: RuleActions = RuleActions(),
    val currency: String? = null,
    val confidence: Double = 0.0,
    val support: Int = 0,
    val lastUsedAt: String? = null,
    val version: Int = 1,
    val createdAt: String = "",
    val updatedAt: String = "",
)
