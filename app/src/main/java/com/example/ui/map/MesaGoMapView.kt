package com.example.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.geo.DeliveryZoneEngine
import com.example.model.DeliveryZone
import com.example.model.GeoVertex
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File

private fun createCornerBadgeDrawable(
    context: Context,
    number: Int,
    accentColor: Int
): BitmapDrawable {
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val sizePx = (28f * density).toInt().coerceAtLeast(48)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val radius = (sizePx / 2f) - (2f * density)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    canvas.drawCircle(cx, cy, radius, fillPaint)
    canvas.drawCircle(cx, cy, radius, borderPaint)
    val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(number.toString(), cx, textY, textPaint)
    return BitmapDrawable(context.resources, bmp)
}

@Composable
fun MesaGoMapView(
    modifier: Modifier = Modifier,
    centerLat: Double,
    centerLng: Double,
    zoomLevel: Double = 13.5,
    focusKey: Any? = null,
    restaurantMarkerLat: Double? = null,
    restaurantMarkerLng: Double? = null,
    restaurantTitle: String = "Restaurante",
    customerMarkerLat: Double? = null,
    customerMarkerLng: Double? = null,
    customerTitle: String = "Ubicación de entrega",
    zones: List<DeliveryZone> = emptyList(),
    selectedZoneId: String? = null,
    drawingVertices: List<GeoVertex> = emptyList(),
    previewRadiusCenter: GeoVertex? = null,
    previewRadiusMeters: Double = 0.0,
    previewColorHex: String = "#6D28D9",
    onMapTap: ((Double, Double) -> Unit)? = null,
    onZoneClick: ((DeliveryZone) -> Unit)? = null
) {
    val context = LocalContext.current
    val latestOnMapTap by rememberUpdatedState(onMapTap)
    val latestOnZoneClick by rememberUpdatedState(onZoneClick)

    remember {
        val osmdroidConfig = Configuration.getInstance()
        osmdroidConfig.userAgentValue = "MesaGoAndroid/1.0"
        val baseDir = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        val tileDir = File(baseDir, "tiles").apply { mkdirs() }
        osmdroidConfig.osmdroidBasePath = baseDir
        osmdroidConfig.osmdroidTileCache = tileDir
        true
    }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            controller.setZoom(zoomLevel)
            controller.setCenter(GeoPoint(centerLat, centerLng))
        }
    }

    var lastAppliedFocusKey by remember { mutableStateOf<Any?>(null) }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { view ->
            if (focusKey != null && focusKey != lastAppliedFocusKey) {
                lastAppliedFocusKey = focusKey
                view.controller.animateTo(GeoPoint(centerLat, centerLng), zoomLevel, 450L)
            }

            view.overlays.clear()

            // 1. Tap receiver
            val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                    if (p != null) {
                        latestOnMapTap?.invoke(p.latitude, p.longitude)
                    }
                    return latestOnMapTap != null
                }

                override fun longPressHelper(p: GeoPoint?): Boolean = false
            })
            view.overlays.add(eventsOverlay)

            // 2. Existing delivery zones (Polygon or Radius Circle)
            zones.forEach { zone ->
                val geoPoints = if (zone.zoneType == "RADIUS") {
                    DeliveryZoneEngine.circleToPolygon(zone.centerLat, zone.centerLng, zone.radiusMeters)
                        .map { GeoPoint(it.lat, it.lng) }
                } else {
                    zone.vertices.map { GeoPoint(it.lat, it.lng) }
                }
                if (geoPoints.size >= 3) {
                    val baseColor = runCatching { Color.parseColor(zone.colorHex) }
                        .getOrDefault(Color.parseColor("#6D28D9"))
                    val isSelected = zone.id == selectedZoneId
                    val isEnabled = zone.active && !zone.temporarilyDisabled
                    val fillAlpha = when {
                        !isEnabled -> 28
                        isSelected -> 92
                        else -> 58
                    }
                    val fillColor = Color.argb(
                        fillAlpha,
                        Color.red(baseColor),
                        Color.green(baseColor),
                        Color.blue(baseColor)
                    )
                    val polygon = Polygon(view).apply {
                        points = geoPoints
                        title = zone.name
                        snippet = zone.communes
                        fillPaint.color = fillColor
                        outlinePaint.color = baseColor
                        outlinePaint.strokeWidth = if (isSelected) 7f else 4f
                        if (!isEnabled) {
                            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
                        }
                        setOnClickListener { _, _, eventPos ->
                            if (latestOnMapTap != null && drawingVertices.isNotEmpty()) {
                                latestOnMapTap?.invoke(eventPos.latitude, eventPos.longitude)
                                true
                            } else {
                                latestOnZoneClick?.invoke(zone)
                                if (latestOnZoneClick == null && latestOnMapTap != null) {
                                    latestOnMapTap?.invoke(eventPos.latitude, eventPos.longitude)
                                }
                                true
                            }
                        }
                    }
                    view.overlays.add(polygon)
                }
            }

            // 3. Radius preview overlay while creating/editing a radius zone
            if (previewRadiusCenter != null && previewRadiusMeters > 50.0) {
                val circlePts = DeliveryZoneEngine.circleToPolygon(
                    previewRadiusCenter.lat,
                    previewRadiusCenter.lng,
                    previewRadiusMeters
                ).map { GeoPoint(it.lat, it.lng) }
                if (circlePts.size >= 3) {
                    val previewColor = runCatching { Color.parseColor(previewColorHex) }
                        .getOrDefault(Color.parseColor("#6D28D9"))
                    val previewPoly = Polygon(view).apply {
                        points = circlePts
                        fillPaint.color = Color.argb(
                            70,
                            Color.red(previewColor),
                            Color.green(previewColor),
                            Color.blue(previewColor)
                        )
                        outlinePaint.color = previewColor
                        outlinePaint.strokeWidth = 6f
                    }
                    view.overlays.add(previewPoly)
                }
            }

            // 4. Live Corner-to-Corner Polygon / Triangle / Rectangle Drawing preview
            if (drawingVertices.isNotEmpty()) {
                val previewColor = runCatching { Color.parseColor(previewColorHex) }
                    .getOrDefault(Color.parseColor("#6D28D9"))
                val pts = drawingVertices.map { GeoPoint(it.lat, it.lng) }
                if (pts.size >= 3) {
                    val draftPoly = Polygon(view).apply {
                        points = pts
                        fillPaint.color = Color.argb(
                            88,
                            Color.red(previewColor),
                            Color.green(previewColor),
                            Color.blue(previewColor)
                        )
                        outlinePaint.color = previewColor
                        outlinePaint.strokeWidth = 6f
                    }
                    view.overlays.add(draftPoly)
                } else if (pts.size == 2) {
                    val line = Polyline(view).apply {
                        setPoints(pts)
                        outlinePaint.color = previewColor
                        outlinePaint.strokeWidth = 7f
                    }
                    view.overlays.add(line)
                }
                drawingVertices.forEachIndexed { idx, v ->
                    val cornerMarker = Marker(view).apply {
                        position = GeoPoint(v.lat, v.lng)
                        title = "Esquina ${idx + 1}"
                        icon = createCornerBadgeDrawable(context, idx + 1, previewColor)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    view.overlays.add(cornerMarker)
                }
            }

            // 5. Restaurant Location Marker
            if (restaurantMarkerLat != null && restaurantMarkerLng != null) {
                val restMarker = Marker(view).apply {
                    position = GeoPoint(restaurantMarkerLat, restaurantMarkerLng)
                    title = restaurantTitle
                    snippet = "Local del Restaurante"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                view.overlays.add(restMarker)
            }

            // 6. Customer Delivery Marker
            if (customerMarkerLat != null && customerMarkerLng != null) {
                val custMarker = Marker(view).apply {
                    position = GeoPoint(customerMarkerLat, customerMarkerLng)
                    title = customerTitle
                    snippet = "Dirección de entrega"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                view.overlays.add(custMarker)
            }

            view.invalidate()
        }
    )
}
