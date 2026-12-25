package vn.devt.billet.core.format

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.TemporalAdjusters

private val DATE_TIME_INPUT = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm")
    .withResolverStyle(ResolverStyle.STRICT)
private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

fun zoneOf(id: String?): ZoneId =
    id?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

fun parseInstant(value: String): Instant? = runCatching { Instant.parse(value) }.getOrNull()

fun parseLocalDate(value: String?): LocalDate? = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

fun Instant.localDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = atZone(zone).toLocalDate()

fun Instant.timeText(zone: ZoneId = ZoneId.systemDefault()): String = TIME.format(atZone(zone))

fun Instant.dateTimeText(zone: ZoneId = ZoneId.systemDefault()): String =
    DATE_TIME_INPUT.format(atZone(zone))

fun parseDateTimeText(value: String, zone: ZoneId = ZoneId.systemDefault()): Instant? =
    runCatching { LocalDateTime.parse(value.trim(), DATE_TIME_INPUT).atZone(zone).toInstant() }.getOrNull()

/** Bắt đầu ngày địa phương dưới dạng ISO instant, đúng định dạng API nhận cho `from`/`to`. */
fun LocalDate.startIso(zone: ZoneId = ZoneId.systemDefault()): String =
    atStartOfDay(zone).toInstant().toString()

fun LocalDate.dayMonth(): String = DAY_MONTH.format(this)

fun LocalDate.fullDate(): String = DAY_MONTH_YEAR.format(this)

fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun DayOfWeek.shortName(): String = if (this == DayOfWeek.SUNDAY) "CN" else "T${value + 1}"

fun DayOfWeek.longName(): String = when (this) {
    DayOfWeek.MONDAY -> "Thứ Hai"
    DayOfWeek.TUESDAY -> "Thứ Ba"
    DayOfWeek.WEDNESDAY -> "Thứ Tư"
    DayOfWeek.THURSDAY -> "Thứ Năm"
    DayOfWeek.FRIDAY -> "Thứ Sáu"
    DayOfWeek.SATURDAY -> "Thứ Bảy"
    DayOfWeek.SUNDAY -> "Chủ Nhật"
}

fun YearMonth.title(): String = "Tháng $monthValue, $year"

/** "Hôm nay", "Hôm qua", hoặc "Thứ Hai, 21/12" (kèm năm khi khác năm hiện tại). */
fun LocalDate.relativeTitle(today: LocalDate): String = when (this) {
    today -> "Hôm nay"
    today.minusDays(1) -> "Hôm qua"
    else -> "${dayOfWeek.longName()}, ${if (year == today.year) dayMonth() else fullDate()}"
}
