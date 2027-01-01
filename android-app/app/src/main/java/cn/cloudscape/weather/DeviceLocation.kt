package cn.cloudscape.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import cn.cloudscape.weather.data.SavedCity
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal enum class LocationPrompt { PERMISSION, SETTINGS }

internal fun locationPrompt(context: Context): LocationPrompt? = when {
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED -> LocationPrompt.PERMISSION
    !context.getSystemService(LocationManager::class.java).isLocationEnabled -> LocationPrompt.SETTINGS
    else -> null
}

internal suspend fun findDeviceCity(context: Context): SavedCity? {
    if (locationPrompt(context) != null) return null
    val manager = context.getSystemService(LocationManager::class.java)
    val enabledProviders = manager.getProviders(true)
    val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .firstOrNull { it in enabledProviders } ?: return null
    val location = try {
        withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                manager.getCurrentLocation(provider, cancellation, context.mainExecutor) { continuation.resume(it) }
            }
        }
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } ?: return null

    val address = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        try {
            @Suppress("DEPRECATION")
            Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    return SavedCity(
        cityId = SavedCity.DEVICE_LOCATION_ID,
        cityName = address?.subLocality ?: address?.locality ?: address?.subAdminArea ?: "当前位置",
        region = listOfNotNull(address?.adminArea, address?.locality).distinct().joinToString(" · "),
        country = address?.countryName.orEmpty(),
        latitude = location.latitude,
        longitude = location.longitude,
        isPinned = true,
    )
}
