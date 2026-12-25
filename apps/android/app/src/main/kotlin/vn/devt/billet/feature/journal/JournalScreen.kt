package vn.devt.billet.feature.journal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.data.ExpenseFilter
import vn.devt.billet.core.format.relativeTitle
import vn.devt.billet.core.format.startIso
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.DayGroup
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.model.groupByDay
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.EmptyState
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RefreshBox
import vn.devt.billet.core.ui.RefreshOnResume
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.feature.budget.PaceStrip
import vn.devt.billet.feature.expense.CaptureFlow
import vn.devt.billet.feature.expense.MomentCard
import vn.devt.billet.feature.onboarding.ChecklistCard
import vn.devt.billet.feature.onboarding.ChecklistItem

/** Danh sách kèm ngày đầu nó phủ tới, để chỉ nói "ngày này trống" với những ngày đã tải. */
data class Timeline(val expenses: List<Expense>, val from: LocalDate)

class JournalViewModel(private val services: AppServices) : ViewModel() {
    private var focusDay: LocalDate? = null
    private val timelineLoader = Loader(viewModelScope) {
        val from = windowStart(LocalDate.now(), focusDay)
        Timeline(services.expenses.listAll(ExpenseFilter(from = from.startIso())), from)
    }
    private val budgetLoader = Loader(viewModelScope) { services.budgets.current() }
    private val profileLoader = Loader(viewModelScope) { services.settings.profile() }
    private val categoryLoader = Loader(viewModelScope) { services.categories.list() }

    val timeline = timelineLoader.state
    val budget = budgetLoader.state
    val profile = profileLoader.state
    val categories = services.categories.cached

    init {
        refresh()
        viewModelScope.launch { services.changes.changes.collect { refresh() } }
        viewModelScope.launch {
            services.expenses.created.collect { expense ->
                val current = timeline.value.data ?: return@collect
                timelineLoader.set(current.copy(expenses = current.expenses.filterNot { it.id == expense.id } + expense))
            }
        }
    }

    fun refresh(): List<Job> = listOf(
        timelineLoader.refresh(),
        budgetLoader.refresh(),
        profileLoader.refresh(),
        categoryLoader.refresh(),
    )

    /** Ngày cũ hơn cửa sổ gần đây cần tải thêm; ngày gần đây dùng lại dữ liệu đang có. */
    fun focus(day: LocalDate?) {
        if (day == focusDay) return
        focusDay = day
        val covered = timeline.value.data?.from
        if (day != null && (covered == null || day < covered)) timelineLoader.refresh()
    }

    fun dismissChecklist() {
        viewModelScope.launch {
            runCatching { services.settings.update { put("checklistDismissed", true) } }
                .onSuccess { settings -> profile.value.data?.let { profileLoader.set(it.copy(settings = settings)) } }
        }
    }
}

/** Yêu cầu mở một ngày từ Lịch; [request] phân biệt hai lần mở cùng một ngày. */
data class DayFocus(val day: LocalDate, val request: Long)

@Composable
fun JournalScreen(
    flow: CaptureFlow,
    focus: DayFocus?,
    contentPadding: PaddingValues,
    onExpense: (String) -> Unit,
    onCapture: () -> Unit,
    onPace: (String) -> Unit,
    onChecklist: (ChecklistItem) -> Unit,
) {
    val model = billetViewModel { JournalViewModel(it) }
    val timeline by model.timeline.collectAsStateWithLifecycle()
    val budget by model.budget.collectAsStateWithLifecycle()
    val profile by model.profile.collectAsStateWithLifecycle()
    val categories by model.categories.collectAsStateWithLifecycle()
    RefreshOnResume { model.refresh() }
    LaunchedEffect(focus) { model.focus(focus?.day) }

    val today = LocalDate.now()
    val data = timeline.data
    val focusReady = focus != null && data != null && data.from <= focus.day
    val groups = remember(data, focus, focusReady) {
        withFocusedDay(groupByDay(data?.expenses.orEmpty(), ZoneId.systemDefault()), focus?.day?.takeIf { focusReady })
    }
    val byId = remember(categories) { categories.associateBy { it.id } }
    val list = rememberLazyListState()
    var highlighted by remember { mutableStateOf<LocalDate?>(null) }
    var handled by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(focus?.request, focusReady) {
        if (focus == null || !focusReady || handled == focus.request) return@LaunchedEffect
        val index = groups.indexOfFirst { it.date == focus.day }
        if (index < 0) return@LaunchedEffect
        handled = focus.request
        highlighted = focus.day
        list.animateScrollToItem(index + LEADING_ITEMS)
        delay(1_400)
        highlighted = null
    }
    LaunchedEffect(flow.savedExpenseId) { if (flow.savedExpenseId != null) list.scrollToItem(0) }

    RefreshBox(model::refresh, Modifier.fillMaxSize()) {
        BoxWithConstraints {
            val cardWidth = min(220.dp, maxWidth - 112.dp)
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding) {
                // Hai mục đầu luôn có mặt để chỉ số cuộn tới từng ngày không đổi.
                item("intro") {
                    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
                        ChecklistCard(
                            profile.data,
                            if (budget.data == null && budget.error == null) null else budget.data?.isSet == true,
                            onChecklist,
                            model::dismissChecklist,
                            Modifier.padding(top = 8.dp),
                        )
                        PaceStrip(budget.data, { onPace(budget.data?.today?.date ?: today.toString()) })
                    }
                }
                item("status") {
                    if (data != null) {
                        StaleBanner(timeline.error, { model.refresh() }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                when {
                    timeline.firstLoad -> item("skeleton") { JournalSkeleton(cardWidth) }
                    data == null -> item("error") { ErrorState(timeline.error.orEmpty(), { model.refresh() }) }
                    groups.isEmpty() -> item("empty") {
                        EmptyState(
                            Icons.Rounded.CameraAlt,
                            "Nhật ký đang chờ tấm ảnh đầu tiên",
                            "Chưa có khoản chi nào trong 14 ngày qua. Chụp một tấm, nhập số tiền là xong.",
                        ) { PrimaryButton("Chụp khoản chi", onCapture, Modifier.padding(top = 8.dp)) }
                    }
                    else -> items(groups, { it.date.toString() }) { group ->
                        DayShelf(group, today, byId, cardWidth, group.date == highlighted, flow, onExpense)
                    }
                }
            }
        }
    }
}

private const val LEADING_ITEMS = 2

private fun min(first: Dp, second: Dp) = if (first < second) first else second

@Composable
private fun DayShelf(
    group: DayGroup,
    today: LocalDate,
    categories: Map<String, Category>,
    cardWidth: Dp,
    highlighted: Boolean,
    flow: CaptureFlow,
    onExpense: (String) -> Unit,
) {
    val tint by animateColorAsState(
        if (highlighted) Billet.colors.accentSoft else Billet.colors.canvas,
        tween(if (highlighted) 220 else 700),
        label = "focus",
    )
    val row = rememberLazyListState()
    val newest = flow.savedExpenseId?.takeIf { id -> group.expenses.any { it.id == id } }
    LaunchedEffect(newest) {
        if (newest != null) row.scrollToItem(group.expenses.indexOfFirst { it.id == newest })
    }
    Column(Modifier.fillMaxWidth().background(tint).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics(mergeDescendants = true) { heading() },
            Arrangement.SpaceBetween,
            Alignment.Bottom,
        ) {
            Column {
                Text(group.date.relativeTitle(today), color = Billet.colors.text, style = Billet.type.titleLarge)
                Text(
                    if (group.expenses.isEmpty()) "Chưa có khoảnh khắc" else "${group.expenses.size} khoảnh khắc",
                    color = Billet.colors.textSecondary,
                    style = Billet.type.bodySmall,
                )
            }
            Money(group.totalMinor, style = Billet.type.headlineSmall, color = Billet.colors.text)
        }
        if (group.expenses.isEmpty()) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.WbSunny, null, tint = Billet.colors.textSecondary)
                Text("Ngày này chưa ghi khoản chi nào.", color = Billet.colors.textSecondary, style = Billet.type.bodyMedium)
            }
        }
        LazyRow(
            state = row,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            flingBehavior = rememberSnapFlingBehavior(row),
        ) {
            items(group.expenses, { it.id }) { expense ->
                val flying = flow.flight?.expenseId == expense.id
                MomentCard(
                    expense,
                    categories[expense.categoryId],
                    { onExpense(expense.id) },
                    Modifier
                        .width(cardWidth)
                        .animateItem()
                        .onGloballyPositioned { if (flying) flow.land(expense.id, it.boundsInRoot()) }
                        .alpha(if (flying) 0f else 1f),
                )
            }
        }
    }
}

@Composable
private fun JournalSkeleton(cardWidth: Dp) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(28.dp)) {
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Skeleton(Modifier.width(140.dp).padding(vertical = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(2) { Skeleton(Modifier.width(cardWidth).aspectRatio(3f / 4f), 24.dp) }
                }
            }
        }
    }
}
