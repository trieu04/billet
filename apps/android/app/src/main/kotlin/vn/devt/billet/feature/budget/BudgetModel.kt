package vn.devt.billet.feature.budget

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCategoryLimit
import vn.devt.billet.core.model.BudgetCycle
import vn.devt.billet.core.model.BudgetState

private fun LocalDate.short() = "$dayOfMonth/$monthValue"

/** "Tháng 12", hoặc "Tháng 12 · 27/11 – 26/12" khi kỳ không bắt đầu vào ngày 1. */
fun cycleLabel(cycle: BudgetCycle): String {
    val title = "Tháng ${cycle.key.substring(5, 7).toInt()}"
    if (cycle.startDay == 1) return title
    val start = parseLocalDate(cycle.startDate) ?: return title
    val end = parseLocalDate(cycle.endDate) ?: return title
    return "$title · ${start.short()} – ${end.short()}"
}

/** "Tháng 12: 27/11 – 26/12": kỳ chứa [today] nếu chọn ngày bắt đầu này. */
fun cyclePreview(startDay: Int, today: LocalDate): String {
    val day = startDay.coerceIn(1, 28)
    val start = today.minusMonths(if (today.dayOfMonth >= day) 0 else 1).withDayOfMonth(day)
    val next = start.plusMonths(1)
    // Kỳ mang tên tháng chứa nhiều ngày của nó nhất, giống server.
    val named = if (day <= 15) start else next
    return "Tháng ${named.monthValue}: ${start.short()} – ${next.minusDays(1).short()}"
}

enum class PaceTone { Within, Near, Over, OverBudget }

data class Pace(
    val tone: PaceTone,
    val spentMinor: Long,
    val allowanceMinor: Long,
    val overMinor: Long,
    val daysLeft: Int,
    /** Chi tiêu hôm nay so với mức ngày, 0–1. */
    val progress: Float,
    val monthLabel: String,
)

data class PaceText(val title: String, val detail: String, val spoken: String)

/** Dải "Nhịp hôm nay" của kỳ đang chạy; `null` khi chưa có hạn mức hoặc không phải kỳ hiện tại. */
fun todayPace(budget: Budget?): Pace? {
    val today = budget?.today ?: return null
    val limit = budget.limitMinor
    val allowance = today.allowanceMinor
    if (!budget.isSet || limit == null || allowance == null) return null
    val tone = when {
        limit - today.spentBeforeTodayMinor <= 0 -> PaceTone.OverBudget
        today.state == BudgetState.Over -> PaceTone.Over
        today.state == BudgetState.Near -> PaceTone.Near
        today.state == null && today.spentMinor > allowance -> PaceTone.Over
        else -> PaceTone.Within
    }
    return Pace(
        tone = tone,
        spentMinor = today.spentMinor,
        allowanceMinor = allowance,
        overMinor = today.overMinor ?: 0,
        daysLeft = today.daysLeft,
        progress = if (tone == PaceTone.OverBudget || allowance <= 0) 1f else (today.spentMinor.toFloat() / allowance).coerceIn(0f, 1f),
        monthLabel = budgetMonthLabel(budget.month),
    )
}

fun paceText(pace: Pace, format: (Long) -> String): PaceText {
    val spent = format(pace.spentMinor)
    val allowance = format(pace.allowanceMinor)
    val days = "còn ${pace.daysLeft} ngày"
    return when (pace.tone) {
        PaceTone.OverBudget -> PaceText(
            "Đã vượt ngân sách ${pace.monthLabel}",
            "Hôm nay $spent · $days",
            "Đã vượt ngân sách ${pace.monthLabel}. Hôm nay đã chi $spent, $days.",
        )
        PaceTone.Over -> PaceText(
            "Hôm nay $spent",
            "Vượt ${format(pace.overMinor)} · mức $allowance/ngày",
            "Hôm nay đã chi $spent, vượt ${format(pace.overMinor)} so với mức $allowance mỗi ngày, $days.",
        )
        else -> PaceText(
            "Hôm nay $spent",
            "Mức $allowance/ngày · $days",
            "Hôm nay đã chi $spent, ${if (pace.tone == PaceTone.Near) "gần chạm" else "trong"} mức $allowance mỗi ngày, $days.",
        )
    }
}

enum class LimitTone { Within, Near, Over }

data class LimitStatus(val tone: LimitTone, val progress: Float, val text: String)

/** Tiến độ của một danh mục so với hạn mức. Ngưỡng 80% trùng với cảnh báo của server. */
fun categoryLimitStatus(limit: BudgetCategoryLimit, format: (Long) -> String): LimitStatus {
    val tone = when {
        limit.remainingMinor < 0 -> LimitTone.Over
        limit.limitMinor > 0 && limit.spentMinor >= limit.limitMinor * 0.8 -> LimitTone.Near
        else -> LimitTone.Within
    }
    val progress = if (limit.limitMinor > 0) (limit.spentMinor.toFloat() / limit.limitMinor).coerceIn(0f, 1f) else 1f
    val text = if (tone == LimitTone.Over) "Vượt ${format(-limit.remainingMinor)}" else "Còn ${format(limit.remainingMinor)}"
    return LimitStatus(tone, progress, text)
}

/** Tổng hạn mức danh mục khi lớn hơn hạn mức chung, để nhắc nhẹ; `null` nếu không vượt. */
fun categoryLimitsOverTotal(budget: Budget?): Long? {
    val limit = budget?.limitMinor ?: return null
    return budget.categories.sumOf { it.limitMinor }.takeIf { it > limit }
}

/** "tháng 12" từ khoá kỳ `2026-12`. */
fun budgetMonthLabel(key: String): String = "tháng ${key.drop(5).take(2).toIntOrNull() ?: ""}".trim()

enum class BudgetTone { On, Ahead, Over }

data class BudgetPace(val daysLeft: Int, /** Phần kỳ đã trôi qua; `null` khi kỳ đã đóng. */ val elapsedShare: Double?)

/** Nhịp của kỳ tính từ chính biên kỳ server trả về, nên khớp với `spentMinor`. */
fun budgetPace(budget: Budget): BudgetPace {
    val today = budget.today ?: return BudgetPace(0, null)
    val start = parseLocalDate(budget.cycle?.startDate)
    val end = parseLocalDate(budget.cycle?.endDate)
    if (start == null || end == null) return BudgetPace(today.daysLeft, null)
    val length = ChronoUnit.DAYS.between(start, end).toInt() + 1
    val daysLeft = today.daysLeft.coerceIn(1, length.coerceAtLeast(1))
    return BudgetPace(daysLeft, if (length > 0) (length - daysLeft + 1).toDouble() / length else null)
}

data class BudgetStatus(val ratio: Double, val tone: BudgetTone)

/** "Ahead" nghĩa là chi nhanh hơn phần tháng đã trôi qua quá 5 điểm phần trăm. */
fun budgetStatus(spentMinor: Long, limitMinor: Long, elapsedShare: Double?): BudgetStatus {
    val ratio = if (limitMinor > 0) spentMinor.toDouble() / limitMinor else 0.0
    val tone = when {
        ratio > 1 -> BudgetTone.Over
        elapsedShare != null && ratio > elapsedShare + 0.05 -> BudgetTone.Ahead
        else -> BudgetTone.On
    }
    return BudgetStatus(ratio, tone)
}
