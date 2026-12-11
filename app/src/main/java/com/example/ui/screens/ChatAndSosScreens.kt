package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sos
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Circle
import com.example.data.model.CircleMessage
import com.example.data.model.EmergencyContact
import com.example.data.model.MessageType
import com.example.data.model.UserProfile
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.SosCrimson
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircleChatScreen(
  circle: Circle?,
  messages: List<CircleMessage>,
  currentUserId: String,
  onBack: () -> Unit,
  onSendMessage: (String) -> Unit,
  onShareLocationPin: () -> Unit,
  onSendCheckIn: () -> Unit,
  onOpenLocationOnMap: (Double, Double) -> Unit,
) {
  var draft by remember { mutableStateOf("") }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("${circle?.name ?: "Circle"} Chat") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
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
        .imePadding(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onShareLocationPin,
          modifier = Modifier.weight(1f).testTag("chat_share_pin_button"),
        ) {
          Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Share Pin")
        }
        OutlinedButton(
          onClick = onSendCheckIn,
          modifier = Modifier.weight(1f).testTag("chat_check_in_button"),
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("I'm Safe")
        }
      }

      LazyColumn(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (messages.isEmpty()) {
          item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              Text(
                text = "Start a private conversation or share your live pin with ${circle?.name ?: "your Circle"}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        items(messages, key = { it.id }) { msg ->
          val isMe = msg.senderId == currentUserId
          val msgType = MessageType.fromRaw(msg.messageType)
          val containerColor = when {
            msgType == MessageType.SOS -> MaterialTheme.colorScheme.errorContainer
            isMe -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
          }
          val textColor = when {
            msgType == MessageType.SOS -> MaterialTheme.colorScheme.onErrorContainer
            isMe -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
          ) {
            Surface(
              color = containerColor,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.widthIn(max = 300.dp),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isMe) {
                  Text(
                    text = msg.senderName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                  )
                }
                Text(text = msg.text, style = MaterialTheme.typography.bodyLarge, color = textColor)
                if (msg.sharedLat != null && msg.sharedLng != null) {
                  TextButton(
                    onClick = { onOpenLocationOnMap(msg.sharedLat, msg.sharedLng) },
                  ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(msg.sharedPlaceName ?: "View Pin on Map", color = textColor)
                  }
                }
                Text(
                  text = formatRelativeTime(msg.createdAt),
                  style = MaterialTheme.typography.labelSmall,
                  color = textColor.copy(alpha = 0.78f),
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          placeholder = { Text("Message ${circle?.name ?: "Circle"}…") },
          maxLines = 3,
          modifier = Modifier.weight(1f).testTag("chat_message_input"),
        )
        IconButton(
          onClick = {
            if (draft.isNotBlank()) {
              onSendMessage(draft)
              draft = ""
            }
          },
          enabled = draft.isNotBlank(),
          modifier = Modifier.testTag("chat_send_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", tint = MaterialTheme.colorScheme.primary)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencySosScreen(
  circle: Circle?,
  userProfile: UserProfile?,
  contacts: List<EmergencyContact>,
  sosCurrentlyActive: Boolean,
  checkInReminderMinutes: Int,
  isCrashSensorAvailable: Boolean,
  onBack: () -> Unit,
  onTriggerSos: () -> Unit,
  onCancelSos: () -> Unit,
  onStartTempShare: (Int) -> Unit,
  onSetCheckInReminder: (Int) -> Unit,
  onToggleCrashDetection: (Boolean) -> Unit,
  onAddEmergencyContact: (String, String, String) -> Unit,
  onDeleteEmergencyContact: (String) -> Unit,
) {
  val context = LocalContext.current
  var countdownSeconds by remember { mutableIntStateOf(0) }
  var showAddContactDialog by remember { mutableStateOf(false) }

  LaunchedEffect(countdownSeconds) {
    if (countdownSeconds > 0) {
      delay(1000L)
      if (countdownSeconds == 1) {
        countdownSeconds = 0
        onTriggerSos()
      } else {
        countdownSeconds--
      }
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Emergency & Safety") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("sos_back_button")) {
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
      // Main SOS Card
      Card(
        colors = CardDefaults.cardColors(
          containerColor = if (sosCurrentlyActive || countdownSeconds > 0) SosCrimson else MaterialTheme.colorScheme.errorContainer,
        ),
        shape = MaterialTheme.shapes.large,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            Icons.Rounded.Sos,
            contentDescription = null,
            tint = if (sosCurrentlyActive || countdownSeconds > 0) Color.White else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(44.dp),
          )
          Text(
            text = when {
              sosCurrentlyActive -> "SOS ALERT IS ACTIVE"
              countdownSeconds > 0 -> "Sending SOS in ${countdownSeconds}s…"
              else -> "Circle Emergency SOS"
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (sosCurrentlyActive || countdownSeconds > 0) Color.White else MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text = "Alerts ${circle?.name ?: "your Circle"} with your live GPS location immediately. For life-threatening emergencies, always dial 911 directly.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (sosCurrentlyActive || countdownSeconds > 0) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onErrorContainer,
          )

          when {
            sosCurrentlyActive -> {
              Button(
                onClick = onCancelSos,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SosCrimson),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("cancel_sos_button"),
              ) {
                Text("I'm Safe — Clear SOS Alert", fontWeight = FontWeight.Bold)
              }
            }
            countdownSeconds > 0 -> {
              Button(
                onClick = { countdownSeconds = 0 },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SosCrimson),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
              ) {
                Text("Cancel Countdown", fontWeight = FontWeight.Bold)
              }
            }
            else -> {
              Button(
                onClick = { countdownSeconds = 3 },
                colors = ButtonDefaults.buttonColors(containerColor = SosCrimson, contentColor = Color.White),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("trigger_sos_button"),
              ) {
                Text("Send Emergency SOS (3s)", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Temporary Live Location Sharing
      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Temporary Live Location Sharing", style = MaterialTheme.typography.titleMedium)
          }
          Text(
            "Share continuous live GPS for a limited window before pausing automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 60, 240).forEach { mins ->
              OutlinedButton(
                onClick = { onStartTempShare(mins) },
                modifier = Modifier.weight(1f),
              ) {
                Text(if (mins < 60) "${mins}m" else "${mins / 60}h")
              }
            }
          }
        }
      }

      // Safety Check-In Reminders
      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Safety Check-In Reminder", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "Off", 30 to "30m", 60 to "1h", 120 to "2h").forEach { (mins, label) ->
              FilterChip(
                selected = checkInReminderMinutes == mins,
                onClick = { onSetCheckInReminder(mins) },
                label = { Text(label) },
              )
            }
          }
        }
      }

      // Experimental Crash Detection (with explicit limitations)
      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
              Text("Experimental Motion Check-In", style = MaterialTheme.typography.titleMedium)
            }
            Switch(
              checked = userProfile?.crashDetectionEnabled == true && isCrashSensorAvailable,
              enabled = isCrashSensorAvailable,
              onCheckedChange = onToggleCrashDetection,
              modifier = Modifier.testTag("crash_detection_switch"),
            )
          }
          Text(
            text = if (isCrashSensorAvailable) {
              stringResource(R.string.crash_detection_disclaimer)
            } else {
              "Device accelerometer sensor not available on this hardware."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Emergency Contacts
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Emergency Contacts (${contacts.size})", style = MaterialTheme.typography.titleMedium)
        TextButton(
          onClick = { showAddContactDialog = true },
          modifier = Modifier.testTag("add_emergency_contact_button"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add Contact")
        }
      }

      if (contacts.isEmpty()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
          Text(
            text = "Add trusted emergency contacts for quick one-tap calling during emergencies.",
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        contacts.forEach { contact ->
          Card(shape = MaterialTheme.shapes.medium) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(contact.name, style = MaterialTheme.typography.titleMedium)
                Text("${contact.relationship} • ${contact.phone}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Row {
                IconButton(onClick = {
                  val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}"))
                  context.startActivity(dial)
                }) {
                  Icon(Icons.Rounded.Call, contentDescription = "Call ${contact.name}", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { onDeleteEmergencyContact(contact.id) }) {
                  Icon(Icons.Rounded.Delete, contentDescription = "Delete ${contact.name}", tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(24.dp))
    }
  }

  if (showAddContactDialog) {
    var cName by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    var cRel by remember { mutableStateOf("Family") }
    AlertDialog(
      onDismissRequest = { showAddContactDialog = false },
      title = { Text("Add Emergency Contact") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text("Full Name") }, singleLine = true)
          OutlinedTextField(value = cPhone, onValueChange = { cPhone = it }, label = { Text("Phone Number") }, singleLine = true)
          OutlinedTextField(value = cRel, onValueChange = { cRel = it }, label = { Text("Relationship") }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (cName.isNotBlank() && cPhone.trim().length >= 3) {
              onAddEmergencyContact(cName, cPhone, cRel)
              showAddContactDialog = false
            }
          },
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showAddContactDialog = false }) { Text("Cancel") }
      },
    )
  }
}
