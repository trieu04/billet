package vn.devt.billet.feature.calendar

import java.time.LocalDate
import java.time.YearMonth
import vn.devt.billet.core.model.CalendarDay
import vn.devt.billet.core.model.CalendarMonth

data class DayCell(
    val date: LocalDate,
    val count: Int,
    val totalMinor: Long,
    val mediaIds: List<String>,
    val future: Boolean,
) {
    /** Độ đậm chấm nhiệt, 0–5 theo số khoản trong ngày. */
    val heat get() = count.coerceIn(0, 5)
}

/** Các ô của một tháng theo tuần bắt đầu từ thứ Hai; ô trống ngoài tháng là `null`. */
fun buildMonth(month: YearMonth, data: CalendarMonth?, today: LocalDate): List<List<DayCell?>> {
    val byDate: Map<String, CalendarDay> = data?.days.orEmpty().associateBy { it.date }
    val leading = month.atDay(1).dayOfWeek.value - 1
    val cells = List<DayCell?>(leading) { null } + (1..month.lengthOfMonth()).map { day ->
        val date = month.atDay(day)
        val entry = byDate[date.toString()]
        DayCell(
            date = date,
            count = entry?.count ?: 0,
            totalMinor = entry?.totalMinor ?: 0,
            mediaIds = entry?.mediaAssetIds?.ifEmpty { null } ?: listOfNotNull(entry?.representativeMediaId),
            future = date > today,
        )
    }
    return cells.chunked(7).map { week -> week + List(7 - week.size) { null } }
}

enum class PressAction { None, Select, Open }

/** Chạm lần đầu để chọn ngày; chạm lại ngày đang chọn để mở dòng thời gian. */
fun pressAction(cell: DayCell, selected: LocalDate?): PressAction = when {
    cell.future -> PressAction.None
    cell.date == selected -> PressAction.Open
    else -> PressAction.Select
}

/** Ngày chọn sẵn: hôm nay nếu có khoản chi, nếu không thì ngày gần nhất có khoản chi. */
fun defaultSelection(cells: List<DayCell>, today: LocalDate): DayCell? {
    val past = cells.filter { it.date <= today }
    val current = past.find { it.date == today }
    return current?.takeIf { it.count > 0 } ?: past.filter { it.count > 0 }.maxByOrNull { it.date } ?: current
}
