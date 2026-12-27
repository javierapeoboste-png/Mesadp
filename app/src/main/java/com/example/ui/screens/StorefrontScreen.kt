package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.geo.DeliveryZoneEngine
import com.example.model.DeliveryCoverageResult
import com.example.model.MenuItem
import com.example.model.Restaurant
import com.example.model.UiState
import com.example.ui.components.QrShareDialog
import com.example.ui.map.MesaGoMapView
import com.example.util.rememberBase64ImageBitmap
import com.example.viewmodel.MesaGoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorefrontScreen(
    viewModel: MesaGoViewModel,
    onNavigateToRestaurantPortal: () -> Unit,
    onOrderPlaced: () -> Unit
) {
    val restaurantsState by viewModel.activeRestaurants.collectAsStateWithLifecycle()
    val selectedRestaurantId by viewModel.selectedStoreRestaurantId.collectAsStateWithLifecycle()
    val menuItems by viewModel.storeMenuItems.collectAsStateWithLifecycle()
    val zones by viewModel.storeZones.collectAsStateWithLifecycle()
    val storeLocation by viewModel.storeLocation.collectAsStateWithLifecycle()
    val deliverySettings by viewModel.storeDeliverySettings.collectAsStateWithLifecycle()
    val savedAddresses by viewModel.savedAddresses.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val cartSubtotal by viewModel.cartSubtotalClp.collectAsStateWithLifecycle()
    val customerAddress by viewModel.customerDeliveryAddress.collectAsStateWithLifecycle()
    val coverageResult by viewModel.storeCoverageResult.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val fallbackRestaurant by viewModel.selectedFallbackRestaurant.collectAsStateWithLifecycle()
    var showAddressPickerSheet by remember { mutableStateOf(false) }
    var showCartSheet by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showOpenByCodeDialog by remember { mutableStateOf(false) }
    var storeCodeInput by remember { mutableStateOf("") }
    var searchFilter by remember { mutableStateOf("") }

    val restaurants = (restaurantsState as? UiState.Success)?.data.orEmpty()
    val selectedRestaurant = restaurants.firstOrNull { it.id == selectedRestaurantId }
        ?: fallbackRestaurant?.takeIf { it.id == selectedRestaurantId }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedRestaurant == null) {
            // --- MULTI-TENANT RESTAURANT DIRECTORY ---
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchFilter,
                            onValueChange = { searchFilter = it },
                            placeholder = { Text("Buscar restaurantes o comuna...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_search_input")
                        )
                        OutlinedButton(
                            onClick = { showOpenByCodeDialog = true },
                            modifier = Modifier.height(54.dp)
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Abrir por código", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Código")
                        }
                    }
                }

                when (val state = restaurantsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val filtered = state.data.filter {
                            searchFilter.isBlank() ||
                                it.name.contains(searchFilter, ignoreCase = true) ||
                                it.category.contains(searchFilter, ignoreCase = true) ||
                                it.commune.contains(searchFilter, ignoreCase = true)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Storefront,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Text(
                                            text = "Aún no hay restaurantes publicados",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Crea tu primer restaurante en el panel Mi Local, ubica su dirección en el mapa real y dibuja sus zonas de delivery.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onNavigateToRestaurantPortal,
                                            modifier = Modifier.testTag("empty_go_create_restaurant")
                                        ) {
                                            Text("Registrar Restaurante")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(filtered, key = { it.id }) { rest ->
                                RestaurantDirectoryCard(
                                    restaurant = rest,
                                    onClick = { viewModel.selectStoreRestaurant(rest.id) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // --- DIGITAL STOREFRONT FOR SELECTED RESTAURANT ---
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        val headerLogo = rememberBase64ImageBitmap(selectedRestaurant.logoBase64)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = { viewModel.selectStoreRestaurant(null) },
                                modifier = Modifier.testTag("store_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Volver a restaurantes"
                                )
                            }
                            if (headerLogo != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Image(
                                        bitmap = headerLogo,
                                        contentDescription = selectedRestaurant.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedRestaurant.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedRestaurant.category} · ${selectedRestaurant.commune}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showQrDialog = true },
                                modifier = Modifier.testTag("store_qr_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCode2,
                                    contentDescription = "Compartir catálogo y QR"
                                )
                            }
                        }

                        // Delivery Address & Real-Time Coverage Banner
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            onClick = { showAddressPickerSheet = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("select_delivery_address_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = customerAddress?.formattedAddress
                                            ?: "Ingresa o selecciona tu dirección en el mapa",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    when (val cov = coverageResult) {
                                        null -> Text(
                                            text = "Toca para consultar cobertura y tarifa de delivery",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        is DeliveryCoverageResult.Covered -> {
                                            val feeText = if (cov.freeDeliveryApplied) {
                                                "Envío GRATIS (por monto mínimo)"
                                            } else {
                                                "Delivery: ${DeliveryZoneEngine.formatClp(cov.finalDeliveryFeeClp)}"
                                            }
                                            Text(
                                                text = "${cov.zone.name} · $feeText · ${cov.estimatedMinutes} min",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }

                                        is DeliveryCoverageResult.OutOfCoverage -> {
                                            Text(
                                                text = cov.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }

                                        is DeliveryCoverageResult.Paused -> {
                                            Text(
                                                text = cov.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (customerAddress == null) "Ubicar" else "Cambiar",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        val threshold = deliverySettings?.freeDeliveryThresholdClp ?: 0
                        if (threshold > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val remaining = (threshold - cartSubtotal).coerceAtLeast(0)
                            Text(
                                text = if (remaining == 0 && cartSubtotal > 0) {
                                    "Envío gratis aplicado por superar ${DeliveryZoneEngine.formatClp(threshold)}"
                                } else {
                                    "Envío gratis sobre ${DeliveryZoneEngine.formatClp(threshold)} en compras"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Menu Items
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeItems = menuItems.filter { it.available }
                    if (activeItems.isEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Este restaurante aún no tiene platos disponibles en su catálogo.",
                                    modifier = Modifier.padding(20.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(activeItems, key = { it.id }) { item ->
                            val qty = cartItems.firstOrNull { it.menuItem.id == item.id }?.quantity ?: 0
                            StoreMenuItemCard(
                                item = item,
                                quantityInCart = qty,
                                onAdd = { viewModel.addToCart(item) },
                                onRemove = { viewModel.removeFromCart(item.id) }
                            )
                        }
                    }
                }

                // Sticky Cart Bar
                if (cartItems.isNotEmpty()) {
                    val cov = coverageResult
                    val deliveryFee = (cov as? DeliveryCoverageResult.Covered)?.finalDeliveryFeeClp ?: 0
                    val total = cartSubtotal + deliveryFee
                    Surface(
                        shadowElevation = 8.dp,
                        tonalElevation = 4.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "${cartItems.sumOf { it.quantity }} productos",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Total: ${DeliveryZoneEngine.formatClp(total)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = { showCartSheet = true },
                                modifier = Modifier.testTag("open_cart_button")
                            ) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ver Carrito")
                            }
                        }
                    }
                }
            }
        }
    }

    // --- ADDRESS PICKER & REAL COVERAGE MAP SHEET ---
    if (showAddressPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddressPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            CustomerAddressMapSheet(
                viewModel = viewModel,
                restaurant = selectedRestaurant,
                storeLat = storeLocation?.lat ?: -33.4489,
                storeLng = storeLocation?.lng ?: -70.6693,
                zones = zones,
                savedAddresses = (savedAddresses as? UiState.Success)?.data.orEmpty(),
                onConfirm = { showAddressPickerSheet = false }
            )
        }
    }

    // --- CHECKOUT & CART SUMMARY SHEET ---
    if (showCartSheet && selectedRestaurant != null) {
        ModalBottomSheet(
            onDismissRequest = { showCartSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            val cov = coverageResult
            val covered = cov as? DeliveryCoverageResult.Covered
            val deliveryFee = covered?.finalDeliveryFeeClp ?: 0
            val total = cartSubtotal + deliveryFee
            var paymentMethod by remember { mutableStateOf("WEBPAY_PLUS") }
            var customerRut by remember { mutableStateOf("") }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Resumen de Pedido", style = MaterialTheme.typography.headlineSmall)

                cartItems.forEach { ci ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ci.quantity}x ${ci.menuItem.name}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = DeliveryZoneEngine.formatClp(ci.menuItem.priceClp * ci.quantity),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }

                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Subtotal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(DeliveryZoneEngine.formatClp(cartSubtotal))
                }

                if (customerAddress == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Falta tu dirección de entrega", fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = {
                                showCartSheet = false
                                showAddressPickerSheet = true
                            }) {
                                Text("Seleccionar en el mapa")
                            }
                        }
                    }
                } else {
                    when (cov) {
                        is DeliveryCoverageResult.Covered -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Delivery (${cov.zone.name} · ${cov.estimatedMinutes} min)")
                                Text(
                                    text = if (cov.freeDeliveryApplied) "GRATIS" else DeliveryZoneEngine.formatClp(cov.finalDeliveryFeeClp),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (cov.missingForMinOrderClp > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Pedido mínimo para ${cov.zone.name}: ${DeliveryZoneEngine.formatClp(cov.zonePrice.minOrderClp)}. Faltan ${DeliveryZoneEngine.formatClp(cov.missingForMinOrderClp)}.",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        is DeliveryCoverageResult.OutOfCoverage -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cov.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is DeliveryCoverageResult.Paused -> {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = cov.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        null -> {}
                    }
                }

                HorizontalDivider()

                Text("Medio de pago (Boleta Electrónica):", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val methods = listOf(
                        "WEBPAY_PLUS" to "Webpay Plus",
                        "MERCADO_PAGO_CL" to "Mercado Pago",
                        "FLOW_CL" to "Flow",
                        "TRANSFERENCIA" to "Transferencia",
                        "EFECTIVO" to "Efectivo"
                    )
                    items(methods) { (code, label) ->
                        FilterChip(
                            selected = paymentMethod == code,
                            onClick = { paymentMethod = code },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = customerRut,
                    onValueChange = { customerRut = it.take(20) },
                    label = { Text("RUT para boleta (opcional, ej: 12.345.678-9)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total (IVA 19% incluido)", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = DeliveryZoneEngine.formatClp(total),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val canOrder = covered != null && covered.missingForMinOrderClp == 0 && !isBusy
                Button(
                    onClick = {
                        viewModel.placeOrder(
                            restaurant = selectedRestaurant,
                            paymentMethod = paymentMethod,
                            customerRut = customerRut
                        ) {
                            showCartSheet = false
                            onOrderPlaced()
                        }
                    },
                    enabled = canOrder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_order_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Confirmar y Emitir Boleta (${DeliveryZoneEngine.formatClp(total)})")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showQrDialog && selectedRestaurant != null) {
        QrShareDialog(
            restaurant = selectedRestaurant,
            onDismiss = { showQrDialog = false },
            onInfoMessage = { viewModel.showInfoMessage(it) }
        )
    }

    if (showOpenByCodeDialog) {
        AlertDialog(
            onDismissRequest = { showOpenByCodeDialog = false },
            title = { Text("Abrir Tienda por Código o Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pega el enlace compartido (mesago://tienda/...) o el código de la tienda para ver su catálogo online.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = storeCodeInput,
                        onValueChange = { storeCodeInput = it },
                        label = { Text("Código o URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.openStoreByCodeOrUri(storeCodeInput)
                        showOpenByCodeDialog = false
                        storeCodeInput = ""
                    },
                    enabled = storeCodeInput.trim().isNotEmpty()
                ) {
                    Text("Abrir Catálogo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOpenByCodeDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun CustomerAddressMapSheet(
    viewModel: MesaGoViewModel,
    restaurant: Restaurant?,
    storeLat: Double,
    storeLng: Double,
    zones: List<com.example.model.DeliveryZone>,
    savedAddresses: List<com.example.model.DeliveryAddress>,
    onConfirm: () -> Unit
) {
    val suggestions by viewModel.geocodeSuggestions.collectAsStateWithLifecycle()
    val isGeocoding by viewModel.isGeocoding.collectAsStateWithLifecycle()
    val currentAddr by viewModel.customerDeliveryAddress.collectAsStateWithLifecycle()
    val coverage by viewModel.storeCoverageResult.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Dirección y Cobertura Real", style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = onConfirm) {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Ej: Av. Providencia 1500, Santiago") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("customer_address_search_input")
            )
            Button(
                onClick = { viewModel.searchAddress(query) },
                enabled = query.trim().length >= 3 && !isGeocoding,
                modifier = Modifier.height(54.dp)
            ) {
                if (isGeocoding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Filled.Search, contentDescription = "Buscar dirección")
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    suggestions.take(4).forEach { sug ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    query = sug.shortAddress
                                    viewModel.selectCustomerSuggestion(sug)
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(sug.shortAddress, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    sug.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        if (savedAddresses.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(savedAddresses, key = { it.id }) { addr ->
                    FilterChip(
                        selected = currentAddr?.formattedAddress == addr.formattedAddress,
                        onClick = { viewModel.setCustomerSavedAddress(addr) },
                        label = { Text("${addr.label}: ${addr.commune}") }
                    )
                }
            }
        }

        Text(
            text = "También puedes tocar directamente el mapa para fijar tu pin exacto:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
        ) {
            MesaGoMapView(
                modifier = Modifier.fillMaxSize(),
                centerLat = currentAddr?.lat ?: storeLat,
                centerLng = currentAddr?.lng ?: storeLng,
                zoomLevel = 13.5,
                focusKey = currentAddr?.let { "${it.lat},${it.lng}" } ?: "store_${restaurant?.id}",
                restaurantMarkerLat = storeLat,
                restaurantMarkerLng = storeLng,
                restaurantTitle = restaurant?.name ?: "Restaurante",
                customerMarkerLat = currentAddr?.lat,
                customerMarkerLng = currentAddr?.lng,
                customerTitle = currentAddr?.label ?: "Mi ubicación",
                zones = zones,
                onMapTap = { lat, lng ->
                    viewModel.selectCustomerMapPoint(lat, lng)
                }
            )
        }

        when (val cov = coverage) {
            is DeliveryCoverageResult.Covered -> {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cobertura confirmada: ${cov.zone.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Tarifa: ${DeliveryZoneEngine.formatClp(cov.finalDeliveryFeeClp)} · Tiempo estimado: ${cov.estimatedMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            is DeliveryCoverageResult.OutOfCoverage -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = stringResource(R.string.out_of_coverage_msg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            is DeliveryCoverageResult.Paused -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cov.message,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            null -> {}
        }

        Button(
            onClick = onConfirm,
            enabled = currentAddr != null,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("confirm_address_button")
        ) {
            Text("Confirmar Dirección")
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun RestaurantDirectoryCard(
    restaurant: Restaurant,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restaurant_card_${restaurant.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val restLogo = rememberBase64ImageBitmap(restaurant.logoBase64)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(56.dp)
            ) {
                if (restLogo != null) {
                    Image(
                        bitmap = restLogo,
                        contentDescription = "Logo ${restaurant.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Storefront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(restaurant.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${restaurant.category} · ${restaurant.commune}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (restaurant.description.isNotBlank()) {
                    Text(
                        text = restaurant.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.DeliveryDining,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Ver menú",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun StoreMenuItemCard(
    item: MenuItem,
    quantityInCart: Int,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    val itemPhoto = rememberBase64ImageBitmap(item.imageBase64)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (itemPhoto != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(72.dp)
                ) {
                    Image(
                        bitmap = itemPhoto,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(text = item.name, style = MaterialTheme.typography.titleMedium)
                if (item.description.isNotBlank()) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = DeliveryZoneEngine.formatClp(item.priceClp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            if (quantityInCart == 0) {
                OutlinedButton(
                    onClick = onAdd,
                    modifier = Modifier.testTag("add_item_${item.id}")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Agregar")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Filled.Remove, contentDescription = "Quitar uno")
                    }
                    Text(
                        text = quantityInCart.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Filled.Add, contentDescription = "Agregar uno")
                    }
                }
            }
        }
    }
}
