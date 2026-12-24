package vn.devt.billet.feature.suggestion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.ApiException
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.DecisionChoice
import vn.devt.billet.core.model.ExpenseRule
import vn.devt.billet.core.model.Settings
import vn.devt.billet.core.ui.BackTopBar
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletChip
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.ConfirmDialog
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.NavRow
import vn.devt.billet.core.ui.PermissionStatus
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.PrimerPermission
import vn.devt.billet.core.ui.RowGroup
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.core.ui.SwitchRow
import vn.devt.billet.core.ui.categoryColor
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.core.ui.rememberPermission

private const val CONFLICT = "Mục này vừa được thay đổi ở nơi khác. Billet đã tải lại danh sách."

data class SuggestionData(
    val settings: Settings,
    val choices: List<DecisionChoice>,
    val rules: List<ExpenseRule>,
    val categories: List<Category>,
) {
    val imageTypes get() = choices.filter { it.kind == "image_type" }
    val personal get() = choices.filter { it.kind == "personal" }
    val accountRules get() = rules.filter { it.origin != "default" }
}

private fun <T> List<T>.replace(item: T, id: (T) -> String): List<T> =
    if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item

class SuggestionSettingsViewModel(private val services: AppServices, private val engine: SuggestionEngine) : ViewModel() {
    private val repository = SuggestionRepository(services.api)
    private val loader = Loader(viewModelScope) {
        coroutineScope {
            val choices = async { repository.choices() }
            val rules = async { repository.rules() }
            val categories = async { services.categories.list() }
            SuggestionData(services.settings.load(), choices.await(), rules.await(), categories.await())
        }
    }
    val state = loader.state
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var formError by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    private fun change(action: (SuggestionData) -> SuggestionData) {
        state.value.data?.let { loader.set(action(it)) }
    }

    private fun run(onError: suspend (Exception) -> Unit, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        formError = null
        viewModelScope.launch {
            try {
                action()
                services.scope.launch { engine.refresh() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onError(error)
            } finally {
                busy = false
            }
        }
    }

    /** 409 khi sửa nghĩa là version đã cũ: tải lại rồi báo, không ghi đè. */
    private suspend fun report(error: Exception, fallback: String) {
        if (error is ApiException && error.status == 409) {
            loader.refresh().join()
            message = CONFLICT
        } else {
            message = error.userMessage(fallback)
        }
    }

    fun saveSetting(optimistic: (Settings) -> Settings, fields: JsonObjectBuilder.() -> Unit) {
        val before = state.value.data?.settings ?: return
        if (busy) return
        change { it.copy(settings = optimistic(before)) }
        run({ error ->
            change { it.copy(settings = before) }
            message = error.userMessage("Không thể lưu thay đổi")
        }) {
            val settings = services.settings.update(fields)
            change { it.copy(settings = settings) }
        }
    }

    fun toggle(choice: DecisionChoice, enabled: Boolean) = run({ report(it, "Không thể cập nhật lựa chọn") }) {
        val saved = repository.saveChoice(choice) { put("status", if (enabled) "enabled" else "disabled") }
        change { it.copy(choices = it.choices.replace(saved, DecisionChoice::id)) }
    }

    fun toggle(rule: ExpenseRule, enabled: Boolean) = run({ report(it, "Không thể cập nhật quy tắc") }) {
        val saved = repository.saveRule(rule) { put("status", if (enabled) "enabled" else "disabled") }
        change { it.copy(rules = it.rules.replace(saved, ExpenseRule::id)) }
    }

    fun delete(choice: DecisionChoice) = run({ report(it, "Không thể xoá lựa chọn") }) {
        repository.deleteChoice(choice.id)
        change { data -> data.copy(choices = data.choices.filterNot { it.id == choice.id }) }
    }

    fun delete(rule: ExpenseRule) = run({ report(it, "Không thể xoá quy tắc") }) {
        repository.deleteRule(rule.id)
        change { data -> data.copy(rules = data.rules.filterNot { it.id == rule.id }) }
    }

    fun saveChoice(current: DecisionChoice?, label: String, description: String, imageType: String?, onDone: () -> Unit) = run({ error ->
        when {
            error !is ApiException || error.status != 409 -> formError = error.userMessage("Không thể lưu lựa chọn")
            current == null -> formError = "Đã đạt giới hạn lựa chọn cá nhân. Hãy xóa bớt lựa chọn cũ."
            else -> {
                onDone()
                report(error, CONFLICT)
            }
        }
    }) {
        val saved = repository.saveChoice(current) {
            put("label", label.trim())
            putOrNull("description", description.trim().ifEmpty { null })
            putOrNull("imageType", imageType)
        }
        change { it.copy(choices = it.choices.replace(saved, DecisionChoice::id)) }
        onDone()
    }

    fun saveRule(current: ExpenseRule?, form: RuleForm, onDone: () -> Unit) {
        val input = when (val value = form.toInput(current?.actions?.currency ?: "VND")) {
            is RuleInput.Invalid -> {
                formError = value.error
                return
            }
            is RuleInput.Valid -> value
        }
        run({ error ->
            val conflict = error is ApiException && error.status == 409
            // Server dùng 409 cho cả version cũ lẫn trùng điều kiện; chỉ câu chữ phân biệt được.
            val stale = conflict && current != null &&
                Regex("changed|reload", RegexOption.IGNORE_CASE).containsMatchIn(error.message.orEmpty())
            when {
                stale -> {
                    onDone()
                    report(error, CONFLICT)
                }
                conflict -> formError = "Đã có quy tắc với các điều kiện này, hoặc đã đạt giới hạn số quy tắc."
                else -> formError = error.userMessage("Không thể lưu quy tắc")
            }
        }) {
            val saved = repository.saveRule(current) { input.write(this) }
            change { it.copy(rules = it.rules.replace(saved, ExpenseRule::id)) }
            onDone()
        }
    }
}

/** Form đang mở; [item] null là tạo mới. */
private data class Editing<T>(val item: T?)

@Composable
fun SuggestionSettingsScreen(engine: SuggestionEngine, onBack: () -> Unit) {
    val model = billetViewModel { SuggestionSettingsViewModel(it, engine) }
    val state by model.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model.message) {
        val text = model.message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        model.message = null
    }
    Scaffold(
        topBar = { BackTopBar("Gợi ý tự động", onBack) },
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        containerColor = Billet.colors.canvas,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.contentWidth(), Arrangement.spacedBy(14.dp)) {
                val data = state.data
                when {
                    data != null -> {
                        StaleBanner(state.error, model::refresh)
                        Content(model, data)
                    }
                    state.error != null -> ErrorState(state.error.orEmpty(), model::refresh)
                    else -> repeat(3) { Skeleton(Modifier.fillMaxWidth().height(150.dp), 24.dp) }
                }
            }
        }
    }
}

@Composable
private fun Content(model: SuggestionSettingsViewModel, data: SuggestionData) {
    var choiceForm by remember { mutableStateOf<Editing<DecisionChoice>?>(null) }
    var ruleForm by remember { mutableStateOf<Editing<ExpenseRule>?>(null) }
    var removingChoice by remember { mutableStateOf<DecisionChoice?>(null) }
    var removingRule by remember { mutableStateOf<ExpenseRule?>(null) }

    Toggles(model, data.settings)

    SectionTitle("Lựa chọn cá nhân") {
        LinkButton("Thêm", { model.formError = null; choiceForm = Editing(null) }, enabled = !model.busy)
    }
    Note("Những thứ bạn hay chụp, ví dụ “Gửi xe – Tòa A”. Billet chọn giúp khi nhận ra ảnh.")
    if (data.personal.isEmpty()) {
        Note("Chưa có lựa chọn nào.")
    } else {
        RowGroup(
            rows = data.personal.map { choice ->
                @Composable {
                    ItemRow(
                        choice.label,
                        listOfNotNull(
                            originLabel(choice.origin),
                            choice.imageType?.let { imageTypeLabel(it, data.imageTypes) },
                            "${choice.support} lần".takeIf { choice.support > 0 },
                        ),
                        choice.status == "enabled",
                        !model.busy,
                        { model.toggle(choice, it) },
                        { model.formError = null; choiceForm = Editing(choice) },
                        { removingChoice = choice },
                    )
                }
            }.toTypedArray(),
        )
    }

    SectionTitle("Quy tắc") {
        LinkButton("Thêm", { model.formError = null; ruleForm = Editing(null) }, enabled = !model.busy)
    }
    Note("Quy tắc điền số tiền, danh mục hoặc cửa hàng khi ảnh khớp điều kiện.")
    if (data.accountRules.isEmpty()) {
        Note("Chưa có quy tắc nào.")
    } else {
        RowGroup(
            rows = data.accountRules.map { rule ->
                @Composable {
                    ItemRow(
                        describeConditions(rule.conditions, data.personal, data.imageTypes),
                        listOfNotNull(
                            describeActions(rule.actions, data.categories),
                            originLabel(rule.origin),
                            "${Math.round(rule.confidence * 100)}%".takeIf { rule.origin == "learned" },
                        ),
                        rule.status == "enabled",
                        !model.busy,
                        { model.toggle(rule, it) },
                        { model.formError = null; ruleForm = Editing(rule) },
                        { removingRule = rule },
                    )
                }
            }.toTypedArray(),
        )
    }

    choiceForm?.let { form -> ChoiceSheet(model, form.item, data.imageTypes) { choiceForm = null } }
    ruleForm?.let { form -> RuleSheet(model, form.item, data) { ruleForm = null } }
    removingChoice?.let { choice ->
        ConfirmDialog(
            "Xoá lựa chọn?",
            "“${choice.label}” sẽ không còn được gợi ý.",
            "Xoá",
            onConfirm = { model.delete(choice); removingChoice = null },
            onDismiss = { removingChoice = null },
        )
    }
    removingRule?.let { rule ->
        ConfirmDialog(
            "Xoá quy tắc?",
            if (rule.origin == "learned") {
                "Quy tắc sẽ bị xoá và Billet không tự học lại trong 90 ngày."
            } else {
                "Quy tắc sẽ không còn điền giá trị khi chụp ảnh."
            },
            "Xoá",
            onConfirm = { model.delete(rule); removingRule = null },
            onDismiss = { removingRule = null },
        )
    }
}

@Composable
private fun Toggles(model: SuggestionSettingsViewModel, settings: Settings) {
    val location = rememberPermission(PrimerPermission.Location)
    val hint = if (location.status == PermissionStatus.Granted) {
        "Billet đã có quyền vị trí khi dùng ứng dụng."
    } else {
        "Billet không xin quyền vị trí chỉ để gợi ý. Khi chưa có quyền, gợi ý không dùng vị trí."
    }
    RowGroup(
        rows = arrayOf(
            {
                SwitchRow(
                    "Gợi ý từ ảnh",
                    settings.suggestionsEnabled,
                    { on -> model.saveSetting({ it.copy(suggestionsEnabled = on) }) { put("suggestionsEnabled", on) } },
                    description = "Đọc hóa đơn ngay trên máy và gửi một ảnh thu nhỏ để gợi ý loại ảnh, danh mục.",
                    enabled = !model.busy,
                )
            },
            {
                SwitchRow(
                    "Học từ lịch sử",
                    settings.ruleLearningEnabled,
                    { on -> model.saveSetting({ it.copy(ruleLearningEnabled = on) }) { put("ruleLearningEnabled", on) } },
                    description = "Tạo lựa chọn và quy tắc từ các khoản chi bạn đã lưu.",
                    enabled = !model.busy,
                )
            },
            {
                SwitchRow(
                    "Dùng vị trí",
                    settings.suggestionLocationEnabled,
                    { on -> model.saveSetting({ it.copy(suggestionLocationEnabled = on) }) { put("suggestionLocationEnabled", on) } },
                    description = "Dùng vị trí gần đúng (khoảng 150 m) để nhận ra nơi quen. $hint",
                    enabled = !model.busy,
                )
            },
            if (settings.suggestionLocationEnabled && location.status == PermissionStatus.Denied) {
                { NavRow("Quyền vị trí đang tắt", location.request, value = "Mở Cài đặt") }
            } else {
                null
            },
        ),
    )
}

@Composable
private fun Note(text: String) = Text(text, color = Billet.colors.textSecondary, style = Billet.type.bodyMedium)

@Composable
private fun ItemRow(
    title: String,
    details: List<String>,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f).clickable(enabled, onClickLabel = "Sửa", role = Role.Button, onClick = onEdit)
                .heightIn(min = 64.dp).padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            Arrangement.Center,
        ) {
            Text(
                title,
                color = if (checked) Billet.colors.text else Billet.colors.textSecondary,
                style = Billet.type.titleSmall,
            )
            Text(
                (if (checked) details else listOf("Đang tắt") + details).joinToString(" · "),
                color = Billet.colors.textSecondary,
                style = Billet.type.bodySmall,
            )
        }
        Switch(checked, onToggle, Modifier.semantics { contentDescription = "Bật $title" }, enabled = enabled)
        IconButton(onDelete, enabled = enabled) { Icon(Icons.Rounded.Delete, "Xoá $title", tint = Billet.colors.danger) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Options(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    dots: Map<String, String> = emptyMap(),
    onSelect: (String?) -> Unit,
) {
    if (options.isEmpty()) return
    Text(label, color = Billet.colors.textSecondary, style = Billet.type.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, text) ->
            BilletChip(
                text,
                value == selected,
                { onSelect(if (value == selected) null else value) },
                dot = dots[value]?.let { categoryColor(it) },
            )
        }
    }
}

@Composable
private fun ChoiceSheet(
    model: SuggestionSettingsViewModel,
    choice: DecisionChoice?,
    imageTypes: List<DecisionChoice>,
    onClose: () -> Unit,
) {
    var label by remember { mutableStateOf(choice?.label.orEmpty()) }
    var description by remember { mutableStateOf(choice?.description.orEmpty()) }
    var imageType by remember { mutableStateOf(choice?.imageType) }
    BilletSheet(onClose, if (choice == null) "Lựa chọn mới" else "Sửa lựa chọn") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BilletTextField(label, { label = it.take(80) }, "Tên lựa chọn", Modifier.fillMaxWidth(), placeholder = "Ví dụ: Gửi xe – Tòa A")
            BilletTextField(
                description,
                { description = it.take(240) },
                "Dấu hiệu nhận biết",
                Modifier.fillMaxWidth(),
                placeholder = "Ví dụ: vé giấy màu xanh có logo tòa nhà",
                singleLine = false,
            )
            Options("Loại ảnh", imageTypeOptions(imageTypes), imageType) { imageType = it }
            InlineError(model.formError)
            PrimaryButton(
                "Lưu",
                { model.saveChoice(choice, label, description, imageType, onClose) },
                Modifier.fillMaxWidth(),
                enabled = label.isNotBlank(),
                busy = model.busy,
            )
        }
    }
}

@Composable
private fun RuleSheet(model: SuggestionSettingsViewModel, rule: ExpenseRule?, data: SuggestionData, onClose: () -> Unit) {
    var form by remember { mutableStateOf(rule.toForm()) }
    fun update(change: RuleForm.() -> RuleForm) {
        form = form.change()
        model.formError = null
    }
    BilletSheet(onClose, if (rule == null) "Quy tắc mới" else "Sửa quy tắc") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Khi ảnh khớp")
            Options("Lựa chọn cá nhân", data.personal.map { it.id to it.label }, form.choiceId) { update { copy(choiceId = it) } }
            Options("Loại ảnh", imageTypeOptions(data.imageTypes), form.imageType) { update { copy(imageType = it) } }
            BilletTextField(
                form.merchantKey,
                { update { copy(merchantKey = it.take(160)) } },
                "Cửa hàng trên hóa đơn",
                Modifier.fillMaxWidth(),
                placeholder = "Ví dụ: highlands coffee",
            )
            if (form.placeKey != null) Note("Chỉ áp dụng tại địa điểm Billet đã học.")
            SectionTitle("Thì điền")
            BilletTextField(
                form.amount,
                { value -> update { copy(amount = value.filter(Char::isDigit).take(18)) } },
                "Số tiền điền sẵn",
                Modifier.fillMaxWidth(),
                placeholder = "Ví dụ: 5000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Options(
                "Danh mục",
                data.categories.map { it.id to it.name },
                form.categoryId,
                data.categories.associate { it.id to it.color },
            ) { update { copy(categoryId = it) } }
            BilletTextField(form.merchant, { update { copy(merchant = it.take(160)) } }, "Tên cửa hàng điền sẵn", Modifier.fillMaxWidth())
            InlineError(model.formError)
            PrimaryButton("Lưu quy tắc", { model.saveRule(rule, form, onClose) }, Modifier.fillMaxWidth(), busy = model.busy)
        }
    }
}
