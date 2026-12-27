package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.ChangeHistory
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geo.DeliveryZoneEngine
import com.example.model.DeliveryCoverageResult
import com.example.model.DeliverySettings
import com.example.model.DeliveryZone
import com.example.model.DeliveryZonePrice
import com.example.model.GeoVertex
import com.example.model.Restaurant
import com.example.model.RestaurantLocation
import com.example.ui.map.MesaGoMapView
import com.example.ui.theme.ZonePaletteColors
import com.example.viewmodel.MesaGoViewModel
import kotlin.math.abs

private enum class MapEditMode {
    VIEW,
    SET_RESTAURANT_PIN,
    DRAW_POLYGON,
    PREVIEW_COVERAGE
}

private enum class DrawShapeStyle {
    CORNER_POLYGON,
    RECTANGLE_TWO_CORNERS
}

private fun buildRectangleFromCorners(a: GeoVertex, b: GeoVertex): List<GeoVertex> {
    val minLat = minOf(a.lat, b.lat)
    val maxLat = maxOf(a.lat, b.lat)
    val minLng = minOf(a.lng, b.lng)
    val maxLng = maxOf(a.lng, b.lng)
    val safeMaxLat = if (abs(maxLat - minLat) < 0.0002) minLat + 0.001 else maxLat
    val safeMaxLng = if (abs(maxLng - minLng) < 0.0002) minLng + 0.001 else maxLng
    return listOf(
        GeoVertex(safeMaxLat, minLng),
        GeoVertex(safeMaxLat, safeMaxLng),
        GeoVertex(minLat, safeMaxLng),
        GeoVertex(minLat, minLng)
    )
}

@Composable
fun DeliveryMapAdminScreen(
    viewModel: MesaGoViewModel,
    restaurant: Restaurant,
    location: RestaurantLocation?,
    zones: List<DeliveryZone>,
    zonePrices: List<DeliveryZonePrice>,
    settings: DeliverySettings?
) {
    val suggestions by viewModel.geocodeSuggestions.collectAsStateWithLifecycle()
    val isGeocoding by viewModel.isGeocoding.collectAsStateWithLifecycle()

    var addressQuery by remember { mutableStateOf("") }
    var mapMode by remember { mutableStateOf(MapEditMode.VIEW) }
    var drawStyle by remember { mutableStateOf(DrawShapeStyle.CORNER_POLYGON) }
    var isFullscreenMap by remember { mutableStateOf(false) }
    var drawingVertices by remember { mutableStateOf<List<GeoVertex>>(emptyList()) }
    var redrawTargetZone by remember { mutableStateOf<DeliveryZone?>(null) }
    var selectedZoneId by remember { mutableStateOf<String?>(null) }
    var previewPoint by remember { mutableStateOf<GeoVertex?>(null) }
    var focusTarget by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    var showZoneEditorDialog by remember { mutableStateOf(false) }
    var editingZone by remember { mutableStateOf<DeliveryZone?>(null) }
    var showAdvancedSettingsDialog by remember { mutableStateOf(false) }

    val baseLat = focusTarget?.first ?: location?.lat ?: -33.4489
    val baseLng = focusTarget?.second ?: location?.lng ?: -70.6693
    val priceMap = remember(zonePrices) { zonePrices.associateBy { it.zoneId } }

    val previewCoverage = remember(previewPoint, zones, zonePrices, settings, location) {
        previewPoint?.let { pt ->
            DeliveryZoneEngine.evaluateDeliveryCoverage(
                customerLat = pt.lat,
                customerLng = pt.lng,
                subtotalClp = 15000,
                zones = zones,
                zonePrices = zonePrices,
                settings = settings,
                restaurantLocation = location
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MAPA Y ZONAS DE DELIVERY",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = location?.let { "${it.address}, ${it.commune}" } ?: restaurant.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showAdvancedSettingsDialog = true }) {
                    Icon(Icons.Filled.Settings, contentDescription = "Configuración avanzada")
                }
                IconButton(onClick = { isFullscreenMap = !isFullscreenMap }) {
                    Icon(
                        imageVector = if (isFullscreenMap) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = "Alternar pantalla completa"
                    )
                }
            }
        }

        // Address & Commune Search Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = addressQuery,
                    onValueChange = { addressQuery = it },
                    placeholder = { Text("Buscar calle, comuna o sector...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_map_search_input")
                )
                Button(
                    onClick = { viewModel.searchAddress(addressQuery) },
                    enabled = addressQuery.trim().length >= 3 && !isGeocoding,
                    modifier = Modifier.height(54.dp)
                ) {
                    if (isGeocoding) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.Search, contentDescription = "Buscar")
                    }
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        suggestions.take(4).forEach { sug ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusTarget = sug.lat to sug.lng
                                        if (mapMode == MapEditMode.SET_RESTAURANT_PIN) {
                                            viewModel.saveRestaurantPinFromSuggestion(restaurant.id, sug)
                                            mapMode = MapEditMode.VIEW
                                        } else {
                                            viewModel.clearSuggestions()
                                        }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sug.shortAddress, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        sug.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = {
                                    focusTarget = sug.lat to sug.lng
                                    viewModel.saveRestaurantPinFromSuggestion(restaurant.id, sug)
                                }) {
                                    Text("Fijar Local")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Action Controls: DIBUJAR ZONA, CREAR ZONA, UBICAR LOCAL, VISTA PREVIA
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Button(
                        onClick = {
                            if (mapMode == MapEditMode.DRAW_POLYGON) {
                                mapMode = MapEditMode.VIEW
                                drawingVertices = emptyList()
                                redrawTargetZone = null
                            } else {
                                mapMode = MapEditMode.DRAW_POLYGON
                                drawingVertices = emptyList()
                                redrawTargetZone = null
                            }
                        },
                        modifier = Modifier.testTag("draw_zone_button")
                    ) {
                        Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (mapMode == MapEditMode.DRAW_POLYGON) "Cancelar Dibujo" else "DIBUJAR ZONA")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            editingZone = DeliveryZone(
                                restaurantId = restaurant.id,
                                name = "Zona ${zones.size + 1}",
                                colorHex = ZonePaletteColors[zones.size % ZonePaletteColors.size],
                                communes = location?.commune ?: restaurant.commune,
                                zoneType = "RADIUS",
                                centerLat = location?.lat ?: baseLat,
                                centerLng = location?.lng ?: baseLng,
                                radiusMeters = 2000.0,
                                estimatedMinutes = 30,
                                priority = zones.size + 1
                            )
                            showZoneEditorDialog = true
                        },
                        modifier = Modifier.testTag("create_zone_button")
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CREAR ZONA")
                    }
                }
                item {
                    FilterChip(
                        selected = mapMode == MapEditMode.SET_RESTAURANT_PIN,
                        onClick = {
                            mapMode = if (mapMode == MapEditMode.SET_RESTAURANT_PIN) MapEditMode.VIEW else MapEditMode.SET_RESTAURANT_PIN
                        },
                        leadingIcon = { Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Ubicar Local") }
                    )
                }
                item {
                    FilterChip(
                        selected = mapMode == MapEditMode.PREVIEW_COVERAGE,
                        onClick = {
                            mapMode = if (mapMode == MapEditMode.PREVIEW_COVERAGE) MapEditMode.VIEW else MapEditMode.PREVIEW_COVERAGE
                        },
                        leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Vista Previa") }
                    )
                }
            }
        }

        // Mode Helper Banner
        if (mapMode != MapEditMode.VIEW) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (mapMode) {
                            MapEditMode.SET_RESTAURANT_PIN -> {
                                Text(
                                    "Toca cualquier punto del mapa para mover la ubicación exacta de tu restaurante.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            MapEditMode.DRAW_POLYGON -> {
                                val targetBase = redrawTargetZone
                                if (targetBase != null) {
                                    Text(
                                        text = "Redibujando esquinas para: ${targetBase.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = drawStyle == DrawShapeStyle.CORNER_POLYGON,
                                        onClick = {
                                            drawStyle = DrawShapeStyle.CORNER_POLYGON
                                            drawingVertices = emptyList()
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.ChangeHistory, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Triángulo / Polígono") }
                                    )
                                    FilterChip(
                                        selected = drawStyle == DrawShapeStyle.RECTANGLE_TWO_CORNERS,
                                        onClick = {
                                            drawStyle = DrawShapeStyle.RECTANGLE_TWO_CORNERS
                                            drawingVertices = emptyList()
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Filled.CropSquare, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Rectángulo (2 esquinas)") }
                                    )
                                }
                                Text(
                                    text = if (drawStyle == DrawShapeStyle.CORNER_POLYGON) {
                                        when (drawingVertices.size) {
                                            0 -> "Toca Esquina 1 en el mapa para iniciar tu triángulo o polígono."
                                            1 -> "1 esquina marcada. Toca Esquina 2 en el mapa."
                                            2 -> "2 esquinas marcadas. Toca Esquina 3 para cerrar el triángulo."
                                            3 -> "Triángulo listo (3 esquinas). Puedes guardar o tocar otra esquina."
                                            else -> "Polígono con ${drawingVertices.size} esquinas marcadas."
                                        }
                                    } else {
                                        when (drawingVertices.size) {
                                            0 -> "Toca la primera esquina (ej: arriba izquierda) en el mapa."
                                            1 -> "Esquina 1 fijada. Toca la esquina opuesta para trazar la zona rectangular."
                                            else -> "Rectángulo trazado esquina a esquina (4 vértices listos)."
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            drawingVertices = if (drawStyle == DrawShapeStyle.RECTANGLE_TWO_CORNERS) {
                                                emptyList()
                                            } else {
                                                drawingVertices.dropLast(1)
                                            }
                                        },
                                        enabled = drawingVertices.isNotEmpty()
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Deshacer")
                                    }
                                    OutlinedButton(
                                        onClick = { drawingVertices = emptyList() },
                                        enabled = drawingVertices.isNotEmpty()
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Limpiar")
                                    }
                                    Button(
                                        onClick = {
                                            val avgLat = drawingVertices.map { it.lat }.average()
                                            val avgLng = drawingVertices.map { it.lng }.average()
                                            editingZone = if (targetBase != null) {
                                                targetBase.copy(
                                                    zoneType = "POLYGON",
                                                    vertices = drawingVertices,
                                                    centerLat = avgLat,
                                                    centerLng = avgLng,
                                                    radiusMeters = 0.0
                                                )
                                            } else {
                                                DeliveryZone(
                                                    restaurantId = restaurant.id,
                                                    name = "Zona ${zones.size + 1}",
                                                    colorHex = ZonePaletteColors[zones.size % ZonePaletteColors.size],
                                                    communes = location?.commune ?: restaurant.commune,
                                                    zoneType = "POLYGON",
                                                    vertices = drawingVertices,
                                                    centerLat = avgLat,
                                                    centerLng = avgLng,
                                                    radiusMeters = 0.0,
                                                    estimatedMinutes = 30,
                                                    priority = zones.size + 1
                                                )
                                            }
                                            showZoneEditorDialog = true
                                        },
                                        enabled = drawingVertices.size >= 3
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            when {
                                                drawingVertices.size == 3 -> "Guardar Triángulo"
                                                drawStyle == DrawShapeStyle.RECTANGLE_TWO_CORNERS && drawingVertices.size >= 4 -> "Guardar Rectángulo"
                                                else -> "Guardar (${drawingVertices.size})"
                                            }
                                        )
                                    }
                                }
                            }

                            MapEditMode.PREVIEW_COVERAGE -> {
                                Text(
                                    "Modo Vista Previa: toca cualquier calle del mapa para simular un cliente y verificar tarifa/zona.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                when (val cov = previewCoverage) {
                                    is DeliveryCoverageResult.Covered -> {
                                        Text(
                                            text = "Cobertura: ${cov.zone.name} · Tarifa: ${DeliveryZoneEngine.formatClp(cov.finalDeliveryFeeClp)} · ETA: ${cov.estimatedMinutes} min",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }

                                    is DeliveryCoverageResult.OutOfCoverage -> {
                                        Text(
                                            text = cov.message,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    is DeliveryCoverageResult.Paused -> {
                                        Text(cov.message, color = MaterialTheme.colorScheme.error)
                                    }

                                    null -> {}
                                }
                            }

                            MapEditMode.VIEW -> {}
                        }
                    }
                }
            }
        }

        // REAL INTERACTIVE MAP
        item {
            val mapHeight = if (isFullscreenMap) 520.dp else 320.dp
            Card(
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mapHeight)
                    .testTag("admin_interactive_map")
            ) {
                MesaGoMapView(
                    modifier = Modifier.fillMaxSize(),
                    centerLat = baseLat,
                    centerLng = baseLng,
                    zoomLevel = 13.5,
                    focusKey = focusTarget?.let { "${it.first},${it.second}" } ?: "init_${restaurant.id}_${location?.lat}",
                    restaurantMarkerLat = location?.lat,
                    restaurantMarkerLng = location?.lng,
                    restaurantTitle = restaurant.name,
                    customerMarkerLat = if (mapMode == MapEditMode.PREVIEW_COVERAGE) previewPoint?.lat else null,
                    customerMarkerLng = if (mapMode == MapEditMode.PREVIEW_COVERAGE) previewPoint?.lng else null,
                    customerTitle = "Prueba de cobertura",
                    zones = zones,
                    selectedZoneId = selectedZoneId,
                    drawingVertices = drawingVertices,
                    onMapTap = { lat, lng ->
                        when (mapMode) {
                            MapEditMode.SET_RESTAURANT_PIN -> {
                                viewModel.updateRestaurantPinOnMap(restaurant.id, lat, lng)
                                focusTarget = lat to lng
                                mapMode = MapEditMode.VIEW
                            }

                            MapEditMode.DRAW_POLYGON -> {
                                val tapped = GeoVertex(lat, lng)
                                drawingVertices = if (drawStyle == DrawShapeStyle.RECTANGLE_TWO_CORNERS) {
                                    when (drawingVertices.size) {
                                        0 -> listOf(tapped)
                                        1 -> buildRectangleFromCorners(drawingVertices.first(), tapped)
                                        else -> listOf(tapped)
                                    }
                                } else {
                                    if (drawingVertices.size < 64) drawingVertices + tapped else drawingVertices
                                }
                            }

                            MapEditMode.PREVIEW_COVERAGE -> {
                                previewPoint = GeoVertex(lat, lng)
                            }

                            MapEditMode.VIEW -> {}
                        }
                    },
                    onZoneClick = { zone ->
                        selectedZoneId = zone.id
                    }
                )
            }
        }

        // Zones List + Starter 4 Zones helper
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Zonas creadas (${zones.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (zones.isEmpty()) {
                    TextButton(onClick = { viewModel.createStarterFourZones(restaurant.id, location) }) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Generar 4 Zonas Base")
                    }
                }
            }
        }

        if (zones.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "No has creado zonas todavía. Pulsa \"DIBUJAR ZONA\" para trazar un polígono en el mapa, \"CREAR ZONA\" para un radio de distancia, o \"Generar 4 Zonas Base\" (Centro $1.500, Norte $2.000, Sur $2.500, Lejano $3.500).",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(zones, key = { it.id }) { zone ->
                val price = priceMap[zone.id]
                val zoneColor = runCatching { Color(android.graphics.Color.parseColor(zone.colorHex)) }
                    .getOrDefault(MaterialTheme.colorScheme.primary)
                Card(
                    onClick = {
                        selectedZoneId = zone.id
                        focusTarget = zone.centerLat to zone.centerLng
                    },
                    border = if (selectedZoneId == zone.id) BorderStroke(2.dp, zoneColor) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(zoneColor)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(zone.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${zone.communes} · ${if (zone.zoneType == "RADIUS") "Radio ${zone.radiusMeters.toInt()}m" else "Polígono (${zone.vertices.size} pts)"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = DeliveryZoneEngine.formatClp(price?.deliveryPriceClp ?: 1500),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ETA ${zone.estimatedMinutes} min · Min ${DeliveryZoneEngine.formatClp(price?.minOrderClp ?: 0)} · Prioridad #${zone.priority}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = zone.active && !zone.temporarilyDisabled,
                                    onCheckedChange = { viewModel.toggleZoneActive(restaurant.id, zone, price) }
                                )
                                IconButton(onClick = {
                                    redrawTargetZone = zone
                                    drawingVertices = emptyList()
                                    drawStyle = DrawShapeStyle.CORNER_POLYGON
                                    mapMode = MapEditMode.DRAW_POLYGON
                                    focusTarget = zone.centerLat to zone.centerLng
                                }) {
                                    Icon(Icons.Filled.Draw, contentDescription = "Redibujar esquinas de zona")
                                }
                                IconButton(onClick = {
                                    editingZone = zone
                                    showZoneEditorDialog = true
                                }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Editar zona")
                                }
                                IconButton(onClick = { viewModel.deleteDeliveryZone(restaurant.id, zone.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Eliminar zona")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- ZONE EDITOR DIALOG ---
    val targetZone = editingZone
    if (showZoneEditorDialog && targetZone != null) {
        val existingPrice = priceMap[targetZone.id]
        ZoneEditorDialog(
            initialZone = targetZone,
            initialPriceClp = existingPrice?.deliveryPriceClp ?: 1500,
            initialMinOrderClp = existingPrice?.minOrderClp ?: 5000,
            onDismiss = { showZoneEditorDialog = false },
            onSave = { updatedZone, priceClp, minOrderClp ->
                viewModel.saveDeliveryZone(restaurant.id, updatedZone, priceClp, minOrderClp)
                drawingVertices = emptyList()
                redrawTargetZone = null
                mapMode = MapEditMode.VIEW
                showZoneEditorDialog = false
            }
        )
    }

    // --- ADVANCED DELIVERY SETTINGS DIALOG ---
    if (showAdvancedSettingsDialog) {
        AdvancedDeliverySettingsDialog(
            initialSettings = settings,
            onDismiss = { showAdvancedSettingsDialog = false },
            onSave = { threshold, mode, hours, paused, provider ->
                viewModel.saveDeliverySettings(restaurant.id, threshold, mode, hours, paused, provider)
                showAdvancedSettingsDialog = false
            }
        )
    }
}

@Composable
private fun ZoneEditorDialog(
    initialZone: DeliveryZone,
    initialPriceClp: Int,
    initialMinOrderClp: Int,
    onDismiss: () -> Unit,
    onSave: (DeliveryZone, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf(initialZone.name) }
    var communes by remember { mutableStateOf(initialZone.communes) }
    var colorHex by remember { mutableStateOf(initialZone.colorHex) }
    var zoneType by remember { mutableStateOf(initialZone.zoneType) }
    var radiusMeters by remember { mutableDoubleStateOf(initialZone.radiusMeters.takeIf { it > 0 } ?: 2000.0) }
    var priceText by remember { mutableStateOf(initialPriceClp.toString()) }
    var minOrderText by remember { mutableStateOf(initialMinOrderClp.toString()) }
    var etaText by remember { mutableStateOf(initialZone.estimatedMinutes.toString()) }
    var priority by remember { mutableIntStateOf(initialZone.priority) }
    var scheduleStart by remember { mutableStateOf(initialZone.scheduleStart) }
    var scheduleEnd by remember { mutableStateOf(initialZone.scheduleEnd) }
    var tempDisabled by remember { mutableStateOf(initialZone.temporarilyDisabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialZone.id.isBlank()) "Configurar Zona" else "Editar Zona") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de zona (ej. Zona 1: Centro)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = communes,
                    onValueChange = { communes = it },
                    label = { Text("Comunas o sectores incluidos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit) },
                        label = { Text("Tarifa CLP") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minOrderText,
                        onValueChange = { minOrderText = it.filter(Char::isDigit) },
                        label = { Text("Mínimo CLP") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = etaText,
                        onValueChange = { etaText = it.filter(Char::isDigit) },
                        label = { Text("Tiempo (min)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priority.toString(),
                        onValueChange = { priority = it.toIntOrNull()?.coerceIn(1, 100) ?: 1 },
                        label = { Text("Prioridad (1=alta)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (zoneType == "RADIUS") {
                    Text("Radio de cobertura: ${(radiusMeters / 1000.0).let { "%.1f km".format(it) }}")
                    Slider(
                        value = radiusMeters.toFloat(),
                        onValueChange = { radiusMeters = it.toDouble() },
                        valueRange = 500f..15000f
                    )
                } else {
                    Text(
                        text = "Polígono trazado con ${initialZone.vertices.size} vértices geográficos.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scheduleStart,
                        onValueChange = { scheduleStart = it.take(5) },
                        label = { Text("Inicio (HH:MM)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = scheduleEnd,
                        onValueChange = { scheduleEnd = it.take(5) },
                        label = { Text("Fin (HH:MM)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Color identificador:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ZonePaletteColors.forEach { hex ->
                        val c = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { colorHex = hex }
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = c,
                                border = if (colorHex == hex) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                modifier = Modifier.size(34.dp)
                            ) {}
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Deshabilitada temporalmente")
                    Switch(checked = tempDisabled, onCheckedChange = { tempDisabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val priceClp = priceText.toIntOrNull() ?: 1500
                    val minClp = minOrderText.toIntOrNull() ?: 0
                    val eta = (etaText.toIntOrNull() ?: 30).coerceIn(5, 180)
                    onSave(
                        initialZone.copy(
                            name = name.trim(),
                            communes = communes.trim(),
                            colorHex = colorHex,
                            zoneType = zoneType,
                            radiusMeters = if (zoneType == "RADIUS") radiusMeters else 0.0,
                            estimatedMinutes = eta,
                            priority = priority,
                            temporarilyDisabled = tempDisabled,
                            scheduleStart = scheduleStart,
                            scheduleEnd = scheduleEnd
                        ),
                        priceClp,
                        minClp
                    )
                },
                enabled = name.trim().length >= 2 && communes.trim().isNotEmpty()
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun AdvancedDeliverySettingsDialog(
    initialSettings: DeliverySettings?,
    onDismiss: () -> Unit,
    onSave: (Int, String, String, Boolean, String) -> Unit
) {
    var thresholdText by remember { mutableStateOf((initialSettings?.freeDeliveryThresholdClp ?: 25000).toString()) }
    var conflictMode by remember { mutableStateOf(initialSettings?.conflictResolutionMode ?: "HIGHEST_PRIORITY") }
    var hoursText by remember { mutableStateOf(initialSettings?.coverageHoursText ?: "09:00 - 23:30") }
    var paused by remember { mutableStateOf(initialSettings?.deliveryPaused ?: false) }
    var provider by remember { mutableStateOf(initialSettings?.providerType ?: "OPENSTREETMAP") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configuración Avanzada de Delivery") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it.filter(Char::isDigit) },
                    label = { Text("Delivery gratis desde monto (CLP, 0 = desactivado)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it },
                    label = { Text("Horario global de cobertura") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Regla de prioridad si dos zonas se superponen:", style = MaterialTheme.typography.labelMedium)
                listOf(
                    "HIGHEST_PRIORITY" to "Mayor prioridad configurada",
                    "LOWEST_PRICE" to "Tarifa más económica",
                    "CLOSEST_DISTANCE" to "Menor distancia al local"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = conflictMode == key,
                        onClick = { conflictMode = key },
                        label = { Text(label) }
                    )
                }
                Text("Motor cartográfico:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OPENSTREETMAP", "GOOGLE_MAPS", "MAPBOX").forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = { provider = p },
                            label = { Text(p.replace("_", " ")) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pausar delivery temporalmente")
                    Switch(checked = paused, onCheckedChange = { paused = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(thresholdText.toIntOrNull() ?: 0, conflictMode, hoursText, paused, provider)
            }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
