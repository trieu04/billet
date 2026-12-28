package vn.devt.billet.feature.onboarding

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.Instant
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.model.Profile
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.LinkButton

/** "Bắt đầu với Billet" ở đầu Nhật ký; tiến độ đọc từ dữ liệu thật của tài khoản. */
@Composable
fun ChecklistCard(
    profile: Profile?,
    budgetSet: Boolean?,
    onOpen: (ChecklistItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (profile == null || budgetSet == null) return
    val prefs = LocalServices.current.prefs
    val flags = remember(profile.id) { OnboardingFlags(prefs, profile.id) }
    val celebratedBefore = remember(profile.id) { flags.celebrated }
    var closed by rememberSaveable(profile.id) { mutableStateOf(false) }
    var expanded by rememberSaveable(profile.id) { mutableStateOf(false) }
    val done = buildSet {
        if (profile.expenseCount > 0) add(ChecklistItem.FirstMoment)
        if (budgetSet) add(ChecklistItem.Budget)
        if (profile.settings.reminderEnabled) add(ChecklistItem.Reminder)
    }
    val view = checklistView(
        done,
        profile.settings.checklistDismissedAt != null,
        celebratedBefore,
        flags.inviteClosedAt,
        Instant.now(),
    )
    // Lời chúc mừng chỉ hiện một lần: ghi nhớ ngay khi nó lên màn hình.
    LaunchedEffect(view) { if (view == ChecklistView.Celebrate) flags.celebrated = true }
    if (closed) return
    when (view) {
        ChecklistView.Hidden -> Unit
        ChecklistView.BudgetInvite -> BudgetInvite(modifier, { onOpen(ChecklistItem.Budget) }) {
            closed = true
            flags.inviteClosedAt = Instant.now()
        }
        ChecklistView.Celebrate -> Celebration(modifier) { closed = true }
        ChecklistView.Collapsed, ChecklistView.Full -> Checklist(
            done,
            collapsible = view == ChecklistView.Collapsed,
            expanded = view == ChecklistView.Full || expanded,
            onExpand = { expanded = it },
            onOpen = onOpen,
            onDismiss = onDismiss,
            modifier = modifier,
        )
    }
}

@Composable
private fun BudgetInvite(modifier: Modifier, onOpen: () -> Unit, onClose: () -> Unit) {
    BilletCard(modifier.fillMaxWidth(), padding = PaddingValues(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 52.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.TrackChanges, null, tint = Billet.colors.accentText)
                Text("Đặt ngân sách để biết mỗi ngày nên chi bao nhiêu", style = Billet.type.titleSmall)
            }
            IconButton(onClose) { Icon(Icons.Rounded.Close, "Ẩn lời mời này trong 30 ngày") }
        }
    }
}

@Composable
private fun Celebration(modifier: Modifier, onClose: () -> Unit) {
    BilletCard(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = Billet.colors.successSoft,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, null, tint = Billet.colors.success)
            Text("Xong cả ba bước", Modifier.semantics { heading() }, style = Billet.type.titleMedium)
        }
        Text(
            "Billet đã sẵn sàng: chụp khi chi, xem nhịp mỗi ngày và nhận lời nhắc đúng giờ.",
            Modifier.padding(top = 6.dp),
            style = Billet.type.bodyMedium,
        )
        LinkButton("Đóng", onClose, Modifier.align(Alignment.End))
    }
}

@Composable
private fun Checklist(
    done: Set<ChecklistItem>,
    collapsible: Boolean,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onOpen: (ChecklistItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier,
) {
    val items = ChecklistItem.entries
    val share = done.size.toFloat() / items.size
    BilletCard(modifier.fillMaxWidth().animateContentSize(), padding = PaddingValues(0.dp)) {
        if (!expanded) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Mở danh sách các bước", role = Role.Button) { onExpand(true) }
                    .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                Arrangement.spacedBy(14.dp),
                Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    { share },
                    Modifier.size(32.dp).clearAndSetSemantics {},
                    Billet.colors.accent,
                    4.dp,
                    Billet.colors.line,
                    gapSize = 0.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text("Bắt đầu với Billet · ${done.size}/${items.size}", style = Billet.type.titleSmall)
                    Text(
                        "Còn: ${items.filter { it !in done }.joinToString(", ") { it.short }}",
                        color = Billet.colors.textSecondary,
                        style = Billet.type.bodySmall,
                    )
                }
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Billet.colors.textSecondary)
            }
            return@BilletCard
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text("Bắt đầu với Billet", Modifier.semantics { heading() }, style = Billet.type.titleMedium)
            Text("${done.size}/${items.size}", color = Billet.colors.textSecondary, style = Billet.type.labelLarge)
        }
        LinearProgressIndicator(
            { share },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .clearAndSetSemantics {},
            Billet.colors.accent,
            Billet.colors.line,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        items.forEach { item ->
            val checked = item in done
            Row(
                Modifier.fillMaxWidth().clickable(!checked, role = Role.Button) { onOpen(item) }
                    .semantics { stateDescription = if (checked) "Đã xong" else "Chưa làm" }
                    .heightIn(min = 52.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Icon(
                    if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    null,
                    tint = if (checked) Billet.colors.success else Billet.colors.textMuted,
                )
                Text(
                    item.label,
                    Modifier.weight(1f),
                    if (checked) Billet.colors.textSecondary else Billet.colors.text,
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                    style = Billet.type.bodyLarge,
                )
                if (!checked) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Billet.colors.textSecondary)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), Arrangement.End) {
            if (collapsible) LinkButton("Thu gọn", { onExpand(false) })
            LinkButton("Ẩn", onDismiss)
        }
    }
}
