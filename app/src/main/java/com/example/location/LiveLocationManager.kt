package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

data class LocationCheckIn(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val placeLabel: String
)

object LiveLocationManager {
    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<LocationCheckIn> {
        if (!hasLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission not granted."))
        }
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val location: Location? = client.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                cts.token
            ).await() ?: client.lastLocation.await()

            if (location == null) {
                return Result.failure(IllegalStateException("GPS signal unavailable right now."))
            }

            val label = resolveAddressLabel(context, location.latitude, location.longitude)
            Result.success(
                LocationCheckIn(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy.toDouble(),
                    placeLabel = label
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveAddressLabel(
        context: Context,
        lat: Double,
        lng: Double
    ): String = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) {
                return@withContext String.format(Locale.US, "%.4f, %.4f", lat, lng)
            }
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                null
            } else {
                geocoder.getFromLocation(lat, lng, 1)
            }
            val addr = addresses?.firstOrNull()
            val parts = listOfNotNull(
                addr?.featureName?.takeIf { it.length > 2 },
                addr?.subLocality ?: addr?.locality
            ).distinct()
            if (parts.isNotEmpty()) {
                parts.joinToString(", ").take(110)
            } else {
                String.format(Locale.US, "%.4f, %.4f", lat, lng)
            }
        } catch (_: Exception) {
            String.format(Locale.US, "%.4f, %.4f", lat, lng)
        }
    }
}
