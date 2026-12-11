package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Circle
import com.example.data.model.CircleMember
import com.example.data.model.SharingPermissionMode
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.MemberAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  userProfile: UserProfile?,
  activeCircle: Circle?,
  myMember: CircleMember?,
  onOpenMembers: () -> Unit,
  onOpenSos: () -> Unit,
  onOpenPrivacy: () -> Unit,
  onOpenAccount: () -> Unit,
  onToggleMasterSharing: (Boolean) -> Unit,
) {
  val sharingEnabled = userProfile?.sharingEnabled == true && myMember?.sharingPaused != true

  Scaffold(
    topBar = { TopAppBar(title = { Text("Profile & Controls") }) },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Card(shape = MaterialTheme.shapes.large) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MemberAvatar(
            name = userProfile?.displayName ?: "Member",
            photoUrl = userProfile?.photoUrl,
            isLive = sharingEnabled,
            isSos = myMember?.sosActive == true,
            size = 62.dp,
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(userProfile?.displayName ?: "Family Member", style = MaterialTheme.typography.headlineMedium)
            if (!userProfile?.email.isNullOrBlank()) {
              Text(userProfile?.email ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LiveStatusPill(
              isLive = sharingEnabled,
              isPaused = !sharingEnabled,
              isSos = myMember?.sosActive == true,
            )
          }
        }
      }

      Card(shape = MaterialTheme.shapes.medium) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Master Location Sharing", style = MaterialTheme.typography.titleMedium)
            Text(
              if (sharingEnabled) "Sharing live location with ${activeCircle?.name ?: "Circle"}" else "Paused — nobody can see your live location",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = sharingEnabled,
            onCheckedChange = onToggleMasterSharing,
            modifier = Modifier.testTag("profile_master_sharing_switch"),
          )
        }
      }

      ProfileMenuTile(
        icon = Icons.Rounded.Group,
        title = "Circle Members & Invites",
        subtitle = activeCircle?.let { "${it.name} • Code ${it.inviteCode}" } ?: "Create or join a Circle",
        onClick = onOpenMembers,
        testTag = "profile_members_tile",
      )
      ProfileMenuTile(
        icon = Icons.Rounded.Sos,
        title = "Emergency SOS & Contacts",
        subtitle = "Emergency contacts, temporary live sharing & check-ins",
        onClick = onOpenSos,
        testTag = "profile_sos_tile",
      )
      ProfileMenuTile(
        icon = Icons.Rounded.Lock,
        title = "Privacy & Location Sharing",
        subtitle = "Per-Circle permissions, telemetry opt-ins & history retention",
        onClick = onOpenPrivacy,
        testTag = "profile_privacy_tile",
      )
      ProfileMenuTile(
        icon = Icons.Rounded.ManageAccounts,
        title = "Account & Appearance",
        subtitle = "Display name, photo, dark/light theme, sign out & deletion",
        onClick = onOpenAccount,
        testTag = "profile_account_tile",
      )
    }
  }
}

@Composable
private fun ProfileMenuTile(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Card(
    onClick = onClick,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
          Text(title, style = MaterialTheme.typography.titleMedium)
          Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
  userProfile: UserProfile?,
  circles: List<Circle>,
  activeCircle: Circle?,
  myMember: CircleMember?,
  simulatedDemoMode: Boolean,
  onBack: () -> Unit,
  onToggleMasterSharing: (Boolean) -> Unit,
  onChangeCirclePermission: (String, SharingPermissionMode) -> Unit,
  onUpdatePrivacyToggles: (driving: Boolean?, batteryNet: Boolean?, retentionHours: Long?) -> Unit,
  onToggleSimulatedDemo: (Boolean) -> Unit,
  onDeleteLocationHistory: () -> Unit,
) {
  var confirmDeleteHistory by remember { mutableStateOf(false) }
  val currentMode = SharingPermissionMode.fromRaw(myMember?.locationPermissionMode)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Privacy & Sharing") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("privacy_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Consent & Telemetry Controls", style = MaterialTheme.typography.titleMedium)
          SettingToggleRow(
            title = "Live location sharing",
            subtitle = "Instant master pause/resume across your Circles",
            checked = userProfile?.sharingEnabled == true,
            onCheckedChange = onToggleMasterSharing,
          )
          SettingToggleRow(
            title = "Share battery & network status",
            subtitle = "Let Circle members see battery % and Wi-Fi/Cellular status",
            checked = userProfile?.shareBatteryAndNetwork == true,
            onCheckedChange = { onUpdatePrivacyToggles(null, it, null) },
          )
          SettingToggleRow(
            title = "Driving activity detection",
            subtitle = "Explicitly opt in to speed and trip route tracking",
            checked = userProfile?.drivingDetectionEnabled == true,
            onCheckedChange = { onUpdatePrivacyToggles(it, null, null) },
          )
        }
      }

      if (activeCircle != null) {
        Card(shape = MaterialTheme.shapes.medium) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sharing Precision for ${activeCircle.name}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SharingPermissionMode.entries.forEach { mode ->
                FilterChip(
                  selected = currentMode == mode,
                  onClick = { onChangeCirclePermission(activeCircle.id, mode) },
                  label = { Text(mode.label) },
                )
              }
            }
          }
        }
      }

      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Auto-Expire Location History", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(24L to "24 Hours", 168L to "7 Days", 720L to "30 Days").forEach { (hours, label) ->
              FilterChip(
                selected = (userProfile?.historyRetentionHours ?: 168L) == hours,
                onClick = { onUpdatePrivacyToggles(null, null, hours) },
                label = { Text(label) },
              )
            }
          }
        }
      }

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        shape = MaterialTheme.shapes.medium,
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          SettingToggleRow(
            title = "Simulated Demo Family Preview",
            subtitle = "Optional local-only simulated markers labeled [SIMULATED] for single-device preview",
            checked = simulatedDemoMode,
            onCheckedChange = onToggleSimulatedDemo,
          )
        }
      }

      OutlinedButton(
        onClick = { confirmDeleteHistory = true },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().testTag("delete_location_history_button"),
      ) {
        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Delete My Location & Trip History")
      }
    }
  }

  if (confirmDeleteHistory) {
    AlertDialog(
      onDismissRequest = { confirmDeleteHistory = false },
      title = { Text("Delete location & trip history?") },
      text = { Text("This clears your stored coordinates across all ${circles.size} Circle(s), deletes your trip logs, and pauses sharing.") },
      confirmButton = {
        TextButton(onClick = {
          confirmDeleteHistory = false
          onDeleteLocationHistory()
        }) { Text("Delete History", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteHistory = false }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsScreen(
  userProfile: UserProfile?,
  themeMode: ThemeMode,
  onBack: () -> Unit,
  onSaveProfile: (name: String, phone: String, photoUrl: String?) -> Unit,
  onChangeTheme: (ThemeMode) -> Unit,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
) {
  var displayName by remember(userProfile?.displayName) { mutableStateOf(userProfile?.displayName ?: "") }
  var phone by remember(userProfile?.phone) { mutableStateOf(userProfile?.phone ?: "") }
  var photoUri by remember(userProfile?.photoUrl) { mutableStateOf(userProfile?.photoUrl) }
  var confirmDeleteAccount by remember { mutableStateOf(false) }

  // Zero-permission Android Photo Picker per Play Policy compliance
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
    onResult = { uri ->
      if (uri != null) {
        photoUri = uri.toString()
        onSaveProfile(displayName, phone, uri.toString())
      }
    },
  )

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Account Settings") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("account_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        MemberAvatar(
          name = displayName.ifBlank { "Member" },
          photoUrl = photoUri,
          isLive = true,
          isSos = false,
          size = 68.dp,
        )
        OutlinedButton(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          modifier = Modifier.testTag("pick_avatar_button"),
        ) {
          Icon(Icons.Rounded.PhotoCamera, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text("Choose Photo")
        }
      }

      OutlinedTextField(
        value = displayName,
        onValueChange = { displayName = it },
        label = { Text("Display Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("account_display_name_input"),
      )

      OutlinedTextField(
        value = phone,
        onValueChange = { phone = it },
        label = { Text("Contact Phone (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Button(
        onClick = { onSaveProfile(displayName, phone, photoUri) },
        enabled = displayName.trim().isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_account_profile_button"),
      ) {
        Text("Save Profile Changes")
      }

      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Appearance Theme", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
              FilterChip(
                selected = themeMode == mode,
                onClick = { onChangeTheme(mode) },
                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
              )
            }
          }
        }
      }

      OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Sign Out")
      }

      OutlinedButton(
        onClick = { confirmDeleteAccount = true },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("delete_account_button"),
      ) {
        Icon(Icons.Rounded.DeleteForever, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Delete Account & All Data")
      }
      Spacer(Modifier.height(24.dp))
    }
  }

  if (confirmDeleteAccount) {
    AlertDialog(
      onDismissRequest = { confirmDeleteAccount = false },
      title = { Text("Delete your KinCircle account?") },
      text = { Text("This permanently deletes your profile, emergency contacts, and removes you from Circles. This action cannot be undone.") },
      confirmButton = {
        TextButton(onClick = {
          confirmDeleteAccount = false
          onDeleteAccount()
        }) { Text("Delete Account", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteAccount = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
