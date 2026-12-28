package vn.devt.billet.feature.expense

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.ApiException
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.device.CurrentPlace
import vn.devt.billet.core.device.DeviceLocation
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.format.localDate
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.format.relativeTitle
import vn.devt.billet.core.format.timeText
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.ui.BackTopBar
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.ConfirmDialog
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.PermissionPrimer
import vn.devt.billet.core.ui.PermissionStatus
import vn.devt.billet.core.ui.PrimerPermission
import vn.devt.billet.core.ui.PrivateImage
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.core.ui.rememberPermission
import vn.devt.billet.feature.share.DraftState

data class ExpenseDetail(val expense: Expense, val categories: List<Category>) {
    val category get() = categories.find { it.id == expense.categoryId }
}

private data class EditDraft(
    val amount: String,
    val caption: String,
    val merchant: String,
    val location: String,
    val categoryId: String,
    val occurredAt: Instant,
    val coordinates: CurrentPlace? = null,
)

class DetailViewModel(
    private val services: AppServices,
    private val location: DeviceLocation,
    private val id: String,
) : ViewModel(), ExpenseFormActions {
    private val loader = Loader(viewModelScope) {
        coroutineScope {
            val categories = async { services.categories.list() }
            ExpenseDetail(services.expenses.get(id), categories.await())
        }
    }
    val state = loader.state

    private var original by mutableStateOf<EditDraft?>(null)
    private var draft by mutableStateOf<EditDraft?>(null)
    var saving by mutableStateOf(false)
        private set
    private var locating by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
        private set
    var deleted by mutableStateOf(false)
        private set

    val editing get() = draft != null
    val dirty get() = draft != original
    val draftState
        get() = when {
            !editing -> DraftState.Idle
            saving -> DraftState.Saving
            dirty -> DraftState.Dirty
            else -> DraftState.Clean
        }

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    fun startEditing() {
        val expense = state.value.data?.expense ?: return
        val value = EditDraft(
            amount = expense.amountMinor.toString(),
            caption = expense.caption.orEmpty(),
            merchant = expense.merchant.orEmpty(),
            location = expense.location.orEmpty(),
            categoryId = expense.categoryId,
            occurredAt = parseInstant(expense.occurredAt) ?: Instant.now(),
        )
        original = value
        draft = value
        error = null
    }

    fun stopEditing() {
        draft = null
        original = null
        error = null
    }

    fun formUi(): ExpenseFormUi? = draft?.let {
        ExpenseFormUi(
            amount = it.amount,
            caption = it.caption,
            merchant = it.merchant,
            location = it.location,
            categoryId = it.categoryId,
            occurredAt = it.occurredAt,
            categories = state.value.data?.categories.orEmpty(),
            saving = saving,
            locating = locating,
            error = error,
        )
    }

    private fun edit(change: EditDraft.() -> EditDraft) {
        draft = draft?.change()
        error = null
    }

    override fun amount(value: String) = edit { copy(amount = value) }
    override fun caption(value: String) = edit { copy(caption = value) }
    override fun merchant(value: String) = edit { copy(merchant = value) }
    override fun location(value: String) = edit { copy(location = value, coordinates = null) }
    override fun category(id: String) = edit { copy(categoryId = id) }
    override fun occurredAt(value: Instant) = edit { copy(occurredAt = value) }

    override fun categoryCreated(category: Category) {
        state.value.data?.let { loader.set(it.copy(categories = it.categories + category)) }
        category(category.id)
    }

    override fun fillCurrentPlace() {
        if (locating) return
        locating = true
        val typed = draft?.location
        viewModelScope.launch {
            val place = location.currentPlace()
            locating = false
            when {
                place == null -> error = "Không lấy được vị trí hiện tại. Bạn vẫn có thể nhập tay."
                draft?.location == typed -> edit { copy(location = place.label, coordinates = place) }
            }
        }
    }

    override fun suggestions(field: FormField): List<FieldSuggestion> {
        val current = draft ?: return emptyList()
        return when (field) {
            FormField.Amount -> amountSuggestions(current.amount, emptyList()).map { value ->
                FieldSuggestion(value, formatMoney(value.toLong()), null) { amount(value) }
            }
            FormField.Caption -> listOf(current.merchant.trim())
                .filter { it.isNotEmpty() && it != current.caption.trim() }
                .map { FieldSuggestion("caption-$it", it, null) { caption(it) } }
            FormField.Time -> listOf(FieldSuggestion("now", "Bây giờ", null) { occurredAt(Instant.now()) })
            else -> emptyList()
        }
    }

    override fun save() {
        val detail = state.value.data ?: return
        val value = draft ?: return
        val start = original ?: return
        val amountMinor = parseAmount(value.amount)
        if (amountMinor == null) {
            error = "Nhập số tiền lớn hơn 0."
            return
        }
        if (saving) return
        saving = true
        error = null
        viewModelScope.launch {
            try {
                val updated = services.expenses.update(id, detail.expense.version) {
                    put("amountMinor", amountMinor.toString())
                    put("caption", value.caption.trim().ifEmpty { null })
                    put("categoryId", value.categoryId)
                    put("merchant", value.merchant.trim().ifEmpty { null })
                    if (value.occurredAt != start.occurredAt) put("occurredAt", value.occurredAt.toString())
                    // Toạ độ gắn với chữ địa điểm, nên chỉ gửi lại khi địa điểm thật sự đổi.
                    if (value.location != start.location || value.coordinates != null) {
                        put("location", value.location.trim().ifEmpty { null })
                        put("latitude", value.coordinates?.latitude)
                        put("longitude", value.coordinates?.longitude)
                    }
                }
                loader.set(detail.copy(expense = updated))
                stopEditing()
            } catch (reason: CancellationException) {
                throw reason
            } catch (reason: Exception) {
                error = if (reason is ApiException && reason.status == 409) {
                    reloadAfterConflict(detail)
                } else {
                    reason.userMessage("Không thể lưu. Hãy thử lại.")
                }
            } finally {
                saving = false
            }
        }
    }

    /** Lấy phiên bản mới của khoản chi để lần lưu sau được chấp nhận, và giữ nguyên nội dung đang nhập. */
    private suspend fun reloadAfterConflict(detail: ExpenseDetail): String = try {
        loader.set(detail.copy(expense = services.expenses.get(id)))
        "Khoản chi này vừa được sửa ở nơi khác. Lưu lần nữa để thay bằng nội dung bạn đang nhập."
    } catch (reason: CancellationException) {
        throw reason
    } catch (reason: Exception) {
        reason.userMessage("Không thể tải bản mới của khoản chi. Hãy thử lại.")
    }

    fun delete() {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                services.expenses.delete(id)
                deleted = true
            } catch (reason: CancellationException) {
                throw reason
            } catch (reason: Exception) {
                error = reason.userMessage("Không thể xoá. Hãy thử lại.")
            } finally {
                saving = false
            }
        }
    }
}

@Composable
fun DetailScreen(id: String, location: DeviceLocation, flow: CaptureFlow, onBack: () -> Unit) {
    val model = billetViewModel(key = "expense-$id") { DetailViewModel(it, location, id) }
    val state by model.state.collectAsStateWithLifecycle()
    var focusField by remember { mutableStateOf<FormField?>(null) }
    LaunchedEffect(model.deleted) { if (model.deleted) onBack() }
    val draftState = model.draftState
    SideEffect { flow.reportEdit(draftState) }
    DisposableEffect(Unit) { onDispose { flow.reportEdit(DraftState.Idle) } }

    val detail = state.data
    val form = model.formUi()
    when {
        detail == null -> Column(Modifier.fillMaxSize()) {
            BackTopBar("Chi tiết", onBack)
            val message = state.error
            if (message != null) {
                ErrorState(message, model::refresh)
            } else {
                Skeleton(
                    Modifier.align(Alignment.CenterHorizontally).padding(24.dp).widthIn(max = 420.dp)
                        .fillMaxWidth().aspectRatio(PHOTO_RATIO),
                    24.dp,
                )
            }
        }
        form != null -> EditContent(model, form, detail, focusField)
        else -> DetailContent(model, detail, onBack) {
            focusField = it
            model.startEditing()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditContent(model: DetailViewModel, ui: ExpenseFormUi, detail: ExpenseDetail, focus: FormField?) {
    var discarding by remember { mutableStateOf(false) }
    var primer by remember { mutableStateOf(false) }
    val permission = rememberPermission(PrimerPermission.Location) { granted ->
        primer = false
        if (granted) model.fillCurrentPlace()
    }
    val close = {
        if (!model.saving) {
            if (model.dirty) discarding = true else model.stopEditing()
        }
    }
    BackHandler(onBack = close)
    val actions = remember(model, permission.status) {
        object : ExpenseFormActions by model {
            override fun fillCurrentPlace() {
                if (permission.status == PermissionStatus.Granted) model.fillCurrentPlace() else primer = true
            }
        }
    }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Sửa khoản chi", Modifier.semantics { heading() }, style = Billet.type.titleMedium) },
                navigationIcon = { LinkButton("Huỷ", close, enabled = !ui.saving) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Billet.colors.canvas),
            )
        },
        containerColor = Billet.colors.canvas,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        ExpenseForm(ui, actions, focus, "Lưu thay đổi", Modifier.padding(padding).fillMaxSize()) {
            ExpensePhoto(detail.expense.mediaAssetId, detail.category, "Ảnh khoản chi", Modifier.fillMaxSize())
        }
    }
    if (discarding) {
        ConfirmDialog(
            "Bỏ thay đổi?",
            "Những gì bạn vừa sửa sẽ không được lưu.",
            "Bỏ thay đổi",
            onConfirm = {
                discarding = false
                model.stopEditing()
            },
            onDismiss = { discarding = false },
            dismiss = "Tiếp tục sửa",
        )
    }
    if (primer) {
        BilletSheet({ primer = false }) {
            PermissionPrimer(
                PrimerPermission.Location,
                permission.status == PermissionStatus.Denied,
                permission.request,
                { primer = false },
            )
        }
    }
}

@Composable
private fun DetailContent(model: DetailViewModel, detail: ExpenseDetail, onBack: () -> Unit, onEdit: (FormField?) -> Unit) {
    val expense = detail.expense
    val zone = ZoneId.systemDefault()
    val time = parseInstant(expense.occurredAt)
    var confirming by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        BackTopBar("Chi tiết", onBack) {
            IconButton({ onEdit(FormField.Amount) }) { Icon(Icons.Rounded.Edit, "Sửa khoản chi") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            Arrangement.spacedBy(20.dp),
            Alignment.CenterHorizontally,
        ) {
            ExpensePhoto(
                expense.mediaAssetId,
                detail.category,
                "Ảnh khoản chi",
                Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(PHOTO_RATIO)
                    .clip(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Money(
                    expense.amountMinor,
                    Modifier.clickable(onClickLabel = "Sửa số tiền", role = Role.Button) { onEdit(FormField.Amount) },
                    expense.currency,
                    Billet.type.displayMedium,
                )
                Text(
                    expense.caption ?: expense.merchant ?: "Khoản chi",
                    Modifier.clickable(onClickLabel = "Sửa tiêu đề", role = Role.Button) { onEdit(FormField.Caption) },
                    style = Billet.type.titleLarge,
                    textAlign = TextAlign.Center,
                )
                detail.category?.let {
                    Row(
                        Modifier.heightIn(min = 44.dp).clickable(onClickLabel = "Sửa danh mục", role = Role.Button) {
                            onEdit(FormField.Category)
                        },
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        CategoryBadge(it.icon, it.color, size = 28.dp)
                        Text(it.name, color = Billet.colors.textSecondary, style = Billet.type.titleSmall)
                    }
                }
            }
            BilletCard(Modifier.contentWidth(), padding = PaddingValues(0.dp)) {
                val when_ = time?.let {
                    "${it.localDate(zone).relativeTitle(Instant.now().localDate(zone))} · ${it.timeText(zone)}"
                }
                InfoRow(Icons.Rounded.Schedule, "Thời gian", when_, "") { onEdit(FormField.Time) }
                HorizontalDivider(Modifier.padding(start = 52.dp), color = Billet.colors.line)
                InfoRow(Icons.Rounded.Storefront, "Cửa hàng", expense.merchant, "Thêm cửa hàng") { onEdit(FormField.Merchant) }
                HorizontalDivider(Modifier.padding(start = 52.dp), color = Billet.colors.line)
                InfoRow(Icons.Rounded.Place, "Địa điểm", expense.location, "Thêm địa điểm") { onEdit(FormField.Location) }
            }
            InlineError(model.error)
            if (model.saving) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
            } else {
                androidx.compose.material3.TextButton({ confirming = true }, Modifier.padding(bottom = 16.dp)) {
                    Text("Xoá khoản chi", color = Billet.colors.danger, style = Billet.type.labelLarge)
                }
            }
        }
    }
    if (confirming) {
        ConfirmDialog(
            "Xoá khoản chi?",
            "Khoản chi này và ảnh của nó sẽ bị xoá khỏi Nhật ký.",
            "Xoá",
            onConfirm = {
                confirming = false
                model.delete()
            },
            onDismiss = { confirming = false },
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String?, placeholder: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Sửa", role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), Billet.colors.accentText)
        Column(Modifier.weight(1f)) {
            Text(label, color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
            Text(
                value ?: placeholder,
                color = if (value == null) Billet.colors.textMuted else Billet.colors.text,
                style = Billet.type.bodyLarge,
            )
        }
    }
}

/** Ảnh khoản chi; khoản không có ảnh dùng nền màu và icon của danh mục. */
@Composable
fun ExpensePhoto(mediaId: String?, category: Category?, contentDescription: String?, modifier: Modifier = Modifier) {
    if (mediaId != null) {
        PrivateImage(mediaId, contentDescription, modifier)
        return
    }
    Surface(modifier, color = vn.devt.billet.core.ui.categoryColor(category?.color)) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            CategoryBadge(category?.icon, category?.color, size = (maxWidth * 0.6f).coerceAtMost(72.dp))
        }
    }
}
