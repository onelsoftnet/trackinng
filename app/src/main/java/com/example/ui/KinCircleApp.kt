package com.example.ui

import android.app.Application
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOut
import com.example.data.local.PreferencesManager
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.remote.KinCircleRepository
import com.example.location.CrashDetectionMonitor
import com.example.location.KinCircleNotificationHelper
import com.example.location.LocationSharingService
import com.example.location.LocationTracker
import com.example.ui.components.CenteredLoadingState
import com.example.ui.components.ErrorBannerCard
import com.example.ui.screens.AccountSettingsScreen
import com.example.ui.screens.ActivityHubScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CircleChatScreen
import com.example.ui.screens.CircleMembersScreen
import com.example.ui.screens.CreateOrJoinCircleScreen
import com.example.ui.screens.EmergencySosScreen
import com.example.ui.screens.MapDashboardScreen
import com.example.ui.screens.MemberDetailScreen
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.PlaceNotificationSettingsScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedPlacesScreen
import com.example.ui.screens.WelcomeOnboardingScreen
import com.example.ui.theme.KinCircleTheme
import com.example.ui.viewmodel.KinCircleViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

object Routes {
  const val MAP = "map"
  const val PLACES = "places"
  const val ACTIVITY = "activity"
  const val PROFILE = "profile"
  const val CIRCLE_SETUP = "circle_setup"
  const val CIRCLE_MEMBERS = "circle_members"
  const val MEMBER_DETAIL = "member_detail/{memberId}"
  const val PLACE_SETTINGS = "place_settings/{placeId}"
  const val CHAT = "chat"
  const val SOS = "sos"
  const val NOTIFICATIONS = "notifications"
  const val PRIVACY = "privacy"
  const val ACCOUNT = "account"
}

@Composable
fun KinCircleApp(
  hasLocationPermission: Boolean,
  onRequestPermissions: () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember(context) { PreferencesManager(context.applicationContext) }
  val themeMode by prefs.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
  val hasSeenOnboarding by prefs.hasSeenOnboarding.collectAsStateWithLifecycle(initialValue = false)
  val scope = rememberCoroutineScope()

  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var showOnboarding by remember(hasSeenOnboarding) { mutableStateOf(!hasSeenOnboarding) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  KinCircleTheme(themeMode = themeMode) {
    val user = currentUser
    if (user == null) {
      if (showOnboarding) {
        WelcomeOnboardingScreen(
          onContinue = {
            showOnboarding = false
            scope.launch { prefs.setHasSeenOnboarding(true) }
          },
        )
      } else {
        AuthScreen(
          onAuthSuccess = { currentUser = Firebase.auth.currentUser },
          onBackToWelcome = { showOnboarding = true },
        )
      }
    } else {
      key(user.uid) {
        AuthenticatedShell(
          user = user,
          hasLocationPermission = hasLocationPermission,
          onRequestPermissions = onRequestPermissions,
        )
      }
    }
  }
}

@Composable
private fun AuthenticatedShell(
  user: FirebaseUser,
  hasLocationPermission: Boolean,
  onRequestPermissions: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val vm: KinCircleViewModel = viewModel(
    key = user.uid,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        } as Application
        val dbId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        val repo = KinCircleRepository(db)
        val prefs = PreferencesManager(app)
        val tracker = LocationTracker(app)
        val crash = CrashDetectionMonitor(app)
        KinCircleViewModel(
          repository = repo,
          preferences = prefs,
          locationTracker = tracker,
          crashMonitor = crash,
          currentUserId = user.uid,
          initialDisplayName = user.displayName ?: "Family Member",
          initialEmail = user.email,
          initialPhotoUrl = user.photoUrl?.toString(),
          onPostLocalNotification = { id, title, body, urgent ->
            KinCircleNotificationHelper.postSafetyNotification(app, id, title, body, urgent)
          },
          onForegroundServiceChange = { running, circleName ->
            if (running) LocationSharingService.start(app, circleName)
            else LocationSharingService.stop(app)
          },
        )
      }
    },
  )

  LaunchedEffect(hasLocationPermission) {
    vm.onLocationPermissionResult(hasLocationPermission)
  }

  val circlesState by vm.circlesState.collectAsStateWithLifecycle()
  val activeCircle by vm.activeCircle.collectAsStateWithLifecycle()
  val profileState by vm.userProfileState.collectAsStateWithLifecycle()
  val membersState by vm.membersState.collectAsStateWithLifecycle()
  val simulatedMembers by vm.simulatedMembers.collectAsStateWithLifecycle()
  val placesState by vm.placesState.collectAsStateWithLifecycle()
  val tripsState by vm.tripsState.collectAsStateWithLifecycle()
  val messagesState by vm.messagesState.collectAsStateWithLifecycle()
  val alertsState by vm.alertsState.collectAsStateWithLifecycle()
  val notificationsState by vm.notificationsState.collectAsStateWithLifecycle()
  val contactsState by vm.emergencyContactsState.collectAsStateWithLifecycle()
  val currentSample by vm.liveLocationSample.collectAsStateWithLifecycle()
  val activeTripId by vm.activeTripId.collectAsStateWithLifecycle()
  val themeMode by vm.themeMode.collectAsStateWithLifecycle()
  val simulatedDemoMode by vm.simulatedDemoMode.collectAsStateWithLifecycle()
  val checkInReminderMinutes by vm.checkInReminderMinutes.collectAsStateWithLifecycle()
  val possibleCrashPrompt by vm.possibleCrashPrompt.collectAsStateWithLifecycle()
  val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      vm.clearMessage()
    }
  }

  if (possibleCrashPrompt) {
    AlertDialog(
      onDismissRequest = { vm.dismissCrashPrompt() },
      title = { Text("Sudden motion detected — are you okay?") },
      text = {
        Text("KinCircle detected a sudden acceleration spike. Send a quick safety check-in or trigger SOS for your Circle.")
      },
      confirmButton = {
        TextButton(onClick = { vm.sendSafetyCheckIn() }) { Text("I'm Safe (Check-In)") }
      },
      dismissButton = {
        TextButton(onClick = { vm.triggerSosAlert() }) { Text("Send SOS") }
      },
    )
  }

  when (val circlesUi = circlesState) {
    UiState.Loading -> CenteredLoadingState("Loading your Circles…")
    is UiState.Error -> ErrorBannerCard(circlesUi.message)
    is UiState.Success -> {
      val circles = circlesUi.data
      if (circles.isEmpty()) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { pad ->
          Box(modifier = Modifier.fillMaxSize().padding(pad)) {
            CreateOrJoinCircleScreen(
              hasExistingCircles = false,
              onCreateCircle = { name, desc, share ->
                vm.createCircle(name, desc, share)
                if (share && !hasLocationPermission) onRequestPermissions()
              },
              onJoinCircle = { code, share ->
                vm.joinCircle(code, share)
                if (share && !hasLocationPermission) onRequestPermissions()
              },
            )
          }
        }
        return
      }

      val navController = rememberNavController()
      val backStackEntry by navController.currentBackStackEntryAsState()
      val currentRoute = backStackEntry?.destination?.route

      val userProfile = (profileState as? UiState.Success)?.data
      val realMembers = (membersState as? UiState.Success)?.data.orEmpty()
      val allMembers = if (simulatedDemoMode) realMembers + simulatedMembers else realMembers
      val places = (placesState as? UiState.Success)?.data.orEmpty()
      val trips = (tripsState as? UiState.Success)?.data.orEmpty()
      val messages = (messagesState as? UiState.Success)?.data.orEmpty()
      val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
      val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
      val contacts = (contactsState as? UiState.Success)?.data.orEmpty()

      val unreadCount = alerts.count { !it.resolved } + notifications.count { !it.readFlag }
      val myMember = realMembers.firstOrNull { it.userId == user.uid }
      var mapFocusCoord by remember { mutableStateOf<Pair<Double, Double>?>(null) }

      val topLevelRoutes = setOf(Routes.MAP, Routes.PLACES, Routes.ACTIVITY, Routes.PROFILE)
      val showNavChrome = currentRoute in topLevelRoutes

      val navItems = listOf(
        Triple(Routes.MAP, stringResource(R.string.nav_map), Icons.Rounded.Map to Icons.Outlined.Map),
        Triple(Routes.PLACES, stringResource(R.string.nav_places), Icons.Rounded.Place to Icons.Outlined.Place),
        Triple(Routes.ACTIVITY, stringResource(R.string.nav_activity), Icons.Rounded.DirectionsCar to Icons.Outlined.DirectionsCar),
        Triple(Routes.PROFILE, stringResource(R.string.nav_profile), Icons.Rounded.Person to Icons.Outlined.Person),
      )

      fun navigateTab(route: String) {
        navController.navigate(route) {
          popUpTo(navController.graph.findStartDestination().id) { saveState = true }
          launchSingleTop = true
          restoreState = true
        }
      }

      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
          snackbarHost = { SnackbarHost(snackbarHostState) },
          bottomBar = {
            if (showNavChrome && !useRail) {
              NavigationBar {
                navItems.forEach { (route, label, icons) ->
                  val selected = currentRoute == route
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTab(route) },
                    icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("nav_item_$route"),
                  )
                }
              }
            }
          },
        ) { innerPadding ->
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(innerPadding),
          ) {
            if (showNavChrome && useRail) {
              NavigationRail {
                navItems.forEach { (route, label, icons) ->
                  val selected = currentRoute == route
                  NavigationRailItem(
                    selected = selected,
                    onClick = { navigateTab(route) },
                    icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
                    label = { Text(label) },
                  )
                }
              }
            }

            NavHost(
              navController = navController,
              startDestination = Routes.MAP,
              modifier = Modifier.weight(1f),
            ) {
              composable(Routes.MAP) {
                MapDashboardScreen(
                  circles = circles,
                  activeCircle = activeCircle,
                  members = allMembers,
                  places = places,
                  activeTrip = trips.firstOrNull { it.status == "ACTIVE" },
                  userProfile = userProfile,
                  currentUserId = user.uid,
                  hasLocationPermission = hasLocationPermission,
                  unreadAlertCount = unreadCount,
                  themeMode = themeMode,
                  simulatedDemoMode = simulatedDemoMode,
                  initialFocusCoord = mapFocusCoord,
                  onSelectCircle = vm::selectCircle,
                  onRequestLocationPermission = onRequestPermissions,
                  onToggleSharing = { enabled ->
                    if (enabled && !hasLocationPermission) onRequestPermissions()
                    vm.toggleMasterSharing(enabled)
                  },
                  onOpenMembers = { navController.navigate(Routes.CIRCLE_MEMBERS) },
                  onOpenMemberDetail = { uid -> navController.navigate("member_detail/$uid") },
                  onOpenChat = { navController.navigate(Routes.CHAT) },
                  onOpenSos = { navController.navigate(Routes.SOS) },
                  onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                  onAddCircle = { navController.navigate(Routes.CIRCLE_SETUP) },
                )
              }

              composable(Routes.PLACES) {
                SavedPlacesScreen(
                  circle = activeCircle,
                  places = places,
                  currentSample = currentSample,
                  themeMode = themeMode,
                  onAddPlace = vm::addSavedPlace,
                  onDeletePlace = vm::deleteSavedPlace,
                  onOpenPlaceSettings = { place -> navController.navigate("place_settings/${place.id}") },
                )
              }

              composable(Routes.ACTIVITY) {
                ActivityHubScreen(
                  userProfile = userProfile,
                  trips = trips,
                  alerts = alerts,
                  notifications = notifications,
                  activeTripId = activeTripId,
                  currentSample = currentSample,
                  themeMode = themeMode,
                  onToggleDrivingConsent = { consent ->
                    if (consent && !hasLocationPermission) onRequestPermissions()
                    vm.updatePrivacyToggles(drivingConsent = consent)
                  },
                  onStartManualTrip = vm::startManualTrip,
                  onEndActiveTrip = vm::endActiveTrip,
                  onResolveAlert = vm::resolveAlert,
                  onMarkNotificationRead = vm::markNotificationRead,
                  onFocusMapCoord = { lat, lng ->
                    mapFocusCoord = lat to lng
                    navigateTab(Routes.MAP)
                  },
                )
              }

              composable(Routes.PROFILE) {
                ProfileScreen(
                  userProfile = userProfile,
                  activeCircle = activeCircle,
                  myMember = myMember,
                  onOpenMembers = { navController.navigate(Routes.CIRCLE_MEMBERS) },
                  onOpenSos = { navController.navigate(Routes.SOS) },
                  onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                  onOpenAccount = { navController.navigate(Routes.ACCOUNT) },
                  onToggleMasterSharing = { enabled ->
                    if (enabled && !hasLocationPermission) onRequestPermissions()
                    vm.toggleMasterSharing(enabled)
                  },
                )
              }

              composable(Routes.CIRCLE_SETUP) {
                BackHandler { navController.popBackStack() }
                CreateOrJoinCircleScreen(
                  hasExistingCircles = true,
                  onCreateCircle = { name, desc, share ->
                    vm.createCircle(name, desc, share)
                    navController.popBackStack()
                  },
                  onJoinCircle = { code, share ->
                    vm.joinCircle(code, share)
                    navController.popBackStack()
                  },
                  onBack = { navController.popBackStack() },
                )
              }

              composable(Routes.CIRCLE_MEMBERS) {
                BackHandler { navController.popBackStack() }
                CircleMembersScreen(
                  circle = activeCircle,
                  members = allMembers,
                  currentUserId = user.uid,
                  onBack = { navController.popBackStack() },
                  onRegenerateCode = vm::regenerateInviteCode,
                  onRemoveMember = vm::removeMember,
                  onLeaveCircle = {
                    vm.leaveActiveCircle()
                    navController.popBackStack()
                  },
                  onChangeMyMode = { mode ->
                    activeCircle?.id?.let { id -> vm.setCirclePermissionMode(id, mode) }
                  },
                  onOpenMemberDetail = { uid -> navController.navigate("member_detail/$uid") },
                  onAddCircle = { navController.navigate(Routes.CIRCLE_SETUP) },
                )
              }

              composable(Routes.MEMBER_DETAIL) { entry ->
                BackHandler { navController.popBackStack() }
                val memberId = entry.arguments?.getString("memberId")
                val member = allMembers.firstOrNull { it.userId == memberId }
                MemberDetailScreen(
                  member = member,
                  trips = trips,
                  onBack = { navController.popBackStack() },
                  onOpenChat = { navController.navigate(Routes.CHAT) },
                  onSendCheckIn = vm::sendSafetyCheckIn,
                  onFocusOnMap = { lat, lng ->
                    mapFocusCoord = lat to lng
                    navigateTab(Routes.MAP)
                  },
                )
              }

              composable(Routes.PLACE_SETTINGS) { entry ->
                BackHandler { navController.popBackStack() }
                val placeId = entry.arguments?.getString("placeId")
                val place = places.firstOrNull { it.id == placeId }
                PlaceNotificationSettingsScreen(
                  place = place,
                  members = realMembers,
                  onBack = { navController.popBackStack() },
                  onSaveSettings = vm::updatePlaceAlerts,
                )
              }

              composable(Routes.CHAT) {
                BackHandler { navController.popBackStack() }
                CircleChatScreen(
                  circle = activeCircle,
                  messages = messages,
                  currentUserId = user.uid,
                  onBack = { navController.popBackStack() },
                  onSendMessage = vm::sendChatMessage,
                  onShareLocationPin = vm::shareLocationInChat,
                  onSendCheckIn = vm::sendSafetyCheckIn,
                  onOpenLocationOnMap = { lat, lng ->
                    mapFocusCoord = lat to lng
                    navigateTab(Routes.MAP)
                  },
                )
              }

              composable(Routes.SOS) {
                BackHandler { navController.popBackStack() }
                EmergencySosScreen(
                  circle = activeCircle,
                  userProfile = userProfile,
                  contacts = contacts,
                  sosCurrentlyActive = myMember?.sosActive == true,
                  checkInReminderMinutes = checkInReminderMinutes,
                  isCrashSensorAvailable = vm.isCrashSensorAvailable,
                  onBack = { navController.popBackStack() },
                  onTriggerSos = vm::triggerSosAlert,
                  onCancelSos = vm::cancelSosAlert,
                  onStartTempShare = vm::startTemporaryLiveShare,
                  onSetCheckInReminder = vm::setCheckInReminderMinutes,
                  onToggleCrashDetection = { vm.updatePrivacyToggles(crashConsent = it) },
                  onAddEmergencyContact = vm::addEmergencyContact,
                  onDeleteEmergencyContact = vm::deleteEmergencyContact,
                )
              }

              composable(Routes.NOTIFICATIONS) {
                BackHandler { navController.popBackStack() }
                NotificationCenterScreen(
                  alerts = alerts,
                  notifications = notifications,
                  onBack = { navController.popBackStack() },
                  onResolveAlert = vm::resolveAlert,
                  onMarkNotificationRead = vm::markNotificationRead,
                  onFocusMapCoord = { lat, lng ->
                    mapFocusCoord = lat to lng
                    navigateTab(Routes.MAP)
                  },
                )
              }

              composable(Routes.PRIVACY) {
                BackHandler { navController.popBackStack() }
                PrivacySettingsScreen(
                  userProfile = userProfile,
                  circles = circles,
                  activeCircle = activeCircle,
                  myMember = myMember,
                  simulatedDemoMode = simulatedDemoMode,
                  onBack = { navController.popBackStack() },
                  onToggleMasterSharing = { enabled ->
                    if (enabled && !hasLocationPermission) onRequestPermissions()
                    vm.toggleMasterSharing(enabled)
                  },
                  onChangeCirclePermission = vm::setCirclePermissionMode,
                  onUpdatePrivacyToggles = { driving, batteryNet, retention ->
                    vm.updatePrivacyToggles(
                      drivingConsent = driving,
                      shareBatteryNetwork = batteryNet,
                      retentionHours = retention,
                    )
                  },
                  onToggleSimulatedDemo = vm::setSimulatedDemoMode,
                  onDeleteLocationHistory = vm::deleteLocationHistory,
                )
              }

              composable(Routes.ACCOUNT) {
                BackHandler { navController.popBackStack() }
                AccountSettingsScreen(
                  userProfile = userProfile,
                  themeMode = themeMode,
                  onBack = { navController.popBackStack() },
                  onSaveProfile = vm::updateProfileDetails,
                  onChangeTheme = vm::setThemeMode,
                  onSignOut = {
                    LocationSharingService.stop(context)
                    signOut(credentialManager, scope)
                  },
                  onDeleteAccount = {
                    scope.launch {
                      LocationSharingService.stop(context)
                      val res = vm.deleteEntireAccountData()
                      if (res.isSuccess) {
                        try {
                          Firebase.auth.currentUser?.delete()?.await()
                        } catch (e: Exception) {
                          Log.w("Auth", "Auth account deletion requires recent sign-in: ${e.message}")
                        }
                        signOut(credentialManager, scope)
                      }
                    }
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}
