package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesManager
import com.example.data.model.AlertType
import com.example.data.model.Circle
import com.example.data.model.CircleAlert
import com.example.data.model.CircleMember
import com.example.data.model.CircleMessage
import com.example.data.model.DrivingStatus
import com.example.data.model.EmergencyContact
import com.example.data.model.MessageType
import com.example.data.model.NetworkStatus
import com.example.data.model.PlaceCategory
import com.example.data.model.SavedPlace
import com.example.data.model.SharingPermissionMode
import com.example.data.model.ThemeMode
import com.example.data.model.TripRecord
import com.example.data.model.UiState
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.data.model.encodeRoutePoints
import com.example.data.remote.KinCircleRepository
import com.example.location.CrashDetectionMonitor
import com.example.location.DeviceLocationSample
import com.example.location.LocationTracker
import com.example.location.haversineMeters
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.roundToLong

@OptIn(ExperimentalCoroutinesApi::class)
class KinCircleViewModel(
  private val repository: KinCircleRepository,
  private val preferences: PreferencesManager,
  private val locationTracker: LocationTracker,
  private val crashMonitor: CrashDetectionMonitor,
  val currentUserId: String,
  private val initialDisplayName: String,
  private val initialEmail: String?,
  private val initialPhotoUrl: String?,
  private val onPostLocalNotification: (Int, String, String, Boolean) -> Unit,
  private val onForegroundServiceChange: (Boolean, String) -> Unit,
) : ViewModel() {

  private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val userProfileState: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile(currentUserId).toUiState("profile")

  val circlesState: StateFlow<UiState<List<Circle>>> =
    repository.observeCircles(currentUserId).toUiState("circles")

  val emergencyContactsState: StateFlow<UiState<List<EmergencyContact>>> =
    repository.observeEmergencyContacts(currentUserId).toUiState("emergency contacts")

  val notificationsState: StateFlow<UiState<List<UserNotification>>> =
    repository.observeUserNotifications(currentUserId).toUiState("notifications")

  val themeMode: StateFlow<ThemeMode> = preferences.themeMode
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ThemeMode.SYSTEM)

  val simulatedDemoMode: StateFlow<Boolean> = preferences.simulatedDemoMode
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

  val checkInReminderMinutes: StateFlow<Int> = preferences.checkInReminderMinutes
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

  private val _selectedCircleId = MutableStateFlow<String?>(null)

  val activeCircle: StateFlow<Circle?> = combine(
    circlesState,
    userProfileState,
    _selectedCircleId,
  ) { circlesUi, profileUi, explicitId ->
    val circles = (circlesUi as? UiState.Success)?.data.orEmpty()
    val profileCircleId = (profileUi as? UiState.Success)?.data?.activeCircleId
    val targetId = explicitId ?: profileCircleId
    circles.firstOrNull { it.id == targetId } ?: circles.firstOrNull()
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

  val membersState: StateFlow<UiState<List<CircleMember>>> = activeCircle
    .flatMapLatest { circle ->
      if (circle == null) flowOf(emptyList())
      else repository.observeCircleMembers(circle.id, currentUserId)
    }
    .toUiState("members")

  val placesState: StateFlow<UiState<List<SavedPlace>>> = activeCircle
    .flatMapLatest { circle ->
      if (circle == null) flowOf(emptyList())
      else repository.observeSavedPlaces(circle.id, currentUserId)
    }
    .toUiState("saved places")

  val tripsState: StateFlow<UiState<List<TripRecord>>> = activeCircle
    .flatMapLatest { circle ->
      if (circle == null) flowOf(emptyList())
      else repository.observeTrips(circle.id, currentUserId)
    }
    .toUiState("trips")

  val messagesState: StateFlow<UiState<List<CircleMessage>>> = activeCircle
    .flatMapLatest { circle ->
      if (circle == null) flowOf(emptyList())
      else repository.observeMessages(circle.id, currentUserId)
    }
    .toUiState("messages")

  val alertsState: StateFlow<UiState<List<CircleAlert>>> = activeCircle
    .flatMapLatest { circle ->
      if (circle == null) flowOf(emptyList())
      else repository.observeCircleAlerts(circle.id, currentUserId)
    }
    .toUiState("alerts")

  private val _liveLocationSample = MutableStateFlow<DeviceLocationSample?>(null)
  val liveLocationSample: StateFlow<DeviceLocationSample?> = _liveLocationSample.asStateFlow()

  private val _hasLocationPermission = MutableStateFlow(false)
  val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _possibleCrashPrompt = MutableStateFlow(false)
  val possibleCrashPrompt: StateFlow<Boolean> = _possibleCrashPrompt.asStateFlow()

  private val _activeTripId = MutableStateFlow<String?>(null)
  val activeTripId: StateFlow<String?> = _activeTripId.asStateFlow()

  private var locationJob: Job? = null
  private var crashJob: Job? = null
  private var checkInJob: Job? = null
  private var demoTickJob: Job? = null

  private val geofenceInsideState = mutableMapOf<String, Boolean>()
  private val activeRoutePoints = mutableListOf<Pair<Double, Double>>()
  private var activeTripDistanceMeters = 0.0
  private var activeTripMaxSpeedKmh = 0.0
  private var activeTripStartMs = 0L
  private var activeTripSpeedSamples = mutableListOf<Double>()

  private val _simulatedMembers = MutableStateFlow<List<CircleMember>>(emptyList())
  val simulatedMembers: StateFlow<List<CircleMember>> = _simulatedMembers.asStateFlow()

  val isCrashSensorAvailable: Boolean = crashMonitor.isSensorAvailable

  init {
    viewModelScope.launch {
      repository.ensureUserProfile(
        displayName = initialDisplayName,
        email = initialEmail,
        photoUrl = initialPhotoUrl,
      )
    }

    // Observe optional experimental crash detection opt-in
    viewModelScope.launch {
      userProfileState.collect { ui ->
        val profile = (ui as? UiState.Success)?.data
        if (profile?.crashDetectionEnabled == true && crashMonitor.isSensorAvailable) {
          if (crashJob == null) {
            crashJob = viewModelScope.launch {
              crashMonitor.observeHighImpactCues().collect {
                _possibleCrashPrompt.value = true
              }
            }
          }
        } else {
          crashJob?.cancel()
          crashJob = null
        }
      }
    }

    // Sync subcollection memberUids when active circle membership changes
    viewModelScope.launch {
      activeCircle.collect { circle ->
        if (circle != null && circle.ownerId == currentUserId) {
          repository.syncCircleSubcollectionsMemberUids(circle)
        }
      }
    }

    // Optional clearly-labeled simulated demo family preview (OFF by default)
    viewModelScope.launch {
      combine(simulatedDemoMode, _liveLocationSample, activeCircle) { enabled, sample, circle ->
        Triple(enabled, sample, circle)
      }.collect { (enabled, sample, circle) ->
        if (!enabled || circle == null) {
          demoTickJob?.cancel()
          demoTickJob = null
          _simulatedMembers.value = emptyList()
        } else if (demoTickJob == null) {
          demoTickJob = viewModelScope.launch {
            var tick = 0
            while (true) {
              val baseLat = sample?.latitude ?: 37.7749
              val baseLng = sample?.longitude ?: -122.4194
              val offset = (tick % 12) * 0.00045
              val nowTs = Timestamp(Date())
              _simulatedMembers.value = listOf(
                CircleMember(
                  id = "sim_elena",
                  userId = "sim_elena",
                  circleId = circle.id,
                  displayName = "Elena [SIMULATED]",
                  role = "MEMBER",
                  sharingPaused = false,
                  locationPermissionMode = SharingPermissionMode.LIVE.name,
                  latitude = baseLat + 0.0065,
                  longitude = baseLng - 0.0052 + offset,
                  accuracyMeters = 9.0,
                  speedMps = 11.2,
                  bearingDeg = 82.0,
                  batteryPercent = 84L,
                  networkType = NetworkStatus.CELLULAR.name,
                  placeLabel = "Commuting",
                  drivingStatus = DrivingStatus.DRIVING.name,
                  lastLocationUpdatedAt = nowTs,
                  simulatedDemo = true,
                ),
                CircleMember(
                  id = "sim_lucas",
                  userId = "sim_lucas",
                  circleId = circle.id,
                  displayName = "Lucas [SIMULATED]",
                  role = "MEMBER",
                  sharingPaused = false,
                  locationPermissionMode = SharingPermissionMode.LIVE.name,
                  latitude = baseLat - 0.0048,
                  longitude = baseLng + 0.0044,
                  accuracyMeters = 14.0,
                  speedMps = 0.0,
                  bearingDeg = 0.0,
                  batteryPercent = 62L,
                  networkType = NetworkStatus.WIFI.name,
                  placeLabel = "Oakridge High",
                  drivingStatus = DrivingStatus.STATIONARY.name,
                  lastLocationUpdatedAt = nowTs,
                  simulatedDemo = true,
                ),
              )
              tick++
              delay(5_000L)
            }
          }
        }
      }
    }
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  fun dismissCrashPrompt() {
    _possibleCrashPrompt.value = false
  }

  fun onLocationPermissionResult(granted: Boolean) {
    _hasLocationPermission.value = granted
    if (granted) {
      startLocationPipeline()
    } else {
      stopLocationPipeline()
    }
  }

  private fun startLocationPipeline() {
    if (locationJob != null) return
    locationJob = viewModelScope.launch {
      combine(userProfileState, activeCircle, _activeTripId) { profileUi, circle, tripId ->
        Triple((profileUi as? UiState.Success)?.data, circle, tripId)
      }.flatMapLatest { (profile, circle, tripId) ->
        val highAccuracy = tripId != null || (profile?.sharingEnabled == true)
        if (profile?.sharingEnabled == true && circle != null) {
          onForegroundServiceChange(true, circle.name)
        } else {
          onForegroundServiceChange(false, "")
        }
        locationTracker.locationUpdates(highAccuracy).map { sample ->
          Triple(sample, profile, circle)
        }
      }.collect { (sample, profile, circle) ->
        _liveLocationSample.value = sample
        if (profile != null && circle != null) {
          handleLiveLocationSample(sample, profile, circle)
        }
      }
    }
  }

  private fun stopLocationPipeline() {
    locationJob?.cancel()
    locationJob = null
    onForegroundServiceChange(false, "")
  }

  private suspend fun handleLiveLocationSample(
    sample: DeviceLocationSample,
    profile: UserProfile,
    circle: Circle,
  ) {
    val members = (membersState.value as? UiState.Success)?.data.orEmpty()
    val myMember = members.firstOrNull { it.userId == currentUserId }
    val nowMs = System.currentTimeMillis()
    val tempShareActive = (myMember?.tempShareExpiresAtMs ?: 0L) > nowMs
    val circlePermMode = SharingPermissionMode.fromRaw(myMember?.locationPermissionMode)

    val canShare = (profile.sharingEnabled || tempShareActive) &&
      myMember?.sharingPaused != true &&
      circlePermMode != SharingPermissionMode.PAUSED

    if (!canShare) {
      onForegroundServiceChange(false, "")
      return
    }

    // Approximate mode rounds coordinates to ~1.1km grid for privacy
    val publishLat = if (circlePermMode == SharingPermissionMode.APPROXIMATE) {
      (sample.latitude * 100.0).roundToLong() / 100.0
    } else sample.latitude
    val publishLng = if (circlePermMode == SharingPermissionMode.APPROXIMATE) {
      (sample.longitude * 100.0).roundToLong() / 100.0
    } else sample.longitude

    val speedKmh = sample.speedMps * 3.6
    val drivingStatus = when {
      profile.drivingDetectionEnabled && speedKmh >= 18.0 -> DrivingStatus.DRIVING
      sample.speedMps >= 1.2 -> DrivingStatus.WALKING
      else -> DrivingStatus.STATIONARY
    }

    val places = (placesState.value as? UiState.Success)?.data.orEmpty()
    val currentPlaceLabel = evaluateGeofences(
      sample = sample,
      places = places,
      circle = circle,
      actorName = profile.displayName,
    )

    val battery = if (profile.shareBatteryAndNetwork) locationTracker.readBatteryPercent() else -1L
    val network = if (profile.shareBatteryAndNetwork) locationTracker.readNetworkStatus() else NetworkStatus.HIDDEN

    repository.updateMyMemberTelemetry(
      circle = circle,
      displayName = profile.displayName,
      photoUrl = profile.photoUrl,
      sharingPaused = false,
      permissionMode = circlePermMode,
      latitude = publishLat,
      longitude = publishLng,
      accuracyMeters = sample.accuracyMeters,
      speedMps = sample.speedMps,
      bearingDeg = sample.bearingDeg,
      batteryPercent = battery,
      networkType = network,
      placeLabel = currentPlaceLabel,
      drivingStatus = drivingStatus,
      tempShareExpiresAtMs = myMember?.tempShareExpiresAtMs ?: 0L,
    )

    // Driving trip auto-detection (only with explicit consent!)
    if (profile.drivingDetectionEnabled) {
      val currentTripId = _activeTripId.value
      if (currentTripId == null && speedKmh >= 20.0) {
        startTripRecording(circle, profile.displayName, currentPlaceLabel.ifBlank { "Departure Point" }, sample)
      } else if (currentTripId != null) {
        appendSampleToActiveTrip(circle, currentTripId, sample, currentPlaceLabel)
      }
    }
  }

  private suspend fun evaluateGeofences(
    sample: DeviceLocationSample,
    places: List<SavedPlace>,
    circle: Circle,
    actorName: String,
  ): String {
    var insidePlaceName = ""
    for (place in places) {
      val dist = haversineMeters(sample.latitude, sample.longitude, place.latitude, place.longitude)
      val isInside = dist <= place.radiusMeters.toDouble()
      if (isInside && insidePlaceName.isEmpty()) {
        insidePlaceName = place.name
      }
      val previous = geofenceInsideState[place.id]
      if (previous != null && previous != isInside) {
        if (isInside && place.notifyArrival) {
          val title = "$actorName arrived at ${place.name}"
          val msg = "${place.name} arrival detected within ${place.radiusMeters}m."
          repository.postCircleAlert(circle, actorName, AlertType.ARRIVAL, title, msg, sample.latitude, sample.longitude)
          repository.addUserNotification("ARRIVAL", title, msg, circle.id)
          onPostLocalNotification(place.id.hashCode(), title, msg, false)
        } else if (!isInside && place.notifyDeparture) {
          val title = "$actorName left ${place.name}"
          val msg = "Departed from ${place.name}."
          repository.postCircleAlert(circle, actorName, AlertType.DEPARTURE, title, msg, sample.latitude, sample.longitude)
          repository.addUserNotification("DEPARTURE", title, msg, circle.id)
          onPostLocalNotification(place.id.hashCode() + 1, title, msg, false)
        }
      }
      geofenceInsideState[place.id] = isInside
    }
    return insidePlaceName
  }

  fun selectCircle(circleId: String) {
    _selectedCircleId.value = circleId
    viewModelScope.launch {
      repository.updateUserProfile(activeCircleId = circleId)
    }
  }

  fun createCircle(name: String, description: String, enableSharingNow: Boolean) {
    val profile = (userProfileState.value as? UiState.Success)?.data
      ?: UserProfile(userId = currentUserId, displayName = initialDisplayName)
    viewModelScope.launch {
      if (enableSharingNow && !profile.sharingEnabled) {
        repository.updateUserProfile(sharingEnabled = true)
      }
      val res = repository.createCircle(name, description, profile, enableSharingNow || profile.sharingEnabled)
      res.onSuccess { created ->
        _selectedCircleId.value = created.id
        _actionMessage.value = "Circle \"${created.name}\" created! Share code ${created.inviteCode}"
      }.onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Unable to create Circle"
      }
    }
  }

  fun joinCircle(inviteCode: String, enableSharingNow: Boolean) {
    val profile = (userProfileState.value as? UiState.Success)?.data
      ?: UserProfile(userId = currentUserId, displayName = initialDisplayName)
    viewModelScope.launch {
      if (enableSharingNow && !profile.sharingEnabled) {
        repository.updateUserProfile(sharingEnabled = true)
      }
      val res = repository.joinCircleByCode(inviteCode, profile, enableSharingNow || profile.sharingEnabled)
      res.onSuccess { joined ->
        _selectedCircleId.value = joined.id
        _actionMessage.value = "Joined \"${joined.name}\""
      }.onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Could not join Circle"
      }
    }
  }

  fun regenerateInviteCode() {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.regenerateInviteCode(circle)
        .onSuccess { code -> _actionMessage.value = "New invite code: $code" }
        .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Failed to rotate code" }
    }
  }

  fun removeMember(targetUid: String) {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.removeMemberFromCircle(circle, targetUid)
        .onSuccess { _actionMessage.value = "Member removed from Circle" }
        .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Could not remove member" }
    }
  }

  fun leaveActiveCircle() {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.leaveCircle(circle)
        .onSuccess {
          _selectedCircleId.value = null
          _actionMessage.value = "Left ${circle.name}"
        }
        .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Could not leave Circle" }
    }
  }

  fun toggleMasterSharing(enabled: Boolean) {
    val circle = activeCircle.value
    viewModelScope.launch {
      repository.updateUserProfile(sharingEnabled = enabled)
      if (circle != null) {
        repository.updateMyCirclePermission(
          circleId = circle.id,
          sharingPaused = !enabled,
          mode = if (enabled) SharingPermissionMode.LIVE else SharingPermissionMode.PAUSED,
          tempShareExpiresAtMs = if (!enabled) 0L else null,
        )
      }
      onForegroundServiceChange(enabled && _hasLocationPermission.value, circle?.name ?: "your Circle")
      _actionMessage.value = if (enabled) "Live location sharing resumed" else "Location sharing paused"
    }
  }

  fun setCirclePermissionMode(circleId: String, mode: SharingPermissionMode) {
    viewModelScope.launch {
      val paused = mode == SharingPermissionMode.PAUSED
      if (!paused) {
        repository.updateUserProfile(sharingEnabled = true)
      }
      repository.updateMyCirclePermission(
        circleId = circleId,
        sharingPaused = paused,
        mode = mode,
      ).onSuccess {
        _actionMessage.value = "Circle sharing set to ${mode.label}"
      }.onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Failed to update Circle permission"
      }
    }
  }

  fun startTemporaryLiveShare(durationMinutes: Int) {
    val circle = activeCircle.value ?: return
    val expiresMs = System.currentTimeMillis() + durationMinutes * 60_000L
    viewModelScope.launch {
      repository.updateUserProfile(sharingEnabled = true)
      repository.updateMyCirclePermission(
        circleId = circle.id,
        sharingPaused = false,
        mode = SharingPermissionMode.LIVE,
        tempShareExpiresAtMs = expiresMs,
      ).onSuccess {
        _actionMessage.value = "Temporary live sharing active for ${durationMinutes}m"
      }
    }
  }

  fun updatePrivacyToggles(
    drivingConsent: Boolean? = null,
    crashConsent: Boolean? = null,
    shareBatteryNetwork: Boolean? = null,
    retentionHours: Long? = null,
  ) {
    viewModelScope.launch {
      repository.updateUserProfile(
        drivingDetectionEnabled = drivingConsent,
        crashDetectionEnabled = crashConsent,
        shareBatteryAndNetwork = shareBatteryNetwork,
        historyRetentionHours = retentionHours,
      )
    }
  }

  fun updateProfileDetails(displayName: String, phone: String, photoUrl: String? = null) {
    viewModelScope.launch {
      repository.updateUserProfile(
        displayName = displayName,
        phone = phone,
        photoUrl = photoUrl,
      ).onSuccess {
        _actionMessage.value = "Profile updated"
      }.onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Failed to update profile"
      }
    }
  }

  fun deleteLocationHistory() {
    val circles = (circlesState.value as? UiState.Success)?.data.orEmpty()
    viewModelScope.launch {
      repository.updateUserProfile(sharingEnabled = false)
      repository.deleteMyLocationAndTripHistory(circles)
        .onSuccess { _actionMessage.value = "Location coordinates & trip history deleted" }
        .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Failed to clear history" }
    }
  }

  // Places
  fun addSavedPlace(
    name: String,
    category: PlaceCategory,
    address: String,
    latitude: Double,
    longitude: Double,
    radiusMeters: Long,
    notifyArrival: Boolean,
    notifyDeparture: Boolean,
  ) {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.addSavedPlace(
        circle = circle,
        name = name,
        category = category,
        address = address,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
        notifyArrival = notifyArrival,
        notifyDeparture = notifyDeparture,
        alertRecipientUids = circle.memberUids,
      ).onSuccess {
        _actionMessage.value = "Saved place \"$name\" added"
      }.onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Could not save place"
      }
    }
  }

  fun updatePlaceAlerts(place: SavedPlace, notifyArrival: Boolean, notifyDeparture: Boolean, radiusMeters: Long, recipientUids: List<String>) {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.updatePlaceNotificationSettings(
        circleId = circle.id,
        placeId = place.id,
        notifyArrival = notifyArrival,
        notifyDeparture = notifyDeparture,
        radiusMeters = radiusMeters,
        alertRecipientUids = recipientUids,
      ).onSuccess {
        _actionMessage.value = "Alert preferences updated for ${place.name}"
      }
    }
  }

  fun deleteSavedPlace(placeId: String) {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.deleteSavedPlace(circle.id, placeId)
        .onSuccess { _actionMessage.value = "Place removed" }
    }
  }

  // Driving trips
  fun startManualTrip() {
    val circle = activeCircle.value ?: return
    val profile = (userProfileState.value as? UiState.Success)?.data ?: return
    if (!profile.drivingDetectionEnabled) {
      _actionMessage.value = "Please enable Driving Activity consent first"
      return
    }
    val sample = _liveLocationSample.value ?: DeviceLocationSample(37.7749, -122.4194, 20.0, 0.0, 0.0, System.currentTimeMillis())
    viewModelScope.launch {
      startTripRecording(circle, profile.displayName, "Manual Trip Start", sample)
    }
  }

  private suspend fun startTripRecording(
    circle: Circle,
    driverName: String,
    startLabel: String,
    sample: DeviceLocationSample,
  ) {
    activeRoutePoints.clear()
    activeRoutePoints.add(sample.latitude to sample.longitude)
    activeTripDistanceMeters = 0.0
    activeTripMaxSpeedKmh = (sample.speedMps * 3.6).coerceAtLeast(0.0)
    activeTripStartMs = System.currentTimeMillis()
    activeTripSpeedSamples.clear()
    activeTripSpeedSamples.add(activeTripMaxSpeedKmh)

    repository.startTrip(
      circle = circle,
      driverName = driverName,
      startLabel = startLabel,
      startLat = sample.latitude,
      startLng = sample.longitude,
      etaMinutes = 15L,
    ).onSuccess { id ->
      _activeTripId.value = id
      _actionMessage.value = "Trip recording started"
    }
  }

  private suspend fun appendSampleToActiveTrip(
    circle: Circle,
    tripId: String,
    sample: DeviceLocationSample,
    placeLabel: String,
  ) {
    val last = activeRoutePoints.lastOrNull()
    if (last != null) {
      val stepMeters = haversineMeters(last.first, last.second, sample.latitude, sample.longitude)
      if (stepMeters >= 8.0) {
        activeTripDistanceMeters += stepMeters
        activeRoutePoints.add(sample.latitude to sample.longitude)
      }
    } else {
      activeRoutePoints.add(sample.latitude to sample.longitude)
    }
    val speedKmh = (sample.speedMps * 3.6).coerceAtLeast(0.0)
    if (speedKmh > activeTripMaxSpeedKmh) activeTripMaxSpeedKmh = speedKmh
    activeTripSpeedSamples.add(speedKmh)
    val avgKmh = activeTripSpeedSamples.average().takeIf { !it.isNaN() } ?: 0.0
    val durationSec = ((System.currentTimeMillis() - activeTripStartMs) / 1000L).coerceAtLeast(1L)
    val safetyNote = if (activeTripMaxSpeedKmh > 110.0) "High speed detected (>110 km/h)" else "Steady driving speed"

    repository.updateOrCompleteTrip(
      circleId = circle.id,
      tripId = tripId,
      complete = false,
      endLabel = placeLabel.ifBlank { "En route" },
      endLat = sample.latitude,
      endLng = sample.longitude,
      routePointsEncoded = encodeRoutePoints(activeRoutePoints),
      distanceMeters = activeTripDistanceMeters,
      durationSeconds = durationSec,
      avgSpeedKmh = avgKmh,
      maxSpeedKmh = activeTripMaxSpeedKmh,
      etaMinutes = if (speedKmh > 5.0) 10L else 0L,
      safetyNote = safetyNote,
    )
  }

  fun endActiveTrip() {
    val circle = activeCircle.value ?: return
    val tripId = _activeTripId.value ?: return
    val sample = _liveLocationSample.value
    val endLat = sample?.latitude ?: activeRoutePoints.lastOrNull()?.first ?: 0.0
    val endLng = sample?.longitude ?: activeRoutePoints.lastOrNull()?.second ?: 0.0
    val avgKmh = activeTripSpeedSamples.average().takeIf { !it.isNaN() } ?: 0.0
    val durationSec = ((System.currentTimeMillis() - activeTripStartMs) / 1000L).coerceAtLeast(1L)
    val safetyNote = if (activeTripMaxSpeedKmh > 110.0) "Peak speed ${activeTripMaxSpeedKmh.toInt()} km/h" else "Smooth journey completed"

    viewModelScope.launch {
      repository.updateOrCompleteTrip(
        circleId = circle.id,
        tripId = tripId,
        complete = true,
        endLabel = "Destination",
        endLat = endLat,
        endLng = endLng,
        routePointsEncoded = encodeRoutePoints(activeRoutePoints),
        distanceMeters = activeTripDistanceMeters,
        durationSeconds = durationSec,
        avgSpeedKmh = avgKmh,
        maxSpeedKmh = activeTripMaxSpeedKmh,
        etaMinutes = 0L,
        safetyNote = safetyNote,
      ).onSuccess {
        _activeTripId.value = null
        _actionMessage.value = "Trip saved to Journey History"
      }
    }
  }

  // Chat & Alerts & SOS
  fun sendChatMessage(text: String) {
    val circle = activeCircle.value ?: return
    val profile = (userProfileState.value as? UiState.Success)?.data ?: return
    viewModelScope.launch {
      repository.sendMessage(
        circle = circle,
        senderName = profile.displayName,
        senderPhotoUrl = profile.photoUrl,
        text = text,
        messageType = MessageType.TEXT,
      )
    }
  }

  fun shareLocationInChat(note: String = "Here is my current location") {
    val circle = activeCircle.value ?: return
    val profile = (userProfileState.value as? UiState.Success)?.data ?: return
    val sample = _liveLocationSample.value
    if (sample == null) {
      _actionMessage.value = "Waiting for GPS fix before sharing location pin"
      return
    }
    viewModelScope.launch {
      repository.sendMessage(
        circle = circle,
        senderName = profile.displayName,
        senderPhotoUrl = profile.photoUrl,
        text = note,
        messageType = MessageType.LOCATION_PIN,
        sharedLat = sample.latitude,
        sharedLng = sample.longitude,
        sharedPlaceName = "Live Pin (±${sample.accuracyMeters.toInt()}m)",
      ).onSuccess {
        _actionMessage.value = "Shared location pin in Circle chat"
      }
    }
  }

  fun sendSafetyCheckIn() {
    val circle = activeCircle.value ?: return
    val profile = (userProfileState.value as? UiState.Success)?.data ?: return
    val sample = _liveLocationSample.value
    val lat = sample?.latitude ?: 0.0
    val lng = sample?.longitude ?: 0.0
    viewModelScope.launch {
      repository.postCircleAlert(
        circle = circle,
        actorName = profile.displayName,
        alertType = AlertType.CHECK_IN,
        title = "${profile.displayName} checked in safe",
        message = "Safety check-in sent to ${circle.name}.",
        latitude = lat,
        longitude = lng,
      )
      repository.sendMessage(
        circle = circle,
        senderName = profile.displayName,
        senderPhotoUrl = profile.photoUrl,
        text = "I'm safe — checking in with the Circle.",
        messageType = MessageType.CHECK_IN,
        sharedLat = if (sample != null) lat else null,
        sharedLng = if (sample != null) lng else null,
        sharedPlaceName = "Safety Check-In",
      )
      _possibleCrashPrompt.value = false
      _actionMessage.value = "Safety check-in sent"
    }
  }

  fun triggerSosAlert() {
    val circle = activeCircle.value ?: return
    val profile = (userProfileState.value as? UiState.Success)?.data ?: return
    val sample = _liveLocationSample.value
    val lat = sample?.latitude ?: 0.0
    val lng = sample?.longitude ?: 0.0
    viewModelScope.launch {
      repository.updateUserProfile(sharingEnabled = true)
      repository.updateMyCirclePermission(
        circleId = circle.id,
        sharingPaused = false,
        mode = SharingPermissionMode.LIVE,
        sosActive = true,
      )
      val title = "SOS EMERGENCY: ${profile.displayName}"
      val msg = "${profile.displayName} triggered an SOS emergency alert in ${circle.name}!"
      repository.postCircleAlert(circle, profile.displayName, AlertType.SOS, title, msg, lat, lng)
      repository.sendMessage(
        circle = circle,
        senderName = profile.displayName,
        senderPhotoUrl = profile.photoUrl,
        text = "SOS EMERGENCY — I need help immediately!",
        messageType = MessageType.SOS,
        sharedLat = if (sample != null) lat else null,
        sharedLng = if (sample != null) lng else null,
        sharedPlaceName = "SOS Location",
      )
      repository.addUserNotification("SOS", title, msg, circle.id)
      onPostLocalNotification(911, title, msg, true)
      _possibleCrashPrompt.value = false
      _actionMessage.value = "SOS Alert sent to ${circle.name}"
    }
  }

  fun cancelSosAlert() {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.updateMyCirclePermission(
        circleId = circle.id,
        sharingPaused = false,
        mode = SharingPermissionMode.LIVE,
        sosActive = false,
      )
      val alerts = (alertsState.value as? UiState.Success)?.data.orEmpty()
      alerts.filter { it.alertType == AlertType.SOS.name && !it.resolved && it.actorId == currentUserId }
        .forEach { repository.resolveCircleAlert(circle.id, it.id) }
      _actionMessage.value = "SOS alert cleared"
    }
  }

  fun resolveAlert(alertId: String) {
    val circle = activeCircle.value ?: return
    viewModelScope.launch {
      repository.resolveCircleAlert(circle.id, alertId)
    }
  }

  fun markNotificationRead(notificationId: String) {
    viewModelScope.launch {
      repository.markNotificationRead(notificationId)
    }
  }

  fun addEmergencyContact(name: String, phone: String, relationship: String) {
    viewModelScope.launch {
      repository.addEmergencyContact(name, phone, relationship)
        .onSuccess { _actionMessage.value = "Emergency contact added" }
        .onFailure { err -> _actionMessage.value = err.localizedMessage ?: "Invalid contact details" }
    }
  }

  fun deleteEmergencyContact(contactId: String) {
    viewModelScope.launch {
      repository.deleteEmergencyContact(contactId)
        .onSuccess { _actionMessage.value = "Emergency contact removed" }
    }
  }

  // Preferences
  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferences.setThemeMode(mode) }
  }

  fun setSimulatedDemoMode(enabled: Boolean) {
    viewModelScope.launch {
      preferences.setSimulatedDemoMode(enabled)
      _actionMessage.value = if (enabled) {
        "Simulated demo members enabled (labeled [SIMULATED])"
      } else {
        "Simulated demo members turned off"
      }
    }
  }

  fun setCheckInReminderMinutes(minutes: Int) {
    viewModelScope.launch {
      preferences.setCheckInReminderMinutes(minutes)
      checkInJob?.cancel()
      if (minutes > 0) {
        checkInJob = viewModelScope.launch {
          delay(minutes * 60_000L)
          val title = "KinCircle Check-In Reminder"
          val body = "Time to send a quick safety check-in to your Circle."
          repository.addUserNotification("CHECK_IN", title, body, activeCircle.value?.id)
          onPostLocalNotification(4242, title, body, false)
        }
        _actionMessage.value = "Safety check-in reminder set for ${minutes}m"
      } else {
        _actionMessage.value = "Check-in reminder turned off"
      }
    }
  }

  suspend fun deleteEntireAccountData(): Result<Unit> {
    val circles = (circlesState.value as? UiState.Success)?.data.orEmpty()
    stopLocationPipeline()
    return repository.deleteUserAccountData(circles)
  }

  override fun onCleared() {
    super.onCleared()
    stopLocationPipeline()
    crashJob?.cancel()
    checkInJob?.cancel()
    demoTickJob?.cancel()
  }

  private companion object {
    const val TAG = "KinCircleVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
