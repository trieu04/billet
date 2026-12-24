package vn.devt.billet.feature.expense

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.data.APP_CURRENCY
import vn.devt.billet.core.device.CurrentPlace
import vn.devt.billet.core.device.DeviceLocation
import vn.devt.billet.core.format.dateTimeText
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.PermissionPrimer
import vn.devt.billet.core.ui.PermissionStatus
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.PrimerPermission
import vn.devt.billet.core.ui.SecondaryButton
import vn.devt.billet.core.ui.rememberPermission
import vn.devt.billet.feature.share.DraftState
import vn.devt.billet.feature.suggestion.Draft
import vn.devt.billet.feature.suggestion.SuggestionEngine
import vn.devt.billet.feature.suggestion.SuggestionField
import vn.devt.billet.feature.suggestion.SuggestionSource
import vn.devt.billet.feature.suggestion.describeSource
import vn.devt.billet.feature.suggestion.toIso

private val FieldMap = mapOf(
    FormField.Amount to SuggestionField.Amount,
    FormField.Merchant to SuggestionField.Merchant,
    FormField.Category to SuggestionField.Category,
    FormField.Time to SuggestionField.OccurredAt,
)

class ReviewViewModel(
    private val services: AppServices,
    private val engine: SuggestionEngine,
    private val location: DeviceLocation,
    val args: ReviewArgs,
) : ViewModel(), ExpenseFormActions {
    private val isSample = args.categoryCode != null
    private val session = engine.prepare(args.photo.takeUnless { isSample }, args.capturedAt)
    val sessionState = session.state

    var categories by mutableStateOf(services.categories.cached.value)
        private set
    var caption by mutableStateOf("")
        private set
    var place by mutableStateOf("")
        private set
    private var coordinates: CurrentPlace? = null
    private var placeRevision = 0
    var locating by mutableStateOf(false)
        private set
    var savingLabel by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf<Expense?>(null)
        private set

    /** Số máy từng điền; người dùng gõ đè thì vẫn còn để chạm lấy lại. */
    private var machineAmount: Pair<String, String?>? = null
    private var uploadedMediaId: String? = null
    private var attempt: Pair<JsonObject, String>? = null

    init {
        loadCategories()
    }

    fun loadCategories() {
        viewModelScope.launch {
            try {
                categories = services.categories.list()
                error = null
            } catch (reason: CancellationException) {
                throw reason
            } catch (reason: Exception) {
                if (categories.isEmpty()) error = "Chưa tải được danh mục. ${reason.userMessage()}"
            }
        }
    }

    /** Bắt đầu đọc ảnh khi ảnh đã hiện, để màn nhập mở ra không bị khựng. */
    fun photoShown() = session.start()

    /** Danh mục gợi ý chỉ được tính khi nó thật sự thuộc tài khoản này. */
    private fun suggestedCategory(draft: Draft) =
        draft.values[SuggestionField.Category]?.takeIf { id -> categories.any { it.id == id } }

    fun selectedCategory(draft: Draft): String? = suggestedCategory(draft)
        ?: categories.find { it.code == args.categoryCode }?.id
        ?: categories.firstOrNull()?.id

    fun draftState(draft: Draft): DraftState = when {
        savingLabel != null -> DraftState.Saving
        caption.isNotBlank() || place.isNotBlank() || draft.locked -> DraftState.Dirty
        else -> DraftState.Clean
    }

    fun formUi(): ExpenseFormUi {
        val state = session.state.value
        val draft = state.draft
        val amount = draft.values[SuggestionField.Amount].orEmpty()
        val sources = FieldMap.mapNotNull { (form, field) ->
            if (form == FormField.Category && suggestedCategory(draft) == null) return@mapNotNull null
            session.sourceLabel(field)?.let { form to it }
        }.toMap()
        if (amount.isNotEmpty() && draft.provenance[SuggestionField.Amount]?.source != SuggestionSource.User) {
            machineAmount = amount to sources[FormField.Amount]
        }
        return ExpenseFormUi(
            amount = amount,
            caption = caption,
            merchant = draft.values[SuggestionField.Merchant].orEmpty(),
            location = place,
            categoryId = selectedCategory(draft),
            occurredAt = occurredAt(draft),
            categories = categories,
            saving = savingLabel != null,
            savingLabel = savingLabel ?: "Đang lưu…",
            locating = locating,
            reading = state.pending,
            error = error,
            sources = sources,
        )
    }

    private fun occurredAt(draft: Draft) =
        draft.values[SuggestionField.OccurredAt]?.let(::parseInstant) ?: args.capturedAt

    override fun amount(value: String) {
        error = null
        session.edit(SuggestionField.Amount, value)
    }

    override fun caption(value: String) {
        caption = value
    }

    // Bản nháp cắt khoảng trắng ở cuối, nên chữ đang gõ được giữ riêng để vẫn gõ được dấu cách.
    private var merchantText by mutableStateOf("")

    override fun merchant(value: String) {
        merchantText = value
        session.edit(SuggestionField.Merchant, value)
    }

    fun merchantText(draft: Draft): String {
        val value = draft.values[SuggestionField.Merchant].orEmpty()
        return if (merchantText.trim() == value) merchantText else value
    }

    override fun location(value: String) {
        placeRevision++
        place = value
        coordinates = null
    }

    override fun category(id: String) = session.edit(SuggestionField.Category, id)

    override fun occurredAt(value: Instant) = session.edit(SuggestionField.OccurredAt, value.toIso())

    override fun categoryCreated(category: Category) {
        categories = categories.filterNot { it.id == category.id } + category
        category(category.id)
    }

    override fun fillCurrentPlace() {
        if (locating) return
        locating = true
        error = null
        val startedAt = placeRevision
        viewModelScope.launch {
            val found = location.currentPlace()
            locating = false
            when {
                found == null -> error = "Không lấy được vị trí hiện tại. Bạn vẫn có thể nhập tay."
                // Người dùng đã gõ trong lúc chờ GPS thì chữ của họ được giữ.
                startedAt == placeRevision -> {
                    place = found.label
                    coordinates = found
                }
            }
        }
    }

    override fun suggestions(field: FormField): List<FieldSuggestion> {
        val draft = session.state.value.draft
        fun pending(target: SuggestionField, text: (String) -> String?) = draft.pending(target).mapNotNull { item ->
            text(item.value)?.let {
                FieldSuggestion(item.candidateId, it, describeSource(item.source, item.choiceId, session.choices)) {
                    session.apply(target, item.candidateId)
                }
            }
        }
        return when (field) {
            FormField.Amount -> {
                val offered = pending(SuggestionField.Amount) { it }
                val typed = draft.values[SuggestionField.Amount].orEmpty()
                val machine = offered.map { it.text } + listOfNotNull(machineAmount?.first)
                amountSuggestions(typed, machine).map { value ->
                    val match = offered.find { it.text == value }
                    FieldSuggestion(
                        value,
                        formatMoney(value.toLong()),
                        match?.source ?: machineAmount?.takeIf { it.first == value }?.second,
                    ) { match?.onPick?.invoke() ?: amount(value) }
                }
            }
            FormField.Caption -> {
                val names = listOf(draft.values[SuggestionField.Merchant].orEmpty()) +
                    draft.pending(SuggestionField.Merchant).map { it.value }
                names.distinct().filter { it.isNotBlank() && it != caption.trim() }
                    .map { FieldSuggestion("caption-$it", it, null) { caption = it } }
            }
            FormField.Merchant -> pending(SuggestionField.Merchant) { it }
            FormField.Category -> pending(SuggestionField.Category) { id -> categories.find { it.id == id }?.name }
            FormField.Location -> emptyList()
            FormField.Time -> buildList {
                addAll(pending(SuggestionField.OccurredAt) { parseInstant(it)?.dateTimeText() })
                if (occurredAt(draft) != args.capturedAt) {
                    val source = if (args.sharedId != null) "Giờ nhận ảnh" else "Giờ chụp ảnh"
                    add(FieldSuggestion("capture", args.capturedAt.dateTimeText(), source) { occurredAt(args.capturedAt) })
                }
                add(FieldSuggestion("now", "Bây giờ", null) { occurredAt(Instant.now()) })
            }
        }
    }

    override fun save() {
        if (savingLabel != null) return
        val draft = session.state.value.draft
        val amountMinor = parseAmount(draft.values[SuggestionField.Amount].orEmpty())
        val categoryId = selectedCategory(draft)
        if (amountMinor == null) {
            error = "Nhập số tiền lớn hơn 0."
            return
        }
        if (categoryId == null) {
            loadCategories()
            error = "Chưa tải được danh mục. Hãy thử lại."
            return
        }
        error = null
        savingLabel = "Đang tải ảnh…"
        viewModelScope.launch {
            try {
                // Lưu lỗi rồi thử lại thì ảnh đã tải lên được dùng lại.
                val mediaId = uploadedMediaId
                    ?: services.expenses.uploadMedia(args.photo, "image/jpeg").also { uploadedMediaId = it }
                savingLabel = "Đang lưu chi tiêu…"
                val fields = buildJsonObject {
                    put("amountMinor", amountMinor.toString())
                    put("currency", APP_CURRENCY)
                    put("occurredAt", occurredAt(draft).toIso())
                    put("occurredTimezone", ZoneId.systemDefault().id)
                    put("categoryId", categoryId)
                    put("mediaAssetId", mediaId)
                    caption.trim().ifEmpty { null }?.let { put("caption", it) }
                    draft.values[SuggestionField.Merchant]?.let { put("merchant", it) }
                    place.trim().ifEmpty { null }?.let { put("location", it) }
                    coordinates?.let {
                        put("latitude", it.latitude)
                        put("longitude", it.longitude)
                    }
                }
                // Cùng nội dung thì cùng khoá, nên gửi lại sau khi mất mạng không tạo khoản trùng.
                val key = attempt?.takeIf { it.first == fields }?.second ?: "android-${UUID.randomUUID()}"
                attempt = fields to key
                val expense = services.expenses.create(
                    buildJsonObject {
                        fields.forEach { (name, value) -> put(name, value) }
                        if (!isSample) {
                            session.writePayload(this, omitCategory = categoryId != draft.values[SuggestionField.Category])
                        }
                        put("idempotencyKey", key)
                    },
                )
                session.stop()
                services.media.seed(mediaId, args.photo)
                saved = expense
            } catch (reason: CancellationException) {
                throw reason
            } catch (reason: Exception) {
                error = reason.userMessage("Không thể lưu. Hãy thử lại.")
            } finally {
                savingLabel = null
            }
        }
    }

    override fun onCleared() = session.stop()
}

enum class ReviewExit { Camera, Journal }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    args: ReviewArgs,
    engine: SuggestionEngine,
    location: DeviceLocation,
    flow: CaptureFlow,
    onExit: (ReviewExit) -> Unit,
) {
    val model = billetViewModel(key = args.photo.name) { ReviewViewModel(it, engine, location, args) }
    val state by model.sessionState.collectAsStateWithLifecycle()
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var primer by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val permission = rememberPermission(PrimerPermission.Location) { granted ->
        primer = false
        if (granted) model.fillCurrentPlace()
    }
    val ui = model.formUi().copy(merchant = model.merchantText(state.draft))
    val draftState = model.draftState(state.draft)

    SideEffect { if (model.saved == null) flow.reportReview(draftState, args.sharedId) }
    DisposableEffect(Unit) { onDispose(flow::endReview) }
    BackHandler { if (draftState != DraftState.Saving) leaving = true }

    val saved = model.saved
    LaunchedEffect(saved) {
        if (saved != null) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            flow.saved(saved.id, args.photo, bounds)
            onExit(ReviewExit.Journal)
        }
    }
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
                title = { Text("Khoản chi mới", Modifier.semantics { heading() }, style = Billet.type.titleMedium) },
                navigationIcon = {
                    IconButton({ leaving = true }, enabled = !ui.saving) { Icon(Icons.Rounded.Close, "Tuỳ chọn thoát") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Billet.colors.canvas),
            )
        },
        containerColor = Billet.colors.canvas,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        ExpenseForm(ui, actions, FormField.Amount, "Lưu chi tiêu", Modifier.padding(padding).fillMaxSize()) {
            AsyncImage(
                model = args.photo,
                contentDescription = "Ảnh vừa chụp",
                modifier = Modifier.fillMaxSize().onGloballyPositioned { bounds = it.boundsInRoot() },
                contentScale = ContentScale.Crop,
                onSuccess = { model.photoShown() },
            )
        }
    }
    if (leaving) {
        BilletSheet({ leaving = false }, "Bỏ khoản chi này?") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Ảnh và nội dung chưa lưu sẽ bị bỏ.",
                    color = Billet.colors.textSecondary,
                    style = Billet.type.bodyMedium,
                )
                PrimaryButton("Ở lại", { leaving = false }, Modifier.fillMaxWidth())
                SecondaryButton("Bỏ và chụp lại", { onExit(ReviewExit.Camera) }, Modifier.fillMaxWidth())
                SecondaryButton("Bỏ và về Nhật ký", { onExit(ReviewExit.Journal) }, Modifier.fillMaxWidth(), danger = true)
            }
        }
    }
    if (primer) {
        BilletSheet({ primer = false }) {
            PermissionPrimer(
                PrimerPermission.Location,
                denied = permission.status == PermissionStatus.Denied,
                onAllow = permission.request,
                onLater = { primer = false },
            )
        }
    }
}
