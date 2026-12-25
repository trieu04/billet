package vn.devt.billet.feature.statistics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import vn.devt.billet.core.format.HIDDEN_MONEY
import vn.devt.billet.core.format.HIDDEN_MONEY_LABEL
import vn.devt.billet.core.format.compactMoney
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletCard
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.core.ui.Money

private class ChartColors(
    val bar: Color,
    val selected: Color,
    val over: Color,
    val empty: Color,
    val guide: Color,
    val limit: Color,
    val axis: Color,
    val axisSelected: Color,
    val surface: Color,
)

/** Chi tiêu theo ngày hoặc tháng. Chạm hay kéo ngang để đọc từng cột; TalkBack chỉnh như thanh trượt. */
@Composable
fun SpendingChart(
    buckets: List<ChartBucket>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    currency: String,
    averageMinor: Long?,
    dailyLimitMinor: Long?,
    animationKey: Any?,
    modifier: Modifier = Modifier,
) {
    val money = LocalMoneyVisibility.current
    val haptics = LocalHapticFeedback.current
    val reached = buckets.filter { !it.isFuture }
    val selected = buckets.find { it.key == selectedKey }
    fun over(bucket: ChartBucket) = dailyLimitMinor != null && !bucket.isFuture && bucket.amountMinor > dailyLimitMinor
    fun compact(value: Long) = if (money.hidden) HIDDEN_MONEY else compactMoney(value, currency)

    val growth = remember { Animatable(0f) }
    LaunchedEffect(animationKey) {
        growth.snapTo(0f)
        growth.animateTo(1f, tween(520))
    }
    val pick by rememberUpdatedState { fraction: Float ->
        val bucket = buckets.getOrNull((fraction * buckets.size).toInt().coerceIn(0, max(0, buckets.lastIndex)))
        val target = if (bucket?.isFuture == true) reached.lastOrNull() else bucket
        if (target != null && target.key != selectedKey) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onSelect(target.key)
        }
    }
    val colors = ChartColors(
        bar = Billet.colors.accent.copy(alpha = 0.45f),
        selected = Billet.colors.accent,
        over = Billet.colors.danger,
        empty = Billet.colors.line,
        guide = Billet.colors.textSecondary,
        limit = Billet.colors.danger,
        axis = Billet.colors.textSecondary,
        axisSelected = Billet.colors.text,
        surface = Billet.colors.surface,
    )
    val measurer = rememberTextMeasurer()
    val labelStyle = Billet.type.labelSmall

    BilletCard(modifier.fillMaxWidth()) {
        Text(selected?.label.orEmpty(), color = Billet.colors.textSecondary, style = Billet.type.labelMedium)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Money(selected?.amountMinor ?: 0, currency = currency, style = Billet.type.headlineMedium, color = Billet.colors.text)
            Text(
                selected?.count?.takeIf { it > 0 }?.let { "$it khoản" } ?: "Không có khoản chi",
                color = Billet.colors.textSecondary,
                style = Billet.type.bodySmall,
            )
        }
        val index = reached.indexOfFirst { it.key == selectedKey }
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(188.dp)
                .pointerInput(Unit) { detectTapGestures { pick(it.x / size.width) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(onDragStart = { pick(it.x / size.width) }) { change, _ ->
                        change.consume()
                        pick(change.position.x / size.width)
                    }
                }
                .clearAndSetSemantics {
                    contentDescription = "Biểu đồ chi tiêu"
                    if (selected != null) {
                        val amount = if (money.hidden) HIDDEN_MONEY_LABEL else money.format(selected.amountMinor, currency)
                        stateDescription = "${selected.label}: $amount, ${selected.count} khoản" +
                            if (over(selected)) ", vượt mức mỗi ngày" else ""
                    }
                    if (reached.size > 1 && index >= 0) {
                        val last = reached.lastIndex
                        progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..last.toFloat(), last - 1)
                        setProgress { value ->
                            val next = value.roundToInt().coerceIn(0, last)
                            // TalkBack có thể xin bước nhỏ hơn một cột; luôn đi ít nhất một cột.
                            val target = if (next == index && value != index.toFloat()) index + (if (value > index) 1 else -1) else next
                            reached.getOrNull(target)?.let { onSelect(it.key) } != null
                        }
                    }
                },
        ) {
            drawChart(
                buckets, selectedKey, averageMinor?.takeIf { it > 0 }, dailyLimitMinor, growth.value,
                colors, measurer, labelStyle, ::over, ::compact,
            )
        }
    }
}

@Suppress("LongParameterList")
private fun DrawScope.drawChart(
    buckets: List<ChartBucket>,
    selectedKey: String?,
    average: Long?,
    limit: Long?,
    growth: Float,
    colors: ChartColors,
    measurer: TextMeasurer,
    style: TextStyle,
    over: (ChartBucket) -> Boolean,
    compact: (Long) -> String,
) {
    if (buckets.isEmpty()) return
    val axisHeight = 24.dp.toPx()
    val top = 18.dp.toPx()
    val floor = size.height - axisHeight
    val plot = floor - top
    // Chừa chỗ phía trên cho nhãn của những cột vượt mức.
    val headroom = if (buckets.any(over)) 1.12f else 1f
    val maximum = max(1L, max(limit ?: 0, buckets.maxOf { it.amountMinor })) * headroom
    val cell = size.width / buckets.size
    val gap = if (buckets.size > 12) 3.dp.toPx() else 8.dp.toPx()
    val radius = CornerRadius(if (buckets.size > 12) 3.dp.toPx() else 8.dp.toPx())
    fun y(amount: Long) = floor - amount / maximum * plot

    buckets.forEachIndexed { index, bucket ->
        val left = index * cell + gap / 2
        val width = cell - gap
        val isSelected = bucket.key == selectedKey
        val height = if (bucket.amountMinor > 0) {
            max(6.dp.toPx(), (floor - y(bucket.amountMinor)) * growth)
        } else {
            4.dp.toPx()
        }
        val color = when {
            bucket.amountMinor == 0L -> colors.empty.copy(alpha = if (bucket.isFuture) 0.5f else 1f)
            isSelected && over(bucket) -> colors.over
            isSelected -> colors.selected
            over(bucket) -> colors.over.copy(alpha = 0.55f)
            else -> colors.bar
        }
        val bar = Path().apply {
            addRoundRect(RoundRect(Rect(Offset(left, floor - height), Size(width, height)), radius, radius))
        }
        drawPath(bar, color)
        val axis = if (isSelected && bucket.axisLabel.isEmpty()) bucket.key.takeLast(2).trimStart('0') else bucket.axisLabel
        // Nhãn của cột đang chọn thay nhãn kề bên để hai số không đè lên nhau.
        val nearSelected = buckets.size > 12 && !isSelected &&
            buckets.indexOfFirst { it.key == selectedKey }.let { it >= 0 && kotlin.math.abs(it - index) <= 2 }
        if (axis.isNotEmpty() && !nearSelected) {
            val text = measurer.measure(axis, style, maxLines = 1, softWrap = false)
            val x = (left + width / 2 - text.size.width / 2).coerceIn(0f, max(0f, size.width - text.size.width))
            drawText(text, if (isSelected) colors.axisSelected else colors.axis, Offset(x, floor + 6.dp.toPx()))
        }
    }

    /** Các cột nằm dưới nhãn ở một phía đều thấp hơn đường, nên nhãn không che cột nào. */
    fun isClear(value: Long, width: Float, alignEnd: Boolean): Boolean {
        val count = kotlin.math.ceil(width / cell).toInt().coerceAtMost(buckets.size)
        return (if (alignEnd) buckets.takeLast(count) else buckets.take(count)).all { it.amountMinor <= value }
    }

    fun guide(value: Long, label: String, color: Color, preferEnd: Boolean) {
        val line = y(value)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        drawLine(color.copy(alpha = 0.7f), Offset(0f, line), Offset(size.width, line), 1.5.dp.toPx(), pathEffect = dash)
        val text = measurer.measure(label, style, maxLines = 1, softWrap = false)
        val pad = 4.dp.toPx()
        val width = text.size.width + 2 * pad
        val alignEnd = if (isClear(value, width, preferEnd) || !isClear(value, width, !preferEnd)) preferEnd else !preferEnd
        val x = if (alignEnd) size.width - text.size.width - pad else pad
        val textTop = line - text.size.height - 2.dp.toPx()
        drawRoundRect(
            colors.surface.copy(alpha = 0.88f),
            Offset(x - pad, textTop),
            Size(width, text.size.height.toFloat()),
            CornerRadius(pad),
        )
        drawText(text, color, Offset(x, textTop))
    }
    // Hai đường sát nhau thì mỗi nhãn đứng một phía.
    val close = average != null && limit != null && kotlin.math.abs(y(average) - y(limit)) < 18.dp.toPx()
    if (average != null) guide(average, "TB ${compact(average)}", colors.guide, preferEnd = true)
    if (limit != null) guide(limit, "Mức/ngày ${compact(limit)}", colors.limit, preferEnd = !close)

    // Vẽ sau cùng để đường kẻ không gạch ngang số tiền.
    if (growth < 1f) return
    buckets.forEachIndexed { index, bucket ->
        if (!over(bucket)) return@forEachIndexed
        val text = measurer.measure(compact(bucket.amountMinor), style, maxLines = 1, softWrap = false)
        if (text.size.width > cell * 1.4f) return@forEachIndexed
        val x = (cell * (index + 0.5f) - text.size.width / 2).coerceIn(0f, max(0f, size.width - text.size.width))
        val labelTop = y(bucket.amountMinor) - text.size.height - 2.dp.toPx()
        val pad = 2.dp.toPx()
        drawRoundRect(
            colors.surface.copy(alpha = 0.88f),
            Offset(x - pad, labelTop),
            Size(text.size.width + 2 * pad, text.size.height.toFloat()),
            CornerRadius(pad),
        )
        drawText(text, colors.over, Offset(x, labelTop))
    }
}
