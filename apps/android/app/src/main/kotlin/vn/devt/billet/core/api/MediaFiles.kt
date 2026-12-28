package vn.devt.billet.core.api

import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/** Ảnh riêng tư được tải kèm token rồi hiển thị từ cache; các lượt tải trùng dùng chung một request. */
class MediaFiles(
    private val api: ApiClient,
    private val directory: File,
    private val scope: CoroutineScope,
) {
    private val pending = ConcurrentHashMap<String, Deferred<File>>()

    fun cached(mediaId: String): File? = target(mediaId).takeIf(File::exists)

    suspend fun load(mediaId: String): File {
        cached(mediaId)?.let { return it }
        val download = synchronized(pending) {
            pending.getOrPut(mediaId) {
                scope.async {
                    try {
                        download(mediaId)
                    } finally {
                        pending.remove(mediaId)
                    }
                }
            }
        }
        return download.await()
    }

    /** Ảnh vừa chụp đã có sẵn trên máy, nên đưa thẳng vào cache thay vì tải lại. */
    fun seed(mediaId: String, source: File) {
        directory.mkdirs()
        runCatching { source.copyTo(target(mediaId), overwrite = true) }
    }

    fun clear() {
        directory.deleteRecursively()
    }

    private suspend fun download(mediaId: String): File {
        directory.mkdirs()
        val target = target(mediaId)
        val partial = File(directory, "$mediaId.download")
        try {
            api.download("/media/$mediaId/content", partial)
            if (!partial.renameTo(target)) throw IOException("Không thể lưu ảnh vào cache")
            return target
        } finally {
            partial.delete()
        }
    }

    private fun target(mediaId: String) = File(directory, mediaId.filter { it.isLetterOrDigit() || it == '-' })
}
