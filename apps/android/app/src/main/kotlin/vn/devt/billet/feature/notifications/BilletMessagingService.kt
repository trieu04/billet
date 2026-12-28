package vn.devt.billet.feature.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class BilletMessagingService : FirebaseMessagingService() {
    private val push get() = (application as PushOwner).push

    override fun onNewToken(token: String) = push.onNewToken(token)

    override fun onMessageReceived(message: RemoteMessage) = push.present(message)
}
