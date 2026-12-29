package com.example.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume

data class ResolvedLocation(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
)

class LocationService(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<ResolvedLocation> = withContext(Dispatchers.IO) {
        if (!hasLocationPermission()) {
            return@withContext Result.failure(SecurityException("Location permission not granted"))
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext Result.failure(IllegalStateException("Location service unavailable"))

        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        var bestLocation: Location? = null
        for (provider in providers) {
            val last = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            if (last != null && (bestLocation == null || last.time > bestLocation.time)) {
                bestLocation = last
            }
        }

        if (bestLocation == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeProvider = providers.firstOrNull()
            if (activeProvider != null) {
                bestLocation = withTimeoutOrNull(8_000L) {
                    suspendCancellableCoroutine { cont ->
                        runCatching {
                            lm.getCurrentLocation(
                                activeProvider,
                                null,
                                context.mainExecutor
                            ) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
        }

        val loc = bestLocation
            ?: return@withContext Result.failure(
                IllegalStateException("Could not determine device location. Enable GPS/Location or pick a city.")
            )

        val label = reverseGeocodeLabel(loc.latitude, loc.longitude)
            ?: String.format(Locale.US, "%.4f, %.4f", loc.latitude, loc.longitude)

        Result.success(
            ResolvedLocation(
                label = label,
                latitude = loc.latitude,
                longitude = loc.longitude,
                timezoneId = TimeZone.getDefault().id
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocodeLabel(lat: Double, lon: Double): String? {
        return runCatching {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull() ?: return null
            listOfNotNull(addr.locality ?: addr.subAdminArea, addr.countryName)
                .joinToString(", ")
                .ifBlank { null }
        }.getOrNull()
    }
}
