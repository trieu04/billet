package vn.devt.billet.feature.search

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.devt.billet.core.data.ExpenseFilter
import vn.devt.billet.core.model.CurrencyTotal

class SearchModelTest {
    private val today = LocalDate.of(2026, 12, 15)

    private fun range(filters: SearchFilters) =
        periodRange(filters, today)?.let { (from, to) -> from.toString() to to.toString() }

    @Test
    fun periodsCoverWholeDays() {
        assertEquals("2026-12-01" to "2027-01-01", range(SearchFilters(period = SearchPeriod.ThisMonth)))
        assertEquals("2026-11-01" to "2026-12-01", range(SearchFilters(period = SearchPeriod.LastMonth)))
        assertEquals("2026-11-16" to "2026-12-16", range(SearchFilters(period = SearchPeriod.Last30Days)))
        val custom = SearchFilters(period = SearchPeriod.Custom, from = "2026-12-10", to = "2026-12-01")
        assertEquals("2026-12-01" to "2026-12-11", range(custom))
        assertNull(range(custom.copy(from = "2026-13-01")))
        assertNull(range(SearchFilters()))
    }

    @Test
    fun mapsToTheApiFilter() = assertEquals(
        ExpenseFilter(
            from = "2026-11-30T17:00:00Z",
            to = "2026-12-31T17:00:00Z",
            query = "phở",
            categoryIds = listOf("1", "4"),
            merchantKey = "pho thin",
            minAmountMinor = 10_000,
            hasMedia = false,
        ),
        SearchFilters(
            text = "  phở  ",
            period = SearchPeriod.ThisMonth,
            categoryIds = listOf("1", "4"),
            merchantKey = "pho thin",
            minAmount = 10_000,
            hasMedia = false,
        ).toExpenseFilter(today, ZoneId.of("Asia/Ho_Chi_Minh")),
    )

    @Test
    fun countsSheetFiltersOnly() {
        assertEquals(0, SearchFilters(text = "pho", period = SearchPeriod.ThisMonth).sheetCount)
        val filters = SearchFilters(categoryIds = listOf("1", "2"), minAmount = 1, maxAmount = 2, hasMedia = true)
        assertEquals(3, filters.sheetCount)
    }

    @Test
    fun resultButtonSaysWhatItOpens() {
        val totals = listOf(CurrencyTotal("VND", 1_200_000, 12))
        assertEquals(ResultButton("Xem 12 khoản · 1,2tr", true), resultButton(totals, amountsHidden = false))
        assertEquals(ResultButton("Xem 12 khoản", true), resultButton(totals, amountsHidden = true))
        assertEquals(ResultButton("Không có khoản nào", false), resultButton(emptyList(), amountsHidden = false))
        assertEquals(false, resultButton(null, amountsHidden = false).enabled)
    }
}
