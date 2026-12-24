package vn.devt.billet.feature.expense

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.format.parseInstant
import vn.devt.billet.core.format.timeText
import vn.devt.billet.core.model.Category
import vn.devt.billet.core.model.Expense
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.CategoryBadge
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money
import vn.devt.billet.core.ui.MoneyFont

val Expense.title get() = caption ?: merchant ?: "Khoản chi"

@Composable
private fun spoken(expense: Expense, category: Category?): String {
    val amount = if (LocalMoneyVisibility.current.hidden) HIDDEN_MONEY_LABEL else formatMoney(expense.amountMinor, expense.currency)
    val time = parseInstant(expense.occurredAt)?.timeText(ZoneId.systemDefault())
    return listOfNotNull(expense.title, amount, category?.name, time).joinToString(", ")
}

private fun Modifier.expenseSemantics(label: String, open: () -> Unit) = clearAndSetSemantics {
    contentDescription = label
    role = Role.Button
    onClick("Mở chi tiết") {
        open()
        true
    }
}

/** Thẻ ảnh của một khoản chi: số tiền và tiêu đề nằm ngay trên ảnh. */
@Composable
fun MomentCard(expense: Expense, category: Category?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(PHOTO_RATIO)
            .clip(MaterialTheme.shapes.large)
            .background(Billet.colors.sunken)
            .clickable(onClick = onClick)
            .expenseSemantics(spoken(expense, category), onClick),
    ) {
        ExpensePhoto(expense.mediaAssetId, category, null, Modifier.fillMaxSize())
        if (category != null && expense.mediaAssetId != null) {
            CategoryBadge(category.icon, category.color, Modifier.align(Alignment.TopEnd).padding(10.dp), 34.dp)
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                .padding(start = 14.dp, end = 14.dp, top = 36.dp, bottom = 12.dp),
        ) {
            Money(expense.amountMinor, currency = expense.currency, style = Billet.type.headlineSmall, color = Color.White)
            Text(
                expense.title,
                color = Color.White,
                style = Billet.type.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Một dòng khoản chi, dùng trong kết quả tìm kiếm. */
@Composable
fun ExpenseRow(expense: Expense, category: Category?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val time = parseInstant(expense.occurredAt)?.timeText(ZoneId.systemDefault())
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .expenseSemantics(spoken(expense, category), onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        ExpensePhoto(
            expense.mediaAssetId,
            category,
            null,
            Modifier.size(52.dp).clip(MaterialTheme.shapes.small),
        )
        Column(Modifier.weight(1f)) {
            Text(
                expense.title,
                color = Billet.colors.text,
                style = Billet.type.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(time, category?.name, expense.merchant?.takeIf { it != expense.title }).joinToString(" · "),
                color = Billet.colors.textSecondary,
                style = Billet.type.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Money(
            expense.amountMinor,
            currency = expense.currency,
            style = Billet.type.titleMedium.copy(fontFamily = MoneyFont),
            color = Billet.colors.text,
        )
    }
}
