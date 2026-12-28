package vn.devt.billet.feature.statistics

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCycle
import vn.devt.billet.core.model.BudgetToday
import vn.devt.billet.core.model.ReportBucket
import vn.devt.billet.core.model.ReportComparison
import vn.devt.billet.core.model.SpendingReport

class StatisticsModelTest {
    /** Thứ Sáu. */
    private val today = day("2026-11-27")

    private fun day(value: String): LocalDate = LocalDate.parse(value)
    private fun window(period: Period, offset: Int = 0, on: LocalDate = today, startDay: Int = 1) =
        reportWindow(period, offset, on, startDay)

    private fun ReportWindow.assertRange(start: String, end: String) {
        assertEquals(day(start), this.start)
        assertEquals(day(end), this.end)
    }

    @Test
    fun weekStartsOnMondayAndQueriesUntilTonight() {
        val week = window(Period.Week)
        week.assertRange("2026-11-23", "2026-11-30")
        assertEquals(day("2026-11-28"), week.to)
        assertEquals("day", week.granularity)
        assertEquals(5, week.elapsedDays)
        assertEquals(day("2026-11-23"), window(Period.Week, on = day("2026-11-29")).start)
        assertEquals(0, window(Period.Week, 3).offset)
    }

    @Test
    fun closedPeriodsAreWhole() {
        val month = window(Period.Month, -1)
        month.assertRange("2026-10-01", "2026-11-01")
        assertEquals(month.end, month.to)
        assertFalse(month.isCurrent)
        assertEquals(31, month.elapsedDays)
        assertEquals(day("2025-12-01"), window(Period.Month, -11).start)
        val year = window(Period.Year, -1)
        year.assertRange("2025-01-01", "2026-01-01")
        assertEquals("month", year.granularity)
    }

    @Test
    fun comparesTheSameNumberOfDays() {
        fun ReportWindow.compared() = compareFrom.toString() to compareTo.toString()
        assertEquals("2026-11-16" to "2026-11-21", window(Period.Week).compared())
        assertEquals("2026-02-01" to "2026-03-01", window(Period.Month, on = day("2026-03-31")).compared())
        assertEquals("2026-09-01" to "2026-10-01", window(Period.Month, -1).compared())
        assertEquals("2025-01-01" to "2025-11-28", window(Period.Year).compared())
    }

    @Test
    fun monthsFollowTheBudgetCycle() {
        val cycle = window(Period.Month, startDay = 27)
        cycle.assertRange("2026-11-27", "2026-12-27")
        assertEquals("2026-12", cycle.cycleKey)
        assertEquals(day("2026-10-27") to day("2026-10-28"), cycle.compareFrom to cycle.compareTo)
        assertEquals(PeriodTitle("Tháng 12, 2026", "Tháng này · 27/11 – 26/12"), periodTitle(cycle, today))

        assertEquals("2026-11", window(Period.Month, on = day("2026-11-26"), startDay = 27).cycleKey)
        assertEquals("2026-10", window(Period.Month, -1, startDay = 10).cycleKey)
        assertEquals(1, window(Period.Month, startDay = 31).cycleStartDay)
    }

    @Test
    fun placesSeriesByDate() {
        val week = chartBuckets(window(Period.Week), listOf(ReportBucket("2026-11-25", 45_000, 2)), today)
        assertEquals(listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN"), week.map { it.axisLabel })
        assertEquals("Thứ Tư, 25/11", week[2].label)
        assertEquals(45_000L, week[2].amountMinor)
        assertTrue(week[4].isCurrent && week.drop(5).all { it.isFuture })

        val month = chartBuckets(window(Period.Month, -9), emptyList(), today)
        assertEquals(28, month.size)
        assertEquals(listOf("1", "8", "15", "22"), month.map { it.axisLabel }.filter(String::isNotEmpty))

        val year = chartBuckets(window(Period.Year), listOf(ReportBucket("2026-03", 900_000, 5)), today)
        assertEquals(12, year.size)
        assertEquals("Tháng 3, 2026" to 900_000L, year[2].label to year[2].amountMinor)
        assertTrue(year[10].isCurrent && year[11].isFuture)
    }

    @Test
    fun selectsTodayThenTheBusiestBucket() {
        assertEquals("2026-11-27", defaultBucketKey(chartBuckets(window(Period.Week), emptyList(), today)))
        val series = listOf(ReportBucket("2026-11-17", 10_000), ReportBucket("2026-11-19", 90_000))
        assertEquals("2026-11-19", defaultBucketKey(chartBuckets(window(Period.Week, -1), series, today)))
    }

    @Test
    fun namesPeriods() {
        fun title(period: Period, offset: Int) = periodTitle(window(period, offset), today)
        assertEquals(PeriodTitle("23 – 29 thg 11", "Tuần này"), title(Period.Week, 0))
        assertEquals(PeriodTitle("26 thg 10 – 1 thg 11", "4 tuần trước"), title(Period.Week, -4))
        assertEquals("29 thg 12, 2025 – 4 thg 1", title(Period.Week, -47).title)
        assertEquals("22 – 28 thg 12, 2025", title(Period.Week, -48).title)
        assertEquals(PeriodTitle("Tháng 10, 2026", "Tháng trước"), title(Period.Month, -1))
        assertEquals(PeriodTitle("Năm 2025", "Năm ngoái"), title(Period.Year, -1))
    }

    @Test
    fun summarisesTheComparison() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        fun summary(change: Double?) = comparisonSummary(
            SpendingReport(
                "VND", 112_400, 4,
                ReportComparison("2026-11-16T17:00:00Z", "2026-11-23T17:00:00Z", 100_000, 3, change),
            ),
            zone,
        )
        assertEquals(Comparison("↑ 12%", "so với 17/11 – 23/11", ComparisonTone.Up), summary(12.4))
        assertEquals("↓ 8%", summary(-8.0).text)
        assertEquals("Kỳ trước chưa có chi tiêu", summary(null).text)
        assertEquals(ComparisonTone.Flat, summary(-0.3).tone)
    }

    @Test
    fun opensThePeriodALinkAsksFor() {
        assertEquals(LinkedPeriod(Period.Week, day("2026-12-14")), linkedPeriod("week", "2026-12-14"))
        assertEquals(LinkedPeriod(Period.Month, null), linkedPeriod("month", "2026-02-31"))
        assertNull(linkedPeriod("year", "2026-12-14"))
        assertNull(linkedPeriod(null, null))

        val monday = day("2026-12-21")
        assertEquals(-1, offsetForDate(Period.Week, day("2026-12-14"), monday))
        assertEquals(-1, offsetForDate(Period.Week, day("2026-12-20"), monday))
        assertEquals(0, offsetForDate(Period.Week, day("2026-12-21"), monday))
        assertEquals(-2, offsetForDate(Period.Week, day("2026-12-14"), day("2026-12-29")))
        assertEquals(-1, offsetForDate(Period.Month, day("2026-11-25"), day("2026-12-25"), 25))
        assertEquals(-1, offsetForDate(Period.Month, day("2026-12-01"), day("2027-01-01")))
        assertEquals(0, offsetForDate(Period.Week, day("2027-01-04"), monday))
        assertEquals(-1, offsetForDate(Period.Year, day("2025-06-01"), monday))
    }

    @Test
    fun drawsTheDailyLimitOnOverlappingWeeks() {
        val budget = Budget(
            cycle = BudgetCycle("2026-12", startDate = "2026-12-01", endDate = "2026-12-31"),
            today = BudgetToday("2026-12-22", 10, allowanceMinor = 120_000),
        )
        fun limit(start: String, budget: Budget?) = weekDailyLimit(window(Period.Week, on = day(start)), budget)
        assertEquals(120_000L, limit("2026-12-21", budget))
        assertEquals(120_000L, limit("2026-11-30", budget))
        assertNull(limit("2026-11-23", budget))
        assertNull(limit("2026-12-21", null))
        assertNull(limit("2026-12-21", budget.copy(today = budget.today!!.copy(allowanceMinor = 0))))
        assertNull(weekDailyLimit(window(Period.Month, on = day("2026-12-21")), budget))
    }
}
