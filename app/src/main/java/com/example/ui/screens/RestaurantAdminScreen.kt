package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geo.DeliveryZoneEngine
import com.example.model.MenuItem
import com.example.model.PlatformSettings
import com.example.model.Restaurant
import com.example.model.SubscriptionPlan
import com.example.model.UiState
import com.example.ui.components.QrShareDialog
import com.example.util.ImageUtils
import com.example.util.rememberBase64ImageBitmap
import com.example.viewmodel.MesaGoViewModel

@Composable
fun RestaurantAdminScreen(
    viewModel: MesaGoViewModel
) {
    val ownerRestaurantsState by viewModel.ownerRestaurants.collectAsStateWithLifecycle()
    val selectedOwnerRestId by viewModel.selectedOwnerRestaurantId.collectAsStateWithLifecycle()
    val menuItems by viewModel.ownerMenuItems.collectAsStateWithLifecycle()
    val zones by viewModel.ownerZones.collectAsStateWithLifecycle()
    val zonePrices by viewModel.ownerZonePrices.collectAsStateWithLifecycle()
    val settings by viewModel.ownerDeliverySettings.collectAsStateWithLifecycle()
    val location by viewModel.ownerLocation.collectAsStateWithLifecycle()
    val plansState by viewModel.subscriptionPlans.collectAsStateWithLifecycle()
    val platformSettingsState by viewModel.platformSettings.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showCreateRestaurantDialog by remember { mutableStateOf(false) }
    var showQrShareDialog by remember { mutableStateOf(false) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    val restaurants = (ownerRestaurantsState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(restaurants) {
        if (selectedOwnerRestId == null && restaurants.isNotEmpty()) {
            viewModel.selectOwnerRestaurant(restaurants.first().id)
        }
    }
    val activeRestaurant = restaurants.firstOrNull { it.id == selectedOwnerRestId } ?: restaurants.firstOrNull()

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val rest = activeRestaurant ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            ImageUtils.encodeUriToBase64Jpeg(context, uri, maxDimensionPx = 380)
                .onSuccess { base64 -> viewModel.updateRestaurantLogo(rest.id, base64) }
                .onFailure { viewModel.showInfoMessage("No se pudo procesar la imagen del logo.") }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-tenant Restaurant Switcher Bar
        Surface(tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (restaurants.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(restaurants, key = { it.id }) { rest ->
                            FilterChip(
                                selected = activeRestaurant?.id == rest.id,
                                onClick = { viewModel.selectOwnerRestaurant(rest.id) },
                                label = { Text(rest.name) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Panel de Restaurante",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = { showCreateRestaurantDialog = true },
                    modifier = Modifier.testTag("new_restaurant_button")
                ) {
                    Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nuevo Local")
                }
            }
        }

        if (ownerRestaurantsState is UiState.Loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (activeRestaurant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.AddBusiness,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                        Text("Crea tu Tienda en MESA GO", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Cada restaurante opera con aislamiento multi-tenant: mapa privado, zonas por polígono o radio, catálogo digital y pedidos en tiempo real.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showCreateRestaurantDialog = true },
                            modifier = Modifier.testTag("cta_create_first_restaurant")
                        ) {
                            Text("Crear Mi Restaurante")
                        }
                    }
                }
            }
        } else {
            // Brand Logo & QR Online Catalog Bar
            val logoBmp = rememberBase64ImageBitmap(activeRestaurant.logoBase64)
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = {
                            logoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("restaurant_logo_picker_button")
                    ) {
                        if (logoBmp != null) {
                            Image(
                                bitmap = logoBmp,
                                contentDescription = "Cambiar logo del restaurante",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.AddPhotoAlternate,
                                    contentDescription = "Subir logo",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeRestaurant.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (logoBmp == null) "Toca el ícono para subir tu logo" else "Logo activo · Toca para cambiar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showQrShareDialog = true },
                        modifier = Modifier.testTag("share_catalog_qr_button")
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("QR y Link")
                    }
                }
            }

            val tabs = listOf(
                "Mapa y Zonas" to Icons.Filled.Map,
                "Menú Digital" to Icons.Filled.RestaurantMenu,
                "Suscripción" to Icons.Filled.CreditCard
            )
            PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
                tabs.forEachIndexed { idx, (label, icon) ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }

            when (selectedTabIndex) {
                0 -> DeliveryMapAdminScreen(
                    viewModel = viewModel,
                    restaurant = activeRestaurant,
                    location = location,
                    zones = zones,
                    zonePrices = zonePrices,
                    settings = settings
                )

                1 -> RestaurantMenuTab(
                    viewModel = viewModel,
                    restaurant = activeRestaurant,
                    menuItems = menuItems
                )

                2 -> RestaurantSubscriptionTab(
                    viewModel = viewModel,
                    restaurant = activeRestaurant,
                    plans = (plansState as? UiState.Success)?.data.orEmpty(),
                    platformSettings = (platformSettingsState as? UiState.Success)?.data
                )
            }
        }
    }

    if (showCreateRestaurantDialog) {
        CreateRestaurantDialog(
            viewModel = viewModel,
            onDismiss = { showCreateRestaurantDialog = false },
            onCreate = { name, category, desc, phone, address, commune, lat, lng, logoBase64 ->
                viewModel.createRestaurant(name, category, desc, phone, address, commune, lat, lng, logoBase64)
                showCreateRestaurantDialog = false
            }
        )
    }

    val qrTarget = activeRestaurant
    if (showQrShareDialog && qrTarget != null) {
        QrShareDialog(
            restaurant = qrTarget,
            onDismiss = { showQrShareDialog = false },
            onInfoMessage = { viewModel.showInfoMessage(it) }
        )
    }
}

@Composable
private fun RestaurantMenuTab(
    viewModel: MesaGoViewModel,
    restaurant: Restaurant,
    menuItems: List<MenuItem>
) {
    var editingItem by remember { mutableStateOf<MenuItem?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (menuItems.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Catálogo vacío", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Agrega platos, combos o bebidas para que aparezcan inmediatamente en tu tienda digital.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(menuItems, key = { it.id }) { item ->
                    val itemBmp = rememberBase64ImageBitmap(item.imageBase64)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(56.dp)
                            ) {
                                if (itemBmp != null) {
                                    Image(
                                        bitmap = itemBmp,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.RestaurantMenu,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                if (item.description.isNotBlank()) {
                                    Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    DeliveryZoneEngine.formatClp(item.priceClp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Switch(
                                checked = item.available,
                                onCheckedChange = {
                                    viewModel.saveMenuItem(restaurant.id, item.copy(available = !item.available))
                                }
                            )
                            IconButton(onClick = {
                                editingItem = item
                                showEditor = true
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Editar plato")
                            }
                            IconButton(onClick = { viewModel.deleteMenuItem(restaurant.id, item.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Eliminar plato")
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingItem = MenuItem(restaurantId = restaurant.id)
                showEditor = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_menu_item_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Agregar producto")
        }
    }

    val target = editingItem
    if (showEditor && target != null) {
        MenuItemDialog(
            initial = target,
            onDismiss = { showEditor = false },
            onSave = { updated ->
                viewModel.saveMenuItem(restaurant.id, updated)
                showEditor = false
            }
        )
    }
}

@Composable
private fun RestaurantSubscriptionTab(
    viewModel: MesaGoViewModel,
    restaurant: Restaurant,
    plans: List<SubscriptionPlan>,
    platformSettings: PlatformSettings?
) {
    val context = LocalContext.current
    val effectivePlans = plans.ifEmpty {
        listOf(
            SubscriptionPlan(
                id = "BASIC",
                name = "BÁSICO",
                priceClp = 9990,
                commissionPct = 8.0,
                maxZones = 4,
                maxMenuItems = 40,
                featuresSummary = "Tienda digital, mapa real y hasta 4 zonas de delivery."
            ),
            SubscriptionPlan(
                id = "PRO",
                name = "PROFESIONAL",
                priceClp = 19990,
                commissionPct = 5.0,
                maxZones = 15,
                maxMenuItems = 150,
                featuresSummary = "Hasta 15 zonas, prioridades avanzadas y envíos gratis por monto."
            ),
            SubscriptionPlan(
                id = "PREMIUM",
                name = "PREMIUM",
                priceClp = 29990,
                commissionPct = 2.5,
                maxZones = 50,
                maxMenuItems = 500,
                featuresSummary = "Zonas ilimitadas (50+), menor comisión (2.5%) y soporte dedicado."
            )
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Plan Actual: ${restaurant.subscriptionPlanId}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Estado: ${restaurant.subscriptionStatus} · Comisión plataforma: ${restaurant.commissionRatePct}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val gw = platformSettings?.paymentGatewayProvider ?: "WEBPAY_PLUS"
                    val configured = platformSettings?.gatewayConfigured == true && !platformSettings.paymentGatewayEndpoint.isBlank()
                    Text(
                        text = if (configured) {
                            "Pasarela Chile conectada: $gw"
                        } else {
                            "Pasarela Chile ($gw): configura el endpoint de checkout en SuperAdmin o backend (/api/payments/chile/create) para pagos en producción."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(effectivePlans, key = { it.id }) { plan ->
            val isCurrent = restaurant.subscriptionPlanId == plan.id
            Card(
                border = if (isCurrent) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(plan.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${DeliveryZoneEngine.formatClp(plan.priceClp)}/mes",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(plan.featuresSummary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Hasta ${plan.maxZones} zonas · ${plan.maxMenuItems} productos · Comisión ${plan.commissionPct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val endpoint = platformSettings?.paymentGatewayEndpoint.orEmpty().trim()
                            if (endpoint.startsWith("https://") && platformSettings?.gatewayConfigured == true) {
                                val checkoutUri = Uri.parse(endpoint).buildUpon()
                                    .appendQueryParameter("restaurantId", restaurant.id)
                                    .appendQueryParameter("planId", plan.id)
                                    .appendQueryParameter("amountClp", plan.priceClp.toString())
                                    .build()
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, checkoutUri))
                                }.onFailure {
                                    viewModel.showInfoMessage("No se pudo abrir el navegador hacia la pasarela de pago.")
                                }
                            } else {
                                viewModel.showInfoMessage(
                                    "Integración real requerida: configura PAYMENT_GATEWAY_ENDPOINT (Webpay Plus / Mercado Pago Chile / Flow) en SuperAdmin antes de procesar cobros reales."
                                )
                            }
                        },
                        enabled = !isCurrent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isCurrent) "Plan Activo" else "Contratar ${plan.name} (Chile)")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateRestaurantDialog(
    viewModel: MesaGoViewModel,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, String, Double, Double, String) -> Unit
) {
    val context = LocalContext.current
    val suggestions by viewModel.geocodeSuggestions.collectAsStateWithLifecycle()
    val isGeocoding by viewModel.isGeocoding.collectAsStateWithLifecycle()

    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Cocina Chilena") }
    var description by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("+56 9 ") }
    var address by remember { mutableStateOf("") }
    var commune by remember { mutableStateOf("Providencia") }
    var lat by remember { mutableStateOf(-33.4372) }
    var lng by remember { mutableStateOf(-70.6506) }
    var logoBase64 by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            ImageUtils.encodeUriToBase64Jpeg(context, uri, maxDimensionPx = 380)
                .onSuccess { logoBase64 = it }
                .onFailure { viewModel.showInfoMessage("No se pudo cargar el logo.") }
        }
    }
    val previewLogo = rememberBase64ImageBitmap(logoBase64)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Restaurante en MESA GO") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        if (previewLogo != null) {
                            Image(
                                bitmap = previewLogo,
                                contentDescription = "Logo del restaurante",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (previewLogo == null) "Subir Logo" else "Cambiar Logo")
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del Restaurante") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría (Sushi, Pizzería, Chilena...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción corta") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Teléfono") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Dirección exacta") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.searchAddress(address) },
                        enabled = address.trim().length >= 3 && !isGeocoding
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Geocodificar dirección")
                    }
                }
                if (suggestions.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(4.dp)) {
                            suggestions.take(3).forEach { sug ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            address = sug.shortAddress
                                            commune = sug.commune
                                            lat = sug.lat
                                            lng = sug.lng
                                            viewModel.clearSuggestions()
                                        }
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(sug.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = commune,
                    onValueChange = { commune = it },
                    label = { Text("Comuna") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, category, description, phone, address, commune, lat, lng, logoBase64) },
                enabled = name.trim().length >= 2 && address.trim().length >= 2 && commune.trim().length >= 2
            ) {
                Text("Crear Local")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun MenuItemDialog(
    initial: MenuItem,
    onDismiss: () -> Unit,
    onSave: (MenuItem) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(initial.category) }
    var priceText by remember { mutableStateOf(initial.priceClp.toString()) }
    var imageBase64 by remember { mutableStateOf(initial.imageBase64) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            ImageUtils.encodeUriToBase64Jpeg(context, uri, maxDimensionPx = 440)
                .onSuccess { imageBase64 = it }
        }
    }
    val photoBmp = rememberBase64ImageBitmap(imageBase64)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Nuevo Plato" else "Editar Plato") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(64.dp)
                    ) {
                        if (photoBmp != null) {
                            Image(
                                bitmap = photoBmp,
                                contentDescription = "Foto del producto",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.RestaurantMenu, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (photoBmp == null) "Subir Foto" else "Cambiar Foto")
                        }
                        if (imageBase64.isNotBlank()) {
                            TextButton(onClick = { imageBase64 = "" }) {
                                Text("Quitar foto")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del producto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter(Char::isDigit) },
                    label = { Text("Precio CLP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val price = priceText.toIntOrNull() ?: 0
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            description = description.trim(),
                            category = category.trim(),
                            priceClp = price,
                            imageBase64 = imageBase64
                        )
                    )
                },
                enabled = name.trim().length >= 2 && price in 100..500000
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
