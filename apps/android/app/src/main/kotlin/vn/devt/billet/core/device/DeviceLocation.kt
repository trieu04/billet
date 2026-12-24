package vn.devt.billet.core.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LastLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import vn.devt.billet.core.format.ViLocale

data class CurrentPlace(val label: String, val latitude: String, val longitude: String)

private const val LAST_KNOWN_MAX_AGE_MS = 5 * 60_000L
private const val LAST_KNOWN_ACCURACY_M = 300f
private const val CURRENT_TIMEOUT_MS = 15_000L
private const val GEOCODE_TIMEOUT_MS = 5_000L

/** Đọc vị trí khi quyền đã có sẵn; lớp này không bao giờ tự xin quyền. */
class DeviceLocation(private val context: Context) {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    /** Vị trí gần đây đủ dùng cho gợi ý; ưu tiên bản có sẵn để không phải bật GPS. */
    @SuppressLint("MissingPermission")
    suspend fun coarse(): Location? = guarded {
        val request = LastLocationRequest.Builder().setMaxUpdateAgeMillis(LAST_KNOWN_MAX_AGE_MS).build()
        client.getLastLocation(request).await()?.takeIf { it.accuracy <= LAST_KNOWN_ACCURACY_M } ?: current()
    }

    /** Nơi người dùng đang đứng, kèm tên do điện thoại tra cứu. */
    suspend fun currentPlace(): CurrentPlace? = guarded {
        val position = current() ?: return@guarded null
        val latitude = String.format(Locale.ROOT, "%.6f", position.latitude)
        val longitude = String.format(Locale.ROOT, "%.6f", position.longitude)
        val label = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) { address(position) }?.let(::placeLabel).orEmpty()
        CurrentPlace(label.ifEmpty { "$latitude, $longitude" }, latitude, longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(): Location? {
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setDurationMillis(CURRENT_TIMEOUT_MS)
            .build()
        return client.getCurrentLocation(request, null).await()
    }

    private suspend fun <T> guarded(block: suspend () -> T?): T? {
        val granted = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return null
        return try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    /** `null` khi không tra được, kể cả lúc mất mạng: có toạ độ thì vẫn dùng được. */
    private suspend fun address(position: Location): Address? = try {
        lookUp(position)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    private suspend fun lookUp(position: Location): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, ViLocale)
        if (Build.VERSION.SDK_INT >= 33) {
            return suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocation(
                    position.latitude,
                    position.longitude,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) =
                            continuation.resume(addresses.firstOrNull())

                        override fun onError(errorMessage: String?) = continuation.resume(null)
                    },
                )
            }
        }
        return withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(position.latitude, position.longitude, 1)?.firstOrNull()
        }
    }
}

private fun placeLabel(address: Address) = joinPlaceParts(
    address.featureName,
    address.thoroughfare,
    address.subLocality ?: address.subAdminArea,
    address.locality ?: address.adminArea,
)

/** Tên nơi chốn ngắn gọn, bỏ những phần lặp lại nhau. */
fun joinPlaceParts(vararg candidates: String?): String {
    val parts = mutableListOf<String>()
    for (candidate in candidates) {
        val part = candidate?.trim().orEmpty()
        if (part.isNotEmpty() && parts.none { it.contains(part, ignoreCase = true) }) parts += part
    }
    return parts.joinToString(", ").take(240)
}
