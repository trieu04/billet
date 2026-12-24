package vn.devt.billet.core.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import vn.devt.billet.core.LocalServices

enum class PrimerPermission(
    val names: List<String>,
    val label: String,
    val icon: ImageVector,
    val title: String,
    val purpose: String,
    val dataNote: String,
    val allowLabel: String,
) {
    Camera(
        listOf(android.Manifest.permission.CAMERA),
        "camera",
        Icons.Rounded.CameraAlt,
        "Chụp khoản chi ngay lúc trả tiền",
        "Billet dùng camera để chụp món, hoá đơn hay nơi bạn vừa chi.",
        "Ảnh chỉ được lưu khi bạn bấm Lưu.",
        "Cho phép camera",
    ),
    Location(
        listOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
        "vị trí",
        Icons.Rounded.Place,
        "Nhớ khoản chi bằng nơi bạn đứng",
        "Billet gắn vị trí khi bạn chọn, để bạn xem lại khoản chi theo nơi chốn.",
        "Toạ độ được lưu cùng khoản chi; tên chỗ do điện thoại tra cứu. Tắt được trong Cài đặt.",
        "Cho phép vị trí",
    ),
    Notifications(
        listOf("android.permission.POST_NOTIFICATIONS"),
        "thông báo",
        Icons.Rounded.Notifications,
        "Không bỏ sót khoản chi nào",
        "Billet nhắc bạn ghi chép, báo khi chi tiêu chạm hạn mức và gửi tóm tắt tuần, tháng.",
        "Billet chỉ gửi những thông báo bạn đã bật.",
        "Cho phép thông báo",
    ),
    ;

    /** Trước Android 13, thông báo không cần quyền lúc chạy. Vị trí gần đúng cũng đủ dùng. */
    fun granted(context: Context): Boolean {
        if (this == Notifications && android.os.Build.VERSION.SDK_INT < 33) {
            return androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        return names.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
}

enum class PermissionStatus { Granted, Undetermined, Denied }

/**
 * Trạng thái quyền kèm cách xin. Android không phân biệt "chưa hỏi" với "chặn hẳn", nên việc đã hỏi
 * được nhớ trên máy.
 */
class PermissionController internal constructor(
    val status: PermissionStatus,
    val request: () -> Unit,
)

@Composable
fun rememberPermission(permission: PrimerPermission, onResult: (Boolean) -> Unit = {}): PermissionController {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val prefs = LocalServices.current.prefs
    val askedKey = "billet.permission-asked.${permission.name}"
    fun read() = when {
        permission.granted(context) -> PermissionStatus.Granted
        prefs.getBoolean(askedKey) && !canAsk(activity, permission) -> PermissionStatus.Denied
        else -> PermissionStatus.Undetermined
    }

    var status by remember { mutableStateOf(read()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = read() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        prefs.putBoolean(askedKey, true)
        status = read()
        onResult(status == PermissionStatus.Granted)
    }
    return PermissionController(status) {
        val needsSettings = status == PermissionStatus.Denied ||
            (permission == PrimerPermission.Notifications && android.os.Build.VERSION.SDK_INT < 33)
        if (needsSettings) openAppSettings(context) else launcher.launch(permission.names.toTypedArray())
    }
}

private fun canAsk(activity: Activity?, permission: PrimerPermission) = activity != null &&
    permission.names.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }

fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Giải thích vì sao cần quyền trước khi hệ thống hỏi. Khi quyền đã bị chặn, dẫn tới Cài đặt. */
@Composable
fun PermissionPrimer(
    permission: PrimerPermission,
    denied: Boolean,
    onAllow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
    laterLabel: String = "Để sau",
) {
    Column(
        modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(80.dp).clip(CircleShape).background(Billet.colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(permission.icon, null, Modifier.size(36.dp), Billet.colors.accentText) }
        Text(permission.title, style = Billet.type.titleLarge, textAlign = TextAlign.Center)
        Text(permission.purpose, style = Billet.type.bodyLarge, textAlign = TextAlign.Center)
        Text(
            permission.dataNote,
            color = Billet.colors.textSecondary,
            style = Billet.type.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (denied) {
            InlineError("Quyền ${permission.label} đang tắt. Bật lại trong Cài đặt của điện thoại.")
        }
        PrimaryButton(if (denied) "Mở Cài đặt" else permission.allowLabel, onAllow, Modifier.fillMaxWidth())
        LinkButton(laterLabel, onLater, Modifier.fillMaxWidth())
    }
}
