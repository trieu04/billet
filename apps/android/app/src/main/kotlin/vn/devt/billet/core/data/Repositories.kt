package vn.devt.billet.core.data

import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import vn.devt.billet.core.api.ApiClient
import vn.devt.billet.core.api.pathWithQuery
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.CalendarHistory
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.model.ExpenseList
import vn.devt.billet.core.model.ExportJob
import vn.devt.billet.core.model.MediaReservation
import vn.devt.billet.core.model.Minor
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.model.Settings
import vn.devt.billet.core.model.SettingsOptions
import vn.devt.billet.core.model.SpendingReport
import vn.devt.billet.core.model.User

/** Khoản chi trong app luôn ghi bằng VND, giống các client khác. */
const val APP_CURRENCY = "VND"

/** Báo cho các màn đang mở rằng dữ liệu đã đổi để tự tải lại. */
class DataChanges {
    private val mutable = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes = mutable.asSharedFlow()
    fun notifyChanged() {
        mutable.tryEmit(Unit)
    }
}

data class ExpenseFilter(
    val from: String? = null,
    val to: String? = null,
    val query: String? = null,
    val categoryIds: List<String> = emptyList(),
    val merchantKey: String? = null,
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
    val hasMedia: Boolean? = null,
)

@Serializable
data class MerchantPlace(
    val merchantKey: String,
    val merchant: String,
    val count: Int = 0,
    val totalMinor: Minor = 0,
)

class ExpenseRepository(private val api: ApiClient, private val changes: DataChanges) {
    private val mutableCreated = MutableSharedFlow<Expense>(extraBufferCapacity = 4)

    /** Khoản vừa tạo, để Nhật ký hiện thẻ ngay mà không đợi tải lại danh sách. */
    val created = mutableCreated.asSharedFlow()

    suspend fun list(filter: ExpenseFilter, limit: Int, cursor: String? = null): ExpenseList {
        val params = buildList {
            add("limit" to limit)
            add("from" to filter.from)
            add("to" to filter.to)
            add("q" to filter.query)
            filter.categoryIds.forEach { add("categoryId" to it) }
            add("merchantKey" to filter.merchantKey)
            add("minAmountMinor" to filter.minAmountMinor)
            add("maxAmountMinor" to filter.maxAmountMinor)
            add("hasMedia" to filter.hasMedia)
            add("cursor" to cursor)
        }
        return api.get(pathWithQuery("/expenses", *params.toTypedArray()))
    }

    /** Lấy trọn khoảng thời gian qua mọi trang, để tổng theo ngày không bị thiếu. */
    suspend fun listAll(filter: ExpenseFilter): List<Expense> {
        val all = LinkedHashMap<String, Expense>()
        var cursor: String? = null
        do {
            val page = list(filter, limit = 100, cursor = cursor)
            page.data.forEach { all[it.id] = it }
            cursor = page.nextCursor?.takeIf { it != cursor }
        } while (cursor != null)
        return all.values.toList()
    }

    suspend fun get(id: String): Expense = api.get("/expenses/$id")

    suspend fun create(body: JsonObject): Expense =
        api.post<Expense>("/expenses", body).also {
            mutableCreated.tryEmit(it)
            changes.notifyChanged()
        }

    suspend fun update(id: String, version: Int, fields: JsonObjectBuilder.() -> Unit): Expense =
        api.patch<Expense>("/expenses/$id", buildJsonObject { put("version", version); fields() })
            .also { changes.notifyChanged() }

    suspend fun delete(id: String) {
        api.delete("/expenses/$id")
        changes.notifyChanged()
    }

    suspend fun places(query: String, currency: String = APP_CURRENCY): List<MerchantPlace> = api.get(
        pathWithQuery(
            "/expenses/places",
            "currency" to currency,
            "limit" to 30,
            "q" to query.trim().take(100).ifEmpty { null },
        ),
    )

    suspend fun calendar(throughMonth: String, timezone: String): CalendarHistory = api.get(
        pathWithQuery(
            "/expenses/calendar/history",
            "throughMonth" to throughMonth,
            "currency" to APP_CURRENCY,
            "timezone" to timezone,
        ),
    )

    suspend fun report(
        from: String,
        to: String,
        compareFrom: String,
        compareTo: String,
        timezone: String,
        granularity: String,
        currency: String = APP_CURRENCY,
    ): SpendingReport = api.get(
        pathWithQuery(
            "/reports/spending",
            "from" to from,
            "to" to to,
            "compareFrom" to compareFrom,
            "compareTo" to compareTo,
            "currency" to currency,
            "timezone" to timezone,
            "granularity" to granularity,
        ),
    )

    /** Giữ chỗ rồi tải bytes lên; trả về id để gắn vào khoản chi. */
    suspend fun uploadMedia(file: File, mimeType: String): String {
        val media = api.post<MediaReservation>(
            "/media",
            buildJsonObject {
                put("mimeType", mimeType)
                put("sizeBytes", file.length())
            },
        )
        api.upload(media.uploadUrl, file, mimeType)
        return media.id
    }
}

class CategoryRepository(private val api: ApiClient, private val changes: DataChanges) {
    private val mutable = MutableStateFlow<List<Category>>(emptyList())

    /** Danh mục lần tải gần nhất, để màn hình có tên và màu ngay khi mở. */
    val cached: StateFlow<List<Category>> = mutable.asStateFlow()

    suspend fun list(): List<Category> =
        api.get<List<Category>>("/categories").also { mutable.value = it }

    suspend fun save(id: String?, name: String, color: String, icon: String): Category {
        val body = buildJsonObject {
            put("name", name)
            put("color", color)
            put("icon", icon)
        }
        val saved: Category = if (id == null) api.post("/categories", body) else api.patch("/categories/$id", body)
        mutable.value = mutable.value.filterNot { it.id == saved.id } + saved
        changes.notifyChanged()
        return saved
    }

    suspend fun delete(id: String) {
        api.delete("/categories/$id")
        mutable.value = mutable.value.filterNot { it.id == id }
        changes.notifyChanged()
    }

    fun clear() {
        mutable.value = emptyList()
    }
}

class BudgetRepository(
    private val api: ApiClient,
    private val changes: DataChanges,
    private val settings: SettingsRepository,
) {
    /** Kỳ đang chạy, theo tiền tệ mặc định của tài khoản. */
    suspend fun current(): Budget = get(currency = settings.load().defaultCurrency)

    suspend fun get(month: String? = null, currency: String = APP_CURRENCY): Budget =
        api.get(pathWithQuery("/budgets", "currency" to currency, "month" to month))

    suspend fun setLimit(month: String, limitMinor: Long, currency: String = APP_CURRENCY): Budget =
        api.put<Budget>("/budgets", limitBody(month, currency, limitMinor)).also { changes.notifyChanged() }

    suspend fun clearLimit(month: String, currency: String = APP_CURRENCY): Budget =
        clear("/budgets", month, currency)

    suspend fun setCategoryLimit(
        categoryId: String,
        month: String,
        limitMinor: Long,
        currency: String = APP_CURRENCY,
    ): Budget = api.put<Budget>("/budgets/categories/$categoryId", limitBody(month, currency, limitMinor))
        .also { changes.notifyChanged() }

    suspend fun clearCategoryLimit(categoryId: String, month: String, currency: String = APP_CURRENCY): Budget =
        clear("/budgets/categories/$categoryId", month, currency)

    private suspend fun clear(path: String, month: String, currency: String): Budget = api.send(
        "DELETE",
        pathWithQuery(path, "currency" to currency, "month" to month),
        null,
        Budget.serializer(),
    ).also { changes.notifyChanged() }

    private fun limitBody(month: String, currency: String, limitMinor: Long) = buildJsonObject {
        put("currency", currency)
        put("limitMinor", limitMinor.toString())
        put("month", month)
    }
}

class SettingsRepository(private val api: ApiClient) {
    private val mutable = MutableStateFlow<Settings?>(null)
    val settings: StateFlow<Settings?> = mutable.asStateFlow()

    val zone: ZoneId get() = ZoneId.systemDefault()

    suspend fun load(): Settings = api.get<Settings>("/profile/settings").also { mutable.value = it }

    suspend fun options(): SettingsOptions = api.get("/profile/settings/options")

    suspend fun profile(): Profile = api.get<Profile>("/profile").also { mutable.value = it.settings }

    suspend fun rename(displayName: String): User =
        api.patch("/profile", buildJsonObject { put("displayName", displayName) })

    suspend fun update(fields: JsonObjectBuilder.() -> Unit): Settings =
        api.patch<Settings>("/profile/settings", buildJsonObject(fields)).also { mutable.value = it }

    /** Server lên lịch nhắc lại theo giờ và múi giờ mới. */
    suspend fun syncReminder() = api.postUnit("/reminders/sync")

    fun clear() {
        mutable.value = null
    }
}

class ExportRepository(private val api: ApiClient) {
    suspend fun list(): List<ExportJob> = api.get("/exports?limit=10")

    suspend fun create(fields: JsonObjectBuilder.() -> Unit): ExportJob =
        api.post("/exports", buildJsonObject(fields))

    suspend fun download(id: String, target: File) {
        target.parentFile?.mkdirs()
        api.download("/exports/$id/download", target)
    }
}
