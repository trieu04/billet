package vn.devt.billet.app

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import kotlinx.coroutines.launch
import vn.devt.billet.MainActivity
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.device.DeviceLocation
import vn.devt.billet.core.ui.MoneyVisibility
import vn.devt.billet.feature.expense.CaptureFiles
import vn.devt.billet.feature.expense.CaptureFlow
import vn.devt.billet.feature.lock.BiometricLock
import vn.devt.billet.feature.notifications.PushNotifications
import vn.devt.billet.feature.share.ShareInbox
import vn.devt.billet.feature.suggestion.SuggestionEngine

private const val APPEARANCE = "billet.appearance"

/** Gốc lắp ghép: dựng các feature một lần cho cả tiến trình. */
class AppContainer(application: Application, val services: AppServices) {
    val location = DeviceLocation(application)
    val engine = SuggestionEngine(services, location)
    val inbox = ShareInbox(application, services.scope)
    val flow = CaptureFlow(CaptureFiles(application))
    val push = PushNotifications(services, MainActivity::class.java)
    val money = MoneyVisibility(services.prefs)
    val lock = BiometricLock(application, services.prefs)

    /** ViewModel của phiên đăng nhập: sống qua xoay màn hình nhưng bị xoá khi đăng xuất. */
    val sessionOwner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    /** Chế độ sáng tối lần trước, để màn đầu tiên không nháy trước khi tải cài đặt. */
    val savedAppearance get() = services.prefs.getString(APPEARANCE) ?: "system"

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(lock)
        services.session.addClearTask {
            sessionOwner.viewModelStore.clear()
            inbox.clear()
            flow.clear()
        }
        services.scope.launch {
            services.settings.settings.collect { if (it != null) services.prefs.putString(APPEARANCE, it.appearance) }
        }
        services.scope.launch { services.session.restore() }
    }
}
