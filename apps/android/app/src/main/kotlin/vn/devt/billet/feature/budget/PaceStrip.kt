package vn.devt.billet.feature.budget

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import vn.devt.billet.core.format.HIDDEN_MONEY
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.model.Budget
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.LocalMoneyVisibility

/** "Nhịp hôm nay": đã chi hôm nay so với mức mỗi ngày của kỳ đang chạy. */
@Composable
fun PaceStrip(budget: Budget?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val pace = todayPace(budget) ?: return
    val money = LocalMoneyVisibility.current
    val text = paceText(pace) { money.format(it, budget?.currency ?: "VND") }
    val (tint, background) = when (pace.tone) {
        PaceTone.Within -> Billet.colors.success to Billet.colors.surface
        PaceTone.Near -> Billet.colors.warning to Billet.colors.warningSoft
        else -> Billet.colors.danger to Billet.colors.dangerSoft
    }
    val progress by animateFloatAsState(pace.progress, label = "pace")
    val spoken = text.spoken.replace(HIDDEN_MONEY, HIDDEN_MONEY_LABEL)
    BilletCard(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick("Mở thống kê kỳ này") {
                onClick()
                true
            }
        },
        onClick,
        background,
        PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            CircularProgressIndicator(
                { progress },
                Modifier.size(38.dp),
                tint,
                5.dp,
                Billet.colors.line,
                StrokeCap.Round,
                0.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(text.title, color = Billet.colors.text, style = Billet.type.titleMedium)
                Text(
                    text.detail,
                    color = if (pace.tone == PaceTone.Within) Billet.colors.textSecondary else tint,
                    style = Billet.type.bodySmall,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Billet.colors.textSecondary)
        }
    }
}
