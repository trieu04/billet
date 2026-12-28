package vn.devt.billet.core.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

val ViLocale: Locale = Locale.forLanguageTag("vi-VN")

const val HIDDEN_MONEY = "•••"
const val HIDDEN_MONEY_LABEL = "Số tiền đã ẩn"

fun fractionDigits(currency: String): Int =
    runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(0).coerceAtLeast(0)

/** `58000` → `58.000₫`; tiền có phần lẻ như USD được chia theo số chữ số thập phân của nó. */
fun formatMoney(amountMinor: Long, currency: String = "VND"): String {
    val digits = fractionDigits(currency)
    val number = NumberFormat.getNumberInstance(ViLocale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }.format(BigDecimal.valueOf(amountMinor, digits))
    val symbol = when (currency) {
        "VND" -> "₫"
        else -> "\u00A0" + runCatching { Currency.getInstance(currency).getSymbol(Locale.US) }.getOrDefault(currency)
    }
    return "$number$symbol"
}

/** Số tiền người dùng gõ → đơn vị nhỏ nhất; `null` khi không hợp lệ hoặc không dương. */
fun majorToMinor(value: String, currency: String): Long? {
    val normalized = value.trim().replace(',', '.')
    if (!Regex("""\d+(\.\d{1,2})?""").matches(normalized)) return null
    val minor = BigDecimal(normalized).movePointRight(fractionDigits(currency))
        .setScale(0, RoundingMode.HALF_UP)
    if (minor > BigDecimal(MAX_SAFE_MINOR)) return null
    return minor.toLong().takeIf { it > 0 }
}

fun minorToMajor(value: Long, currency: String): String =
    BigDecimal.valueOf(value, fractionDigits(currency)).stripTrailingZeros().toPlainString()

/** Trần của API (số nguyên an toàn trong JavaScript). */
const val MAX_SAFE_MINOR = 9_007_199_254_740_991L

/** Số tiền rút gọn cho biểu đồ: `850k`, `1,2tr`, `3,4tỷ`. */
fun compactMoney(amountMinor: Long, currency: String = "VND"): String {
    fun short(value: Double) = NumberFormat.getNumberInstance(ViLocale).apply {
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
        isGroupingUsed = false
    }.format(value)
    val major = BigDecimal.valueOf(amountMinor, fractionDigits(currency)).toDouble()
    return when {
        currency != "VND" -> short(major)
        major >= 1_000_000_000 -> "${short(major / 1_000_000_000)}tỷ"
        // Từ 999.500 trở lên làm tròn sẽ ra "1000k", nên chuyển sang triệu.
        major >= 999_500 -> "${short(major / 1_000_000)}tr"
        major >= 1_000 -> "${Math.round(major / 1_000)}k"
        else -> "$amountMinor₫"
    }
}
