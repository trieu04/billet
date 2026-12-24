package vn.devt.billet.feature.settings

import androidx.annotation.Keep
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.ZoneId
import java.util.Currency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import vn.devt.billet.BuildConfig
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.ViLocale
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.model.Settings
import vn.devt.billet.core.model.SettingsOptions
import vn.devt.billet.core.ui.BackTopBar
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.NavRow
import vn.devt.billet.core.ui.PermissionPrimer
import vn.devt.billet.core.ui.PermissionStatus
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.PrimerPermission
import vn.devt.billet.core.ui.RowGroup
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.SwitchRow
import vn.devt.billet.core.ui.Wordmark
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.core.ui.rememberPermission

/** Tên hằng nằm trong route điều hướng nên R8 không được đổi. */
@Keep
enum class SettingsSection(val title: String) {
    Appearance("Giao diện"),
    Budget("Ngân sách"),
    Categories("Quản lý danh mục"),
    Currency("Tiền tệ mặc định"),
    Export("Xuất dữ liệu"),
    Profile("Thông tin hồ sơ"),
    Reminder("Nhắc và tóm tắt"),
    Timezone("Múi giờ"),
    About("Về Billet"),
}

data class SettingsData(val profile: Profile, val options: SettingsOptions)

class SettingsViewModel(private val services: AppServices) : ViewModel() {
    private val loader = Loader(viewModelScope) {
        coroutineScope {
            val options = async { services.settings.options() }
            SettingsData(services.settings.profile(), options.await())
        }
    }
    val state = loader.state
    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    /** [syncReminder] khi giờ nhắc hoặc múi giờ đổi, để server lên lịch lại. */
    fun save(syncReminder: Boolean = false, fields: JsonObjectBuilder.() -> Unit) = run("Đã lưu thay đổi") {
        val settings = services.settings.update(fields)
        state.value.data?.let { loader.set(it.copy(profile = it.profile.copy(settings = settings))) }
        if (syncReminder) services.settings.syncReminder()
    }

    fun rename(name: String, onDone: () -> Unit) = run(null) {
        services.settings.rename(name)
        services.session.rename(name)
        onDone()
    }

    private fun run(done: String?, action: suspend () -> Unit) {
        if (saving) return
        saving = true
        message = null
        viewModelScope.launch {
            try {
                action()
                message = done
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.userMessage("Không thể lưu thay đổi")
            } finally {
                saving = false
            }
        }
    }
}

@Composable
fun SettingsScreen(section: SettingsSection, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it) }
        message = null
    }
    Scaffold(
        topBar = { BackTopBar(section.title, onBack) },
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        containerColor = Billet.colors.canvas,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.contentWidth(), Arrangement.spacedBy(16.dp)) {
                when (section) {
                    SettingsSection.Budget -> BudgetSection { message = it }
                    SettingsSection.Categories -> CategoriesSection { message = it }
                    SettingsSection.Export -> ExportSection { message = it }
                    SettingsSection.About -> AboutSection()
                    else -> AccountSection(section, onBack) { message = it }
                }
            }
        }
    }
}

@Composable
private fun AccountSection(section: SettingsSection, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val model = billetViewModel { SettingsViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model.message) {
        model.message?.let(onMessage)
        model.message = null
    }
    val data = state.data
    if (data == null) {
        val error = state.error
        if (error != null) ErrorState(error, model::refresh) else Skeleton(Modifier.fillMaxWidth().heightIn(min = 180.dp), 24.dp)
        return
    }
    val settings = data.profile.settings
    when (section) {
        SettingsSection.Appearance -> {
            Choices(
                listOf("system" to "Theo hệ thống", "light" to "Sáng", "dark" to "Tối"),
                settings.appearance,
                !model.saving,
            ) { model.save { put("appearance", it) } }
            val money = LocalMoneyVisibility.current
            RowGroup(
                rows = arrayOf({
                    SwitchRow(
                        "Ẩn số tiền",
                        money.hidden,
                        money::update,
                        description = "Số tiền hiện thành •••, tiện khi đưa máy cho người khác xem. Chỉ áp dụng trên " +
                            "máy này; màn nhập vẫn hiện số bạn đang gõ.",
                    )
                }),
            )
        }
        SettingsSection.Currency -> Choices(
            data.options.currencies.map { it to currencyName(it) },
            settings.defaultCurrency,
            !model.saving,
        ) { model.save { put("defaultCurrency", it) } }
        SettingsSection.Timezone -> {
            val device = ZoneId.systemDefault().id
            RowGroup(
                rows = arrayOf(
                    { ValueRow("Đang dùng", settings.timezone) },
                    { ValueRow("Trên thiết bị", device) },
                ),
            )
            PrimaryButton(
                "Dùng múi giờ thiết bị",
                { model.save(syncReminder = true) { put("timezone", device) } },
                Modifier.fillMaxWidth(),
                enabled = settings.timezone != device,
                busy = model.saving,
            )
        }
        SettingsSection.Reminder -> ReminderSection(settings, model)
        else -> ProfileSection(data.profile, model, onBack)
    }
}

private fun currencyName(code: String): String {
    val name = runCatching { Currency.getInstance(code).getDisplayName(ViLocale) }.getOrDefault(code)
    return if (name == code) code else "${name.replaceFirstChar { it.titlecase(ViLocale) }} ($code)"
}

@Composable
private fun Choices(options: List<Pair<String, String>>, selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    RowGroup(
        Modifier.selectableGroup(),
        *options.map { (value, label) ->
            @Composable {
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(value == selected, enabled, Role.RadioButton) { if (value != selected) onSelect(value) }
                        .heightIn(min = 60.dp).padding(horizontal = 16.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    Text(label, color = Billet.colors.text, style = Billet.type.bodyLarge)
                    RadioButton(value == selected, null)
                }
            }
        }.toTypedArray(),
    )
}

@Composable
internal fun ValueRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Text(label, color = Billet.colors.text, style = Billet.type.bodyLarge)
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                value,
                Modifier.fillMaxWidth(),
                Billet.colors.textSecondary,
                style = Billet.type.bodyMedium,
                textAlign = TextAlign.End,
            )
        }
    }
}

private val QuickTimes = listOf("08:00", "12:00", "20:00", "21:30")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderSection(settings: Settings, model: SettingsViewModel) {
    var picking by remember { mutableStateOf(false) }
    var primer by remember { mutableStateOf(false) }

    /** Việc cần làm sau khi có quyền thông báo. */
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    val time = settings.reminderTime ?: "20:00"
    fun apply(name: String?) {
        when (name) {
            "reminder" -> model.save(syncReminder = true) {
                put("reminderEnabled", true)
                put("reminderTime", time)
            }
            "summary" -> model.save { put("summaryEnabled", true) }
        }
    }
    val permission = rememberPermission(PrimerPermission.Notifications) { granted ->
        if (granted) {
            primer = false
            apply(wanted)
        }
    }
    fun enable(name: String) {
        // Nhắc và tóm tắt đều tới bằng thông báo: nói lý do trước khi hệ thống hỏi quyền.
        if (permission.status == PermissionStatus.Granted) {
            apply(name)
        } else {
            wanted = name
            primer = true
        }
    }

    RowGroup(
        rows = arrayOf(
            {
                SwitchRow(
                    "Nhắc mỗi ngày",
                    settings.reminderEnabled,
                    { on ->
                        if (on) {
                            enable("reminder")
                        } else {
                            model.save(syncReminder = true) {
                                put("reminderEnabled", false)
                                put("reminderTime", null as String?)
                            }
                        }
                    },
                    description = "Billet gửi một lời nhắc theo múi giờ tài khoản.",
                    enabled = !model.saving,
                )
            },
            if (settings.reminderEnabled) {
                { NavRow("Giờ nhắc", { picking = true }, value = time) }
            } else {
                null
            },
            if (permission.status == PermissionStatus.Denied && (settings.reminderEnabled || settings.summaryEnabled)) {
                {
                    NavRow(
                        "Thông báo đang tắt",
                        permission.request,
                        value = "Mở Cài đặt",
                        description = "Bật thông báo cho Billet để nhận lời nhắc. Bạn vẫn ghi khoản chi như thường.",
                    )
                }
            } else {
                null
            },
        ),
    )
    SectionTitle("Tóm tắt")
    RowGroup(
        rows = arrayOf(
            {
                SwitchRow(
                    "Tóm tắt tuần và tháng",
                    settings.summaryEnabled,
                    { on -> if (on) enable("summary") else model.save { put("summaryEnabled", false) } },
                    description = "9:00 thứ Hai cho tuần trước, 9:00 ngày đầu kỳ ngân sách cho kỳ vừa đóng. " +
                        "Tuần hay kỳ không có khoản chi thì không gửi.",
                    enabled = !model.saving,
                )
            },
            {
                SwitchRow(
                    "Ẩn số tiền trong thông báo",
                    settings.notificationAmountsHidden,
                    { on -> model.save { put("notificationAmountsHidden", on) } },
                    description = "Tóm tắt và cảnh báo ngân sách chỉ ghi phần trăm và số khoảnh khắc.",
                    enabled = !model.saving,
                )
            },
        ),
    )
    if (primer) {
        BilletSheet({ primer = false }) {
            PermissionPrimer(
                PrimerPermission.Notifications,
                permission.status == PermissionStatus.Denied,
                permission.request,
                { primer = false },
            )
        }
    }
    if (picking) {
        val (hour, minute) = time.split(":").map { it.toIntOrNull() ?: 0 }.let { (it.getOrNull(0) ?: 20) to (it.getOrNull(1) ?: 0) }
        val picker = rememberTimePickerState(hour, minute, true)
        fun save(value: String) {
            picking = false
            model.save(syncReminder = true) {
                put("reminderEnabled", true)
                put("reminderTime", value)
            }
        }
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { LinkButton("Lưu", { save("%02d:%02d".format(java.util.Locale.ROOT, picker.hour, picker.minute)) }) },
            dismissButton = { LinkButton("Huỷ", { picking = false }) },
            title = { Text("Giờ nhắc", style = Billet.type.titleLarge) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(picker)
                    Row {
                        QuickTimes.forEach { value ->
                            Text(
                                value,
                                Modifier.clickable(role = Role.Button) { save(value) }.heightIn(min = 48.dp).padding(12.dp),
                                Billet.colors.accentText,
                                style = Billet.type.labelLarge,
                            )
                        }
                    }
                }
            },
            containerColor = Billet.colors.surface,
        )
    }
}

@Composable
private fun ProfileSection(profile: Profile, model: SettingsViewModel, onBack: () -> Unit) {
    var name by rememberSaveable(profile.displayName) { mutableStateOf(profile.displayName) }
    BilletTextField(
        name,
        { name = it.take(100) },
        "Tên hiển thị",
        Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
    )
    RowGroup(
        rows = arrayOf(
            { ValueRow("Tên đăng nhập", "@${profile.username}") },
            { ValueRow("Email", profile.email) },
        ),
    )
    PrimaryButton(
        "Lưu hồ sơ",
        { model.rename(name.trim(), onBack) },
        Modifier.fillMaxWidth(),
        enabled = name.isNotBlank() && name.trim() != profile.displayName,
        busy = model.saving,
    )
}

@Composable
private fun AboutSection() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterHorizontally,
    ) {
        Wordmark(height = 44.dp)
        Text(
            "Nhật ký chi tiêu bằng hình ảnh: lưu lại khoảnh khắc trước, hiểu tiền bạc sau.",
            color = Billet.colors.textSecondary,
            style = Billet.type.bodyLarge,
            textAlign = TextAlign.Center,
        )
        SelectionContainer {
            Text("Phiên bản ${BuildConfig.VERSION_NAME}", color = Billet.colors.textMuted, style = Billet.type.bodySmall)
        }
    }
}
