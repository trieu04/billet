package vn.devt.billet.feature.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRouteTest {
    @Test
    fun opensKnownRoutes() = mapOf(
        "/capture" to NotificationRoute.Capture,
        "/statistics?period=month" to NotificationRoute.Statistics("month", null),
        "/statistics?period=week&date=2026-12-14" to NotificationRoute.Statistics("week", "2026-12-14"),
        "/statistics?period=week&date=../x" to NotificationRoute.Statistics("week", null),
        "/statistics?period=year" to NotificationRoute.Statistics(null, null),
        "/expense/42" to NotificationRoute.Expense("42"),
        "/expense?id=42" to NotificationRoute.Expense("42"),
    ).forEach { (route, expected) -> assertEquals(route, expected, notificationRoute(route)) }

    @Test
    fun ignoresEverythingElse() = listOf(
        null,
        "",
        "capture",
        "//evil.example/capture",
        "https://evil.example/capture",
        "/settings",
        "/expense/abc",
        "/expense/0",
        "/expense?id=1;DROP",
        "/expense?id=%",
        "/statistics?period=week&date=%zz",
    ).forEach { assertNull(it, notificationRoute(it)) }
}
