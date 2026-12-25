package vn.devt.billet.feature.auth

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.api.userMessage
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletTextField
import vn.devt.billet.core.ui.InlineError
import vn.devt.billet.core.ui.LinkButton
import vn.devt.billet.core.ui.PrimaryButton
import vn.devt.billet.core.ui.SecondaryButton
import vn.devt.billet.core.ui.Wordmark
import vn.devt.billet.core.ui.contentWidth

private const val CODE_LENGTH = 4

private class FormRunner(private val scope: CoroutineScope, private val fallback: String) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (reason: CancellationException) {
                throw reason
            } catch (reason: Exception) {
                error = reason.userMessage(fallback)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
private fun rememberFormRunner(fallback: String): FormRunner {
    val scope = rememberCoroutineScope()
    return remember { FormRunner(scope, fallback) }
}

@Composable
private fun AuthForm(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.contentWidth(440.dp).padding(horizontal = 24.dp, vertical = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Wordmark(height = 36.dp)
            Spacer(Modifier.height(20.dp))
            Text(title, Modifier.semantics { heading() }, style = Billet.type.headlineLarge)
            Text(subtitle, color = Billet.colors.textSecondary, style = Billet.type.bodyLarge)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    contentType: ContentType,
    onDone: () -> Unit,
    supporting: String? = null,
) {
    var visible by remember { mutableStateOf(false) }
    BilletTextField(
        value = value,
        onValueChange = onChange,
        label = label,
        modifier = Modifier.semantics { this.contentType = contentType },
        supporting = supporting,
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton({ visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    if (visible) "Ẩn mật khẩu" else "Hiện mật khẩu",
                )
            }
        },
    )
}

@Composable
private fun EmailField(value: String, onChange: (String) -> Unit, imeAction: ImeAction = ImeAction.Next) {
    BilletTextField(
        value = value,
        onValueChange = onChange,
        label = "Email",
        modifier = Modifier.semantics { contentType = ContentType.EmailAddress },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Email,
            imeAction = imeAction,
        ),
    )
}

@Composable
private fun CodeField(value: String, onChange: (String) -> Unit) {
    BilletTextField(
        value = value,
        onValueChange = { next -> onChange(next.filter(Char::isDigit).take(CODE_LENGTH)) },
        label = "Mã xác nhận",
        modifier = Modifier.semantics { contentType = ContentType.SmsOtpCode },
        supporting = "Mã gồm $CODE_LENGTH chữ số",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
    )
}

@Composable
fun LoginScreen(onRegister: () -> Unit, onForgotPassword: () -> Unit) {
    val session = LocalServices.current.session
    val activity = LocalActivity.current
    var identifier by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val form = rememberFormRunner("Không thể đăng nhập")
    val ready = identifier.isNotBlank() && password.isNotEmpty()
    val submit = { if (ready) form.run { session.login(identifier.trim(), password) } }

    AuthForm("Chào mừng trở lại", "Mỗi khoản chi là một khoảnh khắc đáng nhớ.") {
        BilletTextField(
            value = identifier,
            onValueChange = { identifier = it },
            label = "Username, email hoặc số điện thoại",
            modifier = Modifier.semantics { contentType = ContentType.Username },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )
        PasswordField(password, { password = it }, "Mật khẩu", ContentType.Password, submit)
        LinkButton("Quên mật khẩu?", onForgotPassword, Modifier.align(Alignment.End))
        InlineError(form.error)
        PrimaryButton("Đăng nhập", submit, Modifier.fillMaxWidth(), enabled = ready, busy = form.busy)
        if (googleSignInEnabled && activity != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(Modifier.weight(1f), color = Billet.colors.line)
                Text("HOẶC", color = Billet.colors.textSecondary, style = Billet.type.labelSmall)
                HorizontalDivider(Modifier.weight(1f), color = Billet.colors.line)
            }
            SecondaryButton(
                "Tiếp tục với Google",
                {
                    form.run {
                        val credential = requestGoogleCredential(activity)
                        session.googleLogin(credential.idToken, credential.displayName)
                    }
                },
                Modifier.fillMaxWidth(),
                enabled = !form.busy,
            )
        }
        LinkButton("Chưa có tài khoản? Đăng ký", onRegister, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun RegisterScreen(onBack: () -> Unit) {
    val session = LocalServices.current.session
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var verifying by rememberSaveable { mutableStateOf(false) }
    val form = rememberFormRunner("Không thể đăng ký")
    val ready = if (verifying) code.length == CODE_LENGTH else email.isNotBlank() && password.isNotEmpty()
    val requestCode = {
        form.run {
            session.requestRegistrationCode(email.trim())
            verifying = true
        }
    }
    val submit = {
        if (ready && !verifying) {
            requestCode()
        } else if (ready) {
            form.run {
                val token = session.confirmRegistrationCode(email.trim(), code)
                session.register(email.trim(), password, token)
            }
        }
    }
    // Quay lại từ bước mã chỉ trở về bước nhập để sửa email.
    BackHandler(verifying) { verifying = false }

    AuthForm(
        if (verifying) "Xác nhận email" else "Tạo tài khoản",
        if (verifying) "Nhập mã 4 số đã gửi tới $email." else "Bắt đầu lưu lại những câu chuyện chi tiêu của bạn.",
    ) {
        if (verifying) {
            CodeField(code) { code = it }
        } else {
            EmailField(email, { email = it })
        }
        // Sau khi tiến trình bị huỷ, mật khẩu không được lưu nên ô này hiện lại ở bước mã.
        AnimatedVisibility(!verifying || password.isEmpty()) {
            PasswordField(
                password,
                { password = it },
                "Mật khẩu",
                ContentType.NewPassword,
                submit,
                "Gồm chữ hoa, chữ thường và số",
            )
        }
        InlineError(form.error)
        PrimaryButton(
            if (verifying) "Xác nhận & đăng ký" else "Gửi mã xác nhận",
            submit,
            Modifier.fillMaxWidth(),
            enabled = ready && password.isNotEmpty(),
            busy = form.busy,
        )
        if (verifying) {
            LinkButton("Gửi lại mã", requestCode, Modifier.align(Alignment.CenterHorizontally), !form.busy)
        }
        LinkButton("Quay lại đăng nhập", onBack, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun ForgotPasswordScreen(onBack: () -> Unit) {
    val session = LocalServices.current.session
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var requested by rememberSaveable { mutableStateOf(false) }
    val form = rememberFormRunner("Không thể đặt lại mật khẩu")
    val ready = if (requested) code.length == CODE_LENGTH && password.isNotEmpty() else email.isNotBlank()
    val requestCode = {
        form.run {
            session.requestPasswordReset(email.trim())
            requested = true
        }
    }
    val submit = {
        if (ready && !requested) {
            requestCode()
        } else if (ready) {
            form.run {
                session.resetPassword(email.trim(), code, password)
                onBack()
            }
        }
    }
    BackHandler(requested) { requested = false }

    AuthForm(
        if (requested) "Đặt mật khẩu mới" else "Quên mật khẩu",
        if (requested) {
            "Nhập mã 4 số đã gửi tới $email."
        } else {
            "Chúng tôi sẽ gửi mã đặt lại nếu email thuộc một tài khoản đã xác minh."
        },
    ) {
        if (requested) {
            CodeField(code) { code = it }
            PasswordField(password, { password = it }, "Mật khẩu mới", ContentType.NewPassword, submit)
        } else {
            EmailField(email, { email = it }, ImeAction.Done)
        }
        InlineError(form.error)
        PrimaryButton(
            if (requested) "Đổi mật khẩu" else "Gửi mã đặt lại",
            submit,
            Modifier.fillMaxWidth(),
            enabled = ready,
            busy = form.busy,
        )
        if (requested) {
            LinkButton("Gửi lại mã", requestCode, Modifier.align(Alignment.CenterHorizontally), !form.busy)
        }
        LinkButton("Quay lại đăng nhập", onBack, Modifier.align(Alignment.CenterHorizontally))
    }
}
