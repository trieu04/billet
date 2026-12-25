package vn.devt.billet.core

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import vn.devt.billet.core.api.ApiClient
import vn.devt.billet.core.api.MediaFiles
import vn.devt.billet.core.data.BudgetRepository
import vn.devt.billet.core.data.CategoryRepository
import vn.devt.billet.core.data.DataChanges
import vn.devt.billet.core.data.ExpenseRepository
import vn.devt.billet.core.data.ExportRepository
import vn.devt.billet.core.data.Session
import vn.devt.billet.core.data.SettingsRepository
import vn.devt.billet.core.store.LocalPrefs
import vn.devt.billet.core.store.TokenStore

/** Dịch vụ dùng chung cho mọi feature, dựng một lần cho cả tiến trình. */
class AppServices(context: Context, baseUrl: String, tokenStore: TokenStore) {
    val context: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = LocalPrefs(this.context)

    val api: ApiClient = ApiClient(baseUrl) { session }
    val session: Session = Session(tokenStore, scope) { api }

    val changes = DataChanges()
    val expenses = ExpenseRepository(api, changes)
    val categories = CategoryRepository(api, changes)
    val settings = SettingsRepository(api)
    val budgets = BudgetRepository(api, changes, settings)
    val exports = ExportRepository(api)
    val media = MediaFiles(api, File(this.context.cacheDir, "media"), scope)

    init {
        session.addClearTask {
            categories.clear()
            settings.clear()
            media.clear()
            File(this.context.cacheDir, "exports").deleteRecursively()
        }
    }
}

val LocalServices = staticCompositionLocalOf<AppServices> { error("Thiếu AppServices") }

/** ViewModel dựng từ [AppServices], gắn với màn hình hiện tại. */
@Composable
inline fun <reified T : ViewModel> billetViewModel(
    key: String? = null,
    crossinline create: (AppServices) -> T,
): T {
    val services = LocalServices.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(services) } })
}
