package vn.devt.billet.feature.suggestion

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Server so khớp mã theo từng byte nên dùng thẳng bộ vector chung thay vì chép lại. */
class KeysTest {
    private val vectors = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "apps/expo/features/suggestion/test-vectors.json") }
        .first(File::exists)
        .let { Json.parseToJsonElement(it.readText()).jsonObject }

    @Test
    fun geohashMatchesSharedVectors() = vectors.getValue("geohash").jsonArray.forEach {
        val vector = it.jsonObject
        fun number(key: String) = vector.getValue(key).jsonPrimitive
        assertEquals(
            number("expected").content,
            encodeGeohash(number("latitude").double, number("longitude").double, number("precision").int),
        )
    }

    @Test
    fun merchantKeyMatchesSharedVectors() = vectors.getValue("merchantKey").jsonArray.forEach {
        val vector = it.jsonObject
        val input = vector.getValue("input").jsonPrimitive.content
        assertEquals(input, vector.getValue("expected").jsonPrimitive.content, normalizeMerchantKey(input))
    }

    @Test
    fun unusableInputHasNoKey() {
        assertNull(toPlaceKey(91.0, 0.0))
        assertNull(toPlaceKey(Double.NaN, 0.0))
        assertNull(toMerchantKey("***"))
        assertNull(toMerchantKey(null))
    }
}
