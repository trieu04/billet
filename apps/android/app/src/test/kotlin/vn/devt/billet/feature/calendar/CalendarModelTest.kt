package vn.devt.billet.feature.calendar

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.devt.billet.core.model.CalendarDay
import vn.devt.billet.core.model.CalendarMonth

class CalendarModelTest {
    private val today = LocalDate.of(2026, 10, 17)
    private val busy = CalendarDay("2026-10-02", 24_000, 7, "13", listOf("13", "12", "11"))

    private fun weeks(vararg days: CalendarDay) =
        buildMonth(YearMonth.of(2026, 10), CalendarMonth("2026-10", "VND", 0, 0, days.toList()), today)

    private fun cells(vararg days: CalendarDay) = weeks(*days).flatten().filterNotNull()
    private fun List<DayCell>.on(day: Int) = first { it.date.dayOfMonth == day }

    @Test
    fun laysOutMondayFirstWeeks() {
        val weeks = weeks(busy)
        assertEquals(5, weeks.size)
        assertTrue(weeks.all { it.size == 7 })
        assertEquals(listOf(null, null, null, 1), weeks.first().take(4).map { it?.date?.dayOfMonth })
    }

    @Test
    fun describesEachDay() {
        val cells = cells(busy)
        assertEquals(0, cells.on(1).count)
        assertEquals(5, cells.on(2).heat)
        assertEquals(listOf("13", "12", "11"), cells.on(2).mediaIds)
        assertTrue(cells.on(18).future && !cells.on(17).future)
    }

    @Test
    fun firstTapSelectsAndSecondOpens() {
        val cells = cells(busy)
        assertEquals(PressAction.Select, pressAction(cells.on(2), today))
        assertEquals(PressAction.Open, pressAction(cells.on(2), cells.on(2).date))
        assertEquals(PressAction.Open, pressAction(cells.on(1), cells.on(1).date))
        assertEquals(PressAction.None, pressAction(cells.on(18), cells.on(18).date))
    }

    @Test
    fun startsOnTodayOrTheLatestDayWithExpenses() {
        assertEquals(2, defaultSelection(cells(busy), today)?.date?.dayOfMonth)
        assertEquals(17, defaultSelection(cells(busy, busy.copy(date = "2026-10-17")), today)?.date?.dayOfMonth)
        assertEquals(17, defaultSelection(cells(), today)?.date?.dayOfMonth)
    }
}
