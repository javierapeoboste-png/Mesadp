package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geo.DeliveryZoneEngine
import com.example.model.PlatformSettings
import com.example.model.SubscriptionPlan
import com.example.model.UiState
import com.example.viewmodel.MesaGoViewModel

@Composable
fun SuperAdminScreen(
    viewModel: MesaGoViewModel
) {
    val plansState by viewModel.subscriptionPlans.collectAsStateWithLifecycle()
    val platformState by viewModel.platformSettings.collectAsStateWithLifecycle()
    val restaurantsState by viewModel.adminRestaurants.collectAsStateWithLifecycle()
    val ordersState by viewModel.adminOrders.collectAsStateWithLifecycle()

    val plans = (plansState as? UiState.Success)?.data.orEmpty()
    val platform = (platformState as? UiState.Success)?.data
    val restaurants = (restaurantsState as? UiState.Success)?.data.orEmpty()
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()

    var editingPlan by remember { mutableStateOf<SubscriptionPlan?>(null) }
    var showPlatformDialog by remember { mutableStateOf(false) }

    val totalGmv = orders.filter { it.status != "CANCELLED" }.sumOf { it.totalClp }
    val totalCommissions = orders.filter { it.status != "CANCELLED" }.sumOf { it.commissionClp }
    val mrr = restaurants.sumOf { rest ->
        plans.firstOrNull { it.id == rest.subscriptionPlanId }?.priceClp
            ?: when (rest.subscriptionPlanId) {
                "PREMIUM" -> 29990
                "PRO" -> 19990
                else -> 9990
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SuperAdmin MESA GO", style = MaterialTheme.typography.headlineSmall)
                }
                if (plans.isEmpty()) {
                    Button(onClick = { viewModel.initializeDefaultPlans() }) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Inicializar SaaS")
                    }
                }
            }
        }

        // Revenue KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "MRR Suscripciones",
                    value = DeliveryZoneEngine.formatClp(mrr),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Comisiones",
                    value = DeliveryZoneEngine.formatClp(totalCommissions),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "GMV Pedidos",
                    value = DeliveryZoneEngine.formatClp(totalGmv),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Platform Integrations & Commissions Card
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Comisiones, Promociones y Pasarela Chile", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { showPlatformDialog = true }) {
                            Text("Configurar")
                        }
                    }
                    Text(
                        text = "Comisión base: ${platform?.defaultCommissionPct ?: 8.0}% · Promo activa: ${platform?.activePromoCode?.ifBlank { "Ninguna" } ?: "Ninguna"} (${platform?.activePromoDiscountPct ?: 0}%)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Pasarela Chile: ${platform?.paymentGatewayProvider ?: "WEBPAY_PLUS"} · Mapa por defecto: ${platform?.mapProviderDefault ?: "OPENSTREETMAP"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text("Planes de Suscripción Configurables", style = MaterialTheme.typography.titleMedium)
        }

        items(plans, key = { it.id }) { plan ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${plan.name} — ${DeliveryZoneEngine.formatClp(plan.priceClp)}/mes", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Comisión ${plan.commissionPct}% · Máx ${plan.maxZones} zonas · Máx ${plan.maxMenuItems} ítems",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editingPlan = plan }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar plan")
                    }
                }
            }
        }

        item {
            Text("Restaurantes Multi-Tenant (${restaurants.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(restaurants, key = { it.id }) { rest ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(rest.name, style = MaterialTheme.typography.titleMedium)
                        Text(rest.subscriptionPlanId, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "${rest.commune} · Estado: ${rest.subscriptionStatus} · Comisión: ${rest.commissionRatePct}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    val planToEdit = editingPlan
    if (planToEdit != null) {
        EditPlanDialog(
            plan = planToEdit,
            onDismiss = { editingPlan = null },
            onSave = { updated ->
                viewModel.saveSubscriptionPlan(updated)
                editingPlan = null
            }
        )
    }

    if (showPlatformDialog) {
        EditPlatformSettingsDialog(
            initial = platform ?: PlatformSettings(id = "global"),
            onDismiss = { showPlatformDialog = false },
            onSave = { updated ->
                viewModel.savePlatformSettings(updated)
                showPlatformDialog = false
            }
        )
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun EditPlanDialog(
    plan: SubscriptionPlan,
    onDismiss: () -> Unit,
    onSave: (SubscriptionPlan) -> Unit
) {
    var name by remember { mutableStateOf(plan.name) }
    var priceText by remember { mutableStateOf(plan.priceClp.toString()) }
    var commissionText by remember { mutableStateOf(plan.commissionPct.toString()) }
    var maxZonesText by remember { mutableStateOf(plan.maxZones.toString()) }
    var maxItemsText by remember { mutableStateOf(plan.maxMenuItems.toString()) }
    var summary by remember { mutableStateOf(plan.featuresSummary) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Plan ${plan.id}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") })
                OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter(Char::isDigit) }, label = { Text("Precio mensual CLP") })
                OutlinedTextField(value = commissionText, onValueChange = { commissionText = it }, label = { Text("Comisión (%)") })
                OutlinedTextField(value = maxZonesText, onValueChange = { maxZonesText = it.filter(Char::isDigit) }, label = { Text("Máx. zonas") })
                OutlinedTextField(value = maxItemsText, onValueChange = { maxItemsText = it.filter(Char::isDigit) }, label = { Text("Máx. productos") })
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Funcionalidades") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    plan.copy(
                        name = name.trim(),
                        priceClp = priceText.toIntOrNull() ?: plan.priceClp,
                        commissionPct = commissionText.toDoubleOrNull() ?: plan.commissionPct,
                        maxZones = maxZonesText.toIntOrNull() ?: plan.maxZones,
                        maxMenuItems = maxItemsText.toIntOrNull() ?: plan.maxMenuItems,
                        featuresSummary = summary.trim()
                    )
                )
            }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun EditPlatformSettingsDialog(
    initial: PlatformSettings,
    onDismiss: () -> Unit,
    onSave: (PlatformSettings) -> Unit
) {
    var commission by remember { mutableStateOf(initial.defaultCommissionPct.toString()) }
    var promoCode by remember { mutableStateOf(initial.activePromoCode) }
    var promoPct by remember { mutableStateOf(initial.activePromoDiscountPct.toString()) }
    var gatewayProvider by remember { mutableStateOf(initial.paymentGatewayProvider) }
    var gatewayEndpoint by remember { mutableStateOf(initial.paymentGatewayEndpoint) }
    var gatewayConfigured by remember { mutableStateOf(initial.gatewayConfigured) }
    var mapDefault by remember { mutableStateOf(initial.mapProviderDefault) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Integraciones y Plataforma") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = commission, onValueChange = { commission = it }, label = { Text("Comisión base (%)") })
                OutlinedTextField(value = promoCode, onValueChange = { promoCode = it }, label = { Text("Código promocional") })
                OutlinedTextField(value = promoPct, onValueChange = { promoPct = it.filter(Char::isDigit) }, label = { Text("Descuento promo (%)") })
                Text("Pasarela de pagos Chile:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WEBPAY_PLUS", "MERCADO_PAGO_CL", "FLOW_CL").forEach { gw ->
                        FilterChip(
                            selected = gatewayProvider == gw,
                            onClick = { gatewayProvider = gw },
                            label = { Text(gw.replace("_", " ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = gatewayEndpoint,
                    onValueChange = { gatewayEndpoint = it },
                    label = { Text("URL Backend Checkout (https://...)") }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pasarela activa en producción")
                    Switch(checked = gatewayConfigured, onCheckedChange = { gatewayConfigured = it })
                }
                Text("Proveedor cartográfico por defecto:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OPENSTREETMAP", "GOOGLE_MAPS", "MAPBOX").forEach { mp ->
                        FilterChip(
                            selected = mapDefault == mp,
                            onClick = { mapDefault = mp },
                            label = { Text(mp.replace("_", " ")) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        defaultCommissionPct = commission.toDoubleOrNull() ?: 8.0,
                        activePromoCode = promoCode.trim(),
                        activePromoDiscountPct = promoPct.toIntOrNull() ?: 0,
                        paymentGatewayProvider = gatewayProvider,
                        paymentGatewayEndpoint = gatewayEndpoint.trim(),
                        gatewayConfigured = gatewayConfigured,
                        mapProviderDefault = mapDefault
                    )
                )
            }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
