package com.example.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CoarseLocationResult(
    val approxLat: Double,
    val approxLng: Double,
    val cityLabel: String
)

object NearbyLocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun getCoarseLocation(context: Context): CoarseLocationResult? {
        if (!hasLocationPermission(context)) return null
        val appCtx = context.applicationContext
        val client = LocationServices.getFusedLocationProviderClient(appCtx)

        val location: Location? = try {
            val tokenSource = CancellationTokenSource()
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                .await()
        } catch (_: Exception) {
            null
        } ?: try {
            client.lastLocation.await()
        } catch (_: Exception) {
            null
        } ?: getFallbackLocationManager(appCtx)

        location ?: return null

        // Round to ~1.1km grid (2 decimal places) for user privacy
        val roundedLat = (location.latitude * 100.0).roundToInt() / 100.0
        val roundedLng = (location.longitude * 100.0).roundToInt() / 100.0
        val city = resolveCityLabel(appCtx, location.latitude, location.longitude)
        return CoarseLocationResult(
            approxLat = roundedLat,
            approxLng = roundedLng,
            cityLabel = city
        )
    }

    @SuppressLint("MissingPermission")
    private fun getFallbackLocationManager(context: Context): Location? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers.firstNotNullOfOrNull { provider ->
                if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun resolveCityLabel(context: Context, lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            try {
                if (!Geocoder.isPresent()) return@withContext "Area Sekitar"
                val geocoder = Geocoder(context, Locale("id", "ID"))
                @Suppress("DEPRECATION")
                val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    geocoder.getFromLocation(lat, lng, 1)
                } else {
                    geocoder.getFromLocation(lat, lng, 1)
                }
                val first = addresses?.firstOrNull()
                val label = first?.subLocality ?: first?.locality ?: first?.subAdminArea ?: first?.adminArea
                label?.take(80)?.ifBlank { "Area Sekitar" } ?: "Area Sekitar"
            } catch (_: Exception) {
                "Area Sekitar"
            }
        }

    fun haversineDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusM = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusM * c
    }

    fun formatDistance(meters: Double): String {
        return when {
            meters < 150.0 -> "< 150 m"
            meters < 1000.0 -> "${(meters / 10).roundToInt() * 10} m"
            else -> String.format(Locale("id", "ID"), "%.1f km", meters / 1000.0)
        }
    }
}
