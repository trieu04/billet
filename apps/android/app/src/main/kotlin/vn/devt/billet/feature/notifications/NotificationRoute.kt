package vn.devt.billet.feature.notifications

import java.net.URI
import java.net.URLDecoder
import vn.devt.billet.core.format.parseLocalDate

/** Đích mà một thông báo được phép mở. Payload không bao giờ dẫn tới màn hình hay URL tuỳ ý. */
sealed interface NotificationRoute {
    data object Capture : NotificationRoute
    data class Statistics(val period: String?, val date: String?) : NotificationRoute
    data class Expense(val id: String) : NotificationRoute
}

private val Id = Regex("""[1-9]\d{0,19}""")

fun notificationRoute(route: String?): NotificationRoute? {
    if (route == null || !route.startsWith("/") || route.startsWith("//")) return null
    val uri = runCatching { URI(route) }.getOrNull() ?: return null
    val query = uri.rawQuery.orEmpty().split('&').filter { '=' in it }.associate {
        it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
    }
    return when (val path = uri.path) {
        "/capture" -> NotificationRoute.Capture
        "/statistics" -> {
            val period = query["period"]?.takeIf { it == "week" || it == "month" }
            NotificationRoute.Statistics(period, query["date"]?.takeIf { period != null && parseLocalDate(it) != null })
        }
        else -> {
            val id = if (path == "/expense") query["id"] else path.removePrefix("/expense/")
            id?.takeIf(Id::matches)?.let(NotificationRoute::Expense)
        }
    }
}
