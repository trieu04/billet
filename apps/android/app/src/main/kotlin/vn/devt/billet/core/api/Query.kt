package vn.devt.billet.core.api

import java.net.URLEncoder

/** Dựng query string, bỏ qua giá trị `null`; key lặp lại được giữ nguyên thứ tự. */
fun pathWithQuery(path: String, vararg params: Pair<String, Any?>): String {
    val query = params.filter { it.second != null }.joinToString("&") { (key, value) ->
        "${encode(key)}=${encode(value.toString())}"
    }
    return if (query.isEmpty()) path else "$path?$query"
}

private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
