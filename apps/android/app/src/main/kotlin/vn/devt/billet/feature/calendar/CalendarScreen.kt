package vn.devt.billet.feature.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.format.longName
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.format.shortName
import vn.devt.billet.core.format.title
import vn.devt.billet.core.model.BudgetCycle
import vn.devt.billet.core.model.CalendarMonth
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.MoneyFont
import vn.devt.billet.core.ui.PrivateImage
import vn.devt.billet.core.ui.RefreshOnResume
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.core.ui.contentWidth

private val BoardWidth = 460.dp
private val SummaryHeight = 92.dp

class CalendarViewModel(private val services: AppServices) : ViewModel() {
    private val months = Loader(viewModelScope) {
        services.expenses.calendar(YearMonth.now().toString(), ZoneId.systemDefault().id).months
    }
    private val budget = Loader(viewModelScope) { services.budgets.current() }
    val state = months.state
    val budgetState = budget.state

    init {
        refresh()
        viewModelScope.launch { services.changes.changes.collect { refresh() } }
    }

    fun refresh(): List<Job> = listOf(months.refresh(), budget.refresh())
}

@Composable
fun CalendarScreen(contentPadding: PaddingValues, onOpenDay: (LocalDate) -> Unit) {
    val model = billetViewModel { CalendarViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    val budget by model.budgetState.collectAsStateWithLifecycle()
    RefreshOnResume { model.refresh() }

    val today = LocalDate.now()
    val months = state.data
    val boards = remember(months, today) {
        months.orEmpty().map { it to buildMonth(YearMonth.parse(it.month), it, today) }
    }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = remember(boards, chosen) {
        val date = parseLocalDate(chosen)
        boards.asSequence().flatMap { it.second }.flatten().filterNotNull().find { it.date == date }
            ?: defaultSelection(boards.lastOrNull()?.second.orEmpty().flatten().filterNotNull(), today)
    }
    // Lưới theo tháng dương lịch; kỳ bắt đầu ngày khác 1 thì tô nhạt để thấy biên kỳ.
    val cycle = budget.data?.cycle?.takeIf { it.startDay != 1 }

    Column(Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.contentWidth(BoardWidth).padding(horizontal = 16.dp).padding(bottom = 6.dp).clearAndSetSemantics {}) {
            DayOfWeek.entries.forEach {
                Text(
                    it.shortName(),
                    Modifier.weight(1f),
                    Billet.colors.textSecondary,
                    style = Billet.type.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val bottom = contentPadding.calculateBottomPadding()
        when {
            state.firstLoad -> CalendarSkeleton()
            months == null -> ErrorState(state.error.orEmpty(), { model.refresh() })
            else -> Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                LazyColumn(
                    Modifier.contentWidth(BoardWidth).fillMaxSize(),
                    rememberLazyListState(),
                    PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom + SummaryHeight),
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.Top),
                ) {
                    items(boards.asReversed(), { it.first.month }) { (month, weeks) ->
                        MonthBoard(month, weeks, cycle, selected?.date) { cell ->
                            when (pressAction(cell, selected?.date)) {
                                PressAction.Open -> onOpenDay(cell.date)
                                PressAction.Select -> chosen = cell.date.toString()
                                PressAction.None -> Unit
                            }
                        }
                    }
                    if (state.error != null) item("stale") { StaleBanner(state.error, { model.refresh() }) }
                }
                if (selected != null) {
                    DaySummary(
                        selected,
                        today,
                        Modifier.contentWidth(BoardWidth).padding(horizontal = 16.dp).padding(bottom = bottom),
                    ) { onOpenDay(selected.date) }
                }
            }
        }
    }
}

@Composable
private fun MonthBoard(
    month: CalendarMonth,
    weeks: List<List<DayCell?>>,
    cycle: BudgetCycle?,
    selected: LocalDate?,
    onPress: (DayCell) -> Unit,
) {
    val start = parseLocalDate(cycle?.startDate)
    val end = parseLocalDate(cycle?.endDate)
    fun inCycle(date: LocalDate) = start != null && end != null && date in start..end
    val showsCycle = weeks.any { week -> week.any { it != null && inCycle(it.date) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp).semantics(mergeDescendants = true) { heading() },
            Arrangement.SpaceBetween,
            Alignment.Bottom,
        ) {
            Column {
                Text(YearMonth.parse(month.month).title(), color = Billet.colors.text, style = Billet.type.titleLarge)
                if (showsCycle && start != null && end != null) {
                    Text(
                        "Kỳ ngân sách ${start.dayOfMonth}/${start.monthValue} – ${end.dayOfMonth}/${end.monthValue}",
                        color = Billet.colors.accentText,
                        style = Billet.type.labelSmall,
                    )
                }
            }
            Money(month.totalMinor, currency = month.currency, color = Billet.colors.textSecondary)
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                week.forEach { cell ->
                    if (cell == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        Day(cell, inCycle(cell.date), cell.date == selected, Modifier.weight(1f)) { onPress(cell) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(cell: DayCell, inCycle: Boolean, selected: Boolean, modifier: Modifier, onPress: () -> Unit) {
    val isToday = cell.date == LocalDate.now()
    val shape = RoundedCornerShape(14.dp)
    val border by animateColorAsState(if (selected) Billet.colors.accent else Color.Transparent, label = "selected")
    val label = buildString {
        if (isToday) append("Hôm nay, ")
        append("Ngày ${cell.date.dayOfMonth} tháng ${cell.date.monthValue}, ")
        append(if (cell.future) "chưa tới" else if (cell.count > 0) "${cell.count} khoản" else "chưa có khoản chi")
    }
    val photo = cell.mediaIds.firstOrNull()
    Box(
        modifier
            .aspectRatio(0.82f)
            .alpha(if (cell.future) 0.4f else 1f)
            .clip(shape)
            .background(if (inCycle) Billet.colors.accentSoft else Billet.colors.surface)
            .border(2.dp, border, shape)
            .clickable(!cell.future, role = Role.Button, onClick = onPress)
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = selected
                role = Role.Button
                if (cell.future) {
                    disabled()
                } else {
                    onClick(if (selected) "Mở dòng thời gian của ngày này" else "Chọn ngày này") {
                        onPress()
                        true
                    }
                }
            },
    ) {
        Column(
            Modifier.fillMaxSize().padding(4.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(if (isToday) Billet.colors.accent else Color.Transparent),
                Alignment.Center,
            ) {
                Text(
                    cell.date.dayOfMonth.toString(),
                    color = when {
                        isToday -> Billet.colors.onAccent
                        cell.count > 0 -> Billet.colors.text
                        else -> Billet.colors.textSecondary
                    },
                    style = Billet.type.labelSmall,
                )
            }
            Box(Modifier.weight(1f).padding(vertical = 2.dp), Alignment.Center) {
                if (photo != null) PhotoStack(cell.mediaIds)
            }
            HeatDots(cell.heat)
        }
    }
}

/** Càng nhiều khoản, càng nhiều chấm và chấm cuối càng đậm. */
@Composable
private fun HeatDots(heat: Int) {
    Row(Modifier.height(5.dp), Arrangement.spacedBy(2.dp)) {
        repeat(heat) { index ->
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(lerp(Billet.colors.accent.copy(alpha = 0.55f), Billet.colors.accentText, index / 4f)),
            )
        }
    }
}

@Composable
private fun PhotoStack(ids: List<String>, modifier: Modifier = Modifier) {
    Box(modifier.aspectRatio(0.9f), Alignment.Center) {
        ids.take(2).reversed().forEachIndexed { index, id ->
            val back = ids.size > 1 && index == 0
            PrivateImage(
                id,
                null,
                Modifier.fillMaxSize().rotate(if (back) 9f else 0f).clip(RoundedCornerShape(7.dp)),
            )
        }
    }
}

fun selectedDateText(date: LocalDate, today: LocalDate): String =
    if (date == today) "Hôm nay" else "${date.dayOfWeek.longName()}, ${date.dayOfMonth}/${date.monthValue}"

@Composable
private fun DaySummary(cell: DayCell, today: LocalDate, modifier: Modifier, onOpen: () -> Unit) {
    val hidden = LocalMoneyVisibility.current.hidden
    val title = selectedDateText(cell.date, today)
    val count = if (cell.count > 0) "${cell.count} khoản" else "Chưa có khoản chi"
    val amount = if (hidden) HIDDEN_MONEY_LABEL else LocalMoneyVisibility.current.format(cell.totalMinor)
    Surface(
        onOpen,
        modifier.clearAndSetSemantics {
            contentDescription = "$title, $count, tổng $amount"
            role = Role.Button
            onClick("Mở dòng thời gian tại ngày này") {
                onOpen()
                true
            }
        },
        shape = MaterialTheme.shapes.large,
        color = Billet.colors.surface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp), Alignment.Center) {
                if (cell.mediaIds.isEmpty()) {
                    Icon(Icons.Rounded.CalendarToday, null, tint = Billet.colors.textSecondary)
                } else {
                    PhotoStack(cell.mediaIds)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Billet.colors.text, style = Billet.type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$count · Xem ngày này", color = Billet.colors.accentText, style = Billet.type.bodySmall, maxLines = 1)
            }
            Money(cell.totalMinor, style = Billet.type.titleLarge.copy(fontFamily = MoneyFont), color = Billet.colors.text)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Billet.colors.textSecondary)
        }
    }
}

@Composable
private fun CalendarSkeleton(gap: Dp = 4.dp) {
    Column(Modifier.contentWidth(BoardWidth).padding(16.dp), Arrangement.spacedBy(gap)) {
        Skeleton(Modifier.size(130.dp, 24.dp))
        Spacer(Modifier.height(8.dp))
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(7) { Skeleton(Modifier.weight(1f).aspectRatio(0.82f), 14.dp) }
            }
        }
    }
}
