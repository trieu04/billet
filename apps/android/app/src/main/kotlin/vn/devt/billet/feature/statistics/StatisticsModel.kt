package vn.devt.billet.feature.statistics

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import vn.devt.billet.core.format.localDate
import vn.devt.billet.core.format.longName
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.format.shortName
import vn.devt.billet.core.format.weekStart
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.ReportBucket
import vn.devt.billet.core.model.SpendingReport

enum class Period(val key: String, val label: String) {
    Week("week", "Tuần"),
    Month("month", "Tháng"),
    Year("year", "Năm"),
}

/** Kỳ báo cáo theo ngày địa phương. [offset] 0 là kỳ chứa hôm nay, số âm là các kỳ trước. */
data class ReportWindow(
    val period: Period,
    val offset: Int,
    val start: LocalDate,
    /** Ngày đầu tiên sau kỳ. */
    val end: LocalDate,
    /** Ngày đầu tiên không lấy dữ liệu: ngày mai nếu là kỳ hiện tại. */
    val to: LocalDate,
    val compareFrom: LocalDate,
    /** Kỳ trước được cắt ở cùng số ngày với kỳ này để so sánh công bằng. */
    val compareTo: LocalDate,
    /** Khoá kỳ ngân sách `YYYY-MM`; `null` với tuần và năm. */
    val cycleKey: String?,
    val cycleStartDay: Int,
) {
    val isCurrent get() = offset == 0
    val granularity get() = if (period == Period.Year) "month" else "day"
    val elapsedDays get() = daysBetween(start, to).coerceAtLeast(1)
    val totalDays get() = daysBetween(start, end)
}

private fun daysBetween(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to).toInt()

private fun cycleStart(day: LocalDate, startDay: Int): LocalDate =
    day.minusMonths(if (day.dayOfMonth >= startDay) 0 else 1).withDayOfMonth(startDay)

private fun validStartDay(value: Int) = if (value in 1..28) value else 1

/**
 * Tuần bắt đầu thứ Hai. Tháng theo kỳ ngân sách: với ngày bắt đầu 27, kỳ 2026-12 chạy từ 27/11 tới
 * 26/12 và mang tên tháng chứa nhiều ngày của nó nhất, giống server.
 */
fun reportWindow(period: Period, offset: Int, today: LocalDate, cycleStartDay: Int = 1): ReportWindow {
    val step = offset.coerceAtMost(0)
    val startDay = validStartDay(cycleStartDay)
    val start = when (period) {
        Period.Week -> today.weekStart().plusWeeks(step.toLong())
        Period.Month -> cycleStart(today, startDay).plusMonths(step.toLong())
        Period.Year -> LocalDate.of(today.year + step, 1, 1)
    }
    fun shift(amount: Long): LocalDate = when (period) {
        Period.Week -> start.plusWeeks(amount)
        Period.Month -> start.plusMonths(amount)
        Period.Year -> start.plusYears(amount)
    }
    val end = shift(1)
    val compareFrom = shift(-1)
    val to = if (step == 0) today.plusDays(1) else end
    val compareTo = when {
        step != 0 -> start
        period == Period.Year -> minOf(to.minusYears(1), start)
        else -> minOf(compareFrom.plusDays(daysBetween(start, to).toLong()), start)
    }
    return ReportWindow(
        period = period,
        offset = step,
        start = start,
        end = end,
        to = to,
        compareFrom = compareFrom,
        compareTo = compareTo,
        cycleKey = if (period == Period.Month) YearMonth.from(if (startDay <= 15) start else end).toString() else null,
        cycleStartDay = startDay,
    )
}

data class LinkedPeriod(val period: Period, val date: LocalDate?)

/** Kỳ mà một liên kết (như thông báo tóm tắt) yêu cầu mở; giá trị lạ thì mở mặc định. */
fun linkedPeriod(period: String?, date: String?): LinkedPeriod? = when (period) {
    Period.Week.key -> LinkedPeriod(Period.Week, parseLocalDate(date))
    Period.Month.key -> LinkedPeriod(Period.Month, parseLocalDate(date))
    else -> null
}

/** Khoảng cách từ kỳ chứa hôm nay tới kỳ chứa [date]; ngày tương lai cho kỳ hiện tại. */
fun offsetForDate(period: Period, date: LocalDate, today: LocalDate, cycleStartDay: Int = 1): Int {
    val startDay = validStartDay(cycleStartDay)
    val offset = when (period) {
        Period.Week -> ChronoUnit.WEEKS.between(today.weekStart(), date.weekStart())
        Period.Month -> ChronoUnit.MONTHS.between(cycleStart(today, startDay), cycleStart(date, startDay))
        Period.Year -> (date.year - today.year).toLong()
    }
    return offset.toInt().coerceAtMost(0)
}

data class ChartBucket(
    val key: String,
    /** Nhãn trục; để trống khi bỏ qua cho đỡ chật. */
    val axisLabel: String,
    val label: String,
    val amountMinor: Long,
    val count: Int,
    val isCurrent: Boolean,
    val isFuture: Boolean,
)

/** Mỗi ngày (tuần, tháng) hoặc mỗi tháng (năm) một cột, gồm cả những ngày chưa tới. */
fun chartBuckets(window: ReportWindow, series: List<ReportBucket>, today: LocalDate): List<ChartBucket> {
    val byKey = series.associateBy { it.bucket }
    fun bucket(key: String, axis: String, label: String, current: Boolean, future: Boolean) = ChartBucket(
        key, axis, label, byKey[key]?.totalMinor ?: 0, byKey[key]?.count ?: 0, current, future,
    )
    if (window.period == Period.Year) {
        return (1..12).map { month ->
            val value = YearMonth.of(window.start.year, month)
            bucket(
                value.toString(),
                "T$month",
                "Tháng $month, ${value.year}",
                value == YearMonth.from(today),
                value.atDay(1) > today,
            )
        }
    }
    return (0 until window.totalDays).map { index ->
        val date = window.start.plusDays(index.toLong())
        val axis = when {
            window.period == Period.Week -> date.dayOfWeek.shortName()
            index % 7 == 0 -> date.dayOfMonth.toString()
            else -> ""
        }
        bucket(date.toString(), axis, date.weekdayAndDay(), date == today, date > today)
    }
}

fun LocalDate.weekdayAndDay(): String = "${dayOfWeek.longName()}, $dayOfMonth/$monthValue"

fun peakBucket(buckets: List<ChartBucket>): ChartBucket? =
    buckets.filter { it.amountMinor > 0 }.maxByOrNull { it.amountMinor }

/** Cột chọn sẵn: hôm nay, nếu không thì cột cao nhất, rồi tới cột cuối. */
fun defaultBucketKey(buckets: List<ChartBucket>): String? =
    (buckets.find { it.isCurrent } ?: peakBucket(buckets) ?: buckets.lastOrNull())?.key

data class PeriodTitle(val title: String, val caption: String)

private fun LocalDate.shortText(withYear: Boolean) = "$dayOfMonth thg $monthValue${if (withYear) ", $year" else ""}"

/** Tên tuyệt đối kèm chú thích tương đối, như "24 – 30 thg 11" và "Tuần này". */
fun periodTitle(window: ReportWindow, today: LocalDate): PeriodTitle {
    val steps = -window.offset
    fun caption(now: String, previous: String, unit: String) = when (steps) {
        0 -> now
        1 -> previous
        else -> "$steps $unit trước"
    }
    val last = window.end.minusDays(1)
    return when (window.period) {
        Period.Week -> {
            val tail = last.shortText(last.year != today.year)
            val head = if (window.start.month == last.month) {
                window.start.dayOfMonth.toString()
            } else {
                window.start.shortText(window.start.year != last.year)
            }
            PeriodTitle("$head – $tail", caption("Tuần này", "Tuần trước", "tuần"))
        }
        Period.Month -> {
            val month = YearMonth.parse(window.cycleKey)
            val relative = caption("Tháng này", "Tháng trước", "tháng")
            val span = if (window.cycleStartDay == 1) "" else " · ${window.start.short()} – ${last.short()}"
            PeriodTitle("Tháng ${month.monthValue}, ${month.year}", relative + span)
        }
        Period.Year -> PeriodTitle("Năm ${window.start.year}", caption("Năm nay", "Năm ngoái", "năm"))
    }
}

private fun LocalDate.short(withYear: Boolean = false) = "$dayOfMonth/$monthValue${if (withYear) "/$year" else ""}"

enum class ComparisonTone { Up, Down, Flat, None }

data class Comparison(val text: String, val detail: String, val tone: ComparisonTone)

/** Nói rõ so với khoảng nào, và không bịa phần trăm khi kỳ trước bằng 0. */
fun comparisonSummary(report: SpendingReport, zone: ZoneId): Comparison {
    val first = parseInstant(report.comparison.from)?.localDate(zone)
    val last = parseInstant(report.comparison.to)?.minusMillis(1)?.localDate(zone)
    val detail = if (first == null || last == null) {
        "so với kỳ trước"
    } else {
        val withYear = first.year != last.year
        "so với ${first.short(withYear)} – ${last.short(withYear)}"
    }
    val change = report.comparison.changePercent
        ?: return Comparison(
            if (report.totalMinor > 0) "Kỳ trước chưa có chi tiêu" else "Chưa có dữ liệu so sánh",
            detail,
            ComparisonTone.None,
        )
    val rounded = change.roundToInt()
    return when {
        rounded == 0 -> Comparison("Tương đương", detail, ComparisonTone.Flat)
        rounded > 0 -> Comparison("↑ $rounded%", detail, ComparisonTone.Up)
        else -> Comparison("↓ ${abs(rounded)}%", detail, ComparisonTone.Down)
    }
}

fun averageMinor(totalMinor: Long, divisor: Int): Long =
    if (divisor <= 0) 0 else (totalMinor.toDouble() / divisor).roundToLong()

/** Mức chi mỗi ngày để vẽ trên biểu đồ tuần, khi tuần chạm vào kỳ đang chạy và kỳ có hạn mức. */
fun weekDailyLimit(window: ReportWindow, budget: Budget?): Long? {
    if (window.period != Period.Week) return null
    val allowance = budget?.today?.allowanceMinor?.takeIf { it > 0 } ?: return null
    val start = parseLocalDate(budget.cycle?.startDate) ?: return null
    val end = parseLocalDate(budget.cycle?.endDate) ?: return null
    return allowance.takeIf { window.end.minusDays(1) >= start && window.start <= end }
}
