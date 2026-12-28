package vn.devt.billet.feature.lock

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import vn.devt.billet.core.store.LocalPrefs
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.Wordmark

private const val KEY = "billet.biometric-lock"
private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

/** Khoá app trên máy này: lúc mở app và mỗi lần trở lại từ nền. */
class BiometricLock(private val context: Context, private val prefs: LocalPrefs) : DefaultLifecycleObserver {
    val available
        get() = BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    /** Máy đã gỡ khoá màn hình thì không khoá app nữa, nếu không người dùng sẽ không vào lại được. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY) && available)
        private set
    var locked by mutableStateOf(enabled)
        private set

    /** Màn nhập mã PIN của hệ thống cũng đẩy app xuống nền; lúc đó không khoá lại. */
    private var authenticating = false

    override fun onStop(owner: LifecycleOwner) {
        if (enabled && !authenticating) locked = true
    }

    override fun onStart(owner: LifecycleOwner) {
        if (enabled && !available) {
            enabled = false
            locked = false
        }
    }

    suspend fun unlock(activity: FragmentActivity) {
        if (authenticate(activity)) locked = false
    }

    /** Bật khoá phải xác thực được một lần trước; tắt thì không cần. */
    suspend fun update(activity: FragmentActivity, value: Boolean): Boolean {
        if (value && (!available || !authenticate(activity))) return false
        prefs.putBoolean(KEY, value)
        enabled = value
        locked = false
        return true
    }

    private suspend fun authenticate(activity: FragmentActivity): Boolean {
        if (authenticating) return false
        authenticating = true
        try {
            return suspendCancellableCoroutine { continuation ->
                val prompt = BiometricPrompt(
                    activity,
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onAuthenticationError(code: Int, message: CharSequence) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    },
                )
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Mở khóa Billet")
                        .setAllowedAuthenticators(AUTHENTICATORS)
                        .build(),
                )
                continuation.invokeOnCancellation { prompt.cancelAuthentication() }
            }
        } finally {
            authenticating = false
        }
    }
}

/** Dùng cửa sổ riêng để che được cả bảng và hộp thoại đang mở bên dưới. */
@Composable
fun LockOverlay(onUnlock: () -> Unit, onLogout: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) { LockContent(onUnlock, onLogout) }
}

@Composable
fun LockContent(onUnlock: () -> Unit, onLogout: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Billet.colors.canvas).safeDrawingPadding().padding(32.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Wordmark(Modifier.padding(bottom = 24.dp), 40.dp)
        Text(
            "Billet đang được khóa",
            Modifier.semantics { heading() },
            Billet.colors.text,
            style = Billet.type.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            "Xác thực bằng sinh trắc hoặc mật mã thiết bị để tiếp tục.",
            Modifier.padding(bottom = 16.dp),
            Billet.colors.textSecondary,
            style = Billet.type.bodyLarge,
            textAlign = TextAlign.Center,
        )
        PrimaryButton("Mở khóa", onUnlock, Modifier.widthIn(max = 360.dp).fillMaxWidth())
        LinkButton("Đăng xuất", onLogout)
    }
}
