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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Circle
import com.example.data.model.CircleMember
import com.example.data.model.PlaceCategory
import com.example.data.model.SavedPlace
import com.example.data.model.ThemeMode
import com.example.location.DeviceLocationSample
import com.example.ui.components.OsmdroidMapView
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPlacesScreen(
  circle: Circle?,
  places: List<SavedPlace>,
  currentSample: DeviceLocationSample?,
  themeMode: ThemeMode,
  onAddPlace: (
    name: String,
    category: PlaceCategory,
    address: String,
    lat: Double,
    lng: Double,
    radiusMeters: Long,
    notifyArrival: Boolean,
    notifyDeparture: Boolean,
  ) -> Unit,
  onDeletePlace: (String) -> Unit,
  onOpenPlaceSettings: (SavedPlace) -> Unit,
) {
  var showAddSheet by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Saved Places") },
      )
    },
    floatingActionButton = {
      if (circle != null) {
        FloatingActionButton(
          onClick = { showAddSheet = true },
          modifier = Modifier.testTag("add_place_fab"),
        ) {
          Icon(Icons.Rounded.AddLocationAlt, contentDescription = "Add Saved Place")
        }
      }
    },
  ) { padding ->
    if (places.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
          )
          Text("No Saved Places yet", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Add Home, School, Workplace, or Gym to receive opt-in arrival and departure alerts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (circle != null) {
            Button(
              onClick = { showAddSheet = true },
              modifier = Modifier.testTag("empty_add_place_button"),
            ) {
              Text("Add First Place")
            }
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Text(
            text = "Tap a place to customize arrival & departure alerts for ${circle?.name ?: "your Circle"}.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(places, key = { it.id }) { place ->
          val category = PlaceCategory.fromRaw(place.category)
          val icon = when (category) {
            PlaceCategory.HOME -> Icons.Rounded.Home
            PlaceCategory.SCHOOL -> Icons.Rounded.School
            PlaceCategory.WORK -> Icons.Rounded.Work
            PlaceCategory.GYM -> Icons.Rounded.FitnessCenter
            PlaceCategory.CUSTOM -> Icons.Rounded.LocationOn
          }
          Card(
            onClick = { onOpenPlaceSettings(place) },
            shape = MaterialTheme.shapes.medium,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
              ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(place.name, style = MaterialTheme.typography.titleMedium)
                  Text(
                    text = "${category.label} • ${place.radiusMeters}m zone" +
                      if (place.address.isNotBlank()) " • ${place.address}" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (place.notifyArrival) {
                      Text("Arrival ON", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (place.notifyDeparture) {
                      Text("Departure ON", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                  }
                }
              }
              Row {
                IconButton(onClick = { onOpenPlaceSettings(place) }) {
                  Icon(Icons.Rounded.Settings, contentDescription = "Alert settings for ${place.name}")
                }
                IconButton(onClick = { onDeletePlace(place.id) }) {
                  Icon(Icons.Rounded.Delete, contentDescription = "Delete ${place.name}", tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
        item { Spacer(Modifier.height(80.dp)) }
      }
    }
  }

  if (showAddSheet) {
    AddSavedPlaceSheet(
      initialLat = currentSample?.latitude ?: 37.7749,
      initialLng = currentSample?.longitude ?: -122.4194,
      themeMode = themeMode,
      onDismiss = { showAddSheet = false },
      onSave = { name, cat, addr, lat, lng, radius, arr, dep ->
        showAddSheet = false
        onAddPlace(name, cat, addr, lat, lng, radius, arr, dep)
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSavedPlaceSheet(
  initialLat: Double,
  initialLng: Double,
  themeMode: ThemeMode,
  onDismiss: () -> Unit,
  onSave: (String, PlaceCategory, String, Double, Double, Long, Boolean, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(PlaceCategory.HOME) }
  var pickedLat by remember { mutableStateOf(initialLat) }
  var pickedLng by remember { mutableStateOf(initialLng) }
  var radiusMeters by remember { mutableFloatStateOf(200f) }
  var notifyArrival by remember { mutableStateOf(true) }
  var notifyDeparture by remember { mutableStateOf(true) }
  var focusNonce by remember { mutableIntStateOf(0) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Add Saved Place", style = MaterialTheme.typography.headlineMedium)

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PlaceCategory.entries.forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = {
              category = cat
              if (name.isBlank()) name = cat.label
            },
            label = { Text(cat.label) },
          )
        }
      }

      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Place name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("place_name_input"),
      )

      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Address or note (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Text(
        text = "Tap anywhere on the map to set the geofence center (${"%.4f".format(pickedLat)}, ${"%.4f".format(pickedLng)})",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(190.dp)
          .clip(MaterialTheme.shapes.medium),
      ) {
        OsmdroidMapView(
          members = emptyList(),
          places = listOf(
            SavedPlace(
              id = "preview",
              name = name.ifBlank { category.label },
              latitude = pickedLat,
              longitude = pickedLng,
              radiusMeters = radiusMeters.roundToLong(),
            )
          ),
          activeTrip = null,
          focusCoordinate = pickedLat to pickedLng,
          focusNonce = focusNonce,
          themeMode = themeMode,
          modifier = Modifier.fillMaxSize(),
          onMapTap = { lat, lng ->
            pickedLat = lat
            pickedLng = lng
            focusNonce++
          },
        )
      }

      OutlinedButton(
        onClick = {
          pickedLat = initialLat
          pickedLng = initialLng
          focusNonce++
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Use Current GPS Position")
      }

      Text("Geofence radius: ${radiusMeters.toInt()} m", style = MaterialTheme.typography.labelLarge)
      Slider(
        value = radiusMeters,
        onValueChange = { radiusMeters = it },
        valueRange = 100f..1000f,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Arrival notifications", style = MaterialTheme.typography.bodyLarge)
        Switch(checked = notifyArrival, onCheckedChange = { notifyArrival = it })
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Departure notifications", style = MaterialTheme.typography.bodyLarge)
        Switch(checked = notifyDeparture, onCheckedChange = { notifyDeparture = it })
      }

      Button(
        onClick = {
          onSave(
            name.trim().ifBlank { category.label },
            category,
            address,
            pickedLat,
            pickedLng,
            radiusMeters.roundToLong(),
            notifyArrival,
            notifyDeparture,
          )
        },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_place_button"),
      ) {
        Text("Save Place")
      }
      Spacer(Modifier.height(18.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceNotificationSettingsScreen(
  place: SavedPlace?,
  members: List<CircleMember>,
  onBack: () -> Unit,
  onSaveSettings: (SavedPlace, Boolean, Boolean, Long, List<String>) -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(place?.name ?: "Place Alert Settings") },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("place_settings_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    if (place == null) {
      Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        Text("Place not found.")
      }
      return@Scaffold
    }

    var notifyArrival by remember(place.id) { mutableStateOf(place.notifyArrival) }
    var notifyDeparture by remember(place.id) { mutableStateOf(place.notifyDeparture) }
    var radius by remember(place.id) { mutableFloatStateOf(place.radiusMeters.toFloat()) }
    val selectedRecipients = remember(place.id) {
      mutableStateListOf<String>().apply { addAll(place.alertRecipientUids) }
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Opt-in Place Alerts", style = MaterialTheme.typography.titleMedium)
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Notify on arrival")
            Switch(checked = notifyArrival, onCheckedChange = { notifyArrival = it })
          }
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Notify on departure")
            Switch(checked = notifyDeparture, onCheckedChange = { notifyDeparture = it })
          }
          Text("Geofence radius: ${radius.toInt()} meters", style = MaterialTheme.typography.labelLarge)
          Slider(value = radius, onValueChange = { radius = it }, valueRange = 100f..1500f)
        }
      }

      Card(shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Who receives alerts", style = MaterialTheme.typography.titleMedium)
          members.filter { !it.simulatedDemo }.forEach { member ->
            val checked = selectedRecipients.contains(member.userId)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = checked,
                onCheckedChange = { isChecked ->
                  if (isChecked && !selectedRecipients.contains(member.userId)) {
                    selectedRecipients.add(member.userId)
                  } else if (!isChecked) {
                    selectedRecipients.remove(member.userId)
                  }
                },
              )
              Text(member.displayName, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      }

      Button(
        onClick = {
          onSaveSettings(place, notifyArrival, notifyDeparture, radius.roundToLong(), selectedRecipients.toList())
          onBack()
        },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_place_alerts_button"),
      ) {
        Text("Save Alert Preferences")
      }
    }
  }
}
