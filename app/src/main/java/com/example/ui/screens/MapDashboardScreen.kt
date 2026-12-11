package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Circle
import com.example.data.model.CircleMember
import com.example.data.model.DrivingStatus
import com.example.data.model.NetworkStatus
import com.example.data.model.SavedPlace
import com.example.data.model.ThemeMode
import com.example.data.model.TripRecord
import com.example.data.model.UserProfile
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.MemberAvatar
import com.example.ui.components.OsmdroidMapView
import com.example.ui.components.TelemetryBadgesRow
import com.example.ui.components.formatDuration
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.SosCrimson
import kotlin.math.roundToInt

@Composable
fun MapDashboardScreen(
  circles: List<Circle>,
  activeCircle: Circle?,
  members: List<CircleMember>,
  places: List<SavedPlace>,
  activeTrip: TripRecord?,
  userProfile: UserProfile?,
  currentUserId: String,
  hasLocationPermission: Boolean,
  unreadAlertCount: Int,
  themeMode: ThemeMode,
  simulatedDemoMode: Boolean,
  initialFocusCoord: Pair<Double, Double>?,
  onSelectCircle: (String) -> Unit,
  onRequestLocationPermission: () -> Unit,
  onToggleSharing: (Boolean) -> Unit,
  onOpenMembers: () -> Unit,
  onOpenMemberDetail: (String) -> Unit,
  onOpenChat: () -> Unit,
  onOpenSos: () -> Unit,
  onOpenNotifications: () -> Unit,
  onAddCircle: () -> Unit,
) {
  var circleMenuExpanded by remember { mutableStateOf(false) }
  var selectedMemberId by remember { mutableStateOf<String?>(currentUserId) }
  var focusCoordinate by remember(initialFocusCoord) {
    mutableStateOf(initialFocusCoord)
  }
  var focusNonce by remember { mutableIntStateOf(0) }

  val myMember = members.firstOrNull { it.userId == currentUserId }
  val selectedMember = members.firstOrNull { it.userId == selectedMemberId } ?: myMember ?: members.firstOrNull()
  val isSharingActive = userProfile?.sharingEnabled == true && myMember?.sharingPaused != true

  Box(modifier = Modifier.fillMaxSize()) {
    OsmdroidMapView(
      members = members,
      places = places,
      activeTrip = activeTrip,
      focusCoordinate = focusCoordinate ?: members.firstOrNull { it.hasValidCoordinates() }?.let { it.latitude to it.longitude },
      focusNonce = focusNonce,
      themeMode = themeMode,
      modifier = Modifier.fillMaxSize(),
      onMemberClick = { member ->
        selectedMemberId = member.userId
        if (member.hasValidCoordinates()) {
          focusCoordinate = member.latitude to member.longitude
          focusNonce++
        }
      },
    )

    // Top Floating Glassmorphic Bar
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Circle Switcher Pill
        Box {
          GlassSurfaceCard(
            onClick = { circleMenuExpanded = true },
            modifier = Modifier.testTag("circle_switcher_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.Group,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = activeCircle?.name ?: "My Circle",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Icon(Icons.Rounded.ExpandMore, contentDescription = "Switch Circle", modifier = Modifier.size(18.dp))
            }
          }

          DropdownMenu(
            expanded = circleMenuExpanded,
            onDismissRequest = { circleMenuExpanded = false },
          ) {
            circles.forEach { circle ->
              DropdownMenuItem(
                text = { Text(circle.name) },
                onClick = {
                  circleMenuExpanded = false
                  onSelectCircle(circle.id)
                },
              )
            }
            DropdownMenuItem(
              text = { Text("+ Create or Join Circle", color = MaterialTheme.colorScheme.primary) },
              onClick = {
                circleMenuExpanded = false
                onAddCircle()
              },
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Notification Center Bell
          GlassSurfaceCard(onClick = onOpenNotifications, modifier = Modifier.testTag("notifications_bell_button")) {
            Box(modifier = Modifier.padding(10.dp)) {
              BadgedBox(
                badge = {
                  if (unreadAlertCount > 0) {
                    Badge { Text(unreadAlertCount.coerceAtMost(9).toString()) }
                  }
                },
              ) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Notification Center")
              }
            }
          }

          // Quick SOS Pill
          Surface(
            onClick = onOpenSos,
            color = SosCrimson,
            shape = CircleShape,
            shadowElevation = 6.dp,
            modifier = Modifier.testTag("dashboard_sos_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(Icons.Rounded.Sos, contentDescription = "Emergency SOS", tint = Color.White, modifier = Modifier.size(18.dp))
              Text("SOS", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Live Sharing Status & Permission Banner
      AnimatedVisibility(visible = !hasLocationPermission) {
        GlassSurfaceCard(onClick = onRequestLocationPermission) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
              Column {
                Text("Location permission needed", style = MaterialTheme.typography.labelLarge)
                Text("Tap to enable live GPS sharing with your Circle.", style = MaterialTheme.typography.bodyMedium)
              }
            }
            Text("Enable", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      if (simulatedDemoMode) {
        Surface(
          color = Color(0xFF7C3AED).copy(alpha = 0.92f),
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            text = "DEMO PREVIEW: Simulated family markers shown alongside your real GPS",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
          )
        }
      }

      // Floating Member Avatars Strip
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(members, key = { it.userId }) { member ->
          val isSelected = selectedMember?.userId == member.userId
          val isLive = member.isLive()
          GlassSurfaceCard(
            onClick = {
              selectedMemberId = member.userId
              if (member.hasValidCoordinates()) {
                focusCoordinate = member.latitude to member.longitude
                focusNonce++
              }
            },
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MemberAvatar(
                name = member.displayName,
                photoUrl = member.photoUrl,
                isLive = isLive,
                isSos = member.sosActive,
                isSimulated = member.simulatedDemo,
                size = 34.dp,
              )
              Column {
                Text(
                  text = member.displayName.substringBefore(" "),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (member.sosActive) "SOS!" else if (member.sharingPaused) "Paused" else if (isLive) "Live" else "Stale",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        item {
          GlassSurfaceCard(
            onClick = onOpenMembers,
            modifier = Modifier.testTag("quick_invite_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text("Invite", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
          }
        }
      }
    }

    // Floating Right Controls (Center, Pause/Resume, Chat)
    Column(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = 14.dp, bottom = if (selectedMember != null) 210.dp else 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.End,
    ) {
      SmallFloatingActionButton(
        onClick = { onToggleSharing(!isSharingActive) },
        containerColor = if (isSharingActive) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.testTag("toggle_sharing_fab"),
      ) {
        Icon(
          imageVector = if (isSharingActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = if (isSharingActive) "Pause location sharing" else "Resume location sharing",
        )
      }

      SmallFloatingActionButton(
        onClick = {
          myMember?.takeIf { it.hasValidCoordinates() }?.let {
            focusCoordinate = it.latitude to it.longitude
            focusNonce++
          } ?: onRequestLocationPermission()
        },
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("center_my_location_fab"),
      ) {
        Icon(Icons.Rounded.MyLocation, contentDescription = "Center on my location")
      }

      FloatingActionButton(
        onClick = onOpenChat,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("open_circle_chat_fab"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Open Circle Chat")
      }
    }

    // Bottom Selected Member Sheet
    if (selectedMember != null) {
      val nowMs = System.currentTimeMillis()
      val isLive = selectedMember.isLive(nowMs)
      val tempMinutes = if (selectedMember.isTempShareActive(nowMs)) {
        ((selectedMember.tempShareExpiresAtMs - nowMs) / 60_000L).toInt().coerceAtLeast(1)
      } else 0

      GlassSurfaceCard(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 12.dp)
          .clickable { onOpenMemberDetail(selectedMember.userId) }
          .testTag("selected_member_bottom_card"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              MemberAvatar(
                name = selectedMember.displayName,
                photoUrl = selectedMember.photoUrl,
                isLive = isLive,
                isSos = selectedMember.sosActive,
                isSimulated = selectedMember.simulatedDemo,
                size = 48.dp,
              )
              Column {
                Text(
                  text = selectedMember.displayName,
                  style = MaterialTheme.typography.titleLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = buildString {
                    if (selectedMember.placeLabel.isNotBlank()) append("${selectedMember.placeLabel} • ")
                    append("Updated ${formatRelativeTime(selectedMember.lastLocationUpdatedAt)}")
                    if (selectedMember.accuracyMeters > 0) append(" • ±${selectedMember.accuracyMeters.toInt()}m")
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            LiveStatusPill(
              isLive = isLive,
              isPaused = selectedMember.sharingPaused,
              isSos = selectedMember.sosActive,
              isSimulated = selectedMember.simulatedDemo,
              tempShareMinutesLeft = tempMinutes,
            )
          }

          TelemetryBadgesRow(member = selectedMember)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            FilledTonalButton(
              onClick = { onOpenMemberDetail(selectedMember.userId) },
              modifier = Modifier.weight(1f).testTag("member_details_button"),
            ) {
              Text("Details & Trips")
            }
            Button(
              onClick = onOpenChat,
              modifier = Modifier.weight(1f).testTag("member_message_button"),
            ) {
              Text("Message Circle")
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberDetailScreen(
  member: CircleMember?,
  trips: List<TripRecord>,
  onBack: () -> Unit,
  onOpenChat: () -> Unit,
  onSendCheckIn: () -> Unit,
  onFocusOnMap: (Double, Double) -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(member?.displayName ?: "Member Details") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("member_detail_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    if (member == null) {
      Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text("Member not found in this Circle.")
      }
      return@Scaffold
    }

    val isLive = member.isLive()
    val memberTrips = trips.filter { it.userId == member.userId }
    val speedKmh = (member.speedMps * 3.6).roundToInt()
    val compass = bearingToCompass(member.bearingDeg)

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Card(shape = MaterialTheme.shapes.large) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MemberAvatar(
            name = member.displayName,
            photoUrl = member.photoUrl,
            isLive = isLive,
            isSos = member.sosActive,
            isSimulated = member.simulatedDemo,
            size = 64.dp,
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            Text(member.displayName, style = MaterialTheme.typography.headlineMedium)
            LiveStatusPill(
              isLive = isLive,
              isPaused = member.sharingPaused,
              isSos = member.sosActive,
              isSimulated = member.simulatedDemo,
            )
            Text(
              text = "Last updated ${formatRelativeTime(member.lastLocationUpdatedAt)}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Card(shape = MaterialTheme.shapes.medium) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Live Telemetry", style = MaterialTheme.typography.titleMedium)
          DetailMetricRow("Status", DrivingStatus.fromRaw(member.drivingStatus).label)
          DetailMetricRow("Speed & Heading", if (speedKmh > 0) "$speedKmh km/h • $compass (${member.bearingDeg.toInt()}°)" else "Stationary")
          DetailMetricRow("GPS Accuracy", if (member.accuracyMeters > 0) "±${member.accuracyMeters.toInt()} meters" else "Unavailable")
          DetailMetricRow("Battery", if (member.batteryPercent >= 0) "${member.batteryPercent}%" else "Not shared")
          DetailMetricRow("Connectivity", NetworkStatus.fromRaw(member.networkType).label)
          if (member.placeLabel.isNotBlank()) {
            DetailMetricRow("Saved Place", member.placeLabel)
          }
          if (member.hasValidCoordinates()) {
            DetailMetricRow(
              "Coordinates",
              "%.4f, %.4f".format(java.util.Locale.US, member.latitude, member.longitude),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (member.hasValidCoordinates()) {
          OutlinedButton(
            onClick = { onFocusOnMap(member.latitude, member.longitude) },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.GpsFixed, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("View on Map")
          }
        }
        Button(
          onClick = onOpenChat,
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
          Spacer(Modifier.width(6.dp))
          Text("Circle Chat")
        }
      }

      FilledTonalButton(
        onClick = onSendCheckIn,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Send Safety Check-In")
      }

      Text("Recent Journeys (${memberTrips.size})", style = MaterialTheme.typography.titleMedium)
      if (memberTrips.isEmpty()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
          Text(
            text = "No recorded trips yet. Driving trips are recorded only when driving detection consent is enabled.",
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        memberTrips.take(5).forEach { trip ->
          Card(shape = MaterialTheme.shapes.medium) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                  Text("${trip.startLabel} → ${trip.endLabel}", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "${"%.1f".format(trip.distanceMeters / 1000.0)} km • ${formatDuration(trip.durationSeconds)} • Avg ${trip.avgSpeedKmh.toInt()} km/h",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.labelLarge)
  }
}

private fun bearingToCompass(deg: Double): String {
  val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
  val idx = (((deg + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)
  return dirs[idx]
}
