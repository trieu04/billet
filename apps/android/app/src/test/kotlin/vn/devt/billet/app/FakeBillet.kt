package vn.devt.billet.app

import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import okio.Buffer
import vn.devt.billet.core.api.BilletJson
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCategoryLimit
import vn.devt.billet.core.model.BudgetCycle
import vn.devt.billet.core.model.BudgetState
import vn.devt.billet.core.model.BudgetToday
import vn.devt.billet.core.model.CalendarDay
import vn.devt.billet.core.model.CalendarHistory
import vn.devt.billet.core.model.CalendarMonth
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.CurrencyTotal
import vn.devt.billet.core.model.DecisionChoice
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.model.ExpenseList
import vn.devt.billet.core.model.ExpenseRule
import vn.devt.billet.core.model.ExportJob
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.model.ReportBucket
import vn.devt.billet.core.model.ReportCategory
import vn.devt.billet.core.model.ReportComparison
import vn.devt.billet.core.model.ReportInsight
import vn.devt.billet.core.model.RuleActions
import vn.devt.billet.core.model.RuleConditions
import vn.devt.billet.core.model.Settings
import vn.devt.billet.core.model.SpendingReport

/** API giả giữ trạng thái trong bộ nhớ, đủ để chạy app thật qua HTTP. */
class FakeBillet : Dispatcher() {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private var nextId = 100

    val requests = CopyOnWriteArrayList<String>()

    @Volatile
    var settings = Settings(id = "1", introCompletedAt = "2026-01-01T00:00:00Z", budgetAlertsEnabled = true)

    val categories = listOf(
        Category("1", "food", "Ăn uống", "#F6C39B", "coffee", 0, 6),
        Category("2", "transport", "Di chuyển", "#A9C7E8", "navigation", 1, 3),
        Category("3", "shopping", "Mua sắm", "#E7B3C9", "shopping-bag", 2, 2),
        Category("4", "bills", "Hoá đơn", "#F2DC8C", "file-text", 3, 1),
    )

    val expenses = CopyOnWriteArrayList(
        listOf(
            expense("1", 0, 12, 65_000, "1", "Phở bò tái", "Phở Thìn", "food-bowl-1"),
            expense("2", 0, 8, 29_000, "1", "Cà phê sáng", "Highlands Coffee", "food-coffee-1"),
            expense("3", 1, 18, 450_000, "3", "Áo len mùa đông", "Uniqlo", "shopping-bag-1"),
            expense("4", 1, 9, 35_000, "2", null, "Grab", null),
            expense("5", 3, 20, 1_250_000, "1", "Sinh nhật Lan", "Nhà hàng Cơm Niêu", "food-cupcake-1"),
            expense("6", 6, 10, 520_000, "4", "Tiền điện", "EVN", "bills-bulb-1"),
        ),
    )

    private fun expense(
        id: String,
        daysAgo: Long,
        hour: Int,
        amount: Long,
        category: String,
        caption: String?,
        merchant: String?,
        media: String?,
    ) = Expense(
        id = id,
        amountMinor = amount,
        currency = "VND",
        occurredAt = LocalDate.now().minusDays(daysAgo).atTime(hour, 15).atZone(ZoneId.systemDefault()).toInstant().toString(),
        categoryId = category,
        mediaAssetId = media,
        caption = caption,
        merchant = merchant,
        location = if (id == "1") "13 Lò Đúc, Hai Bà Trưng" else null,
    )

    private val Expense.day get() = java.time.Instant.parse(occurredAt).atZone(zone).toLocalDate()

    private inline fun <reified T> json(value: T, code: Int = 200) = MockResponse(
        code = code,
        headers = okhttp3.Headers.headersOf("Content-Type", "application/json"),
        body = BilletJson.encodeToString(value),
    )

    override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath.removePrefix("/api/v1")
        requests += "${request.method} $path"
        val body = request.body?.utf8().orEmpty()
        fun fields() = BilletJson.parseToJsonElement(body).jsonObject
        return when {
            path == "/auth/login" ->
                if (fields().text("password") == "devt") {
                    MockResponse(body = """{"accessToken":"a","refreshToken":"r","user":$USER}""")
                } else {
                    MockResponse(code = 401, body = """{"message":"Sai tài khoản hoặc mật khẩu"}""")
                }
            path == "/auth/me" -> MockResponse(body = USER)
            path == "/profile" -> json(Profile("1", "devt", "devt@example.com", "Devt", expenses.size, settings))
            path == "/profile/settings/options" -> MockResponse(body = """{"currencies":["VND","USD"]}""")
            path == "/profile/settings" -> {
                if (request.method == "PATCH") update(fields())
                json(settings)
            }
            path == "/categories" -> json(categories)
            path == "/budgets" || path.startsWith("/budgets/") -> json(budget())
            path == "/expenses" && request.method == "POST" -> {
                val input = fields()
                val created = Expense(
                    id = "${nextId++}",
                    amountMinor = input.text("amountMinor")!!.toLong(),
                    currency = "VND",
                    occurredAt = input.text("occurredAt")!!,
                    categoryId = input.text("categoryId")!!,
                    mediaAssetId = input.text("mediaAssetId"),
                    caption = input.text("caption"),
                    merchant = input.text("merchant"),
                )
                expenses += created
                json(created, 201)
            }
            path == "/expenses" -> list(request)
            path == "/expenses/places" -> MockResponse(
                body = """[{"merchantKey":"pho thin","merchant":"Phở Thìn","count":4,"totalMinor":"260000"}]""",
            )
            path == "/expenses/calendar/history" -> json(calendar())
            path.startsWith("/expenses/") -> {
                val id = path.substringAfterLast('/')
                val found = expenses.find { it.id == id }
                when {
                    found == null -> MockResponse(code = 404, body = """{"message":"Không tìm thấy khoản chi"}""")
                    request.method == "DELETE" -> MockResponse(code = 204).also { expenses -= found }
                    request.method == "PATCH" -> {
                        val input = fields()
                        if (input["version"]?.jsonPrimitive?.intOrNull != found.version) {
                            return MockResponse(code = 409, body = """{"message":"Expense was changed; reload before editing"}""")
                        }
                        val next = found.copy(
                            caption = if ("caption" in input) input.text("caption") else found.caption,
                            amountMinor = input.text("amountMinor")?.toLong() ?: found.amountMinor,
                            version = found.version + 1,
                        )
                        expenses[expenses.indexOf(found)] = next
                        json(next)
                    }
                    else -> json(found)
                }
            }
            path == "/reports/spending" -> json(report(request.url.queryParameter("granularity") == "month"))
            path == "/media" -> MockResponse(
                code = 201,
                body = """{"id":"other-gift-1","uploadUrl":"/api/v1/media/other-gift-1/content"}""",
            )
            path.startsWith("/media/") && request.method == "PUT" -> MockResponse(code = 204)
            path.startsWith("/media/") -> image(path.split('/')[2])
            path == "/exports" -> json(
                listOf(ExportJob("1", "completed", createdAt = "2026-12-20T02:00:00Z", downloadExpiresAt = "2099-01-01T00:00:00Z")),
            )
            path == "/decision-choices" -> json(
                listOf(DecisionChoice("4", "personal", label = "Gửi xe – Tòa A", imageType = "parking_ticket", origin = "learned", support = 4)),
            )
            path == "/expense-rules" -> json(
                listOf(ExpenseRule("9", "learned", "enabled", RuleConditions("4"), RuleActions(5_000, "VND", "2"), "VND", 0.8, 5)),
            )
            path == "/suggestion-config" -> MockResponse(body = SUGGESTIONS)
            else -> MockResponse(code = 204)
        }
    }

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.contentOrNull

    private fun update(input: JsonObject) {
        settings = settings.copy(
            appearance = input.text("appearance") ?: settings.appearance,
            defaultCurrency = input.text("defaultCurrency") ?: settings.defaultCurrency,
            budgetCycleStartDay = input["budgetCycleStartDay"]?.jsonPrimitive?.intOrNull ?: settings.budgetCycleStartDay,
            introCompletedAt = if ("introCompleted" in input) "2026-12-01T00:00:00Z" else settings.introCompletedAt,
        )
    }

    private fun list(request: RecordedRequest): MockResponse {
        val url = request.url
        fun instant(name: String) = url.queryParameter(name)?.let(java.time.Instant::parse)
        val query = url.queryParameter("q")
        val found = expenses.filter { expense ->
            val at = java.time.Instant.parse(expense.occurredAt)
            (instant("from")?.let { at >= it } ?: true) &&
                (instant("to")?.let { at < it } ?: true) &&
                (query == null || listOfNotNull(expense.caption, expense.merchant).any { query.lowercase() in it.lowercase() })
        }.sortedByDescending { it.occurredAt }
        val totals = if (found.isEmpty()) emptyList() else listOf(CurrencyTotal("VND", found.sumOf { it.amountMinor }, found.size))
        val start = url.queryParameter("cursor")?.toInt() ?: 0
        val end = start + (url.queryParameter("limit")?.toInt() ?: 20)
        return json(ExpenseList(found.drop(start).take(end - start), "$end".takeIf { end < found.size }, totals))
    }

    private fun calendar(): CalendarHistory {
        val month = YearMonth.from(today)
        fun build(value: YearMonth): CalendarMonth {
            val inside = expenses.filter { YearMonth.from(it.day) == value }
            return CalendarMonth(
                value.toString(), "VND", inside.sumOf { it.amountMinor }, inside.size,
                inside.groupBy { it.day }.map { (day, items) ->
                    CalendarDay(
                        day.toString(), items.sumOf { it.amountMinor }, items.size,
                        mediaAssetIds = items.mapNotNull { it.mediaAssetId },
                    )
                },
            )
        }
        return CalendarHistory(listOf(build(month.minusMonths(1)), build(month)))
    }

    private fun budget(): Budget {
        val month = YearMonth.from(today)
        val spent = expenses.sumOf { it.amountMinor }
        val spentToday = expenses.filter { it.day == today }.sumOf { it.amountMinor }
        return Budget(
            month = month.toString(), isSet = true, limitMinor = 6_000_000, effectiveFrom = month.toString(),
            spentMinor = spent, remainingMinor = 6_000_000 - spent,
            cycle = BudgetCycle(month.toString(), startDate = "${month.atDay(1)}", endDate = "${month.atEndOfMonth()}"),
            today = BudgetToday(
                today.toString(), month.lengthOfMonth() - today.dayOfMonth + 1, spentToday, spent - spentToday, 180_000, 0,
                BudgetState.Within,
            ),
            categories = listOf(BudgetCategoryLimit("1", 1_500_000, month.toString(), 1_344_000, 156_000)),
        )
    }

    private fun report(byMonth: Boolean): SpendingReport {
        val total = expenses.sumOf { it.amountMinor }
        return SpendingReport(
            "VND", total, expenses.size,
            ReportComparison("${today.minusDays(14)}T00:00:00Z", "${today.minusDays(7)}T00:00:00Z", 2_000_000, 8, 17.4),
            if (byMonth) {
                listOf(ReportBucket(YearMonth.from(today).toString(), total, expenses.size))
            } else {
                expenses.groupBy { it.day }.map { (day, items) -> ReportBucket("$day", items.sumOf { it.amountMinor }, items.size) }
            },
            categories.map { category ->
                val items = expenses.filter { it.categoryId == category.id }
                val sum = items.sumOf { it.amountMinor }
                ReportCategory(category.id, category.code, category.name, sum, items.size, sum * 100.0 / total)
            },
            listOf(ReportInsight("highest_spend_day", today.minusDays(3).toString(), 1_250_000)),
        )
    }

    private fun image(id: String): MockResponse {
        val file = File("src/main/assets/placeholders").listFiles().orEmpty().sorted()
            .let { files -> files.find { it.nameWithoutExtension == id } ?: files.filter(File::isFile)[id.hashCode().mod(12)] }
        return MockResponse.Builder().body(Buffer().write(file.readBytes())).build()
    }

    private companion object {
        const val USER = """{"id":"1","username":"devt","email":"devt@example.com","displayName":"Devt"}"""
        const val SUGGESTIONS = """{"imageTypes":[],"choices":[],"rules":[],"defaultRules":[],
            "thresholds":{"ocrAmount":0.8,"personalRule":0.7,"decisionCategory":0.6},
            "decisionImage":{"maxEdgePx":1024,"quality":0.6,"retryQuality":0.45,"targetBytes":150000,"maxBytes":400000},
            "features":{"suggestions":false}}"""
    }
}
