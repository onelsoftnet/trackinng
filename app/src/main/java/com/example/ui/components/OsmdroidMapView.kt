package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.CircleMember
import com.example.data.model.SavedPlace
import com.example.data.model.ThemeMode
import com.example.data.model.TripRecord
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OsmdroidMapView(
  members: List<CircleMember>,
  places: List<SavedPlace>,
  activeTrip: TripRecord?,
  focusCoordinate: Pair<Double, Double>?,
  focusNonce: Int,
  themeMode: ThemeMode,
  modifier: Modifier = Modifier,
  onMemberClick: (CircleMember) -> Unit = {},
  onMapTap: ((Double, Double) -> Unit)? = null,
) {
  val context = LocalContext.current
  val isDark = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val mapView = remember(context) {
    Configuration.getInstance().userAgentValue = "KinCircleAndroid/1.0"
    MapView(context).apply {
      setTileSource(TileSourceFactory.MAPNIK)
      setMultiTouchControls(true)
      controller.setZoom(14.5)
      controller.setCenter(GeoPoint(37.7749, -122.4194))
    }
  }

  DisposableEffect(mapView) {
    onDispose {
      mapView.onDetach()
    }
  }

  AndroidView(
    factory = { mapView },
    modifier = modifier,
    update = { view ->
      // Apply sleek dark-navy inversion tint in Dark Mode
      if (isDark) {
        val invertMatrix = ColorMatrix(
          floatArrayOf(
            -0.88f, 0f, 0f, 0f, 235f,
            0f, -0.85f, 0f, 0f, 240f,
            0f, 0f, -0.78f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
        view.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(invertMatrix))
      } else {
        view.overlayManager.tilesOverlay.setColorFilter(null)
      }

      view.overlays.clear()

      // Tap listener for picking Saved Place coordinates
      if (onMapTap != null) {
        val receiver = object : MapEventsReceiver {
          override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
            onMapTap(p.latitude, p.longitude)
            return true
          }

          override fun longPressHelper(p: GeoPoint): Boolean = false
        }
        view.overlays.add(MapEventsOverlay(receiver))
      }

      // Draw Saved Place geofence circles
      places.forEach { place ->
        val center = GeoPoint(place.latitude, place.longitude)
        val circlePolygon = Polygon(view).apply {
          points = Polygon.pointsAsCircle(center, place.radiusMeters.toDouble())
          fillPaint.color = android.graphics.Color.argb(42, 37, 99, 235)
          outlinePaint.color = android.graphics.Color.argb(190, 59, 130, 246)
          outlinePaint.strokeWidth = 4f
          title = place.name
        }
        view.overlays.add(circlePolygon)

        val placeMarker = Marker(view).apply {
          position = center
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
          icon = createPlacePinDrawable(context, place.name.take(1).uppercase())
          title = "${place.name} (${place.radiusMeters}m)"
        }
        view.overlays.add(placeMarker)
      }

      // Draw active or selected Trip route polyline
      if (activeTrip != null) {
        val pts = activeTrip.decodeRoutePoints().map { (lat, lng) -> GeoPoint(lat, lng) }
        if (pts.size >= 2) {
          val polyline = Polyline(view).apply {
            setPoints(pts)
            outlinePaint.color = android.graphics.Color.rgb(37, 99, 235)
            outlinePaint.strokeWidth = 10f
            outlinePaint.strokeCap = Paint.Cap.ROUND
          }
          view.overlays.add(polyline)
        }
      }

      // Draw Circle Member markers
      val nowMs = System.currentTimeMillis()
      members.filter { it.hasValidCoordinates() }.forEach { member ->
        val isLive = member.isLive(nowMs)
        val marker = Marker(view).apply {
          position = GeoPoint(member.latitude, member.longitude)
          setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
          icon = createMemberMarkerDrawable(
            context = context,
            initials = member.displayName.split(" ")
              .mapNotNull { it.firstOrNull()?.uppercaseChar() }
              .take(2)
              .joinToString("")
              .ifEmpty { "M" },
            isLive = isLive,
            isSos = member.sosActive,
            isSimulated = member.simulatedDemo,
            bearingDeg = member.bearingDeg,
            speedKmh = (member.speedMps * 3.6).toInt(),
          )
          title = member.displayName
          snippet = if (member.sosActive) "SOS ACTIVE" else if (isLive) "Live" else "Last seen"
          setOnMarkerClickListener { _, _ ->
            onMemberClick(member)
            true
          }
        }
        view.overlays.add(marker)
      }

      // Smoothly pan when focus changes
      if (focusCoordinate != null && focusCoordinate.first != 0.0) {
        val target = GeoPoint(focusCoordinate.first, focusCoordinate.second)
        val tagKey = "focus_$focusNonce"
        if (view.tag != tagKey) {
          view.tag = tagKey
          view.controller.animateTo(target, 15.2, 650L)
        }
      }

      view.invalidate()
    },
  )
}

private fun createPlacePinDrawable(context: Context, initial: String): BitmapDrawable {
  val density = context.resources.displayMetrics.density
  val size = (32 * density).toInt()
  val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.rgb(10, 25, 49)
  }
  val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.rgb(59, 130, 246)
    style = Paint.Style.STROKE
    strokeWidth = 2.5f * density
  }
  val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.WHITE
    textSize = 13f * density
    textAlign = Paint.Align.CENTER
    typeface = Typeface.DEFAULT_BOLD
  }
  val r = size / 2f
  canvas.drawCircle(r, r, r - 2 * density, bgPaint)
  canvas.drawCircle(r, r, r - 2 * density, ringPaint)
  val yOff = (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(initial, r, r - yOff, textPaint)
  return BitmapDrawable(context.resources, bitmap)
}

private fun createMemberMarkerDrawable(
  context: Context,
  initials: String,
  isLive: Boolean,
  isSos: Boolean,
  isSimulated: Boolean,
  bearingDeg: Double,
  speedKmh: Int,
): BitmapDrawable {
  val density = context.resources.displayMetrics.density
  val width = (64 * density).toInt()
  val height = (72 * density).toInt()
  val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)

  val cx = width / 2f
  val cy = width / 2f
  val radius = 21f * density

  val ringColor = when {
    isSos -> android.graphics.Color.rgb(239, 68, 68)
    isSimulated -> android.graphics.Color.rgb(139, 92, 246)
    isLive -> android.graphics.Color.rgb(37, 99, 235)
    else -> android.graphics.Color.rgb(245, 158, 11)
  }

  // Soft outer halo
  val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.argb(65, android.graphics.Color.red(ringColor), android.graphics.Color.green(ringColor), android.graphics.Color.blue(ringColor))
  }
  canvas.drawCircle(cx, cy, radius + 6f * density, haloPaint)

  // Movement direction chevron when moving (> 3 km/h)
  if (speedKmh >= 3) {
    val angleRad = Math.toRadians(bearingDeg - 90.0)
    val tipDist = radius + 8f * density
    val tipX = cx + (cos(angleRad) * tipDist).toFloat()
    val tipY = cy + (sin(angleRad) * tipDist).toFloat()
    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ringColor
    }
    val path = Path().apply {
      moveTo(tipX, tipY)
      val leftX = cx + (cos(angleRad - 0.32) * (radius + 1f * density)).toFloat()
      val leftY = cy + (sin(angleRad - 0.32) * (radius + 1f * density)).toFloat()
      val rightX = cx + (cos(angleRad + 0.32) * (radius + 1f * density)).toFloat()
      val rightY = cy + (sin(angleRad + 0.32) * (radius + 1f * density)).toFloat()
      lineTo(leftX, leftY)
      lineTo(rightX, rightY)
      close()
    }
    canvas.drawPath(path, arrowPaint)
  }

  // Core navy circle + ring
  val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.rgb(10, 25, 49)
  }
  val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = ringColor
    style = Paint.Style.STROKE
    strokeWidth = 3.5f * density
  }
  canvas.drawCircle(cx, cy, radius, fillPaint)
  canvas.drawCircle(cx, cy, radius, borderPaint)

  val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.WHITE
    textSize = 14f * density
    textAlign = Paint.Align.CENTER
    typeface = Typeface.DEFAULT_BOLD
  }
  val textOffset = (textPaint.descent() + textPaint.ascent()) / 2f
  canvas.drawText(initials, cx, cy - textOffset, textPaint)

  // Optional speed badge at bottom when moving
  if (speedKmh >= 3) {
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = ringColor
    }
    val pillRect = RectF(cx - 22f * density, cy + radius - 4f * density, cx + 22f * density, cy + radius + 12f * density)
    canvas.drawRoundRect(pillRect, 8f * density, 8f * density, pillPaint)
    val speedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.WHITE
      textSize = 9.5f * density
      textAlign = Paint.Align.CENTER
      typeface = Typeface.DEFAULT_BOLD
    }
    val spOff = (speedPaint.descent() + speedPaint.ascent()) / 2f
    canvas.drawText("$speedKmh km/h", cx, pillRect.centerY() - spOff, speedPaint)
  }

  return BitmapDrawable(context.resources, bitmap)
}
