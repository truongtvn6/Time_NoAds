package com.timenoads.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val MIN_TIME_MS = 5_000L
private const val MIN_DISTANCE_M = 5f
private const val REGEOCODE_DISTANCE_M = 30f

@Composable
fun rememberLocation(enabled: Boolean): LocationInfo? {
    val context = LocalContext.current
    val hasPermission = hasLocationPermission(context)
    val active = enabled && hasPermission

    var locationInfo by remember { mutableStateOf<LocationInfo?>(null) }

    DisposableEffect(context, active) {
        if (!active) {
            locationInfo = null
            return@DisposableEffect onDispose {}
        }

        val lm = context.getSystemService(LocationManager::class.java)
            ?: return@DisposableEffect onDispose {}

        var disposed = false
        var geocodeToken = 0
        var lastGeoLat: Double? = null
        var lastGeoLng: Double? = null
        val mainHandler = Handler(Looper.getMainLooper())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        fun applyAddress(token: Int, address: String?) {
            if (disposed || token != geocodeToken) return
            locationInfo = locationInfo?.copy(address = address)
        }

        fun onFix(loc: Location) {
            if (disposed) return
            val lat = loc.latitude
            val lng = loc.longitude
            val prevLat = lastGeoLat
            val prevLng = lastGeoLng
            val needsGeocode = prevLat == null || prevLng == null ||
                distanceMeters(prevLat, prevLng, lat, lng) > REGEOCODE_DISTANCE_M

            locationInfo = LocationInfo(lat, lng, locationInfo?.address)
            if (!needsGeocode) return

            lastGeoLat = lat
            lastGeoLng = lng
            val token = ++geocodeToken

            if (!Geocoder.isPresent()) {
                applyAddress(token, null)
                return
            }

            val geocoder = Geocoder(context, Locale.forLanguageTag("vi"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    geocoder.getFromLocation(
                        lat,
                        lng,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: List<Address>) {
                                val addr = addresses.firstOrNull()?.let(::formatAddress)
                                mainHandler.post { applyAddress(token, addr) }
                            }

                            override fun onError(errorMessage: String?) {
                                mainHandler.post { applyAddress(token, null) }
                            }
                        },
                    )
                } catch (_: Exception) {
                    applyAddress(token, null)
                }
            } else {
                scope.launch(Dispatchers.IO) {
                    val addr = try {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(lat, lng, 1)
                            ?.firstOrNull()
                            ?.let(::formatAddress)
                    } catch (_: Exception) {
                        null
                    }
                    withContext(Dispatchers.Main) {
                        applyAddress(token, addr)
                    }
                }
            }
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onFix(location)
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }

        if (hasLocationPermission(context)) {
            val providers = try {
                lm.allProviders
            } catch (_: Exception) {
                emptyList()
            }

            val seed = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { it in providers }
                .mapNotNull { provider ->
                    try {
                        lm.getLastKnownLocation(provider)
                    } catch (_: SecurityException) {
                        null
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                }
                .maxByOrNull { it.time }
            if (seed != null) onFix(seed)

            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (provider in providers) {
                    try {
                        lm.requestLocationUpdates(
                            provider,
                            MIN_TIME_MS,
                            MIN_DISTANCE_M,
                            listener,
                            Looper.getMainLooper(),
                        )
                    } catch (_: SecurityException) {
                    } catch (_: IllegalArgumentException) {
                    }
                }
            }
        }

        onDispose {
            disposed = true
            geocodeToken++
            mainHandler.removeCallbacksAndMessages(null)
            scope.cancel()
            try {
                lm.removeUpdates(listener)
            } catch (_: SecurityException) {
            }
        }
    }

    return if (active) locationInfo else null
}

private fun hasLocationPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
    val results = FloatArray(1)
    Location.distanceBetween(lat1, lng1, lat2, lng2, results)
    return results[0]
}

private fun formatAddress(address: Address): String? {
    val lines = (0..address.maxAddressLineIndex)
        .mapNotNull { address.getAddressLine(it)?.trim()?.takeIf(String::isNotEmpty) }
    if (lines.isNotEmpty()) return lines.joinToString(", ")

    return listOfNotNull(
        address.thoroughfare,
        address.subLocality,
        address.locality ?: address.subAdminArea,
        address.adminArea,
    )
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(", ")
        .ifEmpty { null }
}
