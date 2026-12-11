package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Looper
import com.example.data.model.NetworkStatus
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DeviceLocationSample(
  val latitude: Double,
  val longitude: Double,
  val accuracyMeters: Double,
  val speedMps: Double,
  val bearingDeg: Double,
  val timestampMs: Long,
)

class LocationTracker(private val context: Context) {
  private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

  @SuppressLint("MissingPermission")
  fun locationUpdates(highAccuracy: Boolean): Flow<DeviceLocationSample> = callbackFlow {
    val intervalMs = if (highAccuracy) 8_000L else 25_000L
    val minIntervalMs = if (highAccuracy) 4_000L else 12_000L
    val priority = if (highAccuracy) {
      Priority.PRIORITY_HIGH_ACCURACY
    } else {
      Priority.PRIORITY_BALANCED_POWER_ACCURACY
    }

    val request = LocationRequest.Builder(priority, intervalMs)
      .setMinUpdateIntervalMillis(minIntervalMs)
      .setMinUpdateDistanceMeters(if (highAccuracy) 5f else 15f)
      .build()

    // Seed with last known location immediately when available
    fusedClient.lastLocation.addOnSuccessListener { loc: Location? ->
      if (loc != null) {
        trySend(loc.toSample())
      }
    }

    val callback = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        result.lastLocation?.let { loc ->
          trySend(loc.toSample())
        }
      }
    }

    fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
    awaitClose {
      fusedClient.removeLocationUpdates(callback)
    }
  }

  private fun Location.toSample(): DeviceLocationSample = DeviceLocationSample(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy.toDouble() else 25.0,
    speedMps = if (hasSpeed()) speed.toDouble().coerceAtLeast(0.0) else 0.0,
    bearingDeg = if (hasBearing()) bearing.toDouble().coerceIn(0.0, 360.0) else 0.0,
    timestampMs = time.takeIf { it > 0 } ?: System.currentTimeMillis(),
  )

  fun readBatteryPercent(): Long {
    return try {
      val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
      val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
      if (prop in 0..100) {
        prop.toLong()
      } else {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().toLong() else -1L
      }
    } catch (_: Exception) {
      -1L
    }
  }

  fun readNetworkStatus(): NetworkStatus {
    return try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return NetworkStatus.OFFLINE
      val active = cm.activeNetwork ?: return NetworkStatus.OFFLINE
      val caps = cm.getNetworkCapabilities(active) ?: return NetworkStatus.OFFLINE
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkStatus.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus.CELLULAR
        else -> NetworkStatus.OFFLINE
      }
    } catch (_: Exception) {
      NetworkStatus.OFFLINE
    }
  }
}

fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
  val r = 6371000.0
  val dLat = Math.toRadians(lat2 - lat1)
  val dLng = Math.toRadians(lng2 - lng1)
  val a = sin(dLat / 2).pow(2) +
    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
  val c = 2 * atan2(sqrt(a), sqrt(1 - a))
  return r * c
}
