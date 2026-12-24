package vn.devt.billet.feature.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.api.BilletJson
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.data.APP_CURRENCY
import vn.devt.billet.core.data.MerchantPlace
import vn.devt.billet.core.billetViewModel
import vn.devt.billet.core.format.dayMonth
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.format.localDate
import vn.devt.billet.core.format.parseLocalDate
import vn.devt.billet.core.format.relativeTitle
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.CurrencyTotal
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.model.groupByDay
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.BilletChip
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.EmptyState
import vn.devt.billet.core.ui.ErrorState
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.RefreshOnResume
import vn.devt.billet.core.ui.SectionTitle
import vn.devt.billet.core.ui.SegmentedControl
import vn.devt.billet.core.ui.Skeleton
import vn.devt.billet.core.ui.StaleBanner
import vn.devt.billet.core.ui.categoryColor
import vn.devt.billet.core.ui.contentWidth
import vn.devt.billet.feature.expense.ExpenseRow

private const val DEBOUNCE_MS = 300L
private const val PAGE_SIZE = 30
private const val MAX_PAGE_SIZE = 100
private const val FILTERS = "filters"

data class SearchResults(
    val filters: SearchFilters,
    val items: List<Expense> = emptyList(),
    val cursor: String? = null,
    val totals: List<CurrencyTotal> = emptyList(),
    val error: String? = null,
)

class SearchViewModel(private val services: AppServices, private val saved: SavedStateHandle) : ViewModel() {
    var filters by mutableStateOf(
        saved.get<String>(FILTERS)?.let { runCatching { BilletJson.decodeFromString<SearchFilters>(it) }.getOrNull() }
            ?: SearchFilters(),
    )
        private set
    var results by mutableStateOf<SearchResults?>(null)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set

    /** Bộ lọc của danh sách đang cuộn; chỉ khi nó đổi mới cuộn về đầu. */
    var scrolledFilters: SearchFilters? = null
    val categories = services.categories.cached
    private var job: Job? = null

    init {
        run(0)
        viewModelScope.launch { runCatching { services.categories.list() } }
        viewModelScope.launch { services.changes.changes.collect { run(0) } }
    }

    fun text(value: String) = apply(filters.copy(text = value.take(100)), DEBOUNCE_MS)

    fun apply(next: SearchFilters, wait: Long = 0) {
        if (next == filters) return
        filters = next
        saved[FILTERS] = BilletJson.encodeToString(next)
        run(wait)
    }

    fun refresh() = run(0)

    private fun run(wait: Long) {
        job?.cancel()
        loadingMore = false
        refreshing = true
        val asked = filters
        val shown = results?.takeIf { it.filters == asked }
        job = viewModelScope.launch {
            delay(wait)
            results = try {
                fetch(asked, shown?.items?.size ?: 0)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                (shown ?: SearchResults(asked)).copy(error = error.userMessage("Không thể tìm kiếm"))
            }
            refreshing = false
        }
    }

    /** Lấy ít nhất [size] mục, để tải lại không rút ngắn danh sách người dùng đã cuộn qua. */
    private suspend fun fetch(asked: SearchFilters, size: Int): SearchResults {
        val filter = asked.toExpenseFilter(LocalDate.now(), ZoneId.systemDefault())
        val first = services.expenses.list(filter, size.coerceIn(PAGE_SIZE, MAX_PAGE_SIZE))
        val items = first.data.associateByTo(LinkedHashMap()) { it.id }
        var cursor = first.nextCursor
        while (cursor != null && items.size < size) {
            val page = services.expenses.list(filter, MAX_PAGE_SIZE, cursor)
            page.data.forEach { items[it.id] = it }
            cursor = page.nextCursor?.takeIf { it != cursor }
        }
        return SearchResults(asked, items.values.toList(), cursor, first.totals)
    }

    fun loadMore() {
        val current = results ?: return
        val cursor = current.cursor ?: return
        if (loadingMore || refreshing || current.filters != filters) return
        loadingMore = true
        job = viewModelScope.launch {
            try {
                val filter = current.filters.toExpenseFilter(LocalDate.now(), ZoneId.systemDefault())
                val page = services.expenses.list(filter, PAGE_SIZE, cursor)
                val known = current.items.mapTo(HashSet()) { it.id }
                results = current.copy(
                    items = current.items + page.data.filterNot { it.id in known },
                    cursor = page.nextCursor?.takeIf { it != cursor },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Giữ nguyên danh sách; cuộn tiếp sẽ thử lại.
            } finally {
                loadingMore = false
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(state: SavedStateHandle, onBack: () -> Unit, onExpense: (String) -> Unit) {
    val model = billetViewModel { SearchViewModel(it, state) }
    val categories by model.categories.collectAsStateWithLifecycle()
    val byId = remember(categories) { categories.associateBy { it.id } }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var choosingDates by rememberSaveable { mutableStateOf(false) }
    RefreshOnResume(model::refresh)

    val filters = model.filters
    val results = model.results
    val today = LocalDate.now()
    val groups = remember(results, today) { groupByDay(results?.items.orEmpty(), ZoneId.systemDefault()) }
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 6 } }
    LaunchedEffect(nearEnd, results, model.refreshing) { if (nearEnd) model.loadMore() }
    LaunchedEffect(results?.filters) {
        val shown = results?.filters ?: return@LaunchedEffect
        if (model.scrolledFilters != shown) list.scrollToItem(0)
        model.scrolledFilters = shown
    }

    Column(Modifier.fillMaxSize().background(Billet.colors.canvas).statusBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        SearchBar(filters.text, filters.isEmpty, model::text, onBack)
        FilterChips(filters, { filtering = true }, { choosingDates = true }, model::apply)
        when {
            results == null -> SearchSkeleton()
            results.error != null && results.items.isEmpty() -> ErrorState(results.error, model::refresh)
            results.items.isEmpty() -> EmptyState(
                Icons.Rounded.SearchOff,
                if (filters.isEmpty) "Chưa có khoản chi nào" else "Không có khoản nào khớp",
                if (filters.isEmpty) "Khoản chi bạn lưu sẽ hiện ở đây." else "Thử bớt bộ lọc hoặc tìm từ khác.",
            ) { if (!filters.isEmpty) PrimaryButton("Xoá bộ lọc", { model.apply(SearchFilters()) }) }
            else -> LazyColumn(Modifier.contentWidth().weight(1f), list, PaddingValues(bottom = 32.dp)) {
                item("totals") {
                    StaleBanner(results.error, model::refresh, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    Totals(results.totals)
                }
                groups.forEach { group ->
                    stickyHeader(group.date.toString()) {
                        Row(
                            Modifier.fillMaxWidth().background(Billet.colors.canvas).padding(horizontal = 20.dp, vertical = 8.dp)
                                .semantics(mergeDescendants = true) { heading() },
                            Arrangement.SpaceBetween,
                        ) {
                            Text(group.date.relativeTitle(today), color = Billet.colors.text, style = Billet.type.titleSmall)
                            Money(group.totalMinor, style = Billet.type.titleSmall, color = Billet.colors.textSecondary)
                        }
                    }
                    items(group.expenses, { it.id }) { expense ->
                        ExpenseRow(expense, byId[expense.categoryId], { onExpense(expense.id) }, Modifier.animateItem())
                    }
                }
                if (model.loadingMore) {
                    item("more") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                    }
                }
            }
        }
    }
    if (filtering) {
        FilterSheet(filters, categories, { filtering = false }) {
            filtering = false
            model.apply(it)
        }
    }
    if (choosingDates) {
        DateRangeDialog(filters, { choosingDates = false }) { from, to ->
            choosingDates = false
            model.apply(filters.copy(period = SearchPeriod.Custom, from = from.toString(), to = to.toString()))
        }
    }
}

@Composable
private fun SearchBar(text: String, focusOnOpen: Boolean, onText: (String) -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!opened && focusOnOpen) runCatching { focus.requestFocus() }
        opened = true
    }
    Row(Modifier.contentWidth().padding(end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quay lại") }
        Row(
            Modifier.weight(1f).clip(CircleShape).background(Billet.colors.surface).heightIn(min = 50.dp).padding(start = 16.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = Billet.colors.textSecondary)
            BasicTextField(
                text,
                onText,
                Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Tìm khoản chi" },
                textStyle = Billet.type.bodyLarge.copy(color = Billet.colors.text),
                singleLine = true,
                cursorBrush = SolidColor(Billet.colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text("Ghi chú, tên chỗ, địa điểm", color = Billet.colors.textMuted, style = Billet.type.bodyLarge, maxLines = 1)
                        }
                        field()
                    }
                },
            )
            if (text.isNotEmpty()) {
                IconButton({ onText("") }) { Icon(Icons.Rounded.Cancel, "Xoá nội dung tìm", tint = Billet.colors.textSecondary) }
            }
        }
    }
}

@Composable
private fun FilterChips(filters: SearchFilters, onFilter: () -> Unit, onDates: () -> Unit, onApply: (SearchFilters) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        val count = filters.sheetCount
        BilletChip(if (count > 0) "Lọc · $count" else "Lọc", count > 0, onFilter, icon = Icons.Rounded.Tune)
        SearchPeriod.entries.forEach { period ->
            val selected = filters.period == period
            val from = parseLocalDate(filters.from)
            val to = parseLocalDate(filters.to)
            val label = if (period == SearchPeriod.Custom && selected && from != null && to != null) {
                "${from.dayMonth()} – ${to.dayMonth()}"
            } else {
                period.label
            }
            BilletChip(label, selected, {
                when {
                    period == SearchPeriod.Custom -> onDates()
                    else -> onApply(filters.copy(period = period.takeIf { !selected }, from = null, to = null))
                }
            })
        }
        if (filters.period == SearchPeriod.Custom) {
            LinkButton("Bỏ ngày", { onApply(filters.copy(period = null, from = null, to = null)) })
        }
    }
}

@Composable
private fun Totals(totals: List<CurrencyTotal>) {
    val count = totals.sumOf { it.count }
    if (count == 0) return
    val money = LocalMoneyVisibility.current
    Text(
        "$count khoản · ${totals.joinToString(" · ") { money.format(it.totalMinor, it.currency) }}",
        Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Billet.colors.textSecondary,
        style = Billet.type.bodyMedium,
    )
}

@Composable
private fun SearchSkeleton() {
    Column(Modifier.contentWidth().padding(20.dp), Arrangement.spacedBy(16.dp)) {
        repeat(6) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Skeleton(Modifier.size(52.dp), 12.dp)
                Skeleton(Modifier.weight(1f).height(36.dp), 8.dp)
            }
        }
    }
}

private fun LocalDate.pickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.pickerDate() = Instant.ofEpochMilli(this).localDate(ZoneOffset.UTC)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(filters: SearchFilters, onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val today = remember { LocalDate.now() }
    val picker = rememberDateRangePickerState(
        parseLocalDate(filters.from)?.pickerMillis(),
        parseLocalDate(filters.to)?.pickerMillis(),
        yearRange = 2000..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.pickerDate() <= today
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    val from = picker.selectedStartDateMillis?.pickerDate()
    // Chọn một ngày thôi cũng là một khoảng hợp lệ.
    val to = picker.selectedEndDateMillis?.pickerDate() ?: from
    DatePickerDialog(
        onDismiss,
        { LinkButton("Áp dụng", { if (from != null && to != null) onPick(from, to) }, enabled = from != null) },
        dismissButton = { LinkButton("Huỷ", onDismiss) },
    ) {
        DateRangePicker(
            picker,
            Modifier.weight(1f),
            title = { Text("Chọn khoảng ngày", Modifier.padding(start = 24.dp, top = 20.dp), style = Billet.type.titleMedium) },
            showModeToggle = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    initial: SearchFilters,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onApply: (SearchFilters) -> Unit,
) {
    val services = LocalServices.current
    val hidden = LocalMoneyVisibility.current.hidden
    var draft by remember { mutableStateOf(initial) }

    /** Kèm bộ lọc mà nó trả lời, để số đếm cũ không gắn lên nút của bộ lọc mới. */
    var count by remember { mutableStateOf<Pair<SearchFilters, List<CurrencyTotal>?>?>(null) }
    var placeQuery by remember { mutableStateOf("") }
    var places by remember { mutableStateOf<List<MerchantPlace>>(emptyList()) }
    LaunchedEffect(draft) {
        delay(DEBOUNCE_MS)
        val totals = try {
            services.expenses.list(draft.toExpenseFilter(LocalDate.now(), ZoneId.systemDefault()), 0).totals
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        count = draft to totals
    }
    LaunchedEffect(placeQuery) {
        if (placeQuery.isNotEmpty()) delay(DEBOUNCE_MS)
        places = try {
            val currency = services.settings.settings.value?.defaultCurrency ?: APP_CURRENCY
            services.expenses.places(placeQuery, currency)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
    }
    val current = count?.takeIf { it.first == draft }
    // Đếm lỗi thì vẫn cho áp dụng bộ lọc.
    val button = if (current != null && current.second == null) {
        ResultButton("Xem kết quả", true)
    } else {
        resultButton(current?.second, hidden)
    }
    BilletSheet(onDismiss, scrollable = false) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Lọc", Modifier.semantics { heading() }, style = Billet.type.titleLarge)
            LinkButton("Đặt lại", {
                draft = SearchFilters(draft.text, draft.period, draft.from, draft.to)
            }, enabled = draft.sheetCount > 0)
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("Danh mục")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { category ->
                    val selected = category.id in draft.categoryIds
                    BilletChip(category.name, selected, {
                        draft = draft.copy(
                            categoryIds = if (selected) draft.categoryIds - category.id else draft.categoryIds + category.id,
                        )
                    }, dot = categoryColor(category.color))
                }
            }
            SectionTitle("Số tiền")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmountInput("Từ", draft.minAmount, Modifier.weight(1f)) { draft = draft.copy(minAmount = it) }
                AmountInput("Đến", draft.maxAmount, Modifier.weight(1f)) { draft = draft.copy(maxAmount = it) }
            }
            val min = draft.minAmount
            val max = draft.maxAmount
            if (min != null && max != null && min > max) {
                Text("Số “Từ” đang lớn hơn số “Đến”.", color = Billet.colors.warning, style = Billet.type.bodySmall)
            }
            SectionTitle("Ảnh")
            SegmentedControl(
                listOf(null to "Tất cả", true to "Có ảnh", false to "Không ảnh"),
                draft.hasMedia,
                { draft = draft.copy(hasMedia = it) },
            )
            SectionTitle("Chỗ")
            BilletTextField(placeQuery, { placeQuery = it }, "Tìm chỗ", Modifier.fillMaxWidth())
            Places(draft, places, placeQuery.isNotBlank()) { key, name -> draft = draft.copy(merchantKey = key, merchantName = name) }
        }
        PrimaryButton(
            button.label,
            { onApply(draft) },
            Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            enabled = button.enabled,
        )
    }
}

@Composable
private fun AmountInput(label: String, value: Long?, modifier: Modifier, onChange: (Long?) -> Unit) {
    BilletTextField(
        value?.toString().orEmpty(),
        { text -> onChange(text.filter(Char::isDigit).take(15).toLongOrNull()?.takeIf { it > 0 }) },
        label,
        modifier,
        placeholder = "0",
        supporting = value?.let { formatMoney(it) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun Places(draft: SearchFilters, places: List<MerchantPlace>, searching: Boolean, onSelect: (String?, String?) -> Unit) {
    val chosen = draft.merchantKey
    val missing = chosen?.takeIf { key -> places.none { it.merchantKey == key } }
    if (places.isEmpty() && missing == null) {
        Text(
            if (searching) "Không có chỗ nào khớp" else "Chưa có chỗ nào. Ghi tên chỗ khi lưu để lọc theo chỗ.",
            color = Billet.colors.textSecondary,
            style = Billet.type.bodyMedium,
        )
        return
    }
    BilletCard(Modifier.fillMaxWidth(), color = Billet.colors.sunken, padding = PaddingValues(0.dp)) {
        if (missing != null) PlaceRow(draft.merchantName ?: missing, null, true) { onSelect(null, null) }
        places.forEach { place ->
            val selected = place.merchantKey == chosen
            PlaceRow(place.merchant, "${place.count} khoản", selected) {
                if (selected) onSelect(null, null) else onSelect(place.merchantKey, place.merchant)
            }
        }
    }
}

@Composable
private fun PlaceRow(name: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Place, null, Modifier.size(20.dp), Billet.colors.accentText)
        Text(name, Modifier.weight(1f), Billet.colors.text, style = Billet.type.bodyLarge, maxLines = 1)
        if (detail != null) Text(detail, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
        if (selected) Icon(Icons.Rounded.Check, null, tint = Billet.colors.accentText)
    }
}
