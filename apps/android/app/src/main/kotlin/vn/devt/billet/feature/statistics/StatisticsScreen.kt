package vn.devt.billet.feature.statistics

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.HIDDEN_MONEY
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.format.startIso
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.model.BudgetCategoryLimit
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.ReportCategory
import vn.devt.billet.core.model.SpendingReport
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.EmptyState
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.Loader
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.MoneyFont
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RefreshBox
import vn.devt.billet.core.ui.RefreshOnResume
import vn.devt.billet.core.ui.SecondaryButton
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.SegmentedControl
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.core.ui.categoryColor
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.feature.budget.BudgetTone
import vn.devt.billet.feature.budget.LimitTone
import vn.devt.billet.feature.budget.budgetMonthLabel
import vn.devt.billet.feature.budget.budgetPace
import vn.devt.billet.feature.budget.budgetStatus
import vn.devt.billet.feature.budget.categoryLimitStatus

/** Báo cáo kèm đúng cửa sổ đã hỏi, để số cũ không nằm dưới tiêu đề của kỳ mới. */
data class StatisticsData(val window: ReportWindow, val report: SpendingReport, val budget: Budget?)

class StatisticsViewModel(private val services: AppServices) : ViewModel() {
    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set
    private var cycleStartDay by mutableIntStateOf(services.settings.settings.value?.budgetCycleStartDay ?: 1)
    var period by mutableStateOf(Period.Week)
        private set
    private var offset by mutableIntStateOf(0)

    /** Ngày mà liên kết yêu cầu; vị trí kỳ suy ra từ nó cho tới khi người dùng tự chuyển kỳ. */
    private var anchor by mutableStateOf<LocalDate?>(null)
    var selectedKey by mutableStateOf<String?>(null)

    val window: ReportWindow
        get() = reportWindow(
            period,
            anchor?.let { offsetForDate(period, it, today, cycleStartDay) } ?: offset,
            today,
            cycleStartDay,
        )

    private val loader = Loader(viewModelScope) { load() }
    val state = loader.state
    val categories = services.categories.cached

    init {
        refresh()
        viewModelScope.launch { services.changes.changes.collect { refresh() } }
    }

    private suspend fun load(): StatisticsData {
        val requested = window
        val result = fetch(requested)
        // Ngày bắt đầu kỳ vừa đổi thì biên tháng cũng đổi theo, nên hỏi lại một lần với biên mới.
        val startDay = result.budget?.cycle?.startDay ?: return result
        if (startDay == cycleStartDay) return result
        cycleStartDay = startDay
        return if (window == requested) result else fetch(window)
    }

    private suspend fun fetch(requested: ReportWindow): StatisticsData = coroutineScope {
        val zone = ZoneId.systemDefault()
        val budget = async {
            if (requested.period == Period.Year) return@async null
            try {
                services.budgets.get(requested.cycleKey)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
        val report = services.expenses.report(
            requested.start.startIso(zone),
            requested.to.startIso(zone),
            requested.compareFrom.startIso(zone),
            requested.compareTo.startIso(zone),
            zone.id,
            requested.granularity,
        )
        StatisticsData(requested, report, budget.await())
    }

    fun refresh(): List<Job> {
        today = LocalDate.now()
        val categories = viewModelScope.launch { runCatching { services.categories.list() } }
        return listOf(loader.refresh(), categories)
    }

    fun choose(next: Period) {
        if (next == period) return
        period = next
        show(0, null)
    }

    fun move(step: Int) = show((window.offset + step).coerceAtMost(0), null)

    fun reset() = show(0, null)

    fun open(link: LinkedPeriod) {
        period = link.period
        show(0, link.date)
    }

    private fun show(offset: Int, anchor: LocalDate?) {
        this.offset = offset
        this.anchor = anchor
        selectedKey = null
        loader.refresh()
    }
}

/** Yêu cầu mở một kỳ từ dải nhịp hoặc thông báo. */
data class PeriodRequest(val link: LinkedPeriod, val request: Long)

@Composable
fun StatisticsScreen(
    request: PeriodRequest?,
    contentPadding: PaddingValues,
    onCapture: () -> Unit,
    onSetBudget: () -> Unit,
) {
    val model = billetViewModel { StatisticsViewModel(it) }
    val state by model.state.collectAsStateWithLifecycle()
    val categories by model.categories.collectAsStateWithLifecycle()
    var handled by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(request) {
        if (request != null && request.request != handled) {
            handled = request.request
            model.open(request.link)
        }
    }
    RefreshOnResume { model.refresh() }

    val window = model.window
    val data = state.data
    val stale = data != null && data.window != window
    val scroll = rememberScrollState()
    LaunchedEffect(window.period) { scroll.scrollTo(0) }

    RefreshBox(model::refresh, Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(contentPadding).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.contentWidth(), Arrangement.spacedBy(16.dp)) {
                SegmentedControl(Period.entries.map { it to it.label }, model.period, model::choose)
                PeriodStepper(window, model.today, { model.move(-1) }, { model.move(1) }, model::reset)
                when {
                    // Đổi kỳ mà tải lỗi thì không để số cũ nằm dưới tiêu đề mới.
                    data == null || (stale && state.error != null) ->
                        if (state.error != null) {
                            ErrorState(state.error.orEmpty(), { model.refresh() })
                        } else {
                            StatisticsSkeleton()
                        }
                    else -> {
                        StaleBanner(state.error, { model.refresh() })
                        val dim by animateFloatAsState(if (stale) 0.45f else 1f, label = "stale")
                        Column(Modifier.alpha(dim), Arrangement.spacedBy(16.dp)) {
                            Report(data, model.today, categories, model.selectedKey, { model.selectedKey = it }, onCapture, onSetBudget)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodStepper(window: ReportWindow, today: LocalDate, onBack: () -> Unit, onForward: () -> Unit, onReset: () -> Unit) {
    val heading = periodTitle(window, today)
    val unit = window.period.label
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "$unit trước") }
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(heading.title, color = Billet.colors.text, style = Billet.type.titleLarge, textAlign = TextAlign.Center)
            Text(heading.caption, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
        }
        IconButton(onForward, enabled = !window.isCurrent) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "$unit sau")
        }
    }
    if (!window.isCurrent) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { LinkButton("Về ${unit.lowercase()} hiện tại", onReset) }
    }
}

@Composable
private fun spoken(text: String) = text.replace(HIDDEN_MONEY, HIDDEN_MONEY_LABEL)

@Composable
private fun Report(
    data: StatisticsData,
    today: LocalDate,
    categories: List<Category>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onCapture: () -> Unit,
    onSetBudget: () -> Unit,
) {
    val (window, report, budget) = data
    val money = LocalMoneyVisibility.current
    val buckets = chartBuckets(window, report.series, today)
    val reached = buckets.filter { !it.isFuture }
    val selected = selectedKey?.takeIf { key -> reached.any { it.key == key } } ?: defaultBucketKey(reached)
    val comparison = comparisonSummary(report, ZoneId.systemDefault())
    // Chỉ hiện ngân sách của đúng kỳ đang xem, để số đã chi khớp với tổng của báo cáo.
    val cycleBudget = budget?.takeIf {
        window.period == Period.Month && parseLocalDate(it.cycle?.startDate) == window.start
    }

    val label = spoken(
        "Tổng chi ${money.format(report.totalMinor, report.currency)}, ${report.count} khoản. " +
            "${comparison.text} ${comparison.detail}.",
    )
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        Text("Tổng chi", color = Billet.colors.textSecondary, style = Billet.type.labelLarge)
        Money(report.totalMinor, currency = report.currency, style = Billet.type.displayMedium, color = Billet.colors.text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val (background, tint) = when (comparison.tone) {
                ComparisonTone.Up -> Billet.colors.warningSoft to Billet.colors.warning
                ComparisonTone.Down -> Billet.colors.successSoft to Billet.colors.success
                else -> Billet.colors.sunken to Billet.colors.textSecondary
            }
            Text(
                comparison.text,
                Modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
                tint,
                style = Billet.type.labelMedium,
            )
            Text(comparison.detail, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
        }
    }
    if (report.count == 0) {
        BilletCard(Modifier.fillMaxWidth()) {
            EmptyState(
                Icons.Rounded.BarChart,
                "Chưa có khoản chi trong kỳ này",
                if (window.isCurrent) {
                    "Ghi lại khoảnh khắc chi tiêu đầu tiên, Billet sẽ tự vẽ biểu đồ cho bạn."
                } else {
                    "Thử chọn một kỳ khác để xem lại chi tiêu."
                },
            ) { if (window.isCurrent) PrimaryButton("Ghi khoản chi", onCapture, icon = Icons.Rounded.CameraAlt) }
        }
    } else {
        SpendingChart(
            buckets,
            selected,
            onSelect,
            report.currency,
            averageMinor(report.totalMinor, reached.size).takeIf { reached.size > 1 },
            weekDailyLimit(window, budget),
            window,
        )
    }
    if (cycleBudget != null) BudgetCard(cycleBudget, onSetBudget)
    if (report.count > 0) {
        if (report.categories.isNotEmpty()) {
            CategoryBreakdown(report, categories.associateBy { it.id }, cycleBudget?.categories.orEmpty())
        }
        Highlights(highlights(report, window, buckets) { money.format(it, report.currency) })
    }
}

@Composable
private fun BudgetCard(budget: Budget, onSetBudget: () -> Unit) {
    val limit = budget.limitMinor
    val month = budgetMonthLabel(budget.month)
    if (!budget.isSet || limit == null) {
        if (budget.today == null) return
        BilletCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Icons.Rounded.TrackChanges, null, tint = Billet.colors.accentText)
                Column(Modifier.weight(1f)) {
                    Text("Chưa đặt ngân sách", style = Billet.type.titleMedium)
                    Text(
                        "Đặt hạn mức để theo dõi nhịp chi tiêu trong tháng.",
                        color = Billet.colors.textSecondary,
                        style = Billet.type.bodySmall,
                    )
                }
                SecondaryButton("Đặt", onSetBudget)
            }
        }
        return
    }
    val money = LocalMoneyVisibility.current
    fun format(value: Long) = money.format(value, budget.currency)
    val pace = budgetPace(budget)
    val status = budgetStatus(budget.spentMinor, limit, pace.elapsedShare)
    val remaining = budget.remainingMinor ?: (limit - budget.spentMinor)
    val message = when {
        remaining < 0 -> "Vượt hạn mức ${format(-remaining)}"
        pace.elapsedShare != null && pace.daysLeft > 0 -> "Còn ${format(remaining)} · ${pace.daysLeft} ngày nữa"
        else -> "Còn dư ${format(remaining)}"
    }
    val todayLine = budget.today?.allowanceMinor?.takeIf { it > 0 }?.let { "Hôm nay nên chi tối đa ${format(it)}" }
    val paceLine = "Đang chi nhanh hơn nhịp của tháng.".takeIf { status.tone == BudgetTone.Ahead }
    val tint = when (status.tone) {
        BudgetTone.On -> Billet.colors.success
        BudgetTone.Ahead -> Billet.colors.warning
        BudgetTone.Over -> Billet.colors.danger
    }
    val label = spoken(
        listOfNotNull(
            "Ngân sách $month: đã chi ${format(budget.spentMinor)} trên ${format(limit)}",
            message,
            todayLine,
            paceLine,
        ).joinToString(". "),
    )
    BilletCard(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("Ngân sách $month", style = Billet.type.titleMedium)
            Text("${(status.ratio * 100).roundToInt()}%", color = tint, style = Billet.type.titleMedium)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Money(budget.spentMinor, Modifier.alignByBaseline(), budget.currency, color = Billet.colors.text)
            Text(
                " / ${format(limit)}",
                Modifier.alignByBaseline(),
                Billet.colors.textSecondary,
                style = Billet.type.bodyMedium,
            )
        }
        BoxWithConstraints(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(18.dp), Alignment.CenterStart) {
            Track(status.ratio.toFloat(), tint, Modifier.height(12.dp))
            // Vạch mốc: phần kỳ đã trôi qua, để so với phần tiền đã dùng.
            pace.elapsedShare?.let {
                Box(
                    Modifier.offset(x = (maxWidth - 3.dp) * it.toFloat().coerceIn(0f, 1f)).width(3.dp).fillMaxHeight()
                        .clip(CircleShape).background(Billet.colors.text),
                )
            }
        }
        Text(
            message,
            color = if (status.tone == BudgetTone.Over) Billet.colors.danger else Billet.colors.text,
            style = Billet.type.titleSmall,
        )
        listOfNotNull(todayLine, paceLine).forEach {
            Text(it, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
        }
    }
}

@Composable
private fun Track(share: Float, color: Color, modifier: Modifier = Modifier) {
    val width by animateFloatAsState(share.coerceIn(0.02f, 1f), label = "track")
    Box(modifier.fillMaxWidth().clip(CircleShape).background(Billet.colors.sunken)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(width).clip(CircleShape).background(color))
    }
}

private const val COLLAPSED_ROWS = 5

@Composable
private fun CategoryBreakdown(report: SpendingReport, catalog: Map<String, Category>, limits: List<BudgetCategoryLimit>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rows = report.categories
    val limitById = limits.associateBy { it.categoryId }
    val top = rows.maxOf { it.totalMinor }.coerceAtLeast(1)
    BilletCard(Modifier.fillMaxWidth().animateContentSize()) {
        SectionTitle("Theo danh mục") {
            Text("${rows.size} danh mục", color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
        }
        Row(
            Modifier.padding(vertical = 12.dp).fillMaxWidth().height(14.dp).clip(CircleShape),
            Arrangement.spacedBy(2.dp),
        ) {
            rows.forEach { row ->
                Box(
                    Modifier.weight((row.sharePercent ?: 0.0).toFloat().coerceAtLeast(1f)).fillMaxHeight()
                        .background(categoryColor(catalog[row.categoryId]?.color)),
                )
            }
        }
        (if (expanded) rows else rows.take(COLLAPSED_ROWS)).forEach { row ->
            CategoryRow(row, report.currency, catalog[row.categoryId], limitById[row.categoryId], row.totalMinor.toFloat() / top)
        }
        if (rows.size > COLLAPSED_ROWS) {
            LinkButton(
                if (expanded) "Thu gọn" else "Xem tất cả ${rows.size} danh mục",
                { expanded = !expanded },
                Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun CategoryRow(row: ReportCategory, currency: String, meta: Category?, limit: BudgetCategoryLimit?, share: Float) {
    val money = LocalMoneyVisibility.current
    val percent = (row.sharePercent ?: 0.0).roundToInt()
    val status = limit?.let { value -> categoryLimitStatus(value) { money.format(it, currency) } }
    val limitText = limit?.let { money.format(it.limitMinor, currency) }
    val label = spoken(
        "${row.name}: ${money.format(row.totalMinor, currency)}, $percent%, ${row.count} khoản" +
            if (status != null) ". Hạn mức $limitText, ${status.text.lowercase()}" else "",
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).clearAndSetSemantics { contentDescription = label },
        Arrangement.spacedBy(12.dp),
    ) {
        CategoryBadge(meta?.icon, meta?.color)
        Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Text(row.name, Modifier.weight(1f), style = Billet.type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Money(row.totalMinor, currency = currency, style = Billet.type.titleSmall.copy(fontFamily = MoneyFont))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Track(share, categoryColor(meta?.color), Modifier.weight(1f).height(8.dp))
                Text("$percent% · ${row.count} khoản", color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
            }
            if (status != null) {
                val tint = when (status.tone) {
                    LimitTone.Within -> Billet.colors.success
                    LimitTone.Near -> Billet.colors.warning
                    LimitTone.Over -> Billet.colors.danger
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Track(status.progress, tint, Modifier.weight(1f).height(4.dp))
                    Text("${status.text} / $limitText", color = tint, style = Billet.type.labelSmall)
                }
            }
        }
    }
}

data class Highlight(val icon: ImageVector, val label: String, val value: String, val detail: String)

fun highlights(
    report: SpendingReport,
    window: ReportWindow,
    buckets: List<ChartBucket>,
    money: (Long) -> String,
): List<Highlight> {
    val reached = buckets.filter { !it.isFuture }
    val perItem = Highlight(
        Icons.Rounded.Functions,
        "Trung bình mỗi khoản",
        money(averageMinor(report.totalMinor, report.count)),
        "${report.count} khoản",
    )
    val busiest = report.insights.find { it.type == "highest_spend_day" }?.let {
        Highlight(
            Icons.Rounded.EmojiEvents,
            "Ngày chi nhiều nhất",
            money(it.amountMinor),
            parseLocalDate(it.date.take(10))?.weekdayAndDay().orEmpty(),
        )
    }
    if (window.period == Period.Year) {
        return listOfNotNull(
            Highlight(
                Icons.Rounded.CalendarToday,
                "Trung bình mỗi tháng",
                money(averageMinor(report.totalMinor, reached.size)),
                "${reached.size} tháng",
            ),
            peakBucket(reached)?.let {
                Highlight(Icons.AutoMirrored.Rounded.TrendingUp, "Tháng chi nhiều nhất", money(it.amountMinor), it.label)
            },
            busiest,
            perItem,
        )
    }
    val elapsed = window.elapsedDays
    val active = reached.count { it.count > 0 }
    return listOfNotNull(
        Highlight(
            Icons.Rounded.CalendarToday,
            "Trung bình mỗi ngày",
            money(averageMinor(report.totalMinor, elapsed)),
            "$elapsed ngày",
        ),
        busiest,
        perItem,
        Highlight(
            Icons.Rounded.CheckCircle,
            "Ngày có ghi chép",
            "$active/$elapsed ngày",
            "${(active * 100f / elapsed).roundToInt()}% số ngày",
        ),
    )
}

@Composable
private fun Highlights(items: List<Highlight>) {
    SectionTitle("Điểm nhấn")
    val tints = listOf(Billet.colors.accentSoft, Billet.colors.warningSoft, Billet.colors.successSoft, Billet.colors.surface)
    items.chunked(2).forEachIndexed { rowIndex, pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            pair.forEachIndexed { index, item ->
                val label = spoken("${item.label}: ${item.value}, ${item.detail}")
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(tints[(rowIndex * 2 + index) % tints.size])
                        .padding(14.dp).clearAndSetSemantics { contentDescription = label },
                    Arrangement.spacedBy(4.dp),
                ) {
                    Icon(item.icon, null, Modifier.size(20.dp), Billet.colors.text)
                    Text(item.label, color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
                    Text(item.value, color = Billet.colors.text, style = Billet.type.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.detail, color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatisticsSkeleton() {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Skeleton(Modifier.size(80.dp, 16.dp))
        Skeleton(Modifier.size(210.dp, 44.dp))
        Skeleton(Modifier.fillMaxWidth().height(260.dp), 24.dp)
        Skeleton(Modifier.fillMaxWidth().height(180.dp), 24.dp)
    }
}
