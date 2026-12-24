package vn.devt.billet.feature.journal

import java.time.LocalDate
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.model.DayGroup

/** Số ngày dòng thời gian luôn hiển thị, tính cả hôm nay. */
const val RECENT_JOURNAL_DAYS = 14L

/** Ngày mở từ lịch: phải là ngày có thật và không ở tương lai. */
fun parseFocusDay(value: String?, today: LocalDate): LocalDate? = parseLocalDate(value)?.takeIf { it <= today }

/** Ngày đầu tiên cần tải: cửa sổ gần đây, kéo dài về trước để chạm tới ngày được mở. */
fun windowStart(today: LocalDate, focusDay: LocalDate?): LocalDate {
    val recent = today.minusDays(RECENT_JOURNAL_DAYS - 1)
    return if (focusDay != null && focusDay < recent) focusDay else recent
}

/** Giữ ngày được mở trên dòng thời gian, kể cả khi ngày đó chưa có khoản nào. */
fun withFocusedDay(days: List<DayGroup>, focusDay: LocalDate?): List<DayGroup> {
    if (focusDay == null || days.any { it.date == focusDay }) return days
    return (days + DayGroup(focusDay, emptyList())).sortedByDescending { it.date }
}
