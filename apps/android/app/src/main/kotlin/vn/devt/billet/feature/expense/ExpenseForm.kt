package vn.devt.billet.feature.expense

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import vn.devt.billet.core.format.localDate
import vn.devt.billet.core.format.relativeTitle
import vn.devt.billet.core.format.timeText
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.feature.category.CategoryPicker

enum class FormField(val label: String) {
    Amount("Số tiền"),
    Caption("Tiêu đề"),
    Category("Danh mục"),
    Merchant("Cửa hàng"),
    Location("Địa điểm"),
    Time("Thời gian"),
}

/** Một gợi ý chạm để điền; [source] nói nó đến từ đâu, ví dụ "Từ hóa đơn". */
data class FieldSuggestion(val key: String, val text: String, val source: String?, val onPick: () -> Unit)

data class ExpenseFormUi(
    val amount: String,
    val caption: String,
    val merchant: String,
    val location: String,
    val categoryId: String?,
    val occurredAt: Instant,
    val categories: List<Category>,
    val saving: Boolean = false,
    val savingLabel: String = "Đang lưu…",
    val locating: Boolean = false,
    /** Bộ máy gợi ý còn đang đọc ảnh. */
    val reading: Boolean = false,
    val error: String? = null,
    /** Nhãn nguồn của những giá trị máy đã điền. */
    val sources: Map<FormField, String> = emptyMap(),
)

interface ExpenseFormActions {
    fun amount(value: String)
    fun caption(value: String)
    fun merchant(value: String)
    fun location(value: String)
    fun category(id: String)
    fun occurredAt(value: Instant)
    fun fillCurrentPlace()
    fun categoryCreated(category: Category)
    fun save()

    /** Gợi ý cho một trường, tốt nhất đứng trước. */
    fun suggestions(field: FormField): List<FieldSuggestion>
}

/**
 * Form nhập khoản chi dùng chung cho màn lưu mới và màn sửa. Ảnh tự thu nhỏ khi bàn phím mở để số
 * tiền, danh mục và nút Lưu luôn nằm trong tầm nhìn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseForm(
    ui: ExpenseFormUi,
    actions: ExpenseFormActions,
    initialFocus: FormField?,
    saveLabel: String,
    modifier: Modifier = Modifier,
    photo: @Composable BoxScope.() -> Unit,
) {
    val focus = LocalFocusManager.current
    val focusers = remember { FormField.entries.associateWith { FocusRequester() } }
    var active by remember { mutableStateOf<FormField?>(null) }
    var pickingTime by remember { mutableStateOf(initialFocus == FormField.Time) }
    val typing = WindowInsets.isImeVisible
    val photoHeight by animateDpAsState(if (typing) 112.dp else 300.dp, label = "photo")

    LaunchedEffect(Unit) {
        if (initialFocus != null && initialFocus != FormField.Time && initialFocus != FormField.Category) {
            focusers.getValue(initialFocus).requestFocus()
        }
    }
    fun Modifier.field(field: FormField) = focusRequester(focusers.getValue(field)).onFocusChanged {
        if (it.isFocused) active = field else if (active == field) active = null
    }

    Column(modifier.imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .height(photoHeight)
                    .aspectRatio(PHOTO_RATIO, matchHeightConstraintsFirst = true)
                    .clip(MaterialTheme.shapes.large)
                    .background(Billet.colors.sunken),
                content = photo,
            )
            AmountField(ui.amount, actions::amount, Modifier.field(FormField.Amount), !ui.saving) {
                focusers.getValue(FormField.Caption).requestFocus()
            }
            SourceLine(ui, FormField.Amount, actions, active)
            PlainField(
                value = ui.caption,
                onChange = { actions.caption(it.take(500)) },
                placeholder = ui.merchant.trim().ifEmpty { "Thêm tiêu đề" },
                label = "Tiêu đề",
                modifier = Modifier.padding(horizontal = 32.dp).fillMaxWidth().field(FormField.Caption),
                enabled = !ui.saving,
                centered = true,
                onDone = { focus.clearFocus() },
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryPicker(
                    ui.categories,
                    ui.categoryId,
                    actions::category,
                    enabled = !ui.saving,
                    onCreated = actions::categoryCreated,
                )
                Box(Modifier.align(Alignment.CenterHorizontally)) {
                    SourceLine(ui, FormField.Category, actions, active)
                }
            }
            BilletCard(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), padding = PaddingValues(0.dp)) {
                DetailRow(Icons.Rounded.Storefront, { focusers.getValue(FormField.Merchant).requestFocus() }) {
                    PlainField(
                        ui.merchant,
                        { actions.merchant(it.take(160)) },
                        "Thêm cửa hàng",
                        "Cửa hàng",
                        Modifier.fillMaxWidth().field(FormField.Merchant),
                        !ui.saving,
                        onDone = { focus.clearFocus() },
                    )
                    SourceLine(ui, FormField.Merchant, actions, active)
                }
                HorizontalDivider(Modifier.padding(start = 52.dp), color = Billet.colors.line)
                DetailRow(
                    Icons.Rounded.Place,
                    { focusers.getValue(FormField.Location).requestFocus() },
                    trailing = {
                        IconButton(actions::fillCurrentPlace, enabled = !ui.saving && !ui.locating) {
                            if (ui.locating) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.MyLocation, "Dùng vị trí hiện tại", tint = Billet.colors.accentText)
                            }
                        }
                    },
                ) {
                    PlainField(
                        ui.location,
                        { actions.location(it.take(240)) },
                        "Thêm địa điểm",
                        "Địa điểm",
                        Modifier.fillMaxWidth().field(FormField.Location),
                        !ui.saving,
                        onDone = { focus.clearFocus() },
                    )
                }
                HorizontalDivider(Modifier.padding(start = 52.dp), color = Billet.colors.line)
                DetailRow(Icons.Rounded.Schedule, {
                    focus.clearFocus()
                    pickingTime = true
                }, enabled = !ui.saving) {
                    val zone = ZoneId.systemDefault()
                    val today = Instant.now().localDate(zone)
                    Text(
                        "${ui.occurredAt.localDate(zone).relativeTitle(today)} · ${ui.occurredAt.timeText(zone)}",
                        style = Billet.type.bodyLarge,
                    )
                    SourceLine(ui, FormField.Time, actions, active)
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(Billet.colors.canvas).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val field = active
            if (typing && field != null) SuggestionBar(field, actions.suggestions(field), ui.reading)
            if (ui.error != null) InlineError(ui.error, Modifier.padding(horizontal = 20.dp))
            PrimaryButton(
                if (ui.saving) ui.savingLabel else saveLabel,
                {
                    focus.clearFocus()
                    actions.save()
                },
                Modifier
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 12.dp)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .semantics { if (ui.saving) contentDescription = ui.savingLabel },
                busy = ui.saving,
            )
        }
    }
    if (pickingTime) {
        DateTimeSheet(
            initial = ui.occurredAt,
            shortcuts = actions.suggestions(FormField.Time),
            onDismiss = { pickingTime = false },
            onPick = {
                actions.occurredAt(it)
                pickingTime = false
            },
        )
    }
}

const val PHOTO_RATIO = 3f / 4f

private val GroupedDigits = VisualTransformation { text ->
    val digits = text.text
    val grouped = groupDigits(digits)
    // Con trỏ dịch theo số dấu chấm đứng trước nó.
    fun dotsWithin(count: Int) = if (count > 0) (count - 1) / 3 else 0
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int) =
            offset + dotsWithin(digits.length) - dotsWithin(digits.length - offset)

        override fun transformedToOriginal(offset: Int): Int = grouped.take(offset).count(Char::isDigit)
    }
    TransformedText(AnnotatedString(grouped), mapping)
}

@Composable
private fun AmountField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onNext: () -> Unit,
) {
    // Giữ con trỏ ở cuối khi giá trị đổi từ bên ngoài (gợi ý được áp dụng).
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    val size = when {
        value.length > 12 -> 28.sp
        value.length > 9 -> 36.sp
        else -> 46.sp
    }
    val style = Billet.type.displayLarge.copy(
        fontSize = size,
        color = Billet.colors.text,
        // Ô trống thì con trỏ đứng sau số 0 mờ thay vì đè lên nó.
        textAlign = if (value.isEmpty()) TextAlign.End else TextAlign.Center,
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = field,
            onValueChange = {
                val digits = amountDigits(it.text).trimStart('0')
                field = if (digits == it.text) it else TextFieldValue(digits, TextRange(digits.length))
                if (digits != value) onChange(digits)
            },
            modifier = modifier
                .weight(1f, fill = false)
                .width(androidx.compose.foundation.layout.IntrinsicSize.Min)
                .semantics { contentDescription = "Số tiền" },
            enabled = enabled,
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(Billet.colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            visualTransformation = GroupedDigits,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (value.isEmpty()) Text("0", color = Billet.colors.textMuted, style = style, softWrap = false)
                    inner()
                }
            },
        )
        Text("₫", Modifier.padding(start = 4.dp), Billet.colors.textSecondary, style = Billet.type.headlineLarge)
    }
}

@Composable
private fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    label: String,
    modifier: Modifier,
    enabled: Boolean,
    centered: Boolean = false,
    onDone: () -> Unit,
) {
    val style = Billet.type.bodyLarge.copy(
        color = Billet.colors.text,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.heightIn(min = 32.dp).semantics { contentDescription = label },
        enabled = enabled,
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(Billet.colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Box(contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, color = Billet.colors.textMuted, style = style, maxLines = 1)
                }
                inner()
            }
        },
    )
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), Billet.colors.accentText)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { content() }
        trailing()
    }
}

/** Dưới mỗi trường: nguồn của giá trị máy đã điền, hoặc gợi ý tốt nhất để chạm. */
@Composable
private fun SourceLine(ui: ExpenseFormUi, field: FormField, actions: ExpenseFormActions, active: FormField?) {
    val source = ui.sources[field]
    val suggestion = if (field == active) null else actions.suggestions(field).firstOrNull { it.source != null }
    when {
        suggestion != null && field != FormField.Time -> SuggestionChip(suggestion, field, !ui.saving)
        source != null -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(14.dp), Billet.colors.accentText)
            Text(source, color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
        }
        field == FormField.Amount && ui.reading -> Row(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Text("Đang đọc ảnh…", color = Billet.colors.textSecondary, style = Billet.type.labelMedium)
        }
    }
}

@Composable
private fun SuggestionChip(suggestion: FieldSuggestion, field: FormField, enabled: Boolean) {
    Surface(
        onClick = suggestion.onPick,
        modifier = Modifier.semantics {
            contentDescription = "Dùng ${field.label.lowercase()} gợi ý ${suggestion.text}" +
                suggestion.source?.let { ", $it" }.orEmpty()
        },
        enabled = enabled,
        shape = CircleShape,
        color = Billet.colors.accentSoft,
        border = BorderStroke(1.dp, Billet.colors.accent),
    ) {
        Row(
            Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp), Billet.colors.accentText)
            Text(suggestion.text, style = Billet.type.titleSmall, maxLines = 1)
            if (suggestion.source != null) {
                Text(suggestion.source, color = Billet.colors.textSecondary, style = Billet.type.labelSmall, maxLines = 1)
            }
        }
    }
}

/** Thanh gợi ý nằm ngay trên bàn phím cho trường đang gõ. */
@Composable
private fun SuggestionBar(field: FormField, suggestions: List<FieldSuggestion>, reading: Boolean) {
    AnimatedVisibility(suggestions.isNotEmpty() || reading) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            suggestions.forEach { SuggestionChip(it, field, true) }
            if (reading) CircularProgressIndicator(Modifier.padding(12.dp).size(18.dp), strokeWidth = 2.dp)
        }
    }
}
