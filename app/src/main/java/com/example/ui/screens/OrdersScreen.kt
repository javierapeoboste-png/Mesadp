package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.example.model.Order
import com.example.model.UiState
import com.example.viewmodel.MesaGoViewModel

@Composable
fun OrdersScreen(
    viewModel: MesaGoViewModel
) {
    var showRestaurantQueue by remember { mutableStateOf(false) }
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
                                text = "Los pedidos creados en la tienda digital aparecen aquí en tiempo real con su zona y tarifa validada.",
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
}

@Composable
private fun OrderCard(
    order: Order,
    isRestaurantOwnerView: Boolean,
    onAdvanceStatus: (String) -> Unit
) {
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
                Column {
                    Text(
                        text = if (isRestaurantOwnerView) order.customerName else order.restaurantName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "#${order.id.take(6).uppercase()} · ${order.zoneName} · ${order.estimatedMinutes} min",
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
                Text("Total", fontWeight = FontWeight.Bold)
                Text(
                    text = DeliveryZoneEngine.formatClp(order.totalClp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (isRestaurantOwnerView && order.status !in listOf("DELIVERED", "CANCELLED")) {
                Spacer(modifier = Modifier.height(4.dp))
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
