package vn.devt.billet.core.ui

import androidx.compose.animation.Crossfade
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import vn.devt.billet.core.format.HIDDEN_MONEY
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.format.formatMoney
import vn.devt.billet.core.store.LocalPrefs

/** Ẩn số tiền trên máy này khi đưa điện thoại cho người khác xem. Không đồng bộ. */
class MoneyVisibility(private val prefs: LocalPrefs?) {
    var hidden by mutableStateOf(prefs?.getBoolean(KEY) ?: false)
        private set

    fun update(value: Boolean) {
        hidden = value
        prefs?.putBoolean(KEY, value)
    }

    fun format(amountMinor: Long, currency: String = "VND"): String =
        if (hidden) HIDDEN_MONEY else formatMoney(amountMinor, currency)

    private companion object {
        const val KEY = "billet.money-hidden"
    }
}

val LocalMoneyVisibility = staticCompositionLocalOf { MoneyVisibility(null) }

@Composable
fun Money(
    amountMinor: Long,
    modifier: Modifier = Modifier,
    currency: String = "VND",
    style: TextStyle = Billet.type.headlineSmall,
    color: Color = Color.Unspecified,
) {
    val hidden = LocalMoneyVisibility.current.hidden
    Crossfade(hidden, modifier, label = "money") { masked ->
        Text(
            text = if (masked) HIDDEN_MONEY else formatMoney(amountMinor, currency),
            modifier = if (masked) Modifier.semantics { contentDescription = HIDDEN_MONEY_LABEL } else Modifier,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
