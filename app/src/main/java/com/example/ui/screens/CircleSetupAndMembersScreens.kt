package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Circle
import com.example.data.model.CircleMember
import com.example.data.model.SharingPermissionMode
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.MemberAvatar
import com.example.ui.components.formatRelativeTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOrJoinCircleScreen(
  hasExistingCircles: Boolean,
  onCreateCircle: (name: String, description: String, enableSharing: Boolean) -> Unit,
  onJoinCircle: (code: String, enableSharing: Boolean) -> Unit,
  onBack: (() -> Unit)? = null,
) {
  var isJoinTab by remember { mutableStateOf(false) }
  var circleName by remember { mutableStateOf("") }
  var circleDesc by remember { mutableStateOf("") }
  var inviteCode by remember { mutableStateOf("") }
  var consentSharing by remember { mutableStateOf(true) }

  Scaffold(
    topBar = {
      if (hasExistingCircles && onBack != null) {
        TopAppBar(
          title = { Text("Add or Join Circle") },
          navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("circle_setup_back")) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
          },
        )
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .safeDrawingPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 540.dp)
          .verticalScroll(rememberScrollState())
          .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_circle_invite),
          contentDescription = "Circle safety illustration",
          modifier = Modifier
            .fillMaxWidth()
            .height(175.dp)
            .clip(MaterialTheme.shapes.large),
          contentScale = ContentScale.Crop,
        )

        Text(
          text = if (hasExistingCircles) "Connect with another Circle" else "Create or join your first Circle",
          style = MaterialTheme.typography.headlineMedium,
        )
        Text(
          text = "Circles are private invite-only groups for family and trusted contacts.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = !isJoinTab,
            onClick = { isJoinTab = false },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            modifier = Modifier.testTag("tab_create_circle"),
          ) { Text("Create Circle") }
          SegmentedButton(
            selected = isJoinTab,
            onClick = { isJoinTab = true },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            modifier = Modifier.testTag("tab_join_circle"),
          ) { Text("Join with Code") }
        }

        if (!isJoinTab) {
          OutlinedTextField(
            value = circleName,
            onValueChange = { circleName = it },
            label = { Text("Circle name (e.g., Miller Family)") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("create_circle_name_input"),
          )
          OutlinedTextField(
            value = circleDesc,
            onValueChange = { circleDesc = it },
            label = { Text("Description (optional)") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          OutlinedTextField(
            value = inviteCode,
            onValueChange = { inviteCode = it.uppercase().take(12) },
            label = { Text("6-character Invite Code") },
            placeholder = { Text("e.g., K7M9P2") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("join_circle_code_input"),
          )
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = consentSharing,
              onCheckedChange = { consentSharing = it },
              modifier = Modifier.testTag("circle_consent_checkbox"),
            )
            Column(modifier = Modifier.padding(start = 6.dp)) {
              Text(
                text = "Share my live location with this Circle",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = "You can pause or switch to Approximate mode anytime.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Button(
          onClick = {
            if (!isJoinTab) {
              if (circleName.trim().length >= 2) {
                onCreateCircle(circleName, circleDesc, consentSharing)
              }
            } else {
              if (inviteCode.trim().length >= 6) {
                onJoinCircle(inviteCode, consentSharing)
              }
            }
          },
          enabled = if (!isJoinTab) circleName.trim().length >= 2 else inviteCode.trim().length >= 6,
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("circle_submit_button"),
        ) {
          Icon(Icons.Rounded.GroupAdd, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(if (!isJoinTab) "Create Private Circle" else "Join Circle")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircleMembersScreen(
  circle: Circle?,
  members: List<CircleMember>,
  currentUserId: String,
  onBack: () -> Unit,
  onRegenerateCode: () -> Unit,
  onRemoveMember: (String) -> Unit,
  onLeaveCircle: () -> Unit,
  onChangeMyMode: (SharingPermissionMode) -> Unit,
  onOpenMemberDetail: (String) -> Unit,
  onAddCircle: () -> Unit,
) {
  val context = LocalContext.current
  var confirmLeave by remember { mutableStateOf(false) }
  val isOwner = circle?.ownerId == currentUserId
  val myMember = members.firstOrNull { it.userId == currentUserId }
  val myMode = SharingPermissionMode.fromRaw(myMember?.locationPermissionMode)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(circle?.name ?: "Circle Members") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("members_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          TextButton(onClick = onAddCircle) {
            Text("+ New Circle")
          }
        },
      )
    },
  ) { padding ->
    if (circle == null) {
      Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text("No active Circle selected")
      }
      return@Scaffold
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
          shape = MaterialTheme.shapes.large,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text("Circle Invite Code", style = MaterialTheme.typography.titleMedium)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = circle.inviteCode,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                  onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("KinCircle Code", circle.inviteCode))
                  },
                  modifier = Modifier.testTag("copy_invite_code_button"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy invite code")
                }
                IconButton(
                  onClick = {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                      type = "text/plain"
                      putExtra(
                        Intent.EXTRA_TEXT,
                        "Join my KinCircle \"${circle.name}\" using invite code: ${circle.inviteCode}",
                      )
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Circle Invite"))
                  },
                  modifier = Modifier.testTag("share_invite_code_button"),
                ) {
                  Icon(Icons.Rounded.Share, contentDescription = "Share invite")
                }
                if (isOwner) {
                  IconButton(onClick = onRegenerateCode) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate invite code")
                  }
                }
              }
            }
            Text(
              text = "Only people with this code can join ${circle.name}.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item {
        Card(shape = MaterialTheme.shapes.medium) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("Your sharing mode in ${circle.name}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SharingPermissionMode.entries.forEach { mode ->
                FilterChip(
                  selected = myMode == mode,
                  onClick = { onChangeMyMode(mode) },
                  label = { Text(mode.label) },
                )
              }
            }
          }
        }
      }

      item {
        Text(
          text = "Members (${members.size})",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      items(members, key = { it.userId }) { member ->
        val isLive = member.isLive()
        Card(
          onClick = { onOpenMemberDetail(member.userId) },
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              MemberAvatar(
                name = member.displayName,
                photoUrl = member.photoUrl,
                isLive = isLive,
                isSos = member.sosActive,
                isSimulated = member.simulatedDemo,
              )
              Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                  if (member.role == "OWNER") {
                    Surface(
                      color = MaterialTheme.colorScheme.primaryContainer,
                      shape = MaterialTheme.shapes.extraSmall,
                    ) {
                      Text(
                        text = "Owner",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                }
                Text(
                  text = if (member.placeLabel.isNotBlank()) {
                    "${member.placeLabel} • Updated ${formatRelativeTime(member.lastLocationUpdatedAt)}"
                  } else {
                    "Updated ${formatRelativeTime(member.lastLocationUpdatedAt)}"
                  },
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              LiveStatusPill(
                isLive = isLive,
                isPaused = member.sharingPaused,
                isSos = member.sosActive,
                isSimulated = member.simulatedDemo,
              )
              if (isOwner && member.userId != currentUserId && !member.simulatedDemo) {
                IconButton(onClick = { onRemoveMember(member.userId) }) {
                  Icon(
                    Icons.Rounded.PersonRemove,
                    contentDescription = "Remove ${member.displayName}",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }
          }
        }
      }

      if (!isOwner) {
        item {
          OutlinedButton(
            onClick = { confirmLeave = true },
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Leave Circle")
          }
        }
      }

      item { Spacer(Modifier.height(24.dp)) }
    }
  }

  if (confirmLeave) {
    AlertDialog(
      onDismissRequest = { confirmLeave = false },
      title = { Text("Leave ${circle?.name}?") },
      text = { Text("You will stop seeing Circle members' locations and stop sharing yours here.") },
      confirmButton = {
        TextButton(onClick = {
          confirmLeave = false
          onLeaveCircle()
        }) { Text("Leave", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        TextButton(onClick = { confirmLeave = false }) { Text("Cancel") }
      },
    )
  }
}
