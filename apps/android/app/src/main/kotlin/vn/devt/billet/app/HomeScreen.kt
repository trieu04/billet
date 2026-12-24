package vn.devt.billet.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.feature.calendar.CalendarScreen
import vn.devt.billet.feature.expense.CaptureFlow
import vn.devt.billet.feature.journal.DayFocus
import vn.devt.billet.feature.journal.JournalScreen
import vn.devt.billet.feature.onboarding.ChecklistItem
import vn.devt.billet.feature.settings.SettingsSection
import vn.devt.billet.feature.statistics.LinkedPeriod
import vn.devt.billet.feature.statistics.Period
import vn.devt.billet.feature.statistics.PeriodRequest
import vn.devt.billet.feature.statistics.StatisticsScreen
import vn.devt.billet.feature.statistics.linkedPeriod

enum class HomeTab(val label: String, val icon: ImageVector) {
    Calendar("Bảng", Icons.Rounded.CalendarMonth),
    Journal("Nhật ký", Icons.Rounded.AutoStories),
    Statistics("Thống kê", Icons.Rounded.BarChart),
}

/** Tab đang mở và yêu cầu mở kèm theo (một ngày trong Nhật ký, một kỳ trong Thống kê). */
@Stable
class HomeState(initial: HomeTab = HomeTab.Journal) {
    var tab by mutableStateOf(initial)
        private set
    var focus by mutableStateOf<DayFocus?>(null)
        private set
    var period by mutableStateOf<PeriodRequest?>(null)
        private set

    /** Rời Nhật ký thì bỏ ngày đang mở, lần sau quay lại sẽ thấy dòng thời gian gần đây. */
    fun select(next: HomeTab) {
        if (next != HomeTab.Journal) focus = null
        tab = next
    }

    fun openDay(day: LocalDate) {
        focus = DayFocus(day, System.nanoTime())
        tab = HomeTab.Journal
    }

    fun openStatistics(link: LinkedPeriod?) {
        if (link != null) period = PeriodRequest(link, System.nanoTime())
        select(HomeTab.Statistics)
    }
}

class HomeActions(
    val capture: () -> Unit,
    val search: () -> Unit,
    val profile: () -> Unit,
    val expense: (String) -> Unit,
    val settings: (SettingsSection) -> Unit,
)

private val BarHeight = 104.dp

@Composable
fun HomeScreen(state: HomeState, flow: CaptureFlow, initial: String?, actions: HomeActions) {
    val snackbar = remember { SnackbarHostState() }
    val saved = flow.savedExpenseId
    LaunchedEffect(saved) {
        if (saved != null) {
            state.select(HomeTab.Journal)
            try {
                snackbar.showSnackbar("Đã lưu vào dòng thời gian")
            } finally {
                // Rời Home giữa chừng cũng coi như đã báo, để lúc quay lại không bị kéo về Nhật ký.
                flow.savedExpenseId = null
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Billet.colors.canvas)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            HomeHeader(state.tab, initial, actions)
            val holder = rememberSaveableStateHolder()
            AnimatedContent(
                state.tab,
                Modifier.weight(1f),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (slideInHorizontally { it / 5 * direction } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 5 * direction } + fadeOut())
                },
                label = "tab",
            ) { tab ->
                val padding = PaddingValues(top = 4.dp, bottom = BarHeight + navigationInset())
                holder.SaveableStateProvider(tab.name) {
                    when (tab) {
                        HomeTab.Calendar -> CalendarScreen(padding, state::openDay)
                        HomeTab.Journal -> JournalScreen(
                            flow,
                            state.focus,
                            padding,
                            actions.expense,
                            actions.capture,
                            onPace = { state.openStatistics(linkedPeriod(Period.Month.key, it)) },
                            onChecklist = {
                                when (it) {
                                    ChecklistItem.FirstMoment -> actions.capture()
                                    ChecklistItem.Budget -> actions.settings(SettingsSection.Budget)
                                    ChecklistItem.Reminder -> actions.settings(SettingsSection.Reminder)
                                }
                            },
                        )
                        HomeTab.Statistics -> StatisticsScreen(state.period, padding, actions.capture) {
                            actions.settings(SettingsSection.Budget)
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            SnackbarHost(snackbar)
            HomeBar(state.tab, state::select, actions.capture)
        }
    }
}

@Composable
private fun navigationInset() = with(LocalDensity.current) {
    WindowInsets.navigationBars.getBottom(this).toDp()
}

@Composable
private fun HomeHeader(tab: HomeTab, initial: String?, actions: HomeActions) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(tab.label, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "title") {
            Text(it, Modifier.semantics { heading() }, Billet.colors.text, style = Billet.type.headlineLarge)
        }
        if (tab == HomeTab.Statistics) {
            val money = LocalMoneyVisibility.current
            IconButton({ money.update(!money.hidden) }) {
                Icon(
                    if (money.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    if (money.hidden) "Hiện số tiền" else "Ẩn số tiền",
                    tint = Billet.colors.text,
                )
            }
        } else {
            IconButton(actions.search) { Icon(Icons.Rounded.Search, "Tìm kiếm", tint = Billet.colors.text) }
        }
        IconButton(actions.profile, Modifier.semantics { contentDescription = "Tài khoản" }) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Billet.colors.accentSoft), Alignment.Center) {
                if (initial != null) {
                    Text(initial, color = Billet.colors.accentText, style = Billet.type.titleMedium)
                } else {
                    Icon(Icons.Rounded.Person, null, Modifier.size(20.dp), Billet.colors.accentText)
                }
            }
        }
    }
}

/** Thanh nổi trong tầm ngón cái: ba tab và nút chụp luôn hiện. */
@Composable
private fun HomeBar(current: HomeTab, onSelect: (HomeTab) -> Unit, onCapture: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Billet.colors.canvas)))
            .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        Alignment.Center,
    ) {
        Row(Modifier.widthIn(max = 480.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Surface(Modifier.weight(1f), CircleShape, Billet.colors.surface, shadowElevation = 6.dp) {
                Row(Modifier.padding(5.dp).selectableGroup()) {
                    HomeTab.entries.forEach { tab ->
                        val selected = tab == current
                        val tint by animateColorAsState(
                            if (selected) Billet.colors.accentText else Billet.colors.textSecondary,
                            label = "tint",
                        )
                        val background by animateColorAsState(
                            if (selected) Billet.colors.accentSoft else Billet.colors.surface,
                            label = "background",
                        )
                        Column(
                            Modifier.weight(1f).clip(CircleShape).background(background)
                                .selectable(selected, role = Role.Tab) { onSelect(tab) }
                                .heightIn(min = 54.dp).padding(vertical = 6.dp),
                            Arrangement.Center,
                            Alignment.CenterHorizontally,
                        ) {
                            Icon(tab.icon, null, Modifier.size(22.dp), tint)
                            Text(tab.label, color = tint, style = Billet.type.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
            FloatingActionButton(
                onCapture,
                Modifier.size(64.dp),
                CircleShape,
                Billet.colors.accent,
                Billet.colors.onAccent,
                FloatingActionButtonDefaults.elevation(6.dp),
            ) { Icon(Icons.Rounded.CameraAlt, "Thêm chi tiêu", Modifier.size(28.dp)) }
        }
    }
}
