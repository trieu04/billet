package vn.devt.billet.core.data

import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import vn.devt.billet.core.api.ApiClient
import vn.devt.billet.core.api.ApiException
import vn.devt.billet.core.api.SessionTokens
import vn.devt.billet.core.model.AuthResponse
import vn.devt.billet.core.model.User
import vn.devt.billet.core.store.StoredTokens
import vn.devt.billet.core.store.TokenStore

sealed interface SessionState {
    data object Restoring : SessionState
    data object SignedOut : SessionState

    /** [user] là `null` khi khôi phục phiên lúc mất mạng: token còn đó nhưng chưa xác nhận được. */
    data class SignedIn(val user: User?) : SessionState
}

/** Lỗi do chính app phát hiện, thông điệp hiển thị nguyên văn cho người dùng. */
class SessionException(message: String) : Exception(message)

@Serializable
private data class ConfirmationResponse(val confirmationCode: String)

@Serializable
data class VerificationResponse(val verificationToken: String = "")

class Session(
    private val store: TokenStore,
    private val scope: CoroutineScope,
    api: () -> ApiClient,
) : SessionTokens {
    private val api by lazy(api)
    private val mutableState = MutableStateFlow<SessionState>(SessionState.Restoring)
    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    @Volatile
    private var tokens: StoredTokens? = null
    private val logoutTasks = CopyOnWriteArraySet<suspend () -> Unit>()
    private val clearTasks = CopyOnWriteArraySet<() -> Unit>()

    /** Việc cần token ngay trước khi đăng xuất, như huỷ đăng ký push. Lỗi không chặn đăng xuất. */
    fun addLogoutTask(task: suspend () -> Unit) = logoutTasks.add(task)

    /** Dọn dữ liệu riêng tư trên máy mỗi khi phiên kết thúc vì bất kỳ lý do gì. */
    fun addClearTask(task: () -> Unit) = clearTasks.add(task)

    override fun accessToken(): String? = tokens?.access

    suspend fun restore() {
        val stored = store.load()
        tokens = stored
        if (stored == null) {
            mutableState.value = SessionState.SignedOut
            return
        }
        try {
            // 401 tự đi qua refresh(); refresh hỏng thì phiên đã được xoá trong đó.
            val user = api.get<User>("/auth/me")
            mutableState.value = SessionState.SignedIn(user)
        } catch (error: ApiException) {
            if (error.status == 401) clear() else keepUnverified()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Mất mạng, hoặc trang chặn của wifi/proxy trả 200 không phải JSON.
            keepUnverified()
        }
    }

    private fun keepUnverified() {
        if (tokens != null) mutableState.value = SessionState.SignedIn(null)
    }

    override suspend fun refresh(): String? {
        val refreshToken = tokens?.refresh ?: return null.also { clear() }
        return try {
            val response = api.post<AuthResponse>(
                "/auth/refresh",
                buildJsonObject { put("refreshToken", refreshToken) },
                auth = false,
            )
            // Đăng xuất trong lúc chờ thì bỏ token mới, nếu không phiên sẽ tự sống lại.
            if (tokens?.refresh != refreshToken) return null
            accept(response)
            response.accessToken
        } catch (error: ApiException) {
            // Chỉ kết thúc phiên khi server từ chối token; 5xx, 408 và 429 không nói gì về phiên.
            if (error.status in 400..499 && error.status != 408 && error.status != 429) clear()
            null
        } catch (_: SessionException) {
            clear()
            null
        }
    }

    override fun onExpired() = clear()

    suspend fun login(identifier: String, password: String) = authenticate("/auth/login") {
        put("identifier", identifier)
        put("password", password)
    }

    suspend fun register(email: String, password: String, verificationToken: String) =
        authenticate("/auth/register") {
            put("email", email)
            put("password", password)
            putJsonArray("verificationTokens") { add(verificationToken) }
        }

    suspend fun googleLogin(identityToken: String, displayName: String?) = authenticate("/auth/social") {
        put("provider", "google")
        put("identityToken", identityToken)
        displayName?.let { put("displayName", it) }
    }

    suspend fun requestRegistrationCode(email: String) =
        api.postUnit("/auth/register/verification/request", emailBody(email), auth = false)

    suspend fun confirmRegistrationCode(email: String, code: String): String =
        api.post<VerificationResponse>(
            "/auth/register/verification/confirm",
            buildJsonObject {
                put("method", "email")
                put("email", email)
                put("code", code)
            },
            auth = false,
        ).verificationToken

    suspend fun requestPasswordReset(email: String) = api.postUnit(
        "/auth/password-reset/request",
        buildJsonObject { put("email", email) },
        auth = false,
    )

    suspend fun resetPassword(email: String, code: String, password: String) = api.postUnit(
        "/auth/password-reset",
        buildJsonObject {
            put("email", email)
            put("code", code)
            put("newPassword", password)
        },
        auth = false,
    )

    suspend fun logout() {
        if (tokens != null) {
            withTimeoutOrNull(LOGOUT_TASK_TIMEOUT_MS) {
                supervisorScope { logoutTasks.forEach { launch { runCatching { it() } } } }
            }
        }
        val refreshToken = tokens?.refresh
        clear()
        if (refreshToken != null) {
            scope.launch {
                runCatching {
                    api.postUnit(
                        "/auth/logout",
                        buildJsonObject { put("refreshToken", refreshToken) },
                        auth = false,
                    )
                }
            }
        }
    }

    /** Hồ sơ vừa đổi tên: cập nhật bản đang giữ để nút tài khoản hiện đúng. */
    fun rename(displayName: String) {
        val user = (mutableState.value as? SessionState.SignedIn)?.user ?: return
        mutableState.value = SessionState.SignedIn(user.copy(displayName = displayName))
    }

    suspend fun requestAccountDeletion(): String =
        api.post<ConfirmationResponse>("/profile/deletion-request").confirmationCode

    suspend fun deleteAccount(confirmationCode: String) {
        api.delete("/profile", buildJsonObject { put("confirmationCode", confirmationCode) })
        clear()
    }

    private suspend fun authenticate(path: String, body: JsonObjectBuilder.() -> Unit) {
        accept(api.post<AuthResponse>(path, buildJsonObject(body), auth = false))
    }

    private fun accept(response: AuthResponse) {
        if (response.requiresMfa) {
            throw SessionException("Tài khoản cần xác thực hai bước, chưa được hỗ trợ.")
        }
        if (response.refreshToken == null || response.accessToken.isEmpty()) {
            throw SessionException("Máy chủ không trả về refresh token.")
        }
        val next = StoredTokens(response.accessToken, response.refreshToken)
        store.save(next)
        tokens = next
        val known = (mutableState.value as? SessionState.SignedIn)?.user
        mutableState.value = SessionState.SignedIn(response.user ?: known)
    }

    private fun clear() {
        tokens = null
        store.save(null)
        clearTasks.forEach { runCatching(it) }
        mutableState.value = SessionState.SignedOut
    }

    private fun emailBody(email: String) = buildJsonObject {
        put("method", "email")
        put("email", email)
    }

    private companion object {
        const val LOGOUT_TASK_TIMEOUT_MS = 3000L
    }
}
