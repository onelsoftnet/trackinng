package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.CircleMember
import com.example.data.model.DrivingStatus
import com.example.data.model.NetworkStatus
import com.example.ui.theme.SafetyEmerald
import com.example.ui.theme.SosCrimson
import com.example.ui.theme.StaleAmber
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun MemberAvatar(
  name: String,
  photoUrl: String?,
  isLive: Boolean,
  isSos: Boolean,
  isSimulated: Boolean = false,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  val ringColor = when {
    isSos -> SosCrimson
    isSimulated -> Color(0xFF8B5CF6)
    isLive -> SafetyEmerald
    else -> StaleAmber
  }
  val initials = name.split(" ")
    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
    .take(2)
    .joinToString("")
    .ifEmpty { "M" }

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .border(2.5.dp, ringColor, CircleShape)
      .background(MaterialTheme.colorScheme.primaryContainer),
    contentAlignment = Alignment.Center,
  ) {
    if (!photoUrl.isNullOrBlank()) {
      AsyncImage(
        model = photoUrl,
        contentDescription = "$name avatar",
        modifier = Modifier
          .fillMaxSize()
          .padding(2.dp)
          .clip(CircleShape),
        contentScale = ContentScale.Crop,
      )
    } else {
      Text(
        text = initials,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
fun GlassSurfaceCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  val container = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
  val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
  if (onClick != null) {
    Card(
      onClick = onClick,
      modifier = modifier,
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = container),
      border = border,
      elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) { content() }
  } else {
    Card(
      modifier = modifier,
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = container),
      border = border,
      elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) { content() }
  }
}

@Composable
fun LiveStatusPill(
  isLive: Boolean,
  isPaused: Boolean,
  isSos: Boolean = false,
  isSimulated: Boolean = false,
  tempShareMinutesLeft: Int = 0,
) {
  val (bg, fg, label, icon) = when {
    isSos -> Quad(SosCrimson, Color.White, "SOS ACTIVE", Icons.Rounded.Sos)
    isSimulated -> Quad(Color(0xFF7C3AED), Color.White, "SIMULATED", Icons.Rounded.RadioButtonChecked)
    isPaused -> Quad(StaleAmber.copy(alpha = 0.18f), StaleAmber, "Paused", Icons.Rounded.PauseCircle)
    tempShareMinutesLeft > 0 -> Quad(
      MaterialTheme.colorScheme.primaryContainer,
      MaterialTheme.colorScheme.primary,
      "Live • ${tempShareMinutesLeft}m",
      Icons.Rounded.Schedule,
    )
    isLive -> Quad(SafetyEmerald.copy(alpha = 0.16f), SafetyEmerald, "Live", Icons.Rounded.RadioButtonChecked)
    else -> Quad(StaleAmber.copy(alpha = 0.16f), StaleAmber, "Stale", Icons.Rounded.Schedule)
  }

  Surface(
    color = bg,
    shape = CircleShape,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = fg,
      )
    }
  }
}

@Composable
fun TelemetryBadgesRow(member: CircleMember) {
  val speedKmh = (member.speedMps * 3.6).toInt()
  val network = NetworkStatus.fromRaw(member.networkType)
  val driving = DrivingStatus.fromRaw(member.drivingStatus)

  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (driving == DrivingStatus.DRIVING || speedKmh >= 3) {
      TelemetryChip(
        icon = Icons.Rounded.DirectionsCar,
        text = "$speedKmh km/h",
      )
    }
    if (member.batteryPercent >= 0) {
      TelemetryChip(
        icon = Icons.Rounded.BatteryChargingFull,
        text = "${member.batteryPercent}%",
      )
    }
    if (network != NetworkStatus.HIDDEN) {
      TelemetryChip(
        icon = Icons.Rounded.Wifi,
        text = network.label,
      )
    }
  }
}

@Composable
fun TelemetryChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  text: String,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = MaterialTheme.shapes.extraSmall,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(13.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun CenteredLoadingState(message: String = "Syncing Circle…") {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun ErrorBannerCard(message: String) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .padding(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
  ) {
    Text(
      text = message,
      modifier = Modifier.padding(16.dp),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onErrorContainer,
    )
  }
}

fun formatRelativeTime(timestamp: Timestamp?): String {
  val date = timestamp?.toDate() ?: return "Just now"
  val diffSec = ((System.currentTimeMillis() - date.time) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 45 -> "Just now"
    diffSec < 3600 -> "${diffSec / 60}m ago"
    diffSec < 86400 -> "${diffSec / 3600}h ago"
    else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
  }
}

fun formatDuration(seconds: Long): String {
  val mins = (seconds / 60L).coerceAtLeast(1L)
  return if (mins >= 60L) {
    "${mins / 60L}h ${mins % 60L}m"
  } else {
    "${mins}m"
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
