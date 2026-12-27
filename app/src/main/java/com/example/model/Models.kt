package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "CUSTOMER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeliveryAddress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "Casa",
    val formattedAddress: String = "",
    val commune: String = "",
    val lat: Double = -33.4489,
    val lng: Double = -70.6693,
    val validated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Restaurant(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = "",
    val description: String = "",
    val phone: String = "",
    val address: String = "",
    val commune: String = "",
    val subscriptionPlanId: String = "BASIC",
    val subscriptionStatus: String = "ACTIVE",
    val commissionRatePct: Double = 8.0,
    val active: Boolean = true,
    val logoBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RestaurantLocation(
    @DocumentId val id: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val address: String = "",
    val commune: String = "",
    val city: String = "Santiago",
    val lat: Double = -33.4489,
    val lng: Double = -70.6693,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeoVertex(
    val lat: Double = 0.0,
    val lng: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class DeliveryZone(
    @DocumentId val id: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val colorHex: String = "#6D28D9",
    val communes: String = "",
    val zoneType: String = "POLYGON", // "POLYGON" or "RADIUS"
    val vertices: List<GeoVertex> = emptyList(),
    val centerLat: Double = -33.4489,
    val centerLng: Double = -70.6693,
    val radiusMeters: Double = 0.0,
    val estimatedMinutes: Int = 30,
    val priority: Int = 1,
    val active: Boolean = true,
    val temporarilyDisabled: Boolean = false,
    val scheduleStart: String = "09:00",
    val scheduleEnd: String = "23:30",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeliveryZonePrice(
    @DocumentId val id: String = "",
    val zoneId: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val deliveryPriceClp: Int = 1500,
    val minOrderClp: Int = 0,
    val currency: String = "CLP",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeliverySettings(
    @DocumentId val id: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val freeDeliveryThresholdClp: Int = 25000,
    val conflictResolutionMode: String = "HIGHEST_PRIORITY", // HIGHEST_PRIORITY, LOWEST_PRICE, CLOSEST_DISTANCE
    val coverageHoursText: String = "09:00 - 23:30",
    val deliveryPaused: Boolean = false,
    val providerType: String = "OPENSTREETMAP",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MenuItem(
    @DocumentId val id: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "Principales",
    val priceClp: Int = 5990,
    val available: Boolean = true,
    val imageBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderItem(
    val itemId: String = "",
    val name: String = "",
    val quantity: Int = 1,
    val unitPriceClp: Int = 0
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val restaurantOwnerId: String = "",
    val items: List<OrderItem> = emptyList(),
    val subtotalClp: Int = 0,
    val deliveryFeeClp: Int = 0,
    val totalClp: Int = 0,
    val commissionClp: Int = 0,
    val zoneId: String = "",
    val zoneName: String = "",
    val deliveryAddress: String = "",
    val deliveryCommune: String = "",
    val deliveryLat: Double = 0.0,
    val deliveryLng: Double = 0.0,
    val estimatedMinutes: Int = 30,
    val status: String = "PENDING",
    val receiptFolio: String = "",
    val netAmountClp: Int = 0,
    val ivaClp: Int = 0,
    val paymentMethod: String = "WEBPAY_PLUS",
    val customerRut: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val name: String = "",
    val priceClp: Int = 9990,
    val commissionPct: Double = 8.0,
    val maxZones: Int = 4,
    val maxMenuItems: Int = 50,
    val featuresSummary: String = "",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val defaultCommissionPct: Double = 8.0,
    val activePromoCode: String = "",
    val activePromoDiscountPct: Int = 0,
    val paymentGatewayProvider: String = "WEBPAY_PLUS",
    val paymentGatewayEndpoint: String = "",
    val gatewayConfigured: Boolean = false,
    val mapProviderDefault: String = "OPENSTREETMAP",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CartItem(
    val menuItem: MenuItem,
    val quantity: Int
)

sealed interface DeliveryCoverageResult {
    data class Covered(
        val zone: DeliveryZone,
        val zonePrice: DeliveryZonePrice,
        val finalDeliveryFeeClp: Int,
        val freeDeliveryApplied: Boolean,
        val missingForMinOrderClp: Int,
        val estimatedMinutes: Int,
        val distanceMeters: Double
    ) : DeliveryCoverageResult

    data class OutOfCoverage(
        val message: String = "Lo sentimos, todavía no tenemos cobertura de delivery para tu ubicación"
    ) : DeliveryCoverageResult

    data class Paused(
        val message: String = "El restaurante pausó temporalmente el servicio de delivery"
    ) : DeliveryCoverageResult
}
