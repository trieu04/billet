package vn.devt.billet

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.snapshotFlow
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import vn.devt.billet.app.BilletApp
import vn.devt.billet.core.data.SessionState

class MainActivity : FragmentActivity() {
    private val container get() = (application as BilletApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { container.services.session.state.value == SessionState.Restoring }
        receive(intent, recreated = savedInstanceState != null)
        lifecycleScope.launch { snapshotFlow { container.lock.enabled }.collect(::hideFromRecents) }
        setContent { BilletApp(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent, recreated = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Đóng hẳn Activity thì màn hình sau bắt đầu lại, không giữ ViewModel của lần trước.
        if (isFinishing) container.sessionOwner.viewModelStore.clear()
    }

    private fun receive(intent: Intent, recreated: Boolean) {
        if (!recreated) container.push.open(intent)
        container.inbox.receive(this, intent, recreated)
    }

    /** Bật khoá app thì ảnh thu nhỏ trong Recents cũng không được lộ số tiền. */
    private fun hideFromRecents(hidden: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(!hidden)
        } else if (hidden) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
