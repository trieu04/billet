package vn.devt.billet.feature.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.dateTimeText
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.ExportJob
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.ConfirmDialog
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RowGroup
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.feature.category.CategoryFormSheet

class CategoriesViewModel(private val services: AppServices) : ViewModel() {
    private val loader = Loader(viewModelScope) { services.categories.list() }
    val state = loader.state
    var deletingId by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    fun saved(category: Category) {
        val current = state.value.data.orEmpty()
        loader.set(if (current.any { it.id == category.id }) current.map { if (it.id == category.id) category else it } else current + category)
    }

    fun delete(category: Category) {
        if (deletingId != null) return
        deletingId = category.id
        viewModelScope.launch {
            try {
                services.categories.delete(category.id)
                loader.set(state.value.data.orEmpty().filterNot { it.id == category.id })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.userMessage("Không thể xoá danh mục")
            } finally {
                deletingId = null
            }
        }
    }
}

@Composable
internal fun CategoriesSection(onMessage: (String) -> Unit) {
    val model = billetViewModel { CategoriesViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Category?>(null) }
    LaunchedEffect(model.message) {
        model.message?.let(onMessage)
        model.message = null
    }
    Text(
        "Billet tự đưa các danh mục bạn dùng nhiều lên đầu. Chỉ danh mục của bạn mới sửa hoặc xoá được.",
        color = Billet.colors.textSecondary,
        style = Billet.type.bodyMedium,
    )
    PrimaryButton("Thêm danh mục", { creating = true }, Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
    val categories = state.data
    when {
        categories != null -> {
            StaleBanner(state.error, model::refresh)
            RowGroup(
                rows = categories.map { category ->
                    @Composable {
                        CategoryRow(category, model.deletingId == category.id, { editing = category }, { removing = category })
                    }
                }.toTypedArray(),
            )
        }
        state.error != null -> ErrorState(state.error.orEmpty(), model::refresh)
        else -> Skeleton(Modifier.fillMaxWidth().height(320.dp), 24.dp)
    }
    if (creating || editing != null) {
        CategoryFormSheet(
            editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onDelete = null,
            onSaved = {
                model.saved(it)
                creating = false
                editing = null
            },
        )
    }
    removing?.let { category ->
        if (category.usageCount > 0) {
            ConfirmDialog(
                "Danh mục đang được sử dụng",
                "Bạn có thể đổi tên, màu hoặc biểu tượng nhưng chưa thể xoá danh mục này.",
                "Sửa danh mục",
                onConfirm = {
                    editing = category
                    removing = null
                },
                onDismiss = { removing = null },
                dismiss = "Đóng",
                danger = false,
            )
        } else {
            ConfirmDialog(
                "Xoá danh mục?",
                "“${category.name}” sẽ không còn xuất hiện khi ghi khoản chi mới.",
                "Xoá",
                onConfirm = {
                    model.delete(category)
                    removing = null
                },
                onDismiss = { removing = null },
            )
        }
    }
}

@Composable
private fun CategoryRow(category: Category, deleting: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        CategoryBadge(category.icon, category.color)
        Column(Modifier.weight(1f)) {
            Text(category.name, color = Billet.colors.text, style = Billet.type.titleSmall)
            Text(
                if (category.isCustom) "Của bạn" else "Mặc định",
                color = Billet.colors.textSecondary,
                style = Billet.type.bodySmall,
            )
        }
        if (category.isCustom) {
            IconButton(onEdit) { Icon(Icons.Rounded.Edit, "Sửa ${category.name}", tint = Billet.colors.textSecondary) }
            IconButton(onDelete, enabled = !deleting) {
                if (deleting) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Delete, "Xoá ${category.name}", tint = Billet.colors.danger)
                }
            }
        }
    }
}

private val ExportJob.active get() = status == "pending" || status == "processing"

private fun ExportJob.downloadable(now: Instant) =
    status == "succeeded" && downloadExpiresAt?.let(::parseInstant)?.isAfter(now) == true

private fun ExportJob.statusText(now: Instant) = when {
    active -> "Đang chuẩn bị"
    downloadable(now) -> "Sẵn sàng tải"
    status == "succeeded" || status == "expired" -> "Đã hết hạn"
    else -> "Không tạo được file"
}

class ExportViewModel(private val services: AppServices) : ViewModel() {
    private val loader = Loader(viewModelScope) {
        currency = services.settings.load().defaultCurrency
        services.exports.list()
    }
    val state = loader.state
    var currency by mutableStateOf(services.settings.settings.value?.defaultCurrency ?: "VND")
        private set
    var creating by mutableStateOf(false)
        private set
    var downloadingId by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    /** File vừa tải xong, chờ mở bảng chia sẻ. */
    var ready by mutableStateOf<File?>(null)

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    suspend fun poll() {
        while (state.value.data?.any { it.active } == true) {
            delay(2_000)
            loader.refresh().join()
        }
    }

    fun create() {
        if (creating) return
        creating = true
        viewModelScope.launch {
            try {
                services.exports.create { put("currency", currency) }
                loader.refresh().join()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.userMessage("Không thể tạo file CSV")
            } finally {
                creating = false
            }
        }
    }

    fun download(job: ExportJob) {
        if (downloadingId != null) return
        downloadingId = job.id
        viewModelScope.launch {
            try {
                val target = File(services.context.cacheDir, "exports/billet-export-${job.id}.csv")
                services.exports.download(job.id, target)
                ready = target
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.userMessage("Không thể tải file CSV")
            } finally {
                downloadingId = null
            }
        }
    }
}

private fun share(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, "Lưu hoặc chia sẻ file CSV"))
}

@Composable
internal fun ExportSection(onMessage: (String) -> Unit) {
    val model = billetViewModel { ExportViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val jobs = state.data
    val active = jobs?.any { it.active } == true
    LaunchedEffect(active) { if (active) model.poll() }
    LaunchedEffect(model.message) {
        model.message?.let(onMessage)
        model.message = null
    }
    LaunchedEffect(model.ready) {
        val file = model.ready ?: return@LaunchedEffect
        model.ready = null
        try {
            share(context, file)
        } catch (_: ActivityNotFoundException) {
            onMessage("Máy chưa có ứng dụng nào nhận được file CSV")
        }
    }
    Text(
        "Tạo file CSV riêng tư cho các khoản chi bằng ${model.currency}. File hoàn tất có hiệu lực trong 24 giờ.",
        color = Billet.colors.textSecondary,
        style = Billet.type.bodyMedium,
    )
    PrimaryButton(
        if (active) "Đang chuẩn bị…" else "Tạo file CSV",
        model::create,
        Modifier.fillMaxWidth(),
        enabled = !active,
        busy = model.creating,
    )
    when {
        jobs == null && state.error != null -> ErrorState(state.error.orEmpty(), model::refresh)
        jobs == null -> Skeleton(Modifier.fillMaxWidth().height(120.dp), 24.dp)
        jobs.isNotEmpty() -> RowGroup(
            rows = jobs.map { job ->
                @Composable { ExportRow(job, model.downloadingId == job.id) { model.download(job) } }
            }.toTypedArray(),
        )
    }
}

@Composable
private fun ExportRow(job: ExportJob, downloading: Boolean, onDownload: () -> Unit) {
    val now = Instant.now()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(parseInstant(job.createdAt)?.dateTimeText().orEmpty(), color = Billet.colors.text, style = Billet.type.titleSmall)
            Text(
                job.statusText(now),
                color = if (job.status == "failed") Billet.colors.danger else Billet.colors.textSecondary,
                style = Billet.type.bodySmall,
            )
        }
        when {
            job.active || downloading -> CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.dp)
            job.downloadable(now) -> IconButton(onDownload) {
                Icon(Icons.Rounded.Download, "Tải file CSV", tint = Billet.colors.accentText)
            }
        }
    }
}
