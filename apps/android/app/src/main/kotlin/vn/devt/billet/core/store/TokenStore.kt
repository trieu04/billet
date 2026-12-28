package vn.devt.billet.core.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class StoredTokens(val access: String, val refresh: String?)

interface TokenStore {
    fun load(): StoredTokens?
    fun save(tokens: StoredTokens?)
}

/** Token mã hoá AES-GCM bằng khoá nằm trong Android Keystore; SharedPreferences chỉ giữ bản mã. */
class KeystoreTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("billet.session", Context.MODE_PRIVATE)

    override fun load(): StoredTokens? {
        val access = read(ACCESS) ?: return null
        return StoredTokens(access, read(REFRESH))
    }

    override fun save(tokens: StoredTokens?) = prefs.edit(commit = true) {
        clear()
        if (tokens != null) {
            putString(ACCESS, encrypt(tokens.access))
            tokens.refresh?.let { putString(REFRESH, encrypt(it)) }
        }
    }

    /** Khoá có thể mất hiệu lực (khôi phục máy, xoá dữ liệu Keystore); khi đó coi như chưa đăng nhập. */
    private fun read(name: String): String? =
        prefs.getString(name, null)?.let { runCatching { decrypt(it) }.getOrNull() }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = cipher.iv + cipher.doFinal(value.toByteArray())
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        }
        return String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "billet.session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val ACCESS = "access"
        const val REFRESH = "refresh"
    }
}
