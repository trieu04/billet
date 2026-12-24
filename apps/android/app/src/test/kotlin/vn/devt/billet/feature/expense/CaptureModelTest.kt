package vn.devt.billet.feature.expense

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureModelTest {
    @Test
    fun keepsAmountDigitsOnly() {
        assertEquals("1250000", amountDigits("1.250.000₫"))
        assertEquals("1.250.000", groupDigits("1250000"))
        assertEquals("", groupDigits(""))
        assertEquals(1_250_000L, parseAmount("1250000"))
        assertNull(parseAmount("0"))
        assertNull(parseAmount(""))
    }

    @Test
    fun suggestsReceiptValuesThenThousands() {
        assertEquals(listOf("58000", "12000", "120000"), amountSuggestions("12", listOf("58000")))
        assertEquals(listOf("58000"), amountSuggestions("", listOf("58000", "58000")))
        assertEquals(emptyList<String>(), amountSuggestions("58000", listOf("58000")))
        assertEquals(emptyList<String>(), amountSuggestions("012", emptyList()))
    }

    @Test
    fun cyclesZoomWithinTheCameraRange() {
        assertEquals(2f, nextZoomPreset(1f, 8f))
        assertEquals(5f, nextZoomPreset(3f, 8f))
        assertEquals(1f, nextZoomPreset(5f, 8f))
        assertEquals(1f, nextZoomPreset(2f, 4f))
        assertEquals(listOf("1×", "2,5×", "5×"), listOf(1f, 2.46f, 5f).map(::zoomLabel))
    }

    @Test
    fun picksOneVariantPerMotif() {
        val picked = pickVariants(PlaceholderPhotos)
        assertEquals(PlaceholderPhotos.map { it.motifId }.distinct(), picked.map { it.motifId })
    }
}
