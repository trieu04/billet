package vn.devt.billet.feature.suggestion

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min

// Bộ đọc hoá đơn tiếng Việt từ chữ OCR trên máy. OCR có thể mất dấu hoặc đọc nhầm "đ", nên từ khoá
// luôn so trên chữ thường không dấu, còn số tiền dựa vào chữ số và dấu phân cách.

data class AmountMatch(val value: Long, val confidence: Double, val line: Int)

data class DateMatch(val value: Instant, val confidence: Double, val line: Int, val hasTime: Boolean)

data class MerchantMatch(val value: String, val confidence: Double, val line: Int)

/** Ứng viên theo trường, tốt nhất đứng trước. */
data class Receipt(
    val amounts: List<AmountMatch>,
    val dates: List<DateMatch>,
    val merchants: List<MerchantMatch>,
)

private val VietnamOffset: ZoneOffset = ZoneOffset.ofHours(7)

fun parseReceipt(lines: List<OcrLine>, captureTime: Instant? = null, offset: ZoneOffset = VietnamOffset): Receipt {
    val norms = lines.map { stripDiacritics(it.text) }
    return Receipt(parseAmounts(lines, norms), parseDates(norms, captureTime, offset), parseMerchants(lines, norms))
}

/** Ứng viên tốt nhất của mỗi trường dưới dạng ứng viên cho bộ trộn. */
fun Receipt.toCandidates(): List<Candidate> = listOfNotNull(
    amounts.firstOrNull()?.let {
        Candidate("ocr:amountMinor", SuggestionField.Amount, it.value.toString(), SuggestionSource.Ocr, it.confidence)
    },
    dates.firstOrNull()?.let {
        Candidate("ocr:occurredAt", SuggestionField.OccurredAt, it.value.toIso(), SuggestionSource.Ocr, it.confidence)
    },
    merchants.firstOrNull()?.let {
        Candidate("ocr:merchant", SuggestionField.Merchant, it.value, SuggestionSource.Ocr, it.confidence)
    },
)

// --- Số tiền ---------------------------------------------------------------------------------

private const val MIN_AMOUNT = 1_000L
private const val MAX_AMOUNT = 999_999_999L
private const val FALLBACK_BEST = 0.45
private const val FALLBACK_OTHER = 0.3
private const val SUBTOTAL_CONFIDENCE = 0.45

private enum class LineKind { Excluded, Subtotal, Total, Other }

private data class AmountToken(val value: Long, val hasSeparator: Boolean, val hasCurrency: Boolean)

private val CashLine = Regex(
    """\b(?:tien mat|tien khach dua|khach dua|khach tra|tien thua|tien thoi|thoi lai|tra lai|tien tra lai|cash|change|tien tip)\b""",
)
private val ContactLine = Regex(
    """\b(?:dt|tel|sdt|hotline|phone|fax|zalo|mst|ma so thue|tax code|stk|so tai khoan|ma giao dich|transaction id|so du|balance(?! due)|dia chi|dc|ma don|ma hd|so hd|so hoa don|bill no|order no|bien so|so ve|ma ve)\b""",
)

// Nhãn chỉ là mã định danh khi đứng đầu dòng: "Thanh toan tu tai khoan" vẫn là dòng tổng.
private val AccountLine = Regex("""^\W*(?:tai khoan|reference)\b""")
private val TaxOrDiscountLine = Regex(
    """\b(?:vat|thue|gtgt|giam gia|chiet khau|khuyen mai|discount|phi dich vu|phi phuc vu|service charge|voucher|diem tich luy|tich diem|points?)\b""",
)
private val SubtotalLine = Regex(
    """\b(?:tam tinh|tong tien hang|tong hang|cong tien hang|tien hang|subtotal|sub total|tong tam|truoc thue|truoc giam gia)\b""",
)

// Bậc cao đứng trước; mẫu khớp đầu tiên quyết định độ tin cậy gốc.
private val TotalTiers = listOf(
    Regex(
        """\b(?:tong cong thanh toan|tong tien thanh toan|tong thanh toan|so tien thanh toan|so tien giao dich|so tien chuyen|tien thanh toan|can thanh toan|phai thanh toan|grand total|amount due|total due|balance due)\b""",
    ) to 0.95,
    Regex("""\bthanh toan\b""") to 0.92,
    Regex("""\b(?:tong cong|tong tien|tong so tien|tong bill|tong don|total)\b""") to 0.9,
    Regex("""\bthanh tien\b""") to 0.7,
)

private val CurrencySuffix = Regex("""^\s*(?:vnd|dong|d|₫)(?![a-z])""")
private val AmountOnlyLine = Regex("""[\s:]*\d[\d.,]*\s*(?:vnd|dong|d|₫)?\s*""")
private val NumberToken = Regex("""\d[\d.,]*""")
private val GroupedNumber = Regex("""(\d{1,3})((?:[.,]\d{3})+)(?:[.,]\d{1,2})?""")
private val Digits = Regex("""\d+""")
private val Percentage = Regex("""\d[\d.,]*\s*%""")
private val Parenthesised = Regex("""\([^)]*\)""")
private val IncludesNote = Regex("""\b(?:da|bao)\s+gom\b.*$""")
private val InclNote = Regex("""\bincl\w*\b.*$""")

private fun classifyLine(norm: String): Pair<LineKind, Double> {
    // Ghi chú như "(da gom VAT 8%)" không được biến dòng tổng thành dòng thuế.
    val core = norm.replace(Parenthesised, " ").replace(IncludesNote, " ").replace(InclNote, " ")
    if (listOf(ContactLine, AccountLine, CashLine).any { it.containsMatchIn(core) }) return LineKind.Excluded to 0.0
    if (SubtotalLine.containsMatchIn(core)) return LineKind.Subtotal to SUBTOTAL_CONFIDENCE
    if (TaxOrDiscountLine.containsMatchIn(core)) return LineKind.Excluded to 0.0
    val tier = TotalTiers.firstOrNull { it.first.containsMatchIn(core) }
    return if (tier != null) LineKind.Total to tier.second else LineKind.Other to 0.0
}

private fun String.mask(pattern: Regex) = replace(pattern) { " ".repeat(it.value.length) }

/** Xoá ngày, giờ và phần trăm: chúng trông giống số tiền nhưng không phải. */
private fun maskNonAmounts(norm: String) = norm.mask(DatePattern).mask(IsoDatePattern).mask(TimePattern).mask(Percentage)

private fun extractAmounts(norm: String, allowBareDigits: Boolean): List<AmountToken> {
    val masked = maskNonAmounts(norm)
    return NumberToken.findAll(masked).mapNotNull { match ->
        val raw = match.value.trimEnd('.', ',')
        if (raw.startsWith("0")) return@mapNotNull null
        val hasCurrency = CurrencySuffix.containsMatchIn(masked.substring(match.range.last + 1))
        val grouped = GroupedNumber.matchEntire(raw)
        val value = when {
            grouped != null ->
                (grouped.groupValues[1] + grouped.groupValues[2].filter(Char::isDigit)).toLongOrNull()
            Digits.matches(raw) && (hasCurrency || allowBareDigits) -> raw.toLongOrNull()
            else -> null
        }
        value?.takeIf { it in MIN_AMOUNT..MAX_AMOUNT }?.let { AmountToken(it, grouped != null, hasCurrency) }
    }.toList()
}

private fun isAmountOnly(norm: String) = AmountOnlyLine.matches(maskNonAmounts(norm))

private fun verticalOverlap(a: OcrBox, b: OcrBox): Double =
    (min(a.y + a.height, b.y + b.height) - max(a.y, b.y)) / min(a.height, b.height)

/** OCR hay tách "TONG CONG" và "58.000" trên cùng một hàng thành hai dòng. */
private fun findPairedLine(lines: List<OcrLine>, norms: List<String>, index: Int): Int? {
    val label = lines[index].box
    val others = lines.indices.filter { it != index && label != null && lines[it].box != null }
    if (label != null && others.isNotEmpty()) {
        return others.filter {
            val box = lines[it].box!!
            isAmountOnly(norms[it]) && box.x >= label.x && verticalOverlap(label, box) >= 0.5
        }.minByOrNull { lines[it].box!!.x }
    }
    return (index + 1).takeIf { it < norms.size && isAmountOnly(norms[it]) }
}

private fun parseAmounts(lines: List<OcrLine>, norms: List<String>): List<AmountMatch> {
    val found = LinkedHashMap<Long, AmountMatch>()
    val fallback = mutableListOf<Pair<AmountToken, Int>>()

    fun record(value: Long, confidence: Double, line: Int) {
        val existing = found[value]
        val keep = existing != null &&
            (existing.confidence > confidence || (existing.confidence == confidence && existing.line > line))
        if (!keep) found[value] = AmountMatch(value, confidence, line)
    }

    norms.forEachIndexed { line, norm ->
        val (kind, base) = classifyLine(norm)
        if (kind == LineKind.Excluded) return@forEachIndexed
        if (kind == LineKind.Other) {
            extractAmounts(norm, allowBareDigits = false).forEach { fallback += it to line }
            return@forEachIndexed
        }
        val own = extractAmounts(norm, allowBareDigits = true)
        val paired = if (own.isEmpty()) {
            findPairedLine(lines, norms, line)?.let { extractAmounts(norms[it], allowBareDigits = true) }.orEmpty()
        } else {
            emptyList()
        }
        // Số tiền là số cuối trên dòng tổng ("Tong cong 3 mon 58.000").
        val token = (own.lastOrNull() ?: paired.lastOrNull()) ?: return@forEachIndexed
        val confidence = base +
            (if (token.hasCurrency) 0.03 else 0.0) -
            (if (paired.isNotEmpty()) 0.05 else 0.0) -
            (if (token.hasSeparator || token.hasCurrency) 0.0 else 0.05)
        record(token.value, confidence.coerceIn(0.0, 0.99), line)
    }

    if (found.isEmpty()) {
        // Không có dòng nào mang nhãn: số lớn nhất đứng riêng chỉ là phỏng đoán yếu cho tổng tiền.
        fallback.sortedWith(
            compareByDescending<Pair<AmountToken, Int>> { it.first.value }.thenByDescending { it.second },
        ).forEachIndexed { rank, (token, line) ->
            val base = if (rank == 0) FALLBACK_BEST else FALLBACK_OTHER
            record(token.value, base + if (token.hasCurrency) 0.05 else 0.0, line)
        }
    } else {
        fallback.forEach { (token, line) -> if (token.value !in found) record(token.value, FALLBACK_OTHER, line) }
    }
    return found.values.sortedWith(compareByDescending<AmountMatch> { it.confidence }.thenByDescending { it.line })
}

// --- Ngày giờ --------------------------------------------------------------------------------

private val DatePattern = Regex("""(?<!\d)(\d{1,2})\s?([/\-.])\s?(\d{1,2})\s?\2\s?(\d{4}|\d{2})(?!\d)""")
private val IsoDatePattern = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)""")
private val LongDatePattern = Regex("""ngay\s*(\d{1,2})\s*thang\s*(\d{1,2})\s*nam\s*(\d{4})""")

// `[h:]` chứ không phải `[:h]`: regex ICU của Android hiểu `[:` là mở đầu lớp ký tự POSIX.
private val TimePattern = Regex("""(?<!\d)(\d{1,2})\s?[h:]\s?(\d{2})(?:\s?:\s?(\d{2}))?(?:\s?(am|pm))?(?!\d)""")
private val DateKeyword = Regex("""\b(?:ngay|date|thoi gian|gio|time|in luc|vao|ra)\b""")

private data class FoundDate(val date: LocalDate, val shortYear: Boolean)

private fun findDates(norm: String): List<FoundDate> {
    fun of(year: String, month: String, day: String): FoundDate? {
        val short = year.length == 2
        val fullYear = if (short) 2000 + year.toInt() else year.toInt()
        if (fullYear !in 2000..2099) return null
        return runCatching { LocalDate.of(fullYear, month.toInt(), day.toInt()) }.getOrNull()
            ?.let { FoundDate(it, short) }
    }
    return IsoDatePattern.findAll(norm).mapNotNull { of(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
        .plus(LongDatePattern.findAll(norm).mapNotNull { of(it.groupValues[3], it.groupValues[2], it.groupValues[1]) })
        .plus(DatePattern.findAll(norm).mapNotNull { of(it.groupValues[4], it.groupValues[3], it.groupValues[1]) })
        .toList()
}

/** Phút trong ngày, hoặc `null`. Ngày như "12.03.25" không được đọc thành giờ. */
private fun findMinuteOfDay(norm: String): Int? = TimePattern.findAll(norm.mask(DatePattern)).firstNotNullOfOrNull {
    var hour = it.groupValues[1].toInt()
    val minute = it.groupValues[2].toInt()
    when (it.groupValues[4]) {
        "pm" -> if (hour < 12) hour += 12
        "am" -> if (hour == 12) hour = 0
    }
    if (hour < 24 && minute < 60) hour * 60 + minute else null
}

private fun parseDates(norms: List<String>, captureTime: Instant?, offset: ZoneOffset): List<DateMatch> {
    val best = LinkedHashMap<Instant, DateMatch>()
    norms.forEachIndexed { line, norm ->
        val minute = findMinuteOfDay(norm)
        val keyword = DateKeyword.containsMatchIn(norm)
        for ((date, shortYear) in findDates(norm)) {
            val dayStart = date.atStartOfDay().toInstant(offset)
            // Hoá đơn chỉ có ngày: cùng ngày chụp thì lấy giờ chụp, khác ngày thì lấy 12:00.
            val instant = when {
                minute != null -> dayStart.plus(minute.toLong(), ChronoUnit.MINUTES)
                captureTime != null && captureTime.atOffset(offset).toLocalDate() == date -> captureTime
                else -> dayStart.plus(12, ChronoUnit.HOURS)
            }
            val confidence = 0.7 +
                (if (keyword) 0.15 else 0.0) +
                (if (minute != null) 0.05 else 0.0) -
                (if (shortYear) 0.1 else 0.0)
            val match = DateMatch(instant, confidence.coerceIn(0.0, 0.95), line, minute != null)
            val existing = best[instant]
            if (existing == null || existing.confidence < match.confidence) best[instant] = match
        }
    }
    return best.values.sortedWith(compareByDescending<DateMatch> { it.confidence }.thenBy { it.line })
}

// --- Cửa hàng --------------------------------------------------------------------------------

private const val MERCHANT_SCAN_LINES = 8

private val BoilerplateLine = Regex(
    """\b(?:hoa don|phieu|receipt|invoice|bill|ban hang|gtgt|cam on|thank|welcome|xin chao|hen gap lai|wifi|password|website|email|ngay|date|gio|thu ngan|nhan vien|khach hang|so ban|quay|pos|stt|mst|ma so thue|hotline|tel|sdt|dt|fax|zalo|vat|tax)\b""",
)
private val BoilerplateSubstring = Regex("""www\.|https?:|@|\.com\b|\.vn\b""")
private val TableHeaderWords = Regex("""\b(?:stt|ten hang|mat hang|don gia|so luong|sl|dvt|thanh tien)\b""")
private val AddressPrefix = Regex("""^(?:dia chi|d/c|dc|add(?:ress)?|dchi)\b""")
private val AddressAbbreviation = Regex("""(?:^|[\s,])(?:tp|q|p|f|h|tx|x)\.\s?[a-z0-9]""")

// "12 Nguyen Hue 1" là số nhà kèm tên đường; "7 Eleven" vẫn hợp lệ.
private val HouseNumber = Regex("""^\d+[a-z]?(?:[/-]\d+[a-z]?)*\s+\S+\s+\S+""")
private val MerchantEdges = Regex("""^[^\p{L}\p{N}]+|[^\p{L}\p{N})]+$""")
private val Whitespace = Regex("""\s+""")

private fun isAddressLine(norm: String): Boolean {
    if (AddressPrefix.containsMatchIn(norm)) return true
    if (',' in norm && (norm.any(Char::isDigit) || AddressAbbreviation.containsMatchIn(norm))) return true
    return HouseNumber.containsMatchIn(norm)
}

private fun isPlausibleMerchant(text: String): Boolean {
    if (text.length !in 3..50) return false
    val norm = stripDiacritics(text)
    val letters = text.count(Char::isLetter)
    val visible = text.count { !it.isWhitespace() }.toDouble()
    if (letters < 3 || text.count(Char::isDigit) / visible > 0.4 || letters / visible < 0.6) return false
    return !BoilerplateLine.containsMatchIn(norm) &&
        !BoilerplateSubstring.containsMatchIn(norm) &&
        !isAddressLine(norm) &&
        findDates(norm).isEmpty()
}

private fun parseMerchants(lines: List<OcrLine>, norms: List<String>): List<MerchantMatch> {
    val merchants = mutableListOf<MerchantMatch>()
    for (index in 0 until min(lines.size, MERCHANT_SCAN_LINES)) {
        // Bảng món nằm sau phần đầu hoá đơn, từ đó trở đi không còn tên cửa hàng.
        if (TableHeaderWords.findAll(norms[index]).count() >= 2) break
        val text = lines[index].text.replace(Whitespace, " ").replace(MerchantEdges, "").trim()
        if (!isPlausibleMerchant(text)) continue
        val letters = text.filter(Char::isLetter)
        val shout = letters.count { it == it.uppercaseChar() }.toDouble() / letters.length >= 0.7
        val confidence = 0.72 - merchants.size * 0.06 - index * 0.04 + if (shout) 0.05 else 0.0
        merchants += MerchantMatch(text, confidence.coerceIn(0.3, 0.8), index)
    }
    return merchants.sortedWith(compareByDescending<MerchantMatch> { it.confidence }.thenBy { it.line })
}
