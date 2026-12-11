package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class SharingPermissionMode(val label: String) {
  LIVE("Live GPS"),
  APPROXIMATE("Approximate"),
  PAUSED("Paused");

  companion object {
    fun fromRaw(raw: String?): SharingPermissionMode =
      entries.firstOrNull { it.name == raw } ?: LIVE
  }
}

enum class DrivingStatus(val label: String) {
  STATIONARY("Stationary"),
  WALKING("Walking"),
  DRIVING("Driving"),
  PAUSED("Sharing Paused");

  companion object {
    fun fromRaw(raw: String?): DrivingStatus =
      entries.firstOrNull { it.name == raw } ?: STATIONARY
  }
}

enum class NetworkStatus(val label: String) {
  WIFI("Wi-Fi"),
  CELLULAR("Cellular"),
  OFFLINE("Offline"),
  HIDDEN("Hidden");

  companion object {
    fun fromRaw(raw: String?): NetworkStatus =
      entries.firstOrNull { it.name == raw } ?: HIDDEN
  }
}

enum class PlaceCategory(val label: String) {
  HOME("Home"),
  SCHOOL("School"),
  WORK("Workplace"),
  GYM("Gym"),
  CUSTOM("Custom");

  companion object {
    fun fromRaw(raw: String?): PlaceCategory =
      entries.firstOrNull { it.name == raw } ?: CUSTOM
  }
}

enum class MessageType {
  TEXT,
  LOCATION_PIN,
  CHECK_IN,
  SOS;

  companion object {
    fun fromRaw(raw: String?): MessageType =
      entries.firstOrNull { it.name == raw } ?: TEXT
  }
}

enum class AlertType(val label: String) {
  ARRIVAL("Arrival"),
  DEPARTURE("Departure"),
  SOS("SOS Emergency"),
  CHECK_IN("Check-In"),
  CRASH_POSSIBLE("Motion Check-In");

  companion object {
    fun fromRaw(raw: String?): AlertType =
      entries.firstOrNull { it.name == raw } ?: CHECK_IN
  }
}

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  val phone: String = "",
  val photoUrl: String = "",
  val sharingEnabled: Boolean = false,
  val drivingDetectionEnabled: Boolean = false,
  val crashDetectionEnabled: Boolean = false,
  val shareBatteryAndNetwork: Boolean = false,
  val historyRetentionHours: Long = 168L,
  val activeCircleId: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EmergencyContact(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val phone: String = "",
  val relationship: String = "",
  val notifyOnSos: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
  @DocumentId val id: String = "",
  val userId: String = "",
  val circleId: String = "",
  val type: String = "SYSTEM",
  val title: String = "",
  val body: String = "",
  val readFlag: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Circle(
  @DocumentId val id: String = "",
  val name: String = "",
  val description: String = "",
  val ownerId: String = "",
  val inviteCode: String = "",
  val lastJoinCode: String = "",
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CircleMember(
  @DocumentId val id: String = "",
  val userId: String = "",
  val circleId: String = "",
  val memberUids: List<String> = emptyList(),
  val displayName: String = "",
  val photoUrl: String = "",
  val role: String = "MEMBER",
  val sharingPaused: Boolean = true,
  val locationPermissionMode: String = SharingPermissionMode.PAUSED.name,
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val accuracyMeters: Double = 0.0,
  val speedMps: Double = 0.0,
  val bearingDeg: Double = 0.0,
  val batteryPercent: Long = -1L,
  val networkType: String = NetworkStatus.HIDDEN.name,
  val placeLabel: String = "",
  val drivingStatus: String = DrivingStatus.PAUSED.name,
  val sosActive: Boolean = false,
  val tempShareExpiresAtMs: Long = 0L,
  @ServerTimestamp val lastLocationUpdatedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
  val simulatedDemo: Boolean = false,
) {
  fun hasValidCoordinates(): Boolean =
    latitude != 0.0 || longitude != 0.0

  fun isLive(nowMs: Long = System.currentTimeMillis()): Boolean {
    if (sharingPaused || locationPermissionMode == SharingPermissionMode.PAUSED.name) return false
    val updatedMs = lastLocationUpdatedAt?.toDate()?.time ?: return false
    return (nowMs - updatedMs) <= 180_000L
  }

  fun isTempShareActive(nowMs: Long = System.currentTimeMillis()): Boolean =
    tempShareExpiresAtMs > nowMs
}

@Keep
@IgnoreExtraProperties
data class SavedPlace(
  @DocumentId val id: String = "",
  val circleId: String = "",
  val createdBy: String = "",
  val memberUids: List<String> = emptyList(),
  val name: String = "",
  val category: String = PlaceCategory.CUSTOM.name,
  val address: String = "",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val radiusMeters: Long = 200L,
  val notifyArrival: Boolean = true,
  val notifyDeparture: Boolean = true,
  val alertRecipientUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TripRecord(
  @DocumentId val id: String = "",
  val circleId: String = "",
  val userId: String = "",
  val driverName: String = "",
  val memberUids: List<String> = emptyList(),
  val status: String = "COMPLETED",
  val startLabel: String = "",
  val endLabel: String = "",
  val startLat: Double = 0.0,
  val startLng: Double = 0.0,
  val endLat: Double = 0.0,
  val endLng: Double = 0.0,
  val routePointsEncoded: String = "",
  val distanceMeters: Double = 0.0,
  val durationSeconds: Long = 0L,
  val avgSpeedKmh: Double = 0.0,
  val maxSpeedKmh: Double = 0.0,
  val etaMinutes: Long = 0L,
  val safetyNote: String = "",
  @ServerTimestamp val startedAt: Timestamp? = null,
  @ServerTimestamp val endedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun decodeRoutePoints(): List<Pair<Double, Double>> {
    if (routePointsEncoded.isBlank()) return emptyList()
    return routePointsEncoded.split(";").mapNotNull { pair ->
      val parts = pair.split(",")
      if (parts.size == 2) {
        val lat = parts[0].toDoubleOrNull()
        val lng = parts[1].toDoubleOrNull()
        if (lat != null && lng != null) lat to lng else null
      } else null
    }
  }
}

@Keep
@IgnoreExtraProperties
data class CircleMessage(
  @DocumentId val id: String = "",
  val circleId: String = "",
  val senderId: String = "",
  val senderName: String = "",
  val senderPhotoUrl: String = "",
  val memberUids: List<String> = emptyList(),
  val text: String = "",
  val messageType: String = MessageType.TEXT.name,
  val sharedLat: Double? = null,
  val sharedLng: Double? = null,
  val sharedPlaceName: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CircleAlert(
  @DocumentId val id: String = "",
  val circleId: String = "",
  val actorId: String = "",
  val actorName: String = "",
  val memberUids: List<String> = emptyList(),
  val alertType: String = AlertType.CHECK_IN.name,
  val title: String = "",
  val message: String = "",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val resolved: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun encodeRoutePoints(points: List<Pair<Double, Double>>): String {
  val trimmed = if (points.size > 160) {
    val step = (points.size / 160).coerceAtLeast(1)
    points.filterIndexed { idx, _ -> idx % step == 0 || idx == points.lastIndex }
  } else points
  return trimmed.joinToString(";") { (lat, lng) ->
    "%.5f,%.5f".format(java.util.Locale.US, lat, lng)
  }.take(11900)
}
