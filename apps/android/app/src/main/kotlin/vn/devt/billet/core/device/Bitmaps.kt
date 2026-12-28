package vn.devt.billet.core.device

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max

/** Giải mã ảnh đã xoay đúng chiều theo EXIF, cạnh dài không quá [maxEdge]. */
fun decodeUpright(file: File, maxEdge: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val longEdge = max(bounds.outWidth, bounds.outHeight)
    if (longEdge <= 0) return null

    val options = BitmapFactory.Options().apply {
        // Lấy mẫu thô theo luỹ thừa 2 trước để không phải nạp ảnh gốc đầy đủ vào bộ nhớ.
        inSampleSize = Integer.highestOneBit((longEdge / maxEdge).coerceAtLeast(1))
    }
    val decoded = BitmapFactory.decodeFile(file.path, options) ?: return null
    val scale = (maxEdge.toFloat() / max(decoded.width, decoded.height)).coerceAtMost(1f)
    val matrix = Matrix().apply {
        postScale(scale, scale)
        applyExif(ExifInterface(file))
    }
    if (matrix.isIdentity) return decoded
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (upright !== decoded) decoded.recycle()
    return upright
}

private fun Matrix.applyExif(exif: ExifInterface) {
    if (exif.isFlipped) postScale(-1f, 1f)
    postRotate(exif.rotationDegrees.toFloat())
}
