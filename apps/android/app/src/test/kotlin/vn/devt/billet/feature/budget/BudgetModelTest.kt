package vn.devt.billet.feature.budget

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCategoryLimit
import vn.devt.billet.core.model.BudgetCycle
import vn.devt.billet.core.model.BudgetState
import vn.devt.billet.core.model.BudgetToday

class BudgetModelTest {
    private val today = BudgetToday("2026-12-22", 10, 85_000, 2_400_000, 120_000, 0, BudgetState.Within)
    private val budget = Budget(
        month = "2026-12",
        isSet = true,
        limitMinor = 3_600_000,
        cycle = BudgetCycle("2026-12", 1, startDate = "2026-12-01", endDate = "2026-12-31"),
        today = today,
    )

    private fun pace(day: BudgetToday) = todayPace(budget.copy(today = day))!!
    private fun text(day: BudgetToday) = paceText(pace(day), ::formatMoney)
    private fun formatMoney(value: Long) = formatMoney(value, "VND")

    @Test
    fun labelsTheCycle() {
        assertEquals("Tháng 12", cycleLabel(budget.cycle!!))
        assertEquals(
            "Tháng 12 · 27/11 – 26/12",
            cycleLabel(BudgetCycle("2026-12", 27, startDate = "2026-11-27", endDate = "2026-12-26")),
        )
        assertEquals("tháng 12", budgetMonthLabel("2026-12"))
    }

    @Test
    fun previewsTheCycleOfAStartDay() = mapOf(
        27 to "Tháng 12: 27/11 – 26/12",
        1 to "Tháng 12: 1/12 – 31/12",
        10 to "Tháng 12: 10/12 – 9/1",
        18 to "Tháng 1: 18/12 – 17/1",
    ).forEach { (day, expected) -> assertEquals(expected, cyclePreview(day, LocalDate.of(2026, 12, 18))) }

    @Test
    fun hidesPaceWithoutALimitOrCurrentCycle() {
        assertNull(todayPace(null))
        assertNull(todayPace(budget.copy(today = null)))
        assertNull(todayPace(budget.copy(isSet = false, limitMinor = null)))
        assertNull(todayPace(budget.copy(today = today.copy(allowanceMinor = null, state = null))))
    }

    @Test
    fun readsTheFourPaceStates() {
        assertEquals(PaceTone.Within, pace(today).tone)
        assertEquals(85_000f / 120_000, pace(today).progress, 0.001f)
        assertEquals("Hôm nay 85.000₫", text(today).title)
        assertEquals("Mức 120.000₫/ngày · còn 10 ngày", text(today).detail)

        val near = today.copy(spentMinor = 110_000, state = BudgetState.Near)
        assertEquals(PaceTone.Near, pace(near).tone)
        assertEquals(
            "Hôm nay đã chi 110.000₫, gần chạm mức 120.000₫ mỗi ngày, còn 10 ngày.",
            text(near).spoken,
        )

        val over = today.copy(spentMinor = 135_000, overMinor = 15_000, state = BudgetState.Over)
        assertEquals(1f, pace(over).progress)
        assertEquals("Vượt 15.000₫ · mức 120.000₫/ngày", text(over).detail)

        val spentAll = today.copy(spentBeforeTodayMinor = 3_700_000, allowanceMinor = 0, state = BudgetState.Over)
        assertEquals(PaceTone.OverBudget, pace(spentAll).tone)
        assertEquals("Đã vượt ngân sách tháng 12", text(spentAll).title)
        assertEquals("Hôm nay 85.000₫ · còn 10 ngày", text(spentAll).detail)
    }

    @Test
    fun describesCategoryLimits() {
        fun status(limit: Long, spent: Long) =
            categoryLimitStatus(BudgetCategoryLimit("1", limit, "", spent, limit - spent), ::formatMoney)
        assertEquals(LimitStatus(LimitTone.Within, 0.3f, "Còn 700.000₫"), status(1_000_000, 300_000))
        assertEquals(LimitTone.Near, status(1_000_000, 800_000).tone)
        assertEquals(LimitStatus(LimitTone.Over, 1f, "Vượt 150.000₫"), status(500_000, 650_000))
    }

    @Test
    fun warnsWhenCategoryLimitsExceedTheTotal() {
        fun total(limit: Long?, vararg categories: Long) =
            categoryLimitsOverTotal(Budget(limitMinor = limit, categories = categories.map { BudgetCategoryLimit("1", it) }))
        assertEquals(3_500_000L, total(3_000_000, 2_000_000, 1_500_000))
        assertNull(total(3_000_000, 3_000_000))
        assertNull(total(null, 1))
    }

    @Test
    fun measuresPaceOnTheServerCycle() {
        val cycle = BudgetCycle("2026-12", 27, startDate = "2026-11-27", endDate = "2026-12-26")
        val current = Budget(cycle = cycle, today = BudgetToday("2026-12-15", 12))
        assertEquals(BudgetPace(12, 19.0 / 30), budgetPace(current))
        assertEquals(BudgetPace(0, null), budgetPace(current.copy(today = null)))
        assertEquals(BudgetTone.Ahead, budgetStatus(500_000, 1_000_000, 0.4).tone)
        assertEquals(BudgetTone.On, budgetStatus(400_000, 1_000_000, 0.4).tone)
        assertEquals(BudgetStatus(1.2, BudgetTone.Over), budgetStatus(1_200_000, 1_000_000, null))
    }
}
