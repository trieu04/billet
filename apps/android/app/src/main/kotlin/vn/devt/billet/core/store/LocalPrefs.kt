package vn.devt.billet.core.store

import android.content.Context
import androidx.core.content.edit

/** Tuỳ chọn chỉ thuộc về máy này, không đồng bộ lên server. */
class LocalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("billet.local", Context.MODE_PRIVATE)

    fun getBoolean(key: String, default: Boolean = false) = prefs.getBoolean(key, default)
    fun putBoolean(key: String, value: Boolean) = prefs.edit { putBoolean(key, value) }

    fun getString(key: String): String? = prefs.getString(key, null)
    fun putString(key: String, value: String?) =
        prefs.edit { if (value == null) remove(key) else putString(key, value) }

    fun getLong(key: String): Long? = if (prefs.contains(key)) prefs.getLong(key, 0) else null
    fun putLong(key: String, value: Long) = prefs.edit { putLong(key, value) }
}
