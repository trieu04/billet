package vn.devt.billet.feature.expense

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import coil3.compose.AsyncImage
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import vn.devt.billet.core.device.decodeUpright
import vn.devt.billet.feature.share.DraftState

private const val MAX_LONG_EDGE = 3_000
private const val JPEG_QUALITY = 88
private const val STALE_AFTER_MS = 60 * 60 * 1000L

/** Ảnh chờ nhập nằm trong cache; ảnh cũ được dọn mỗi khi có ảnh mới. */
class CaptureFiles(private val context: Context) {
    private val directory = File(context.cacheDir, "captures")

    fun create(): File {
        directory.mkdirs()
        val oldest = System.currentTimeMillis() - STALE_AFTER_MS
        directory.listFiles()?.filter { it.lastModified() < oldest }?.forEach(File::delete)
        return File(directory, "${UUID.randomUUID()}.jpg")
    }

    /** Ảnh thư viện được mã hoá lại thành JPEG đúng chiều: nhỏ hơn, và bỏ EXIF kể cả toạ độ GPS. */
    suspend fun importFrom(uri: Uri): File = withContext(Dispatchers.IO) {
        val target = create()
        val source = File(target.path + ".tmp")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Không mở được ảnh")
            input.use { stream -> source.outputStream().use(stream::copyTo) }
            val bitmap = decodeUpright(source, MAX_LONG_EDGE) ?: throw IOException("Không giải mã được ảnh")
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            bitmap.recycle()
        } finally {
            source.delete()
        }
        target
    }

    suspend fun fromSample(photo: PlaceholderPhoto): File = withContext(Dispatchers.IO) {
        create().also { target ->
            context.assets.open(photo.asset).use { input -> target.outputStream().use(input::copyTo) }
        }
    }

    fun clear() {
        directory.deleteRecursively()
    }
}

/** Ảnh vừa lưu đang bay từ màn nhập về thẻ của nó trong Nhật ký. */
data class PhotoFlight(val expenseId: String, val photo: File, val from: Rect, val to: Rect? = null)

/** Trạng thái luồng chụp nối nhiều màn hình: màn nhập đang mở, và ảnh vừa lưu. */
class CaptureFlow(val files: CaptureFiles) {
    var reviewActive by mutableStateOf(false)
        private set
    private var review by mutableStateOf(DraftState.Idle)

    /** Trạng thái form sửa của màn chi tiết; [DraftState.Idle] khi không sửa. */
    private var edit by mutableStateOf(DraftState.Idle)

    /** Form đang mở, dù là nhập mới hay sửa khoản cũ; ảnh chia sẻ và thông báo không được cướp mất nó. */
    val draft get() = if (edit != DraftState.Idle) edit else review
    val formActive get() = reviewActive || edit != DraftState.Idle
    var reviewSharedId by mutableStateOf<String?>(null)
        private set

    var flight by mutableStateOf<PhotoFlight?>(null)
        private set

    /** Thông báo ngắn sau khi lưu; màn Nhật ký hiện rồi xoá. */
    var savedExpenseId by mutableStateOf<String?>(null)

    fun reportReview(state: DraftState, sharedId: String?) {
        reviewActive = true
        review = state
        reviewSharedId = sharedId
    }

    fun endReview() {
        reviewActive = false
        review = DraftState.Idle
        reviewSharedId = null
    }

    fun reportEdit(state: DraftState) {
        edit = state
    }

    fun saved(expenseId: String, photo: File?, bounds: Rect?) {
        savedExpenseId = expenseId
        flight = if (photo != null && bounds != null) PhotoFlight(expenseId, photo, bounds) else null
    }

    /** Thẻ của khoản chi mới báo vị trí của nó để ảnh biết bay tới đâu. */
    fun land(expenseId: String, bounds: Rect) {
        val current = flight ?: return
        if (current.expenseId == expenseId && current.to == null && bounds.width > 0) {
            flight = current.copy(to = bounds)
        }
    }

    fun endFlight() {
        flight = null
    }

    fun clear() {
        endReview()
        flight = null
        savedExpenseId = null
        files.clear()
    }
}

/** Lớp phủ toàn app vẽ ảnh đang bay. Tắt hoạt ảnh hệ thống thì ảnh tới đích ngay. */
@Composable
fun PhotoFlightOverlay(flow: CaptureFlow) {
    val flight = flow.flight ?: return
    val progress = remember(flight.expenseId) { Animatable(0f) }
    LaunchedEffect(flight.expenseId, flight.to) {
        if (flight.to == null) {
            // Nhật ký chưa kịp hiện thẻ (mạng chậm) thì bỏ hiệu ứng, không che màn hình.
            delay(1_800)
        } else {
            progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
        }
        flow.endFlight()
    }
    val bounds = flight.to?.let { lerp(flight.from, it, progress.value) } ?: flight.from
    val density = LocalDensity.current
    AsyncImage(
        model = flight.photo,
        contentDescription = null,
        modifier = with(density) {
            Modifier
                .offset { IntOffset(bounds.left.toInt(), bounds.top.toInt()) }
                .width(bounds.width.toDp())
                .height(bounds.height.toDp())
                .clip(MaterialTheme.shapes.large)
        },
        contentScale = ContentScale.Crop,
    )
}

/** Điều cần biết để mở màn nhập; đủ để dựng lại màn sau khi tiến trình bị huỷ. */
data class ReviewArgs(
    val photo: File,
    val capturedAt: Instant,
    /** Có khi dùng ảnh mẫu: chọn sẵn danh mục và bỏ qua đọc hoá đơn. */
    val categoryCode: String? = null,
    val sharedId: String? = null,
)
