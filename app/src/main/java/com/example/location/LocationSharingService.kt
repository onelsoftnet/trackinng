package com.example.location

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object KinCircleNotificationHelper {
  const val CHANNEL_LOCATION = "kincircle_live_sharing"
  const val CHANNEL_ALERTS = "kincircle_safety_alerts"
  const val FOREGROUND_NOTIFICATION_ID = 4101

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val locationChannel = NotificationChannel(
        CHANNEL_LOCATION,
        context.getString(R.string.location_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = context.getString(R.string.location_channel_desc)
        setShowBadge(false)
      }
      val alertsChannel = NotificationChannel(
        CHANNEL_ALERTS,
        context.getString(R.string.alerts_channel_name),
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = context.getString(R.string.alerts_channel_desc)
      }
      manager.createNotificationChannel(locationChannel)
      manager.createNotificationChannel(alertsChannel)
    }
  }

  fun postSafetyNotification(
    context: Context,
    id: Int,
    title: String,
    body: String,
    isUrgent: Boolean = false,
  ) {
    ensureChannels(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      id,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(if (isUrgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    NotificationManagerCompat.from(context).notify(id, notification)
  }
}

class LocationSharingService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }
    val circleName = intent?.getStringExtra(EXTRA_CIRCLE_NAME) ?: "your Circle"
    KinCircleNotificationHelper.ensureChannels(this)
    val notification = buildOngoingNotification(circleName)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        KinCircleNotificationHelper.FOREGROUND_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
      )
    } else {
      startForeground(KinCircleNotificationHelper.FOREGROUND_NOTIFICATION_ID, notification)
    }
    return START_STICKY
  }

  private fun buildOngoingNotification(circleName: String): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pendingOpen = PendingIntent.getActivity(
      this,
      0,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return NotificationCompat.Builder(this, KinCircleNotificationHelper.CHANNEL_LOCATION)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("KinCircle live sharing active")
      .setContentText("Sharing your live location with $circleName. Tap to pause anytime.")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(pendingOpen)
      .build()
  }

  companion object {
    const val ACTION_START = "com.example.location.START"
    const val ACTION_STOP = "com.example.location.STOP"
    const val EXTRA_CIRCLE_NAME = "circle_name"

    fun start(context: Context, circleName: String) {
      val hasLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
      if (!hasLocation) return
      val intent = Intent(context, LocationSharingService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_CIRCLE_NAME, circleName)
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, LocationSharingService::class.java).apply {
        action = ACTION_STOP
      }
      context.stopService(intent)
    }
  }
}
