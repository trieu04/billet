package vn.devt.billet.core.api

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class ApiException(message: String, val status: Int) : Exception(message)

val BilletJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** Phần phiên đăng nhập mà API client cần: đọc token, đổi token mới và báo khi phiên hết hạn. */
interface SessionTokens {
    fun accessToken(): String?

    /** Trả về access token mới, hoặc `null` nếu phiên không còn dùng được. */
    suspend fun refresh(): String?

    fun onExpired()
}

private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

class ApiClient(
    val baseUrl: String,
    val http: OkHttpClient = defaultHttpClient(),
    private val tokens: () -> SessionTokens?,
) {
    private val refreshLock = Mutex()

    suspend inline fun <reified T> get(path: String): T = send("GET", path, null, serializer<T>())

    suspend inline fun <reified T> post(path: String, body: JsonObject? = null, auth: Boolean = true): T =
        send("POST", path, body, serializer<T>(), auth)

    suspend inline fun <reified T> put(path: String, body: JsonObject): T =
        send("PUT", path, body, serializer<T>())

    suspend inline fun <reified T> patch(path: String, body: JsonObject): T =
        send("PATCH", path, body, serializer<T>())

    suspend fun delete(path: String, body: JsonObject? = null) {
        execute(path, true, { method("DELETE", body?.toBody()) }) {}
    }

    /** POST không quan tâm nội dung trả về (204 hoặc JSON bỏ qua). */
    suspend fun postUnit(path: String, body: JsonObject? = null, auth: Boolean = true) {
        execute(path, auth, { method("POST", body?.toBody() ?: EMPTY_BODY) }) {}
    }

    suspend fun <T> send(
        method: String,
        path: String,
        body: JsonObject?,
        serializer: KSerializer<T>,
        auth: Boolean = true,
    ): T {
        val payload = body?.toBody() ?: EMPTY_BODY.takeIf { method != "GET" }
        return execute(path, auth, { method(method, payload) }) { response ->
            BilletJson.decodeFromString(serializer, response.body.string())
        }
    }

    suspend fun upload(path: String, file: File, mimeType: String) {
        execute(path, true, { put(file.asRequestBody(mimeType.toMediaType())) }) {}
    }

    suspend fun download(path: String, target: File) {
        execute(path, true, { get() }) { response ->
            target.outputStream().use { response.body.byteStream().copyTo(it) }
        }
    }

    /**
     * Gửi request, tự đổi token và thử lại đúng một lần khi gặp 401. [read] chỉ nhận response thành công
     * hoặc có mã nằm trong [accept]; nó chạy ở luồng IO vì đọc body có thể còn phải chờ mạng.
     */
    suspend fun <T> execute(
        path: String,
        auth: Boolean,
        build: Request.Builder.() -> Unit,
        accept: Set<Int> = emptySet(),
        http: OkHttpClient = this.http,
        read: suspend (Response) -> T,
    ): T = withContext(Dispatchers.IO) {
        val session = tokens().takeIf { auth }
        val token = session?.accessToken()
        var response = http.newCall(request(path, token, build)).await()
        if (response.code == 401 && session != null && token != null) {
            val fresh = freshToken(session, token)
            if (fresh != null) {
                response.close()
                response = http.newCall(request(path, fresh, build)).await()
                if (response.code == 401) session.onExpired()
            }
        }
        response.use {
            if (it.isSuccessful || it.code in accept) return@withContext read(it)
            throw ApiException(errorMessage(it.body.string()) ?: "Yêu cầu thất bại (${it.code})", it.code)
        }
    }

    /** Nhiều request cùng gặp 401 chỉ đổi token một lần; request tới sau dùng lại kết quả. */
    private suspend fun freshToken(session: SessionTokens, usedToken: String): String? =
        refreshLock.withLock {
            val current = session.accessToken() ?: return null
            if (current != usedToken) current else session.refresh()
        }

    private fun request(path: String, token: String?, build: Request.Builder.() -> Unit) =
        Request.Builder()
            .url(resolveApiUrl(baseUrl, path))
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .apply(build)
            .build()

    companion object {
        private val EMPTY_BODY: RequestBody = ByteArray(0).toRequestBody()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}

private fun JsonObject.toBody() = toString().toRequestBody(JSON_TYPE)

internal fun errorMessage(body: String): String? {
    val payload = runCatching { BilletJson.parseToJsonElement(body) }.getOrNull() as? JsonObject
    return when (val message: JsonElement? = payload?.get("message")) {
        is JsonPrimitive -> message.contentOrNull?.takeIf { message.isString }
        is JsonArray -> message
            .map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull }
            .takeIf { items -> items.isNotEmpty() && items.all { it != null } }
            ?.joinToString("\n")
        else -> null
    }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}

/** Lỗi hiển thị cho người dùng: thông điệp của API, hoặc câu tiếng Việt cho lỗi mạng. */
fun Throwable.userMessage(fallback: String = "Không thể tải dữ liệu"): String = when (this) {
    is ApiException -> message ?: fallback
    is IOException -> "Không thể kết nối máy chủ. Kiểm tra mạng rồi thử lại."
    is IllegalStateException, is IllegalArgumentException -> fallback
    else -> message?.takeIf { it.isNotBlank() } ?: fallback
}
