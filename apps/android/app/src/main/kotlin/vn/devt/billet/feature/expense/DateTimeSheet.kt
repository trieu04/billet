package vn.devt.billet.feature.expense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import vn.devt.billet.core.format.ViLocale
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletChip
import vn.devt.billet.core.ui.BilletSheet
import vn.devt.billet.core.ui.PrimaryButton

/** Chọn ngày và giờ bằng bộ chọn của hệ thống; [shortcuts] là các mốc chạm một lần là xong. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DateTimeSheet(
    initial: Instant,
    shortcuts: List<FieldSuggestion>,
    onDismiss: () -> Unit,
    onPick: (Instant) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val local = initial.atZone(zone)
    // DatePicker làm việc với nửa đêm UTC của ngày được chọn.
    val saver = Saver<DatePickerState, Long>({ it.selectedDateMillis }, { DatePickerState(ViLocale, it) })
    val date = rememberSaveable(saver = saver) {
        DatePickerState(ViLocale, local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    }
    val time = rememberTimePickerState(local.hour, local.minute, is24Hour = true)

    BilletSheet(onDismiss, "Thời gian") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (shortcuts.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    shortcuts.forEach { shortcut ->
                        BilletChip(
                            listOfNotNull(shortcut.text, shortcut.source).joinToString(" · "),
                            selected = false,
                            onClick = {
                                shortcut.onPick()
                                onDismiss()
                            },
                        )
                    }
                }
            }
            DatePicker(
                date,
                title = null,
                headline = null,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(containerColor = Billet.colors.canvas),
            )
            TimeInput(time)
            PrimaryButton(
                "Xong",
                {
                    val day = date.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        ?: local.toLocalDate()
                    val sameMinute = day == local.toLocalDate() && time.hour == local.hour && time.minute == local.minute
                    // Không đổi gì thì giữ nguyên giây gốc, để không bị tính là người dùng đã sửa.
                    if (sameMinute) onDismiss() else onPick(day.atTime(LocalTime.of(time.hour, time.minute)).atZone(zone).toInstant())
                },
                Modifier.padding(top = 8.dp).fillMaxWidth(),
            )
        }
    }
}
