package vn.devt.billet.core.api

import java.net.URI

/**
 * Ghép [path] vào [baseUrl]. API có thể trả về path đã gồm base path (như `uploadUrl`), khi đó path
 * được ghép với origin để không lặp `/api/v1`.
 */
fun resolveApiUrl(baseUrl: String, path: String): String {
    val base = baseUrl.trimEnd('/')
    val normalizedPath = if (path.startsWith("/")) path else "/$path"
    val uri = URI(base)
    val basePath = uri.path.orEmpty().trimEnd('/')
    val alreadyBased = basePath.isNotEmpty() &&
        (normalizedPath == basePath || normalizedPath.startsWith("$basePath/"))
    return if (alreadyBased) "${uri.scheme}://${uri.authority}$normalizedPath" else "$base$normalizedPath"
}

/** Kiểm tra cấu hình lúc khởi động để lỗi hiện ngay, không đợi tới request đầu tiên. */
fun requireApiBaseUrl(value: String): String {
    val trimmed = value.trim().trimEnd('/')
    val uri = runCatching { URI(trimmed) }.getOrNull()
    require(uri != null && uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank()) {
        "BILLET_API_BASE_URL phải là URL http(s) đầy đủ, ví dụ https://billet.devt.vn/api/v1"
    }
    return trimmed
}
