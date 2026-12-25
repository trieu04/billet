package vn.devt.billet.feature.suggestion

import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {
    private fun parse(text: String) = parseReceipt(lines(text), CaptureInstant)
    private fun amountOf(text: String) = parse(text).amounts.firstOrNull()?.value
    private fun merchantOf(text: String) = parse(text).merchants.firstOrNull()?.value

    @Test
    fun readsRealisticReceipts() = ReceiptFixtures.forEach { fixture ->
        val receipt = parseReceipt(fixture.lines, CaptureInstant)
        val amount = receipt.amounts.firstOrNull()
        if (fixture.amount != null) {
            assertEquals(fixture.name, fixture.amount, amount?.value)
            assertTrue(fixture.name, amount!!.confidence >= 0.8)
        } else {
            assertTrue(fixture.name, (amount?.confidence ?: 0.0) < 0.8)
        }
        assertEquals(fixture.name, fixture.date, receipt.dates.firstOrNull()?.value?.toIso())
        if (fixture.merchant != null) {
            assertEquals(fixture.name, fixture.merchant, receipt.merchants.firstOrNull()?.value)
        }
    }

    @Test
    fun readsAmountFormats() = mapOf(
        "TỔNG CỘNG 58.000" to 58_000L,
        "TỔNG CỘNG: 58,000đ" to 58_000L,
        "TONG CONG 58.000 VND" to 58_000L,
        "Tổng cộng 58.000 VNĐ" to 58_000L,
        "THANH TOAN: 1.250.000" to 1_250_000L,
        "Tổng tiền 58000" to 58_000L,
        "Tổng tiền: 58.000,00" to 58_000L,
        "Thanh toán 2.500.000₫" to 2_500_000L,
        "TOTAL 120,000" to 120_000L,
        "Tổng cộng (3 món) 58.000" to 58_000L,
        "Tổng cộng 12,50" to null,
        "Tổng cộng 500" to null,
        "Tổng cộng 12.345.678.901" to null,
    ).forEach { (text, expected) -> assertEquals(text, expected, amountOf(text)) }

    @Test
    fun prefersTheAmountActuallyPaid() {
        val paid = parse("Tổng cộng 60.000\nGiảm giá 2.000\nThanh toán 58.000").amounts
        assertEquals(58_000L, paid[0].value)
        assertTrue(paid[0].confidence > paid[1].confidence)

        val values = parse(
            "Tạm tính 100.000\nVAT 10% 10.000\nTổng cộng 110.000\nTiền mặt 200.000\nTiền thừa 90.000",
        ).amounts.map { it.value }
        assertEquals(110_000L, values.first())
        assertTrue(values.none { it in setOf(200_000L, 90_000L, 10_000L) })

        assertEquals(58_000L, amountOf("Tổng cộng 60.000\nTổng cộng 58.000"))
        assertEquals(110_000L, amountOf("Tổng cộng (đã bao gồm VAT 10%) 110.000"))
        assertEquals(110_000L, amountOf("Tổng tiền đã gồm VAT 110.000"))
    }

    @Test
    fun weakAmountsStayBelowThePrefillThreshold() {
        val subtotal = parse("Tạm tính 58.000").amounts.first()
        assertEquals(58_000L, subtotal.value)
        assertTrue(subtotal.confidence < 0.8)

        val loose = parse("Trà đào 35.000\nBánh 45.000").amounts
        assertEquals(listOf(45_000L, 35_000L), loose.map { it.value })
        assertTrue(loose[0].confidence < 0.6)

        val noise = "ĐT: 0903.123.456\nNgày 28/10/2026 08:42\nGiảm 10%\nHotline 1900 1234"
        assertTrue(parse(noise).amounts.isEmpty())
    }

    @Test
    fun pairsLabelsWithAmountsOnOtherLines() {
        val same = parse("Tổng cộng 58.000").amounts.first()
        val paired = parse("Tổng cộng\n58.000").amounts.first()
        assertTrue(paired.confidence in 0.8..<same.confidence)

        val rows = parseReceipt(
            listOf(
                OcrLine("Tổng cộng", OcrBox(0.1, 0.5, 0.3, 0.03)),
                OcrLine("99.000", OcrBox(0.7, 0.2, 0.2, 0.03)),
                OcrLine("58.000", OcrBox(0.7, 0.5, 0.2, 0.03)),
            ),
        )
        assertEquals(58_000L, rows.amounts.first().value)
    }

    @Test
    fun readsDateFormats() = mapOf(
        "Ngày 28/10/2026" to "2026-10-28T05:00:00.000Z",
        "28-10-2026" to "2026-10-28T05:00:00.000Z",
        "28/10/26" to "2026-10-28T05:00:00.000Z",
        "28.10.2026" to "2026-10-28T05:00:00.000Z",
        "Ngày 28/10/2026 08:42" to "2026-10-28T01:42:00.000Z",
        "08:42:15 28-10-26" to "2026-10-28T01:42:00.000Z",
        "Ngay: 28/10/2026 8h05" to "2026-10-28T01:05:00.000Z",
        "28/10/2026 08:42 PM" to "2026-10-28T13:42:00.000Z",
        "Ngay 28 thang 10 nam 2026" to "2026-10-28T05:00:00.000Z",
        "2026-10-28 08:42" to "2026-10-28T01:42:00.000Z",
        "28 / 10 / 2026" to "2026-10-28T05:00:00.000Z",
        "31/10/2026" to CaptureInstant.toIso(),
        "31/02/2026" to null,
        "32/10/2026" to null,
        "28/13/2026" to null,
        "Tổng cộng 1.250.000" to null,
    ).forEach { (text, expected) -> assertEquals(text, expected, parse(text).dates.firstOrNull()?.value?.toIso()) }

    @Test
    fun ranksDatesAndHonoursTheOffset() {
        val utc = parseReceipt(lines("28/10/2026 08:42"), CaptureInstant, ZoneOffset.UTC)
        assertEquals(Instant.parse("2026-10-28T08:42:00Z"), utc.dates.first().value)

        val ranked = parse("01/01/2026\nNgày: 28/10/2026 08:42").dates
        assertEquals("2026-10-28T01:42:00.000Z", ranked[0].value.toIso())
        assertTrue(ranked[0].confidence > ranked[1].confidence)
        assertTrue(parse("28/10/26").dates[0].confidence < parse("28/10/2026").dates[0].confidence)
    }

    @Test
    fun findsTheMerchantInTheHeader() {
        assertEquals("Highlands Coffee", merchantOf("Highlands Coffee\nHÓA ĐƠN"))
        val header = """
            0903 123 456
            ĐT: 028 3822 1234
            MST: 0312345678
            12 Nguyễn Huệ, Quận 1
            Địa chỉ: Hà Nội
            HÓA ĐƠN THANH TOÁN
            28/10/2026
            Cơm Tấm Ba Ghiền
        """
        assertEquals("Cơm Tấm Ba Ghiền", merchantOf(header))
        assertEquals("7-Eleven", merchantOf("*** 7-Eleven ***"))
        assertEquals("Phở 24", merchantOf("Phở 24"))
        assertEquals("7 Eleven", merchantOf("12 Nguyễn Huệ Quận 1\n7 Eleven"))
        assertNull(merchantOf("0903123456\n58.000\n---"))
        assertNull(merchantOf("STT Tên hàng SL Thành tiền\nCơm gà"))

        val several = parse("Quán A Một\nQuán Bê Hai").merchants
        assertEquals("Quán A Một", several[0].value)
        assertTrue(several[0].confidence > several[1].confidence)
    }

    @Test
    fun mapsTheBestMatchOfEachFieldToCandidates() {
        val candidates = parse("Quán Cà Phê\nNgày 28/10/2026 08:42\nTổng cộng 58.000").toCandidates()
        assertEquals(
            listOf(
                Triple("ocr:amountMinor", SuggestionField.Amount, "58000"),
                Triple("ocr:occurredAt", SuggestionField.OccurredAt, "2026-10-28T01:42:00.000Z"),
                Triple("ocr:merchant", SuggestionField.Merchant, "Quán Cà Phê"),
            ),
            candidates.map { Triple(it.id, it.field, it.value) },
        )
        assertTrue(parseReceipt(emptyList()).toCandidates().isEmpty())
    }
}
