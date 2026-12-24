package vn.devt.billet.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.contentWidth

private val Steps = listOf(
    "Chụp là xong" to "Trả tiền xong thì chụp một tấm, nhập số tiền. Billet lưu lại cùng giờ và nơi bạn chi.",
    "Mỗi khoản chi là một khoảnh khắc" to "Nhật ký giữ ảnh và lời ghi chú, nên xem lại là nhớ ngay mình đã chi cho gì.",
    "Biết hôm nay nên chi bao nhiêu" to "Đặt ngân sách tháng, Billet chia ra mức mỗi ngày và cho bạn biết khi sắp chạm.",
    "Trước giờ bạn ghi chi tiêu thế nào?" to "Câu trả lời chỉ nằm trên máy này, để Billet nói chuyện với bạn cho hợp.",
)

enum class IntroExit { Journal, Capture, Manual }

/** Phần giới thiệu lần đầu: vuốt hoặc bấm để qua bước, bỏ qua được từ mọi bước. */
@Composable
fun IntroScreen(onDone: (IntroExit) -> Unit, startStep: Int = 0) {
    val pager = rememberPagerState(startStep) { Steps.size }
    val scope = rememberCoroutineScope()
    // Chỉ giữ trong màn này, không gửi đi đâu.
    var habit by rememberSaveable { mutableStateOf<Habit?>(null) }
    BackHandler {
        if (pager.currentPage == 0) {
            onDone(IntroExit.Journal)
        } else {
            scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Billet.colors.canvas).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.contentWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Progress(pager.currentPage, Modifier.weight(1f))
            LinkButton("Bỏ qua", { onDone(IntroExit.Journal) })
        }
        HorizontalPager(pager, Modifier.weight(1f)) { step ->
            Step(step, habit) { habit = it }
        }
        Column(Modifier.contentWidth(480.dp).padding(24.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            if (pager.currentPage == Steps.lastIndex) {
                PrimaryButton(
                    "Chụp khoảnh khắc đầu tiên",
                    { onDone(IntroExit.Capture) },
                    Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.CameraAlt,
                )
                LinkButton("Nhập tay", { onDone(IntroExit.Manual) })
            } else {
                PrimaryButton(
                    "Tiếp tục",
                    { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Progress(step: Int, modifier: Modifier) {
    Row(
        modifier.clearAndSetSemantics {
            contentDescription = "Bước ${step + 1}/${Steps.size}"
            progressBarRangeInfo = ProgressBarRangeInfo(step + 1f, 1f..Steps.size.toFloat())
        },
        Arrangement.spacedBy(6.dp),
    ) {
        Steps.indices.forEach { index ->
            Box(
                Modifier.weight(1f).height(5.dp).clip(CircleShape)
                    .background(if (index <= step) Billet.colors.accent else Billet.colors.line),
            )
        }
    }
}

@Composable
private fun Step(step: Int, habit: Habit?, onHabit: (Habit) -> Unit) {
    val (title, body) = Steps[step]
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
        Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.heightIn(min = if (step == 3) 0.dp else 220.dp).clearAndSetSemantics {}, Alignment.Center) {
            when (step) {
                0 -> CaptureDemo()
                1 -> MomentsDemo()
                2 -> PaceDemo()
            }
        }
        Text(
            title,
            Modifier.semantics { heading() },
            Billet.colors.text,
            style = Billet.type.headlineLarge,
            textAlign = TextAlign.Center,
        )
        Text(body, color = Billet.colors.textSecondary, style = Billet.type.bodyLarge, textAlign = TextAlign.Center)
        if (step == Steps.lastIndex) {
            Column(Modifier.contentWidth(480.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                Habit.entries.forEach { HabitRow(it, it == habit) { onHabit(it) } }
            }
            AnimatedContent(habit, label = "ending") { chosen ->
                if (chosen != null) {
                    Column(
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(chosen.endingTitle, style = Billet.type.titleMedium)
                        Text(
                            chosen.endingBody,
                            color = Billet.colors.textSecondary,
                            style = Billet.type.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitRow(habit: Habit, checked: Boolean, onSelect: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (checked) Billet.colors.accentSoft else Billet.colors.surface)
            .border(1.dp, if (checked) Billet.colors.accent else Billet.colors.line, shape)
            .selectable(checked, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 52.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(checked, null)
        Text(habit.label, style = Billet.type.titleSmall)
    }
}

// Hình minh hoạ tĩnh; không con số nào ở đây đi vào dữ liệu thật.

@Composable
private fun CaptureDemo() {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(Billet.colors.text) { Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(30.dp), Billet.colors.accent) }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Billet.colors.textMuted)
        Tile(Billet.colors.surface) { Text("45.000₫", style = Billet.type.titleMedium.copy(fontFamily = vn.devt.billet.core.ui.MoneyFont)) }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Billet.colors.textMuted)
        Tile(Billet.colors.successSoft) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Check, null, tint = Billet.colors.success)
                Text("Đã lưu", color = Billet.colors.success, style = Billet.type.labelMedium)
            }
        }
    }
}

@Composable
private fun Tile(color: Color, content: @Composable () -> Unit) {
    Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.large).background(color), Alignment.Center) { content() }
}

@Composable
private fun MomentsDemo() {
    Row {
        Moment("Cà phê sáng", Icons.Rounded.LocalCafe, Billet.colors.accentSoft, Modifier.rotate(-5f))
        Moment(
            "Chợ cuối tuần",
            Icons.Rounded.ShoppingBag,
            Billet.colors.successSoft,
            Modifier.offset(x = (-14).dp, y = 18.dp).rotate(4f),
        )
    }
}

@Composable
private fun Moment(caption: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Column(
        modifier.width(136.dp).clip(MaterialTheme.shapes.large).background(Billet.colors.surface)
            .border(1.dp, Billet.colors.line, MaterialTheme.shapes.large).padding(10.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(124.dp).clip(MaterialTheme.shapes.medium).background(color),
            Alignment.Center,
        ) { Icon(icon, null, Modifier.size(38.dp), Billet.colors.text) }
        Text(caption, style = Billet.type.labelMedium)
    }
}

@Composable
private fun PaceDemo() {
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            { 0.42f },
            Modifier.size(190.dp),
            Billet.colors.success,
            16.dp,
            Billet.colors.line,
            gapSize = 0.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Hôm nay", color = Billet.colors.textSecondary, style = Billet.type.labelMedium)
            Text("85.000₫", style = Billet.type.headlineMedium)
            Text("Mức 200.000₫/ngày", color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
        }
    }
}
