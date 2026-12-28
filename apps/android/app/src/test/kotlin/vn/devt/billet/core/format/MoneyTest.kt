package vn.devt.billet.core.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun formatsByCurrency() {
        assertEquals("1.250.000₫", formatMoney(1_250_000))
        assertEquals("12,50\u00A0$", formatMoney(1_250, "USD"))
    }

    @Test
    fun shortensChartAmounts() = mapOf(
        850L to "850₫",
        85_400L to "85k",
        680_000L to "680k",
        999_600L to "1tr",
        1_250_000L to "1,3tr",
        5_000_000L to "5tr",
        2_000_000_000L to "2tỷ",
    ).forEach { (amount, expected) -> assertEquals(expected, compactMoney(amount)) }

    @Test
    fun convertsTypedAmounts() {
        assertEquals(58_000L, majorToMinor("58000", "VND"))
        assertEquals(1_250L, majorToMinor("12,5", "USD"))
        assertEquals("12.5", minorToMajor(1_250, "USD"))
        listOf("", "0", "-5", "abc", "99999999999999999").forEach { assertNull(it, majorToMinor(it, "VND")) }
    }
}
