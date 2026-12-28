package vn.devt.billet.feature.expense

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import kotlin.math.roundToInt
import vn.devt.billet.core.format.ViLocale

private const val MAX_AMOUNT_DIGITS = 15

/** Số gõ ngắn cỡ này vẫn đọc được thành nghìn, như `12` cho 12.000. */
private const val MAX_SHORTHAND_DIGITS = 3

/** Chỉ giữ chữ số; ô nhập hiển thị chúng theo nhóm nghìn. */
fun amountDigits(value: String): String = value.filter { it in '0'..'9' }.take(MAX_AMOUNT_DIGITS)

fun parseAmount(value: String): Long? = value.toLongOrNull()?.takeIf { it > 0 }

/** `1250000` → `1.250.000`, giữ nguyên số 0 đứng đầu khi đang gõ dở. */
fun groupDigits(digits: String): String = digits.reversed().chunked(3).joinToString(".").reversed()

/**
 * Số tiền đề nghị khi đang gõ: số trên hoá đơn trước, rồi số đã gõ đọc theo nghìn
 * (`12` → `12000`, `120000`). Không bao giờ đề nghị số đã gõ sẵn.
 */
fun amountSuggestions(typed: String, machineValues: List<String>): List<String> {
    val digits = amountDigits(typed)
    val shorthand = if (digits.isNotEmpty() && digits[0] != '0' && digits.length <= MAX_SHORTHAND_DIGITS) {
        listOf("${digits}000", "${digits}0000")
    } else {
        emptyList()
    }
    return (machineValues + shorthand).distinct().filter { it != digits }
}

val ZoomPresets = listOf(1f, 2f, 5f)

/** Mức zoom kế tiếp trong dải máy hỗ trợ, quay vòng về mức đầu. */
fun nextZoomPreset(ratio: Float, max: Float): Float =
    ZoomPresets.firstOrNull { it > ratio + 0.05f && it <= max } ?: ZoomPresets.first()

fun zoomLabel(ratio: Float): String {
    val rounded = (ratio * 10).roundToInt() / 10f
    return DecimalFormat("0.#", DecimalFormatSymbols(ViLocale)).format(rounded) + "×"
}

/** Mỗi motif chọn ngẫu nhiên một biến thể màu, giữ nguyên thứ tự motif. */
fun pickVariants(photos: List<PlaceholderPhoto>, random: kotlin.random.Random = kotlin.random.Random): List<PlaceholderPhoto> =
    photos.groupBy { it.motifId }.values.map { it.random(random) }
