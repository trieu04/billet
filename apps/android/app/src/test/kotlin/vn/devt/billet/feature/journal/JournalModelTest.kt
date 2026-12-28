package vn.devt.billet.feature.journal

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import vn.devt.billet.core.format.relativeTitle
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.model.groupByDay

class JournalModelTest {
    private fun day(value: String): LocalDate = LocalDate.parse(value)
    private fun expense(id: String, occurredAt: String, amount: Long) =
        Expense(id, amount, "VND", occurredAt, categoryId = "1")

    private val groups = groupByDay(
        listOf(
            expense("1", "2026-10-18T11:00:00Z", 10_000),
            expense("2", "2026-10-19T17:30:00Z", 20_000),
            expense("3", "2026-10-20T05:00:00Z", 30_000),
        ),
        ZoneId.of("Asia/Ho_Chi_Minh"),
    )

    @Test
    fun groupsByLocalDayNewestFirst() {
        assertEquals(
            listOf("2026-10-20" to 50_000L, "2026-10-18" to 10_000L),
            groups.map { it.date.toString() to it.totalMinor },
        )
        assertEquals(listOf("3", "2"), groups.first().expenses.map { it.id })
    }

    @Test
    fun titlesRecentDays() {
        val today = day("2026-10-20")
        assertEquals("Hôm nay", today.relativeTitle(today))
        assertEquals("Hôm qua", day("2026-10-19").relativeTitle(today))
        assertEquals("Chủ Nhật, 18/10", day("2026-10-18").relativeTitle(today))
        assertEquals("Thứ Hai, 20/10/2025", day("2025-10-20").relativeTitle(today))
    }

    @Test
    fun opensOnlyRealPastDays() {
        val today = day("2026-12-13")
        assertEquals(today, parseFocusDay("2026-12-13", today))
        listOf("2026-12-14", "2026-02-30", "13/12/2026", null).forEach { assertNull(parseFocusDay(it, today)) }
    }

    @Test
    fun windowStretchesBackForOlderDays() {
        val today = day("2026-12-13")
        assertEquals(day("2026-11-30"), windowStart(today, null))
        assertEquals(day("2026-11-30"), windowStart(today, day("2026-12-05")))
        assertEquals(day("2026-09-02"), windowStart(today, day("2026-09-02")))
        assertEquals(day("2026-02-20"), windowStart(day("2026-03-05"), null))
    }

    @Test
    fun keepsAnEmptyFocusedDayInOrder() {
        val focused = withFocusedDay(groups, day("2026-10-19"))
        assertEquals(listOf("2026-10-20", "2026-10-19", "2026-10-18"), focused.map { it.date.toString() })
        assertEquals(0L, focused[1].totalMinor)
        assertSame(groups, withFocusedDay(groups, day("2026-10-20")))
    }
}
