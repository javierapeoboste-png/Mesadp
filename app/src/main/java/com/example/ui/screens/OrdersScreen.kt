package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.geo.DeliveryZoneEngine
import com.example.model.Order
import com.example.model.UiState
import com.example.util.BoletaHelper
import com.example.util.QrCodeHelper
import com.example.viewmodel.MesaGoViewModel

@Composable
fun OrdersScreen(
    viewModel: MesaGoViewModel
) {
    var showRestaurantQueue by remember { mutableStateOf(false) }
    var boletaOrder by remember { mutableStateOf<Order?>(null) }
    val customerOrdersState by viewModel.customerOrders.collectAsStateWithLifecycle()
    val restaurantOrdersState by viewModel.restaurantOrders.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showRestaurantQueue,
                onClick = { showRestaurantQueue = false },
                label = { Text("Mis Pedidos") }
            )
            FilterChip(
                selected = showRestaurantQueue,
                onClick = { showRestaurantQueue = true },
                label = { Text("Pedidos del Local") }
            )
        }

        val activeState = if (showRestaurantQueue) restaurantOrdersState else customerOrdersState
        when (val state = activeState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (showRestaurantQueue) "Sin pedidos entrantes" else "No has realizado pedidos aún",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Los pedidos creados en la tienda digital aparecen aquí con su boleta electrónica lista para imprimir o compartir en PDF.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.data, key = { it.id }) { order ->
                            OrderCard(
                                order = order,
                                isRestaurantOwnerView = showRestaurantQueue,
                                onViewBoleta = { boletaOrder = order },
                                onAdvanceStatus = { nextStatus ->
                                    viewModel.updateOrderStatus(order.id, nextStatus)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    val targetOrder = boletaOrder
    if (targetOrder != null) {
        BoletaPreviewDialog(
            order = targetOrder,
            onDismiss = { boletaOrder = null },
            onInfoMessage = { viewModel.showInfoMessage(it) }
        )
    }
}

@Composable
private fun OrderCard(
    order: Order,
    isRestaurantOwnerView: Boolean,
    onViewBoleta: () -> Unit,
    onAdvanceStatus: (String) -> Unit
) {
    val folio = BoletaHelper.resolveFolio(order)
    val net = BoletaHelper.resolveNetClp(order)
    val iva = BoletaHelper.resolveIvaClp(order)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRestaurantOwnerView) order.customerName else order.restaurantName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$folio · ${order.zoneName} · ${order.estimatedMinutes} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = when (order.status) {
                        "DELIVERED" -> MaterialTheme.colorScheme.tertiaryContainer
                        "CANCELLED" -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = order.status,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Entrega: ${order.deliveryAddress}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Pago: ${BoletaHelper.paymentLabel(order.paymentMethod)}${if (order.customerRut.isNotBlank()) " · RUT ${order.customerRut}" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            HorizontalDivider()

            order.items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${item.quantity}x ${item.name}", style = MaterialTheme.typography.bodyMedium)
                    Text(DeliveryZoneEngine.formatClp(item.unitPriceClp * item.quantity), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Delivery (${order.zoneName})", style = MaterialTheme.typography.bodySmall)
                Text(DeliveryZoneEngine.formatClp(order.deliveryFeeClp), style = MaterialTheme.typography.bodySmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Neto ${DeliveryZoneEngine.formatClp(net)} · IVA ${DeliveryZoneEngine.formatClp(iva)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "Total ${DeliveryZoneEngine.formatClp(order.totalClp)}",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedButton(
                onClick = onViewBoleta,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("view_boleta_${order.id}")
            ) {
                Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ver Boleta / PDF ($folio)")
            }

            if (isRestaurantOwnerView && order.status !in listOf("DELIVERED", "CANCELLED")) {
                val next = when (order.status) {
                    "PENDING" -> "CONFIRMED" to "Confirmar Pedido"
                    "CONFIRMED" -> "PREPARING" to "En Preparación"
                    "PREPARING" -> "ON_THE_WAY" to "En Camino"
                    "ON_THE_WAY" -> "DELIVERED" to "Marcar Entregado"
                    else -> null
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (next != null) {
                        Button(
                            onClick = { onAdvanceStatus(next.first) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(next.second)
                        }
                    }
                    OutlinedButton(onClick = { onAdvanceStatus("CANCELLED") }) {
                        Text("Cancelar")
                    }
                }
            } else if (!isRestaurantOwnerView && order.status == "PENDING") {
                OutlinedButton(
                    onClick = { onAdvanceStatus("CANCELLED") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancelar Pedido")
                }
            }
        }
    }
}

@Composable
private fun BoletaPreviewDialog(
    order: Order,
    onDismiss: () -> Unit,
    onInfoMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val folio = remember(order.id, order.receiptFolio) { BoletaHelper.resolveFolio(order) }
    val net = remember(order) { BoletaHelper.resolveNetClp(order) }
    val iva = remember(order) { BoletaHelper.resolveIvaClp(order) }
    val verificationQr = remember(order.id, folio, order.totalClp) {
        QrCodeHelper.generateQrBitmap(
            "MESAGO|FOLIO:$folio|ORDER:${order.id}|TOTAL:${order.totalClp}",
            260
        )?.asImageBitmap()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null) },
        title = { Text("Boleta Electrónica") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("MESA GO · SII CHILE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text("Folio N° $folio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Fecha: ${BoletaHelper.formatOrderDate(order)}", style = MaterialTheme.typography.bodySmall)
                        Text("Emisor: ${order.restaurantName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Receptor: ${order.customerName}${if (order.customerRut.isNotBlank()) " · RUT ${order.customerRut}" else ""}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Pago: ${BoletaHelper.paymentLabel(order.paymentMethod)}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                HorizontalDivider()

                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${item.quantity}x ${item.name}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(DeliveryZoneEngine.formatClp(item.unitPriceClp * item.quantity), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Delivery (${order.zoneName})", style = MaterialTheme.typography.bodySmall)
                    Text(DeliveryZoneEngine.formatClp(order.deliveryFeeClp), style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Monto Neto:", style = MaterialTheme.typography.bodySmall)
                    Text(DeliveryZoneEngine.formatClp(net), style = MaterialTheme.typography.bodySmall)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("IVA (19%):", style = MaterialTheme.typography.bodySmall)
                    Text(DeliveryZoneEngine.formatClp(iva), style = MaterialTheme.typography.bodySmall)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TOTAL:", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        DeliveryZoneEngine.formatClp(order.totalClp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (verificationQr != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(color = Color.White, shape = RoundedCornerShape(10.dp)) {
                            Image(
                                bitmap = verificationQr,
                                contentDescription = "Timbre QR de boleta $folio",
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(78.dp)
                            )
                        }
                        Text(
                            text = "Timbre electrónico de verificación del pedido #${order.id.take(8).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            BoletaHelper.exportAndShareBoletaPdf(context, order)
                                .onFailure { onInfoMessage("No se pudo generar el PDF de la boleta.") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF")
                    }
                    OutlinedButton(
                        onClick = { BoletaHelper.printBoleta(context, order) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Imprimir")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

