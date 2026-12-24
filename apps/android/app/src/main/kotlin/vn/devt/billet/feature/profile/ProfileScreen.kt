package vn.devt.billet.feature.profile

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.ui.BackTopBar
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.ConfirmDialog
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.NavRow
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RefreshOnResume
import vn.devt.billet.core.ui.RowGroup
import vn.devt.billet.core.ui.SecondaryButton
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.core.ui.SwitchRow
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.feature.budget.cycleLabel
import vn.devt.billet.feature.lock.BiometricLock
import vn.devt.billet.feature.settings.SettingsSection

data class ProfileData(val profile: Profile, val budget: Budget)

class ProfileViewModel(private val services: AppServices) : ViewModel() {
    private val loader = Loader(viewModelScope) {
        val profile = services.settings.profile()
        ProfileData(profile, services.budgets.get(currency = profile.settings.defaultCurrency))
    }
    val state = loader.state

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }
}

@Composable
fun ProfileScreen(
    lock: BiometricLock,
    onBack: () -> Unit,
    onSettings: (SettingsSection) -> Unit,
    onSuggestions: () -> Unit,
) {
    val model = billetViewModel { ProfileViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    val services = LocalServices.current
    val activity = LocalActivity.current as? FragmentActivity
    val scope = rememberCoroutineScope()
    val money = LocalMoneyVisibility.current
    var leaving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    RefreshOnResume(model::refresh)

    val profile = state.data?.profile
    val settings = profile?.settings
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Hồ sơ", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.contentWidth(), Arrangement.spacedBy(16.dp)) {
                StaleBanner(state.error, model::refresh)
                Identity(profile) { onSettings(SettingsSection.Profile) }
                BudgetSummary(state.data?.budget) { onSettings(SettingsSection.Budget) }
                SectionTitle("Ghi chép")
                RowGroup(
                    rows = arrayOf(
                        {
                            NavRow(
                                "Nhắc và tóm tắt",
                                { onSettings(SettingsSection.Reminder) },
                                icon = Icons.Rounded.NotificationsNone,
                                description = settings?.let {
                                    listOfNotNull(
                                        if (it.reminderEnabled) "Nhắc lúc ${it.reminderTime ?: "20:00"}" else "Nhắc đang tắt",
                                        "Tóm tắt đang bật".takeIf { _ -> settings.summaryEnabled },
                                    ).joinToString(" · ")
                                },
                            )
                        },
                        {
                            NavRow(
                                "Gợi ý tự động",
                                onSuggestions,
                                icon = Icons.Rounded.AutoAwesome,
                                description = if (settings?.suggestionsEnabled == false) "Đang tắt" else "Gợi ý từ ảnh và quy tắc",
                            )
                        },
                        { NavRow("Quản lý danh mục", { onSettings(SettingsSection.Categories) }, icon = Icons.Rounded.Category) },
                    ),
                )
                SectionTitle("Hiển thị")
                RowGroup(
                    rows = arrayOf(
                        {
                            NavRow(
                                "Giao diện",
                                { onSettings(SettingsSection.Appearance) },
                                icon = Icons.Rounded.Palette,
                                value = when (settings?.appearance) {
                                    null -> "…"
                                    "light" -> "Sáng"
                                    "dark" -> "Tối"
                                    else -> "Theo hệ thống"
                                },
                            )
                        },
                        {
                            NavRow(
                                "Tiền tệ",
                                { onSettings(SettingsSection.Currency) },
                                icon = Icons.Rounded.AttachMoney,
                                value = settings?.defaultCurrency ?: "…",
                            )
                        },
                        {
                            NavRow(
                                "Múi giờ",
                                { onSettings(SettingsSection.Timezone) },
                                icon = Icons.Rounded.Public,
                                value = settings?.timezone ?: "…",
                            )
                        },
                    ),
                )
                SectionTitle("Riêng tư")
                RowGroup(
                    rows = arrayOf(
                        {
                            SwitchRow(
                                "Khóa bằng sinh trắc học",
                                lock.enabled,
                                { on -> activity?.let { scope.launch { lock.update(it, on) } } },
                                description = if (lock.available) {
                                    "Hỏi vân tay, khuôn mặt hoặc mã khoá màn hình mỗi khi mở Billet."
                                } else {
                                    "Đặt khoá màn hình trong Cài đặt máy để dùng tính năng này."
                                },
                                enabled = lock.available,
                            )
                        },
                        {
                            SwitchRow(
                                "Ẩn số tiền trên máy này",
                                money.hidden,
                                money::update,
                                description = "Số tiền hiện thành ••• cho tới khi bạn tắt.",
                            )
                        },
                    ),
                )
                SectionTitle("Dữ liệu")
                RowGroup(
                    rows = arrayOf(
                        { NavRow("Xuất dữ liệu", { onSettings(SettingsSection.Export) }, icon = Icons.Rounded.Download) },
                        { NavRow("Về Billet", { onSettings(SettingsSection.About) }, icon = Icons.Rounded.Info) },
                        { NavRow("Đăng xuất", { leaving = true }, icon = Icons.AutoMirrored.Rounded.Logout) },
                    ),
                )
                TextButton({ deleting = true }, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)) {
                    Text("Xoá tài khoản", color = Billet.colors.danger, style = Billet.type.labelLarge)
                }
            }
        }
    }
    if (leaving) {
        ConfirmDialog(
            "Đăng xuất khỏi Billet?",
            "Bạn sẽ cần đăng nhập lại để xem nhật ký.",
            "Đăng xuất",
            onConfirm = {
                leaving = false
                services.scope.launch { services.session.logout() }
            },
            onDismiss = { leaving = false },
        )
    }
    if (deleting) DeleteAccountSheet { deleting = false }
}

@Composable
private fun Identity(profile: Profile?, onClick: () -> Unit) {
    BilletCard(Modifier.fillMaxWidth(), onClick) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Billet.colors.accentSoft), Alignment.Center) {
                Text(
                    profile?.displayName?.take(1)?.uppercase() ?: "…",
                    color = Billet.colors.accentText,
                    style = Billet.type.headlineMedium,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    profile?.displayName ?: "Đang tải…",
                    color = Billet.colors.text,
                    style = Billet.type.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Đã lưu ${profile?.expenseCount ?: 0} khoảnh khắc",
                    color = Billet.colors.textSecondary,
                    style = Billet.type.bodyMedium,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Billet.colors.textSecondary)
        }
    }
}

@Composable
private fun BudgetSummary(budget: Budget?, onClick: () -> Unit) {
    val money = LocalMoneyVisibility.current
    val limit = budget?.limitMinor
    val currency = budget?.currency ?: "VND"
    val share = if (budget == null || limit == null || limit <= 0) 0f else (budget.spentMinor.toFloat() / limit).coerceIn(0f, 1f)
    val progress by animateFloatAsState(share, label = "budget")
    val remaining = budget?.remainingMinor
    BilletCard(Modifier.fillMaxWidth(), onClick) {
        Text(
            "Ngân sách ${budget?.cycle?.let(::cycleLabel)?.replaceFirst("Tháng", "tháng") ?: "tháng này"}",
            color = Billet.colors.textSecondary,
            style = Billet.type.labelMedium,
        )
        Row(Modifier.padding(top = 4.dp)) {
            Money(budget?.spentMinor ?: 0, Modifier.alignByBaseline(), currency, Billet.type.headlineMedium, Billet.colors.text)
            Text(
                " / ${limit?.let { money.format(it, currency) } ?: "Chưa đặt"}",
                Modifier.alignByBaseline(),
                Billet.colors.textSecondary,
                style = Billet.type.bodyMedium,
            )
        }
        LinearProgressIndicator(
            { progress },
            Modifier.padding(vertical = 10.dp).fillMaxWidth().height(10.dp).clearAndSetSemantics {},
            if (remaining != null && remaining < 0) Billet.colors.danger else Billet.colors.accent,
            Billet.colors.sunken,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(
            when {
                remaining == null -> "Bạn chưa đặt ngân sách tháng này"
                remaining < 0 -> "Đã vượt ${money.format(-remaining, currency)}"
                else -> "Còn ${money.format(remaining, currency)} cho ${budget.today?.daysLeft ?: 0} ngày"
            },
            color = Billet.colors.textSecondary,
            style = Billet.type.bodySmall,
        )
    }
}

private const val CONFIRM_WORD = "Delete"

fun isDeleteConfirmed(input: String) = input.trim() == CONFIRM_WORD

@Composable
private fun DeleteAccountSheet(onDismiss: () -> Unit) {
    val services = LocalServices.current
    var code by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        try {
            code = services.session.requestAccountDeletion()
        } catch (reason: CancellationException) {
            throw reason
        } catch (reason: Exception) {
            error = reason.userMessage("Vui lòng thử lại.")
        }
    }
    BilletSheet({ if (!busy) onDismiss() }, "Xoá tài khoản?") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                "Toàn bộ khoản chi, ảnh, danh mục, cài đặt và phiên đăng nhập sẽ bị xoá vĩnh viễn. Hành động này không thể " +
                    "hoàn tác.",
                color = Billet.colors.textSecondary,
                style = Billet.type.bodyMedium,
            )
            BilletTextField(
                input,
                { input = it },
                "Nhập $CONFIRM_WORD để xác nhận",
                Modifier.fillMaxWidth(),
                enabled = !busy,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            )
            InlineError(error)
            if (code == null && error != null) {
                SecondaryButton(
                    "Thử lại",
                    {
                        error = null
                        attempt++
                    },
                    Modifier.fillMaxWidth(),
                )
            }
            SecondaryButton(
                if (busy) "Đang xoá…" else "Xoá tài khoản",
                {
                    val confirmation = code ?: return@SecondaryButton
                    busy = true
                    error = null
                    services.scope.launch {
                        try {
                            services.session.deleteAccount(confirmation)
                        } catch (reason: CancellationException) {
                            throw reason
                        } catch (reason: Exception) {
                            error = reason.userMessage("Vui lòng thử lại.")
                            busy = false
                        }
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = code != null && isDeleteConfirmed(input) && !busy,
                danger = true,
            )
            PrimaryButton("Giữ tài khoản", onDismiss, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}
