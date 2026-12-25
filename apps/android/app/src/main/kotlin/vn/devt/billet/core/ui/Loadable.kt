package vn.devt.billet.core.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.devt.billet.core.api.userMessage

data class Loadable<out T>(
    val data: T? = null,
    val error: String? = null,
    val loading: Boolean = true,
) {
    val firstLoad get() = data == null && error == null
}

/** Tải lại huỷ lượt đang chạy, nên một phản hồi chậm không bao giờ ghi đè kết quả mới hơn. */
class Loader<T>(private val scope: CoroutineScope, private val load: suspend () -> T) {
    private val mutable = MutableStateFlow(Loadable<T>())
    val state: StateFlow<Loadable<T>> = mutable.asStateFlow()
    private var job: Job? = null

    fun refresh(): Job {
        job?.cancel()
        mutable.update { it.copy(loading = true, error = null) }
        return scope.launch {
            try {
                val data = load()
                mutable.value = Loadable(data, null, false)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutable.update { it.copy(error = error.userMessage(), loading = false) }
            }
        }.also { job = it }
    }

    fun set(data: T) {
        mutable.update { it.copy(data = data) }
    }
}
