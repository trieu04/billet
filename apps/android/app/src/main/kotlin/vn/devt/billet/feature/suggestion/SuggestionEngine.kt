package vn.devt.billet.feature.suggestion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.BilletJson
import vn.devt.billet.core.data.SessionState
import vn.devt.billet.core.device.DeviceLocation
import vn.devt.billet.core.device.decodeUpright

private const val DEADLINE_HEADER = "X-Billet-Deadline-Ms"

/** Giữ snapshot gợi ý của tài khoản và phiên ảnh hiện tại. */
class SuggestionEngine(private val services: AppServices, private val location: DeviceLocation) {
    private val directory = File(services.context.filesDir, "suggestion-config")
    private val snapshot = MutableStateFlow<Pair<String, Snapshot>?>(null)
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** Phiên của ảnh đang được xem ở màn nhập; tạo phiên mới sẽ dừng phiên cũ. */
    var current: PhotoSession? = null
        private set

    init {
        services.scope.launch {
            services.session.state.collectLatest { state ->
                when (state) {
                    is SessionState.SignedIn -> state.user?.let { load(it.id) }
                    SessionState.SignedOut -> clear()
                    SessionState.Restoring -> Unit
                }
            }
        }
    }

    fun prepare(photo: File?, capturedAt: Instant): PhotoSession {
        current?.stop()
        val userId = (services.session.state.value as? SessionState.SignedIn)?.user?.id
        val config = snapshot.value?.takeIf { it.first == userId }?.second
        return PhotoSession(services.scope, Deps(), photo, capturedAt, config).also { current = it }
    }

    /** Kiểm tra lại snapshot (rẻ nhờ ETag), ví dụ sau khi đổi cài đặt gợi ý. */
    suspend fun refresh() {
        val userId = (services.session.state.value as? SessionState.SignedIn)?.user?.id ?: return
        load(userId)
    }

    private suspend fun load(userId: String) {
        val file = File(directory, "${URLEncoder.encode(userId, "UTF-8")}.json")
        if (snapshot.value?.first != userId) {
            snapshot.value = withContext(Dispatchers.IO) {
                runCatching { BilletJson.decodeFromString<Snapshot>(file.readText()) }.getOrNull()
            }?.let { userId to it }
        }
        // Mất mạng hoặc server lỗi thì giữ bản đã lưu; gợi ý luôn là phần tuỳ chọn.
        runCatching {
            val etag = snapshot.value?.second?.etag
            services.api.execute(
                "/suggestion-config",
                auth = true,
                build = { if (etag != null) header("If-None-Match", etag) },
                accept = setOf(304),
            ) { response ->
                if (response.code != 304) {
                    val body = response.body.string()
                    // Đăng xuất trong lúc chờ thì không ghi lại dữ liệu vừa dọn.
                    currentCoroutineContext().ensureActive()
                    snapshot.value = userId to BilletJson.decodeFromString<Snapshot>(body)
                    directory.mkdirs()
                    file.writeText(body)
                }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }

    private suspend fun clear() {
        current?.stop()
        current = null
        snapshot.value = null
        withContext(Dispatchers.IO) { directory.deleteRecursively() }
    }

    private inner class Deps : PhotoSessionDeps {
        override fun now(): Instant = Instant.now()

        override suspend fun readPlaceKey(): String? =
            location.coarse()?.let { toPlaceKey(it.latitude, it.longitude) }

        /** Các dòng theo thứ tự đọc, khung chuẩn hoá về 0..1. Ảnh không rời khỏi máy. */
        override suspend fun recognizeText(photo: File): List<OcrLine> {
            val image = withContext(Dispatchers.IO) {
                InputImage.fromFilePath(services.context, Uri.fromFile(photo))
            }
            val rotated = image.rotationDegrees % 180 != 0
            val width = (if (rotated) image.height else image.width).coerceAtLeast(1).toDouble()
            val height = (if (rotated) image.width else image.height).coerceAtLeast(1).toDouble()
            return recognizer.process(image).await().textBlocks
                .flatMap { it.lines }
                .mapNotNull { line -> line.boundingBox?.let { line.text.trim() to it } }
                .filter { it.first.isNotEmpty() }
                .sortedWith(compareBy({ it.second.top }, { it.second.left }))
                .map { (text, box) -> OcrLine(text, box.normalized(width, height)) }
        }

        override suspend fun compress(photo: File, config: DecisionImageConfig): File? =
            withContext(Dispatchers.IO) { compressForDecision(services.context, photo, config) }

        override suspend fun requestDecision(request: DecisionRequest): InferenceResult = withContext(Dispatchers.IO) {
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("clientRequestId", "photo-${UUID.randomUUID()}")
                .addFormDataPart("timezone", ZoneId.systemDefault().id)
                .addFormDataPart("locale", requestLocale(Locale.getDefault().toLanguageTag()))
                .apply { request.placeKey?.let { addFormDataPart("placeKey", it) } }
                .addFormDataPart("image", "photo.jpg", request.image.asRequestBody("image/jpeg".toMediaType()))
                .build()
            val http = services.api.http.newBuilder()
                .callTimeout(request.deadlineMs, TimeUnit.MILLISECONDS)
                .build()
            services.api.execute(
                "/expense-inferences",
                auth = true,
                build = {
                    header(DEADLINE_HEADER, request.deadlineMs.toString())
                    post(form)
                },
                http = http,
            ) { response ->
                BilletJson.decodeFromString<InferenceResult>(response.body.string())
            }
        }
    }
}

private fun Rect.normalized(width: Double, height: Double) = OcrBox(
    x = (left / width).coerceIn(0.0, 1.0),
    y = (top / height).coerceIn(0.0, 1.0),
    width = (width() / width).coerceIn(0.0, 1.0),
    height = (height() / height).coerceIn(0.0, 1.0),
)

private val LocalePattern = Regex("""[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8}){0,3}""")

/** Locale server chấp nhận (`vi-VN`); phần mở rộng như `-u-hc-h23` bị bỏ. */
internal fun requestLocale(raw: String): String {
    val locale = raw.split('-', '_').takeWhile { it.length > 1 }.take(4).joinToString("-")
    return locale.takeIf(LocalePattern::matches) ?: "vi-VN"
}

/**
 * JPEG nhỏ chỉ dùng cho yêu cầu gợi ý. Mã hoá lại nên không còn EXIF (kể cả GPS). Vượt `maxBytes` thì
 * thử thêm một lần với chất lượng thấp hơn, vẫn vượt thì trả `null` để không gửi ảnh.
 */
private fun compressForDecision(context: Context, photo: File, config: DecisionImageConfig): File? {
    val bitmap = decodeUpright(photo, config.maxEdgePx) ?: return null
    val target = File.createTempFile("billet-decision-", ".jpg", context.cacheDir)
    try {
        for (quality in listOf(config.quality, config.retryQuality)) {
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, (quality * 100).toInt(), it) }
            if (target.length() in 1..config.maxBytes) return target
        }
    } finally {
        bitmap.recycle()
    }
    target.delete()
    return null
}
