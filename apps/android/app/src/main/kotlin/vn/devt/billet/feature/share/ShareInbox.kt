package vn.devt.billet.feature.share

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import vn.devt.billet.core.api.BilletJson
import vn.devt.billet.core.device.decodeUpright
import vn.devt.billet.core.format.parseInstant

private const val MAX_LONG_EDGE = 3_000
private const val JPEG_QUALITY = 90
private val InboxLifetime: Duration = Duration.ofHours(24)

data class SharedImage(val id: String, val file: File, val receivedAt: Instant)

enum class DraftState { Idle, Clean, Dirty, Saving }

enum class ArrivalDecision { Open, Replace, Ask, Defer }

/** Ảnh mới tới thì làm gì với màn nhập đang mở. */
fun decideArrival(draft: DraftState, reviewActive: Boolean): ArrivalDecision = when {
    draft == DraftState.Saving -> ArrivalDecision.Defer
    !reviewActive || draft == DraftState.Idle -> ArrivalDecision.Open
    draft == DraftState.Dirty -> ArrivalDecision.Ask
    else -> ArrivalDecision.Replace
}

@Serializable
internal data class Manifest(val id: String, val receivedAt: String) {
    /** Id nằm trong tên file, nên chỉ chấp nhận ký tự an toàn. */
    fun valid(now: Instant): Boolean {
        val received = parseInstant(receivedAt) ?: return false
        return Regex("[a-zA-Z0-9-]+").matches(id) && Duration.between(received, now) < InboxLifetime
    }
}

/**
 * Hộp nhận một ảnh được chia sẻ. Ảnh được sao chép ngay (quyền đọc URI hết hạn theo Activity) và chờ
 * tối đa 24 giờ, kể cả khi người dùng phải đăng nhập trước.
 */
class ShareInbox(private val context: Context, private val scope: CoroutineScope) {
    private val directory = File(context.filesDir, "share-inbox")
    private val manifestFile = File(directory, "manifest.json")
    private val lock = Mutex()

    var pending by mutableStateOf<SharedImage?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Ảnh đang nằm trên màn nhập; khác với [pending] khi có ảnh mới hơn chưa được quyết định. */
    private var opened: SharedImage? = null

    init {
        scope.launch {
            val restored = lock.withLock { withContext(Dispatchers.IO) { restore() } }
            if (pending == null) pending = restored
        }
    }

    fun dismissError() {
        error = null
    }

    /**
     * Android lặp lại intent chia sẻ khi Activity được tạo lại hoặc mở từ Recents; bỏ qua để không
     * đưa lại ảnh người dùng đã xử lý.
     */
    fun receive(activity: Activity, intent: Intent, recreated: Boolean) {
        if (intent.action != Intent.ACTION_SEND) return
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        activity.intent = Intent(Intent.ACTION_MAIN)
        if (recreated || fromHistory) return
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (uri == null || intent.type?.startsWith("image/", ignoreCase = true) != true) {
            error = "Billet hiện chỉ nhận một ảnh."
            return
        }
        scope.launch {
            try {
                val image = lock.withLock { withContext(Dispatchers.IO) { store(uri) } }
                pending?.takeIf { it.id != opened?.id }?.file?.delete()
                pending = image
                error = null
            } catch (_: IOException) {
                error = "Không thể đọc ảnh được chia sẻ."
            } catch (_: SecurityException) {
                error = "Không thể đọc ảnh được chia sẻ."
            }
        }
    }

    /** Đánh dấu ảnh đang hiện ở màn nhập; ảnh bị nó thay thế sẽ được xoá. */
    fun open(image: SharedImage) {
        opened?.takeIf { it.id != image.id }?.file?.delete()
        opened = image
    }

    /** Ảnh đã lưu hoặc bị bỏ. Nếu ảnh trước vẫn đang được sửa thì hộp trỏ lại về nó. */
    fun complete(id: String) {
        if (opened?.id == id) opened = null
        val current = pending
        if (current?.id == id) pending = opened
        val next = pending
        scope.launch {
            lock.withLock {
                withContext(Dispatchers.IO) {
                    File(directory, "$id.jpg").delete()
                    if (next == null) manifestFile.delete() else writeManifest(next)
                }
            }
        }
    }

    fun clear() {
        pending = null
        opened = null
        scope.launch { lock.withLock { withContext(Dispatchers.IO) { directory.deleteRecursively() } } }
    }

    private fun store(uri: Uri): SharedImage {
        directory.mkdirs()
        val id = UUID.randomUUID().toString()
        val copy = File(directory, "$id.tmp")
        val target = File(directory, "$id.jpg")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Không mở được ảnh")
            input.use { source -> copy.outputStream().use(source::copyTo) }
            val bitmap = decodeUpright(copy, MAX_LONG_EDGE) ?: throw IOException("Không giải mã được ảnh")
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            bitmap.recycle()
        } finally {
            copy.delete()
        }
        return SharedImage(id, target, Instant.now()).also(::writeManifest)
    }

    private fun writeManifest(image: SharedImage) {
        val partial = File(directory, "manifest.tmp")
        partial.writeText(BilletJson.encodeToString(Manifest(image.id, image.receivedAt.toString())))
        partial.renameTo(manifestFile)
    }

    private fun restore(): SharedImage? {
        val manifest = runCatching { BilletJson.decodeFromString<Manifest>(manifestFile.readText()) }.getOrNull()
        val file = manifest?.takeIf { it.valid(Instant.now()) }?.let { File(directory, "${it.id}.jpg") }
        if (manifest == null || file?.exists() != true) {
            directory.deleteRecursively()
            return null
        }
        directory.listFiles()?.filter { it != file && it != manifestFile }?.forEach(File::delete)
        return SharedImage(manifest.id, file, Instant.parse(manifest.receivedAt))
    }
}
