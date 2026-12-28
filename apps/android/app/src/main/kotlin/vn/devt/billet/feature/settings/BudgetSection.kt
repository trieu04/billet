package vn.devt.billet.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.format.majorToMinor
import vn.devt.billet.core.format.minorToMajor
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCategoryLimit
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.Settings
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.BilletChip
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RowGroup
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.SwitchRow
import vn.devt.billet.core.ui.categoryColor
import vn.devt.billet.feature.budget.LimitTone
import vn.devt.billet.feature.budget.categoryLimitStatus
import vn.devt.billet.feature.budget.categoryLimitsOverTotal
import vn.devt.billet.feature.budget.cycleLabel
import vn.devt.billet.feature.budget.cyclePreview

data class BudgetData(val settings: Settings, val budget: Budget, val categories: List<Category>)

class BudgetViewModel(private val services: AppServices) : ViewModel() {
    private val loader = Loader(viewModelScope) {
        coroutineScope {
            val categories = async { services.categories.list() }
            val settings = services.settings.load()
            BudgetData(settings, services.budgets.get(currency = settings.defaultCurrency), categories.await())
        }
    }
    val state = loader.state
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        loader.refresh()
    }

    private fun run(done: String, onDone: () -> Unit = {}, action: suspend (BudgetData) -> BudgetData) {
        val data = state.value.data ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                loader.set(action(data))
                message = done
                onDone()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.userMessage("Không thể lưu thay đổi")
            } finally {
                busy = false
            }
        }
    }

    fun saveDay(day: Int) = run("Đã đổi ngày bắt đầu kỳ") {
        val settings = services.settings.update { put("budgetCycleStartDay", day) }
        // Biên mới đổi cả kỳ đang chạy lẫn số đã chi của kỳ.
        val budget = services.budgets.get(currency = settings.defaultCurrency)
        services.changes.notifyChanged()
        it.copy(settings = settings, budget = budget)
    }

    fun saveLimit(limitMinor: Long) = run("Đã lưu hạn mức") {
        it.copy(budget = services.budgets.setLimit(it.budget.month, limitMinor, it.budget.currency))
    }

    fun clearLimit() = run("Đã bỏ hạn mức từ kỳ này") {
        it.copy(budget = services.budgets.clearLimit(it.budget.month, it.budget.currency))
    }

    fun saveCategoryLimit(categoryId: String, limitMinor: Long, onDone: () -> Unit) = run("Đã lưu hạn mức danh mục", onDone) {
        it.copy(budget = services.budgets.setCategoryLimit(categoryId, it.budget.month, limitMinor, it.budget.currency))
    }

    fun clearCategoryLimit(categoryId: String, onDone: () -> Unit) = run("Đã bỏ hạn mức danh mục từ kỳ này", onDone) {
        it.copy(budget = services.budgets.clearCategoryLimit(categoryId, it.budget.month, it.budget.currency))
    }

    fun saveAlerts(enabled: Boolean) = run("Đã lưu thay đổi") {
        it.copy(settings = services.settings.update { put("budgetAlertsEnabled", enabled) })
    }
}

@Composable
internal fun BudgetSection(onMessage: (String) -> Unit) {
    val model = billetViewModel { BudgetViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model.message) {
        model.message?.let(onMessage)
        model.message = null
    }
    val data = state.data
    if (data == null) {
        val error = state.error
        if (error != null) ErrorState(error, model::refresh) else Skeleton(Modifier.fillMaxWidth().height(260.dp), 24.dp)
        return
    }
    TotalLimit(model, data.budget)
    CycleDay(model, data.settings.budgetCycleStartDay)
    CategoryLimits(model, data)
    RowGroup(
        rows = arrayOf({
            SwitchRow(
                "Cảnh báo ngân sách",
                data.settings.budgetAlertsEnabled,
                model::saveAlerts,
                description = "Báo khi chi tới 80% và 100% hạn mức tổng hoặc hạn mức danh mục, mỗi mốc một lần trong kỳ.",
                enabled = !model.busy,
            )
        }),
    )
}

/** Ô nhập số tiền theo đơn vị chính; hiện lại số đã định dạng để dễ đếm số 0. */
@Composable
internal fun AmountField(value: String, onChange: (String) -> Unit, label: String, currency: String) {
    BilletTextField(
        value,
        { text -> onChange(text.filter { it.isDigit() || it == ',' || it == '.' }.take(15)) },
        label,
        Modifier.fillMaxWidth(),
        placeholder = "0",
        supporting = majorToMinor(value, currency)?.takeIf { it > 0 }?.let { formatMoney(it, currency) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun TotalLimit(model: BudgetViewModel, budget: Budget) {
    val stored = budget.limitMinor?.let { minorToMajor(it, budget.currency) }.orEmpty()
    var amount by rememberSaveable(stored) { mutableStateOf(stored) }
    val limit = majorToMinor(amount, budget.currency)?.takeIf { it > 0 }
    BilletCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AmountField(amount, { amount = it }, "Hạn mức tổng (${budget.currency})", budget.currency)
            Hint(
                "Áp dụng từ ${budget.cycle?.let(::cycleLabel) ?: "kỳ này"} trở đi, cho tới khi bạn đổi. Không chặn ghi khoản " +
                    "chi mới; số dư không chuyển sang kỳ sau.",
            )
            PrimaryButton(
                if (budget.isSet) "Cập nhật hạn mức" else "Đặt hạn mức",
                { limit?.let(model::saveLimit) },
                Modifier.fillMaxWidth(),
                enabled = limit != null && limit != budget.limitMinor,
                busy = model.busy,
            )
            if (budget.isSet) {
                LinkButton("Bỏ hạn mức", model::clearLimit, Modifier.align(Alignment.CenterHorizontally), !model.busy)
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)

@Composable
private fun CycleDay(model: BudgetViewModel, stored: Int) {
    var day by rememberSaveable(stored) { mutableIntStateOf(stored) }
    BilletCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tháng của tôi bắt đầu từ ngày", color = Billet.colors.text, style = Billet.type.titleMedium)
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics {
                    contentDescription = "Ngày bắt đầu kỳ ngân sách"
                    stateDescription = "ngày $day"
                    progressBarRangeInfo = ProgressBarRangeInfo(day.toFloat(), 1f..28f, 26)
                    setProgress {
                        day = it.roundToInt().coerceIn(1, 28)
                        true
                    }
                },
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                FilledTonalIconButton({ day-- }, enabled = day > 1) { Icon(Icons.Rounded.Remove, null) }
                Text(day.toString(), color = Billet.colors.text, style = Billet.type.displaySmall)
                FilledTonalIconButton({ day++ }, enabled = day < 28) { Icon(Icons.Rounded.Add, null) }
            }
            Text(
                cyclePreview(day, LocalDate.now()),
                Modifier.fillMaxWidth(),
                Billet.colors.accentText,
                style = Billet.type.titleSmall,
                textAlign = TextAlign.Center,
            )
            Hint(
                "Có hiệu lực từ kỳ đang diễn ra. Khoản chi và hạn mức đã lưu giữ nguyên; tổng đã chi của kỳ này tính lại " +
                    "theo biên mới.",
            )
            if (day != stored) {
                PrimaryButton("Lưu ngày bắt đầu", { model.saveDay(day) }, Modifier.fillMaxWidth(), busy = model.busy)
            }
        }
    }
}

@Composable
private fun CategoryLimits(model: BudgetViewModel, data: BudgetData) {
    val budget = data.budget
    val money = LocalMoneyVisibility.current
    val byId = remember(data.categories) { data.categories.associateBy { it.id } }

    /** `""` là hạn mức mới chưa chọn danh mục. */
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val available = data.categories.filter { category -> budget.categories.none { it.categoryId == category.id } }
    SectionTitle("Theo danh mục") {
        if (available.isNotEmpty()) LinkButton("Thêm hạn mức", { editing = "" })
    }
    Hint(
        "Độc lập với hạn mức tổng, áp dụng từ ${budget.cycle?.let(::cycleLabel) ?: "kỳ này"} trở đi. Có thể đặt cho vài danh " +
            "mục bạn muốn để ý.",
    )
    if (budget.categories.isNotEmpty()) {
        RowGroup(
            rows = budget.categories.map { limit ->
                @Composable { LimitRow(limit, byId[limit.categoryId], budget.currency) { editing = limit.categoryId } }
            }.toTypedArray(),
        )
    }
    categoryLimitsOverTotal(budget)?.let { sum ->
        BilletCard(Modifier.fillMaxWidth(), color = Billet.colors.warningSoft) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Info, null, tint = Billet.colors.warning)
                Text(
                    (
                        if (money.hidden) {
                            "Tổng hạn mức danh mục lớn hơn hạn mức tổng."
                        } else {
                            "Tổng hạn mức danh mục ${money.format(sum, budget.currency)} lớn hơn hạn mức tổng " +
                                "${money.format(budget.limitMinor ?: 0, budget.currency)}."
                        }
                        ) + " Billet vẫn giữ cả hai, chỉ nhắc để bạn cân lại.",
                    color = Billet.colors.text,
                    style = Billet.type.bodySmall,
                )
            }
        }
    }
    editing?.let { id ->
        LimitSheet(model, budget, available, byId[id], budget.categories.find { it.categoryId == id }) { editing = null }
    }
}

@Composable
private fun LimitRow(limit: BudgetCategoryLimit, category: Category?, currency: String, onClick: () -> Unit) {
    val money = LocalMoneyVisibility.current
    val status = categoryLimitStatus(limit) { money.format(it, currency) }
    val tint = when (status.tone) {
        LimitTone.Within -> Billet.colors.success
        LimitTone.Near -> Billet.colors.warning
        LimitTone.Over -> Billet.colors.danger
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Sửa hoặc bỏ hạn mức này", role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        CategoryBadge(category?.icon, category?.color)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(category?.name ?: "Danh mục", color = Billet.colors.text, style = Billet.type.titleSmall)
                Text(money.format(limit.limitMinor, currency), color = Billet.colors.text, style = Billet.type.titleSmall)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Billet.colors.sunken)) {
                LinearProgressIndicator(
                    { status.progress },
                    Modifier.fillMaxWidth().height(6.dp).clearAndSetSemantics {},
                    tint,
                    Billet.colors.sunken,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            Text(status.text, color = tint, style = Billet.type.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LimitSheet(
    model: BudgetViewModel,
    budget: Budget,
    available: List<Category>,
    category: Category?,
    limit: BudgetCategoryLimit?,
    onClose: () -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf(category?.id) }
    var amount by rememberSaveable { mutableStateOf(limit?.let { minorToMajor(it.limitMinor, budget.currency) }.orEmpty()) }
    val value = majorToMinor(amount, budget.currency)?.takeIf { it > 0 }
    BilletSheet(onClose, category?.let { "Hạn mức ${it.name}" } ?: "Thêm hạn mức danh mục") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (limit == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    available.forEach {
                        BilletChip(it.name, it.id == chosen, { chosen = it.id }, dot = categoryColor(it.color))
                    }
                }
            }
            AmountField(amount, { amount = it }, "Hạn mức mỗi kỳ (${budget.currency})", budget.currency)
            PrimaryButton(
                "Lưu hạn mức",
                { chosen?.let { id -> value?.let { model.saveCategoryLimit(id, it, onClose) } } },
                Modifier.fillMaxWidth(),
                enabled = chosen != null && value != null && value != limit?.limitMinor,
                busy = model.busy,
            )
            if (limit != null) {
                LinkButton(
                    "Bỏ hạn mức này",
                    { model.clearCategoryLimit(limit.categoryId, onClose) },
                    Modifier.align(Alignment.CenterHorizontally),
                    !model.busy,
                )
            }
        }
    }
}
