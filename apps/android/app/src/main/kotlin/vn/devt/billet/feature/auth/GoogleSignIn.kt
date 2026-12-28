package vn.devt.billet.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import vn.devt.billet.BuildConfig
import vn.devt.billet.core.data.SessionException

/** Chỉ bật khi bản build có OAuth client ID. */
val googleSignInEnabled: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

suspend fun requestGoogleCredential(activity: Context): GoogleIdTokenCredential {
    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val credential = try {
        CredentialManager.create(activity).getCredential(activity, request).credential
    } catch (_: GetCredentialCancellationException) {
        throw SessionException("Google Sign-In đã bị hủy")
    } catch (_: NoCredentialException) {
        throw SessionException("Máy chưa có tài khoản Google nào để đăng nhập")
    }
    if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        throw SessionException("Google không trả về token đăng nhập")
    }
    return GoogleIdTokenCredential.createFrom(credential.data)
}
