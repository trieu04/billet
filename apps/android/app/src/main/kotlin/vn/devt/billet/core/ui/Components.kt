package vn.devt.billet.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 54.dp),
        enabled = enabled && !busy,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = if (busy) Billet.colors.accent else Billet.colors.sunken,
            disabledContentColor = if (busy) Billet.colors.onAccent else Billet.colors.textMuted,
        ),
    ) {
        AnimatedContent(busy, label = "busy") { spinning ->
            if (spinning) {
                CircularProgressIndicator(Modifier.size(22.dp), Billet.colors.onAccent, strokeWidth = 2.5.dp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(icon, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(text, style = Billet.type.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    danger: Boolean = false,
) {
    val tint = if (danger) Billet.colors.danger else Billet.colors.text
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.dp, Billet.colors.line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Billet.colors.surface, contentColor = tint),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Billet.type.labelLarge, textAlign = TextAlign.Center)
    }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick, modifier.heightIn(min = 48.dp), enabled) {
        Text(
            text,
            style = Billet.type.labelLarge,
            color = if (enabled) Billet.colors.accentText else Billet.colors.textMuted,
        )
    }
}

@Composable
fun BilletCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = Billet.colors.surface,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val body: @Composable () -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick == null) {
        Surface(modifier, MaterialTheme.shapes.large, color, content = body)
    } else {
        Surface(onClick, modifier, shape = MaterialTheme.shapes.large, color = color, content = body)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = Billet.type.titleMedium)
        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, Modifier.semantics { heading() }, style = Billet.type.titleLarge) },
        navigationIcon = {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quay lại") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Billet.colors.canvas,
            scrolledContainerColor = Billet.colors.canvas,
        ),
    )
}

@Composable
fun BilletTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supporting: String? = null,
    error: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions =
        androidx.compose.foundation.text.KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions =
        androidx.compose.foundation.text.KeyboardActions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation =
        androidx.compose.ui.text.input.VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = Billet.colors.textMuted) } },
        supportingText = supporting?.let { { Text(it) } },
        isError = error,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Billet.colors.surface,
            unfocusedContainerColor = Billet.colors.surface,
            errorContainerColor = Billet.colors.surface,
            disabledContainerColor = Billet.colors.sunken,
            unfocusedBorderColor = Billet.colors.line,
            focusedLabelColor = Billet.colors.accentText,
            cursorColor = Billet.colors.accentText,
        ),
    )
}

/** Lỗi ngay trong form; trình đọc màn hình tự đọc khi nó xuất hiện. */
@Composable
fun InlineError(message: String?, modifier: Modifier = Modifier) {
    if (message == null) return
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        MaterialTheme.shapes.small,
        Billet.colors.dangerSoft,
    ) {
        Text(message, Modifier.padding(12.dp), Billet.colors.danger, style = Billet.type.bodyMedium)
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        icon = Icons.Rounded.CloudOff,
        title = "Chưa tải được",
        message = message,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) { SecondaryButton("Thử lại", onRetry) }
}

/** Dải báo lỗi khi vẫn còn dữ liệu cũ để xem. */
@Composable
fun StaleBanner(message: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (message == null) return
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.medium, Billet.colors.warningSoft) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f).padding(vertical = 12.dp), Billet.colors.warning, style = Billet.type.bodySmall)
            LinkButton("Thử lại", onRetry)
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(Billet.colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(32.dp), Billet.colors.accentText) }
        Spacer(Modifier.height(4.dp))
        Text(title, style = Billet.type.titleLarge, textAlign = TextAlign.Center)
        Text(
            message,
            Modifier.widthIn(max = 320.dp),
            color = Billet.colors.textSecondary,
            style = Billet.type.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        action()
    }
}

@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Dp = 16.dp) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.55f,
        1f,
        infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(modifier.alpha(alpha).clip(RoundedCornerShape(radius)).background(Billet.colors.sunken))
}

@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Billet.colors.sunken)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val background by animateColorAsState(
                if (active) Billet.colors.surface else Color.Transparent,
                label = "segment",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(background)
                    .selectable(active, role = Role.Tab) { onSelect(value) }
                    .heightIn(min = 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = Billet.type.titleSmall,
                    color = if (active) Billet.colors.text else Billet.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun BilletChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dot: Color? = null,
) {
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = CircleShape,
        color = if (selected) Billet.colors.accentSoft else Billet.colors.surface,
        border = BorderStroke(1.dp, if (selected) Billet.colors.accent else Billet.colors.line),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), Billet.colors.accentText)
            Text(text, style = Billet.type.titleSmall, maxLines = 1)
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Billet.type.titleSmall)
            if (description != null) {
                Text(description, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
            }
        }
        Switch(checked, null, enabled = enabled)
    }
}

@Composable
fun NavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    value: String? = null,
    description: String? = null,
    danger: Boolean = false,
) {
    val tint = if (danger) Billet.colors.danger else Billet.colors.text
    Row(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(22.dp), if (danger) tint else Billet.colors.accentText)
        Column(Modifier.weight(1f)) {
            Text(title, color = tint, style = Billet.type.titleSmall)
            if (description != null) {
                Text(description, color = Billet.colors.textSecondary, style = Billet.type.bodySmall)
            }
        }
        if (value != null) {
            Text(value, color = Billet.colors.textSecondary, style = Billet.type.bodyMedium, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), Billet.colors.textMuted)
    }
}

/** Nhóm các hàng trong một thẻ, tự chèn đường kẻ giữa hai hàng. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, vararg rows: (@Composable () -> Unit)?) {
    BilletCard(modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        rows.filterNotNull().forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Billet.colors.line)
            row()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BilletSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    /** Tắt khi nội dung tự cuộn và cần ghim nút phía dưới. */
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Billet.colors.canvas,
    ) {
        Column(scroll.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            if (title != null) {
                Text(title, Modifier.semantics { heading() }.padding(bottom = 12.dp), style = Billet.type.titleLarge)
            }
            content()
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = "Huỷ",
    danger: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Billet.type.titleLarge) },
        text = { Text(message, color = Billet.colors.textSecondary, style = Billet.type.bodyMedium) },
        confirmButton = {
            TextButton(onConfirm) {
                Text(
                    confirm,
                    color = if (danger) Billet.colors.danger else Billet.colors.accentText,
                    style = Billet.type.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(onDismiss) { Text(dismiss, color = Billet.colors.text, style = Billet.type.labelLarge) }
        },
    )
}

/** Giới hạn bề rộng nội dung để tablet và màn gập không kéo giãn thẻ. */
fun Modifier.contentWidth(max: Dp = 640.dp): Modifier = widthIn(max = max).fillMaxWidth()
