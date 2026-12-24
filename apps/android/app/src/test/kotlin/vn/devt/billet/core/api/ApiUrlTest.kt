package vn.devt.billet.core.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiUrlTest {
    private val base = "http://192.168.1.10:6700/api/v1"

    @Test
    fun joinsPathsWithoutRepeatingTheBase() {
        assertEquals("$base/expenses", resolveApiUrl("$base/", "/expenses"))
        assertEquals("$base/media/42/content", resolveApiUrl(base, "/api/v1/media/42/content"))
        assertEquals("$base/api/v10", resolveApiUrl(base, "/api/v10"))
    }

    @Test
    fun rejectsABrokenBaseUrl() {
        assertEquals(base, requireApiBaseUrl(" $base/ "))
        listOf("", "billet.devt.vn", "ftp://x/y", "https://").forEach {
            assertThrows(IllegalArgumentException::class.java) { requireApiBaseUrl(it) }
        }
    }

    @Test
    fun encodesQueries() = assertEquals(
        "/expenses?q=ph%E1%BB%9F%20b%C3%B2&categoryId=1&categoryId=4",
        pathWithQuery("/expenses", "q" to "phở bò", "from" to null, "categoryId" to 1, "categoryId" to 4),
    )
}
