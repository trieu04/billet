package vn.devt.billet.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Tải lại khi màn hình trở lại, trừ lần đầu vì ViewModel đã tự tải. Cờ phải sống qua điều hướng: mở màn
 * con thì màn này bị gỡ khỏi composition trong khi ViewModel vẫn giữ dữ liệu cũ.
 */
@Composable
fun RefreshOnResume(refresh: () -> Unit) {
    var first by rememberSaveable { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (first) first = false else refresh()
    }
}

/** Kéo để tải lại. Vòng xoay chỉ hiện khi người dùng tự kéo, không hiện cho lượt tải ngầm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(refresh: () -> List<Job>, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            scope.launch {
                refresh().joinAll()
                pulled = false
            }
        },
        modifier = modifier,
    ) { Box(content = content) }
}
