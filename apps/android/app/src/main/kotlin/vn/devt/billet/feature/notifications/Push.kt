package vn.devt.billet.feature.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import vn.devt.billet.R
import vn.devt.billet.core.AppServices
import vn.devt.billet.core.data.SessionState
import vn.devt.billet.core.ui.PrimerPermission

const val CHANNEL_ID = "default"
private const val EXTRA_ROUTE = "route"
private const val JOURNAL_REMINDER_TYPE = "journal.reminder"

/** Đăng ký thiết bị với server và chuyển thông báo được chạm thành đích trong app. */
class PushNotifications(private val services: AppServices, private val activityClass: Class<*>) {
    private val context = services.context

    /** Bản build không có `google-services.json` thì không có push. */
    val supported: Boolean by lazy { FirebaseApp.getApps(context).isNotEmpty() }

    private val mutableRoute = MutableStateFlow<NotificationRoute?>(null)

    /** Đích đang chờ điều hướng; giữ tới khi giao diện sẵn sàng và gọi [consumeRoute]. */
    val route: StateFlow<NotificationRoute?> = mutableRoute.asStateFlow()

    private var registeredToken: String? = null

    init {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Nhắc nhở và cảnh báo", NotificationManager.IMPORTANCE_DEFAULT),
        )
        services.session.addLogoutTask {
            registeredToken?.let { token ->
                services.api.delete("/notifications/devices", buildJsonObject { put("token", token) })
            }
        }
        services.session.addClearTask {
            registeredToken = null
            mutableRoute.value = null
            NotificationManagerCompat.from(context).cancelAll()
        }
    }

    fun consumeRoute() {
        mutableRoute.value = null
    }

    /**
     * Đọc đích từ intent mở app, rồi xoá nó để xoay màn hình không điều hướng lại. Mở từ Recents thì
     * Android gửi lại intent của thông báo cũ, nên bỏ qua.
     */
    fun open(intent: Intent) {
        val raw = intent.getStringExtra(EXTRA_ROUTE) ?: return
        intent.removeExtra(EXTRA_ROUTE)
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        notificationRoute(raw)?.let { mutableRoute.value = it }
    }

    /** Gọi khi đăng nhập và mỗi lần app trở lại: quyền có thể vừa đổi trong Cài đặt hệ thống. */
    suspend fun register(freshToken: String? = null) {
        val signedIn = services.session.state.value is SessionState.SignedIn
        if (!supported || !signedIn || !PrimerPermission.Notifications.granted(context)) return
        runCatching {
            val token = freshToken ?: FirebaseMessaging.getInstance().token.await()
            if (token == registeredToken) return
            services.api.postUnit(
                "/notifications/devices",
                buildJsonObject {
                    put("token", token)
                    put("platform", "android")
                },
            )
            registeredToken = token
        }
    }

    fun onNewToken(token: String) {
        services.scope.launch { register(token) }
    }

    /** Khi app đang mở, Firebase giao tin cho app thay vì tự hiện, nên app tự đăng thông báo. */
    fun present(message: RemoteMessage) {
        val content = message.notification ?: return
        if (!PrimerPermission.Notifications.granted(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.notification))
            .setContentTitle(content.title ?: context.getString(R.string.app_name))
            .setContentText(content.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.body))
            .setContentIntent(openIntent(message.data[EXTRA_ROUTE]))
            .setAutoCancel(true)
        if (message.data["type"] == JOURNAL_REMINDER_TYPE) {
            builder.addAction(0, "Chụp ngay", openIntent("/capture"))
        }
        val id = (message.data["notificationId"] ?: message.messageId ?: "").hashCode()
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // Quyền bị thu hồi giữa lúc kiểm tra và lúc đăng.
        }
    }

    private fun openIntent(route: String?): PendingIntent {
        val intent = Intent(context, activityClass)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_ROUTE, route)
        return PendingIntent.getActivity(
            context,
            route.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Application cài đặt để service của Firebase tới được [PushNotifications]. */
interface PushOwner {
    val push: PushNotifications
}
