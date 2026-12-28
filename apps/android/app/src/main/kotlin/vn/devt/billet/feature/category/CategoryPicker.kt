package vn.devt.billet.feature.category

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.CategoryIcons
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.LightColors
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.categoryColor

private const val MAX_NAME_LENGTH = 80

private val ColorNames = linkedMapOf(
    "#F4B89C" to "đào",
    "#F2CB70" to "vàng",
    "#9CCFB8" to "bạc hà",
    "#8DC8E8" to "xanh trời",
    "#B9AFE3" to "oải hương",
    "#E99AA6" to "hồng",
    "#B5C67A" to "xanh ô liu",
    "#B9A38D" to "nâu cát",
)

private val IconNames = mapOf(
    "coffee" to "cà phê",
    "shopping-bag" to "túi mua sắm",
    "navigation" to "di chuyển",
    "home" to "nhà",
    "file-text" to "hoá đơn",
    "heart" to "trái tim",
    "book-open" to "sách",
    "play-circle" to "giải trí",
    "gift" to "quà",
    "smartphone" to "điện thoại",
    "map-pin" to "địa điểm",
    "star" to "ngôi sao",
    "tool" to "sửa chữa",
    "grid" to "khác",
)

/** Dải danh mục cuộn ngang; danh mục đang chọn luôn được cuộn vào tầm nhìn. */
@Composable
fun CategoryPicker(
    categories: List<Category>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCreated: ((Category) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
) {
    var creating by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(selectedId, categories.size) {
        val index = categories.indexOfFirst { it.id == selectedId }
        if (index >= 0 && list.layoutInfo.visibleItemsInfo.none { it.index == index && it.offset >= 0 }) {
            list.animateScrollToItem(index)
        }
    }
    LazyRow(modifier, list, contentPadding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(categories, key = { it.id }) { category ->
            CategoryChip(category, category.id == selectedId, enabled) { onSelect(category.id) }
        }
        if (onCreated != null) {
            item(key = "add") {
                Surface(
                    onClick = { creating = true },
                    modifier = Modifier.semantics { contentDescription = "Thêm danh mục" },
                    enabled = enabled,
                    shape = CircleShape,
                    color = Billet.colors.canvas,
                    border = BorderStroke(1.dp, Billet.colors.line),
                ) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                        Arrangement.spacedBy(6.dp),
                        Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp), Billet.colors.accentText)
                        Text("Thêm", color = Billet.colors.accentText, style = Billet.type.titleSmall)
                    }
                }
            }
        }
    }
    if (creating) {
        CategoryFormSheet(null, { creating = false }) {
            creating = false
            onCreated?.invoke(it)
        }
    }
}

@Composable
private fun CategoryChip(category: Category, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (selected) Billet.colors.accentSoft else Billet.colors.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Billet.colors.accent else Billet.colors.line),
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(start = 6.dp, end = 16.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            CategoryBadge(category.icon, category.color, size = 36.dp)
            Text(category.name, style = Billet.type.titleSmall, maxLines = 1)
        }
    }
}

/** Tạo danh mục mới khi [category] là `null`, ngược lại là sửa. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryFormSheet(
    category: Category?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSaved: (Category) -> Unit,
) {
    val repository = LocalServices.current.categories
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(category?.name.orEmpty()) }
    var color by remember { mutableStateOf(category?.color ?: ColorNames.keys.first()) }
    var icon by remember { mutableStateOf(category?.icon ?: CategoryIcons.keys.first()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val save = {
        if (name.isNotBlank() && !saving) {
            saving = true
            error = null
            scope.launch {
                try {
                    onSaved(repository.save(category?.id, name.trim(), color, icon))
                } catch (reason: CancellationException) {
                    throw reason
                } catch (reason: Exception) {
                    error = reason.userMessage("Không thể lưu danh mục")
                } finally {
                    saving = false
                }
            }
        }
    }

    BilletSheet(onDismiss, if (category == null) "Danh mục mới" else "Sửa danh mục") {
        Column(
            Modifier.imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                CategoryBadge(icon, color, size = 56.dp)
                BilletTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_LENGTH) },
                    label = "Tên danh mục",
                    modifier = Modifier.weight(1f),
                    placeholder = "Ví dụ: Cà phê",
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
            }
            Text("Màu", style = Billet.type.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Danh mục cũ có thể dùng màu ngoài bảng; giữ nó trong danh sách để không bị đổi ngầm.
                (listOfNotNull(category?.color).filter { it !in ColorNames } + ColorNames.keys).forEach { value ->
                    Swatch(value == color, "Màu ${ColorNames[value] ?: "hiện tại"}", { color = value }) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(categoryColor(value)), Alignment.Center) {
                            if (value == color) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), LightColors.text)
                        }
                    }
                }
            }
            Text("Biểu tượng", style = Billet.type.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryIcons.forEach { (value, vector) ->
                    Swatch(value == icon, "Biểu tượng ${IconNames[value] ?: value}", { icon = value }) {
                        Icon(vector, null, Modifier.size(22.dp), Billet.colors.text)
                    }
                }
            }
            InlineError(error)
            PrimaryButton("Lưu danh mục", save, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), busy = saving)
            if (onDelete != null) {
                Text(
                    "Xoá danh mục",
                    Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable(enabled = !saving, role = Role.Button, onClick = onDelete)
                        .padding(14.dp),
                    color = Billet.colors.danger,
                    style = Billet.type.labelLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Swatch(selected: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(2.dp, if (selected) Billet.colors.accent else Billet.colors.line, CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}
