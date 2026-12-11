package com.example.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

/**
 * Optional, explicit-opt-in experimental accelerometer spike monitor.
 * Prompts the user with a safety check-in on high sudden acceleration (>= 32 m/s^2, ~3.3G).
 * Never auto-triggers 911 and explicitly discloses hardware limitations.
 */
class CrashDetectionMonitor(context: Context) {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

  val isSensorAvailable: Boolean = accelerometer != null

  fun observeHighImpactCues(thresholdMps2: Float = 32f): Flow<Float> = callbackFlow {
    val sensor = accelerometer
    val manager = sensorManager
    if (sensor == null || manager == null) {
      close()
      return@callbackFlow
    }
    var lastTriggerMs = 0L
    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val magnitude = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()
        if (magnitude >= thresholdMps2 && now - lastTriggerMs > 30_000L) {
          lastTriggerMs = now
          trySend(magnitude)
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    awaitClose {
      manager.unregisterListener(listener)
    }
  }
}
