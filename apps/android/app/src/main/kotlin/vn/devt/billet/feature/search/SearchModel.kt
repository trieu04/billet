package vn.devt.billet.feature.search

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import vn.devt.billet.core.data.ExpenseFilter
import vn.devt.billet.core.format.compactMoney
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.format.startIso
import vn.devt.billet.core.model.CurrencyTotal

enum class SearchPeriod(val label: String) {
    ThisMonth("Tháng này"),
    LastMonth("Tháng trước"),
    Last30Days("30 ngày"),
    Custom("Chọn ngày…"),
}

@Serializable
data class SearchFilters(
    val text: String = "",
    val period: SearchPeriod? = null,
    /** Ngày địa phương `YYYY-MM-DD`, tính cả hai đầu; chỉ dùng cho kỳ tự chọn. */
    val from: String? = null,
    val to: String? = null,
    val categoryIds: List<String> = emptyList(),
    val merchantKey: String? = null,
    val merchantName: String? = null,
    val minAmount: Long? = null,
    val maxAmount: Long? = null,
    /** `true` chỉ khoản có ảnh, `false` chỉ khoản không ảnh. */
    val hasMedia: Boolean? = null,
) {
    /** Số nhóm lọc đặt trong bảng lọc; chữ và kỳ đã hiện sẵn trên màn hình. */
    val sheetCount
        get() = listOf(
            categoryIds.isNotEmpty(),
            merchantKey != null,
            minAmount != null || maxAmount != null,
            hasMedia != null,
        ).count { it }

    val isEmpty get() = text.isBlank() && period == null && sheetCount == 0
}

/** Khoảng ngày nửa mở `[from, to)` của kỳ, hoặc `null` cho mọi thời gian. */
fun periodRange(filters: SearchFilters, today: LocalDate): Pair<LocalDate, LocalDate>? {
    val month = today.withDayOfMonth(1)
    return when (filters.period) {
        SearchPeriod.ThisMonth -> month to month.plusMonths(1)
        SearchPeriod.LastMonth -> month.minusMonths(1) to month
        SearchPeriod.Last30Days -> today.minusDays(29) to today.plusDays(1)
        SearchPeriod.Custom -> {
            val from = parseLocalDate(filters.from) ?: return null
            val to = parseLocalDate(filters.to) ?: return null
            minOf(from, to) to maxOf(from, to).plusDays(1)
        }
        null -> null
    }
}

/** Bộ lọc cho API. Mức tiền là số nguyên VND nên đơn vị nhỏ nhất bằng chính nó. */
fun SearchFilters.toExpenseFilter(today: LocalDate, zone: ZoneId): ExpenseFilter {
    val range = periodRange(this, today)
    return ExpenseFilter(
        from = range?.first?.startIso(zone),
        to = range?.second?.startIso(zone),
        query = text.trim().take(100).ifEmpty { null },
        categoryIds = categoryIds,
        merchantKey = merchantKey,
        minAmountMinor = minAmount,
        maxAmountMinor = maxAmount,
        hasMedia = hasMedia,
    )
}

data class ResultButton(val label: String, val enabled: Boolean)

/** Nhãn nút chính của bảng lọc, đếm trực tiếp theo bộ lọc đang chỉnh. */
fun resultButton(totals: List<CurrencyTotal>?, amountsHidden: Boolean): ResultButton {
    if (totals == null) return ResultButton("Đang đếm…", false)
    val count = totals.sumOf { it.count }
    if (count == 0) return ResultButton("Không có khoản nào", false)
    val amount = totals.singleOrNull()?.takeIf { !amountsHidden }
        ?.let { " · ${compactMoney(it.totalMinor, it.currency)}" }.orEmpty()
    return ResultButton("Xem $count khoản$amount", true)
}
