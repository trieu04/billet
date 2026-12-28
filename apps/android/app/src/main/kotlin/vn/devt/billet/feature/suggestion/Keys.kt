package vn.devt.billet.feature.suggestion

import java.text.Normalizer

// Chuẩn hoá dùng chung với server. Hai bên phải khớp từng byte; vector chung nằm trong
// apps/expo/features/suggestion/test-vectors.json.

private const val GEOHASH_ALPHABET = "0123456789bcdefghjkmnpqrstuvwxyz"
const val PLACE_KEY_PRECISION = 7

fun encodeGeohash(latitude: Double, longitude: Double, precision: Int = PLACE_KEY_PRECISION): String {
    require(latitude in -90.0..90.0) { "latitude phải nằm trong [-90, 90]" }
    require(longitude in -180.0..180.0) { "longitude phải nằm trong [-180, 180]" }
    require(precision in 1..12) { "precision phải nằm trong [1, 12]" }

    val lat = doubleArrayOf(-90.0, 90.0)
    val lng = doubleArrayOf(-180.0, 180.0)
    var longitudeTurn = true
    return buildString {
        repeat(precision) {
            var bits = 0
            repeat(5) {
                val range = if (longitudeTurn) lng else lat
                val value = if (longitudeTurn) longitude else latitude
                val middle = (range[0] + range[1]) / 2
                bits = bits shl 1
                if (value >= middle) {
                    bits = bits or 1
                    range[0] = middle
                } else {
                    range[1] = middle
                }
                longitudeTurn = !longitudeTurn
            }
            append(GEOHASH_ALPHABET[bits])
        }
    }
}

/** Geohash 7 ký tự (khoảng 150 m), hoặc `null` khi toạ độ không dùng được. */
fun toPlaceKey(latitude: Double, longitude: Double): String? =
    runCatching { encodeGeohash(latitude, longitude) }.getOrNull()

private val CombiningMarks = Regex("""\p{M}+""")
private val NonWord = Regex("""[^\p{L}\p{N}]+""")

/** Chữ thường, bỏ dấu tiếng Việt (gồm `đ` → `d`), giữ nguyên dấu câu. */
fun stripDiacritics(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(CombiningMarks, "")
    .replace('đ', 'd')
    .replace('Đ', 'd')
    .lowercase(java.util.Locale.ROOT)

fun normalizeMerchantKey(name: String): String = stripDiacritics(name).replace(NonWord, " ").trim()

fun toMerchantKey(name: String?): String? = name?.let(::normalizeMerchantKey)?.ifEmpty { null }
