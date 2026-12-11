package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertType
import com.example.data.model.CircleAlert
import com.example.data.model.ThemeMode
import com.example.data.model.TripRecord
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.location.DeviceLocationSample
import com.example.ui.components.OsmdroidMapView
import com.example.ui.components.formatDuration
import com.example.ui.components.formatRelativeTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityHubScreen(
  userProfile: UserProfile?,
  trips: List<TripRecord>,
  alerts: List<CircleAlert>,
  notifications: List<UserNotification>,
  activeTripId: String?,
  currentSample: DeviceLocationSample?,
  themeMode: ThemeMode,
  onToggleDrivingConsent: (Boolean) -> Unit,
  onStartManualTrip: () -> Unit,
  onEndActiveTrip: () -> Unit,
  onResolveAlert: (String) -> Unit,
  onMarkNotificationRead: (String) -> Unit,
  onFocusMapCoord: (Double, Double) -> Unit,
) {
  var tabIndex by remember { mutableIntStateOf(0) }
  var selectedTrip by remember { mutableStateOf<TripRecord?>(null) }

  Scaffold(
    topBar = {
      TopAppBar(title = { Text("Activity & Safety") })
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
    ) {
      SingleChoiceSegmentedButtonRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      ) {
        SegmentedButton(
          selected = tabIndex == 0,
          onClick = { tabIndex = 0 },
          shape = SegmentedButtonDefaults.itemShape(0, 2),
          modifier = Modifier.testTag("tab_driving_trips"),
        ) { Text("Driving & Trips") }
        SegmentedButton(
          selected = tabIndex == 1,
          onClick = { tabIndex = 1 },
          shape = SegmentedButtonDefaults.itemShape(1, 2),
          modifier = Modifier.testTag("tab_alerts_feed"),
        ) { Text("Alerts (${alerts.count { !it.resolved }})") }
      }

      if (tabIndex == 0) {
        val drivingConsent = userProfile?.drivingDetectionEnabled == true
        val speedKmh = ((currentSample?.speedMps ?: 0.0) * 3.6).toInt()
        val activeTrip = trips.firstOrNull { it.id == activeTripId } ?: trips.firstOrNull { it.status == "ACTIVE" }

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = MaterialTheme.shapes.large,
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                      Text("Driving Activity & Insights", style = MaterialTheme.typography.titleMedium)
                      Text(
                        text = if (drivingConsent) "Consent active • Current speed: $speedKmh km/h" else "Disabled until you consent",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  Switch(
                    checked = drivingConsent,
                    onCheckedChange = onToggleDrivingConsent,
                    modifier = Modifier.testTag("driving_consent_switch"),
                  )
                }

                if (drivingConsent) {
                  if (activeTrip == null) {
                    Button(
                      onClick = onStartManualTrip,
                      modifier = Modifier.fillMaxWidth().testTag("start_trip_button"),
                    ) {
                      Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                      Spacer(Modifier.width(8.dp))
                      Text("Start Recording Trip")
                    }
                  } else {
                    Card(
                      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                    ) {
                      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Active Trip in Progress", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                          "${"%.2f".format(activeTrip.distanceMeters / 1000.0)} km • Avg ${activeTrip.avgSpeedKmh.toInt()} km/h • Max ${activeTrip.maxSpeedKmh.toInt()} km/h • ETA ${activeTrip.etaMinutes}m",
                          style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                          onClick = onEndActiveTrip,
                          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                          modifier = Modifier.fillMaxWidth().testTag("end_trip_button"),
                        ) {
                          Icon(Icons.Rounded.Stop, contentDescription = null)
                          Spacer(Modifier.width(8.dp))
                          Text("End & Save Trip")
                        }
                      }
                    }
                  }
                } else {
                  Text(
                    text = "KinCircle only collects speed, distance, and route paths when you turn on Driving Activity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          val previewTrip = selectedTrip ?: activeTrip ?: trips.firstOrNull()
          if (previewTrip != null) {
            item {
              Card(shape = MaterialTheme.shapes.large) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      "Route Preview: ${previewTrip.startLabel} → ${previewTrip.endLabel}",
                      style = MaterialTheme.typography.titleMedium,
                    )
                  }
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(170.dp)
                      .clip(MaterialTheme.shapes.medium),
                  ) {
                    OsmdroidMapView(
                      members = emptyList(),
                      places = emptyList(),
                      activeTrip = previewTrip,
                      focusCoordinate = previewTrip.endLat.takeIf { it != 0.0 }?.let { it to previewTrip.endLng },
                      focusNonce = previewTrip.id.hashCode(),
                      themeMode = themeMode,
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                }
              }
            }
          }

          item {
            Text("Journey History (${trips.size})", style = MaterialTheme.typography.titleMedium)
          }

          if (trips.isEmpty()) {
            item {
              Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.Rounded.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text("No journeys recorded yet", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Start a trip or enable automatic driving detection to view distance, speed, and route history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          } else {
            items(trips, key = { it.id }) { trip ->
              Card(
                onClick = { selectedTrip = trip },
                shape = MaterialTheme.shapes.medium,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${trip.driverName} • ${trip.startLabel} → ${trip.endLabel}", style = MaterialTheme.typography.titleMedium)
                    Surface(
                      color = if (trip.status == "ACTIVE") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                      shape = MaterialTheme.shapes.extraSmall,
                    ) {
                      Text(
                        text = trip.status,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                      )
                    }
                  }
                  Text(
                    text = "${"%.2f".format(trip.distanceMeters / 1000.0)} km • ${formatDuration(trip.durationSeconds)} • Avg ${trip.avgSpeedKmh.toInt()} km/h • Max ${trip.maxSpeedKmh.toInt()} km/h",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (trip.safetyNote.isNotBlank()) {
                    Text(
                      text = "${trip.safetyNote} • ${formatRelativeTime(trip.startedAt)}",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
          item { Spacer(Modifier.height(24.dp)) }
        }
      } else {
        AlertsFeedList(
          alerts = alerts,
          notifications = notifications,
          onResolveAlert = onResolveAlert,
          onMarkNotificationRead = onMarkNotificationRead,
          onFocusMapCoord = onFocusMapCoord,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterScreen(
  alerts: List<CircleAlert>,
  notifications: List<UserNotification>,
  onBack: () -> Unit,
  onResolveAlert: (String) -> Unit,
  onMarkNotificationRead: (String) -> Unit,
  onFocusMapCoord: (Double, Double) -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Notification Center") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("notifications_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
      AlertsFeedList(
        alerts = alerts,
        notifications = notifications,
        onResolveAlert = onResolveAlert,
        onMarkNotificationRead = onMarkNotificationRead,
        onFocusMapCoord = onFocusMapCoord,
      )
    }
  }
}

@Composable
private fun AlertsFeedList(
  alerts: List<CircleAlert>,
  notifications: List<UserNotification>,
  onResolveAlert: (String) -> Unit,
  onMarkNotificationRead: (String) -> Unit,
  onFocusMapCoord: (Double, Double) -> Unit,
) {
  if (alerts.isEmpty() && notifications.isEmpty()) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text("All quiet in your Circle", style = MaterialTheme.typography.titleLarge)
        Text(
          "Place arrivals, check-ins, and SOS alerts will appear here.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (alerts.isNotEmpty()) {
      item { Text("Circle Alerts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
      items(alerts, key = { "alert_${it.id}" }) { alert ->
        val isSos = alert.alertType == AlertType.SOS.name
        Card(
          colors = CardDefaults.cardColors(
            containerColor = if (isSos && !alert.resolved) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
          ),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = if (isSos) Icons.Rounded.Sos else Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = if (isSos) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Text(alert.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              }
              Text(formatRelativeTime(alert.createdAt), style = MaterialTheme.typography.labelSmall)
            }
            Text(alert.message, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (alert.latitude != 0.0 || alert.longitude != 0.0) {
                OutlinedButton(onClick = { onFocusMapCoord(alert.latitude, alert.longitude) }) {
                  Text("View on Map")
                }
              }
              if (!alert.resolved) {
                TextButton(onClick = { onResolveAlert(alert.id) }) {
                  Text("Mark Resolved")
                }
              }
            }
          }
        }
      }
    }

    if (notifications.isNotEmpty()) {
      item { Text("Personal Reminders", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
      items(notifications, key = { "notif_${it.id}" }) { item ->
        Card(
          onClick = { if (!item.readFlag) onMarkNotificationRead(item.id) },
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(item.title, style = MaterialTheme.typography.titleMedium)
              Text(item.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!item.readFlag) {
              Text("NEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(24.dp)) }
  }
}
