package vn.devt.billet

import android.app.Application
import vn.devt.billet.app.AppContainer
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.api.requireApiBaseUrl
import vn.devt.billet.core.store.KeystoreTokenStore
import vn.devt.billet.feature.notifications.PushNotifications
import vn.devt.billet.feature.notifications.PushOwner

class BilletApplication : Application(), PushOwner {
    val container by lazy {
        AppContainer(this, AppServices(this, requireApiBaseUrl(BuildConfig.API_BASE_URL), KeystoreTokenStore(this)))
    }

    override val push: PushNotifications get() = container.push
}
