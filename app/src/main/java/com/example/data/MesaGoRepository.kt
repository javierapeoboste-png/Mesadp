package com.example.data

import android.content.Context
import com.example.R
import com.example.geo.DeliveryZoneEngine
import com.example.model.DeliveryAddress
import com.example.model.DeliverySettings
import com.example.model.DeliveryZone
import com.example.model.DeliveryZonePrice
import com.example.model.GeoVertex
import com.example.model.MenuItem
import com.example.model.Order
import com.example.model.OrderItem
import com.example.model.PlatformSettings
import com.example.model.Restaurant
import com.example.model.RestaurantLocation
import com.example.model.SubscriptionPlan
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MesaGoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para continuar.")
    }

    private fun <T> Flow<T>.logFirestoreErrors(operation: OperationType, path: String, expectedUid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(toLog, operation, path)
            }
            throw error
        }

    // --- USER PROFILE & SAVED ADDRESSES ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.GET, path, userId)
        )
    }

    suspend fun ensureUserProfile(displayName: String, email: String, role: String = "CUSTOMER"): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sesión no iniciada"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Usuario MESA GO" }.take(80)
            val safeEmail = email.trim().ifBlank { "usuario@mesago.cl" }.take(120)
            val safeRole = if (role in listOf("CUSTOMER", "RESTAURANT_OWNER")) role else "CUSTOMER"
            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "role" to safeRole,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserRole(role: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sesión no iniciada"))
        val path = "users/$uid"
        return try {
            require(role in listOf("CUSTOMER", "RESTAURANT_OWNER")) { "Rol no permitido" }
            db.collection("users").document(uid).update(
                mapOf(
                    "role" to role,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSavedAddresses(userId: String): Flow<List<DeliveryAddress>> = flow {
        val path = "users/$userId/delivery_addresses"
        emitAll(
            db.collection("users").document(userId).collection("delivery_addresses")
                .snapshots()
                .map { snap -> snap.toObjects(DeliveryAddress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, userId)
        )
    }

    suspend fun saveDeliveryAddress(address: DeliveryAddress): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/delivery_addresses"
        return try {
            val uid = requireUserId()
            require(address.formattedAddress.trim().length in 3..200) { "Dirección inválida (3..200 caracteres)" }
            val docRef = if (address.id.isNotBlank()) {
                db.collection("users").document(uid).collection("delivery_addresses").document(address.id)
            } else {
                db.collection("users").document(uid).collection("delivery_addresses").document()
            }
            path = docRef.path
            if (address.id.isBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to address.label.trim().ifBlank { "Casa" }.take(50),
                        "formattedAddress" to address.formattedAddress.trim().take(200),
                        "commune" to address.commune.trim().take(80),
                        "lat" to address.lat,
                        "lng" to address.lng,
                        "validated" to address.validated,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "label" to address.label.trim().ifBlank { "Casa" }.take(50),
                        "formattedAddress" to address.formattedAddress.trim().take(200),
                        "commune" to address.commune.trim().take(80),
                        "lat" to address.lat,
                        "lng" to address.lng,
                        "validated" to address.validated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- MULTI-TENANT RESTAURANTS ---

    fun observeActiveRestaurants(uid: String): Flow<List<Restaurant>> = flow {
        val path = "restaurants"
        emitAll(
            db.collection("restaurants")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap -> snap.toObjects(Restaurant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeOwnerRestaurants(ownerId: String): Flow<List<Restaurant>> = flow {
        val path = "restaurants"
        emitAll(
            db.collection("restaurants")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap -> snap.toObjects(Restaurant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, ownerId)
        )
    }

    fun observeAllRestaurantsForAdmin(adminUid: String): Flow<List<Restaurant>> = flow {
        val path = "restaurants"
        emitAll(
            db.collection("restaurants")
                .snapshots()
                .map { snap -> snap.toObjects(Restaurant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, adminUid)
        )
    }

    suspend fun getRestaurantById(restaurantId: String): Result<Restaurant?> {
        val path = "restaurants/$restaurantId"
        return try {
            requireUserId()
            val cleanId = restaurantId.trim()
            require(cleanId.isNotEmpty()) { "Código de tienda vacío" }
            val snap = db.collection("restaurants").document(cleanId).get().await()
            val rest = snap.toObject(Restaurant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(rest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createRestaurant(
        name: String,
        category: String,
        description: String,
        phone: String,
        address: String,
        commune: String,
        lat: Double,
        lng: Double,
        logoBase64: String = ""
    ): Result<String> {
        var path = "restaurants"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 2..80) { "Nombre debe tener entre 2 y 80 caracteres" }
            require(address.trim().length in 2..160) { "Dirección inválida" }
            require(commune.trim().length in 2..80) { "Comuna inválida" }

            val restRef = db.collection("restaurants").document()
            path = restRef.path
            val batch = db.batch()
            val restPayload = buildMap<String, Any> {
                put("ownerId", uid)
                put("name", name.trim().take(80))
                put("category", category.trim().ifBlank { "Restaurante" }.take(50))
                put("description", description.trim().take(400))
                put("phone", phone.trim().take(30))
                put("address", address.trim().take(160))
                put("commune", commune.trim().take(80))
                put("subscriptionPlanId", "BASIC")
                put("subscriptionStatus", "ACTIVE")
                put("commissionRatePct", 8.0)
                put("active", true)
                if (logoBase64.isNotBlank()) {
                    put("logoBase64", logoBase64.take(160000))
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(restRef, restPayload)
            val locRef = restRef.collection("restaurant_locations").document("primary")
            batch.set(
                locRef,
                mapOf(
                    "restaurantId" to restRef.id,
                    "ownerId" to uid,
                    "address" to address.trim().take(200),
                    "commune" to commune.trim().take(80),
                    "city" to "Santiago",
                    "lat" to lat,
                    "lng" to lng,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val settingsRef = restRef.collection("delivery_settings").document("default")
            batch.set(
                settingsRef,
                mapOf(
                    "restaurantId" to restRef.id,
                    "ownerId" to uid,
                    "freeDeliveryThresholdClp" to 25000,
                    "conflictResolutionMode" to "HIGHEST_PRIORITY",
                    "coverageHoursText" to "09:00 - 23:30",
                    "deliveryPaused" to false,
                    "providerType" to "OPENSTREETMAP",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(restRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRestaurantSubscription(
        restaurantId: String,
        planId: String,
        status: String = "ACTIVE"
    ): Result<Unit> {
        val path = "restaurants/$restaurantId"
        return try {
            requireUserId()
            require(planId in listOf("BASIC", "PRO", "PREMIUM"))
            require(status in listOf("ACTIVE", "PENDING", "PAST_DUE"))
            db.collection("restaurants").document(restaurantId).update(
                mapOf(
                    "subscriptionPlanId" to planId,
                    "subscriptionStatus" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRestaurantLogo(
        restaurantId: String,
        logoBase64: String
    ): Result<Unit> {
        val path = "restaurants/$restaurantId"
        return try {
            requireUserId()
            db.collection("restaurants").document(restaurantId).update(
                mapOf(
                    "logoBase64" to logoBase64.take(160000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- RESTAURANT LOCATION & MAP ZONES ---

    fun observeRestaurantLocations(restaurantId: String, uid: String): Flow<List<RestaurantLocation>> = flow {
        val path = "restaurants/$restaurantId/restaurant_locations"
        emitAll(
            db.collection("restaurants").document(restaurantId)
                .collection("restaurant_locations")
                .whereEqualTo("restaurantId", restaurantId)
                .snapshots()
                .map { snap -> snap.toObjects(RestaurantLocation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveRestaurantLocation(
        restaurantId: String,
        address: String,
        commune: String,
        city: String,
        lat: Double,
        lng: Double
    ): Result<Unit> {
        val path = "restaurants/$restaurantId/restaurant_locations/primary"
        return try {
            val uid = requireUserId()
            require(address.trim().length in 2..200) { "Dirección inválida" }
            val locRef = db.collection("restaurants").document(restaurantId)
                .collection("restaurant_locations").document("primary")
            val snap = locRef.get().await()
            if (snap.exists()) {
                locRef.update(
                    mapOf(
                        "address" to address.trim().take(200),
                        "commune" to commune.trim().ifBlank { "Santiago" }.take(80),
                        "city" to city.trim().ifBlank { "Santiago" }.take(80),
                        "lat" to lat,
                        "lng" to lng,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                locRef.set(
                    mapOf(
                        "restaurantId" to restaurantId,
                        "ownerId" to uid,
                        "address" to address.trim().take(200),
                        "commune" to commune.trim().ifBlank { "Santiago" }.take(80),
                        "city" to city.trim().ifBlank { "Santiago" }.take(80),
                        "lat" to lat,
                        "lng" to lng,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeDeliveryZones(restaurantId: String, uid: String): Flow<List<DeliveryZone>> = flow {
        val path = "restaurants/$restaurantId/delivery_zones"
        emitAll(
            db.collection("restaurants").document(restaurantId)
                .collection("delivery_zones")
                .whereEqualTo("restaurantId", restaurantId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeliveryZone::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.priority }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeDeliveryZonePrices(restaurantId: String, uid: String): Flow<List<DeliveryZonePrice>> = flow {
        val path = "restaurants/$restaurantId/delivery_zone_prices"
        emitAll(
            db.collection("restaurants").document(restaurantId)
                .collection("delivery_zone_prices")
                .whereEqualTo("restaurantId", restaurantId)
                .snapshots()
                .map { snap -> snap.toObjects(DeliveryZonePrice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeDeliverySettings(restaurantId: String, uid: String): Flow<DeliverySettings?> = flow {
        val path = "restaurants/$restaurantId/delivery_settings"
        emitAll(
            db.collection("restaurants").document(restaurantId)
                .collection("delivery_settings")
                .whereEqualTo("restaurantId", restaurantId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeliverySettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveDeliveryZoneWithPrice(
        restaurantId: String,
        zone: DeliveryZone,
        deliveryPriceClp: Int,
        minOrderClp: Int
    ): Result<String> {
        var path = "restaurants/$restaurantId/delivery_zones"
        return try {
            val uid = requireUserId()
            require(zone.name.trim().length in 2..60) { "Nombre de zona entre 2 y 60 caracteres" }
            require(zone.communes.trim().isNotEmpty()) { "Indica al menos una comuna o sector" }
            require(zone.zoneType in listOf("POLYGON", "RADIUS"))
            if (zone.zoneType == "POLYGON") {
                require(zone.vertices.size in 3..64) { "Un polígono requiere entre 3 y 64 vértices" }
            } else {
                require(zone.radiusMeters in 100.0..100000.0) { "Radio debe ser entre 100m y 100km" }
            }
            require(deliveryPriceClp in 0..100000) { "Tarifa fuera de rango (0..100.000 CLP)" }
            require(minOrderClp in 0..500000) { "Pedido mínimo fuera de rango" }

            val restDoc = db.collection("restaurants").document(restaurantId)
            val zoneRef = if (zone.id.isNotBlank()) {
                restDoc.collection("delivery_zones").document(zone.id)
            } else {
                restDoc.collection("delivery_zones").document()
            }
            path = zoneRef.path
            val priceRef = restDoc.collection("delivery_zone_prices").document("price_${zoneRef.id}")
            val verticesPayload = zone.vertices.map { mapOf("lat" to it.lat, "lng" to it.lng) }
            val batch = db.batch()

            if (zone.id.isBlank()) {
                batch.set(
                    zoneRef,
                    mapOf(
                        "restaurantId" to restaurantId,
                        "ownerId" to uid,
                        "name" to zone.name.trim().take(60),
                        "colorHex" to zone.colorHex.take(9),
                        "communes" to zone.communes.trim().take(200),
                        "zoneType" to zone.zoneType,
                        "vertices" to verticesPayload,
                        "centerLat" to zone.centerLat,
                        "centerLng" to zone.centerLng,
                        "radiusMeters" to zone.radiusMeters,
                        "estimatedMinutes" to zone.estimatedMinutes.coerceIn(5, 180),
                        "priority" to zone.priority.coerceIn(1, 100),
                        "active" to zone.active,
                        "temporarilyDisabled" to zone.temporarilyDisabled,
                        "scheduleStart" to zone.scheduleStart.take(5).padEnd(5, '0'),
                        "scheduleEnd" to zone.scheduleEnd.take(5).padEnd(5, '0'),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    zoneRef,
                    mapOf(
                        "name" to zone.name.trim().take(60),
                        "colorHex" to zone.colorHex.take(9),
                        "communes" to zone.communes.trim().take(200),
                        "zoneType" to zone.zoneType,
                        "vertices" to verticesPayload,
                        "centerLat" to zone.centerLat,
                        "centerLng" to zone.centerLng,
                        "radiusMeters" to zone.radiusMeters,
                        "estimatedMinutes" to zone.estimatedMinutes.coerceIn(5, 180),
                        "priority" to zone.priority.coerceIn(1, 100),
                        "active" to zone.active,
                        "temporarilyDisabled" to zone.temporarilyDisabled,
                        "scheduleStart" to zone.scheduleStart.take(5).padEnd(5, '0'),
                        "scheduleEnd" to zone.scheduleEnd.take(5).padEnd(5, '0'),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val existingPriceExists = if (zone.id.isBlank()) false else priceRef.get().await().exists()
            if (existingPriceExists) {
                batch.update(
                    priceRef,
                    mapOf(
                        "deliveryPriceClp" to deliveryPriceClp,
                        "minOrderClp" to minOrderClp,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    priceRef,
                    mapOf(
                        "zoneId" to zoneRef.id,
                        "restaurantId" to restaurantId,
                        "ownerId" to uid,
                        "deliveryPriceClp" to deliveryPriceClp,
                        "minOrderClp" to minOrderClp,
                        "currency" to "CLP",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(zoneRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeliveryZone(restaurantId: String, zoneId: String): Result<Unit> {
        val path = "restaurants/$restaurantId/delivery_zones/$zoneId"
        return try {
            requireUserId()
            val restDoc = db.collection("restaurants").document(restaurantId)
            val batch = db.batch()
            batch.delete(restDoc.collection("delivery_zones").document(zoneId))
            batch.delete(restDoc.collection("delivery_zone_prices").document("price_$zoneId"))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createStarterFourZonesAroundLocation(
        restaurantId: String,
        centerLat: Double,
        centerLng: Double,
        baseCommune: String
    ): Result<Unit> {
        val zones = listOf(
            Triple("Zona 1: Centro", "#6D28D9", 1500) to DeliveryZoneEngine.createPolygonAround(centerLat, centerLng, 0.008, 0.010),
            Triple("Zona 2: Sector Norte", "#059669", 2000) to DeliveryZoneEngine.createPolygonAround(centerLat + 0.016, centerLng, 0.009, 0.014),
            Triple("Zona 3: Sector Sur", "#EA580C", 2500) to DeliveryZoneEngine.createPolygonAround(centerLat - 0.016, centerLng, 0.009, 0.014),
            Triple("Zona 4: Sector Lejano", "#0284C7", 3500) to DeliveryZoneEngine.createPolygonAround(centerLat, centerLng + 0.024, 0.018, 0.012)
        )
        zones.forEachIndexed { idx, (meta, vertices) ->
            val (name, color, price) = meta
            val res = saveDeliveryZoneWithPrice(
                restaurantId = restaurantId,
                zone = DeliveryZone(
                    restaurantId = restaurantId,
                    name = name,
                    colorHex = color,
                    communes = baseCommune.ifBlank { "Sector ${idx + 1}" },
                    zoneType = "POLYGON",
                    vertices = vertices,
                    centerLat = vertices.map { it.lat }.average(),
                    centerLng = vertices.map { it.lng }.average(),
                    radiusMeters = 0.0,
                    estimatedMinutes = 20 + idx * 10,
                    priority = idx + 1,
                    active = true,
                    temporarilyDisabled = false,
                    scheduleStart = "09:00",
                    scheduleEnd = "23:30"
                ),
                deliveryPriceClp = price,
                minOrderClp = if (idx >= 2) 8000 else 5000
            )
            if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: Exception("Error creando zonas"))
        }
        return Result.success(Unit)
    }

    suspend fun saveDeliverySettings(
        restaurantId: String,
        freeDeliveryThresholdClp: Int,
        conflictResolutionMode: String,
        coverageHoursText: String,
        deliveryPaused: Boolean,
        providerType: String
    ): Result<Unit> {
        val path = "restaurants/$restaurantId/delivery_settings/default"
        return try {
            val uid = requireUserId()
            val ref = db.collection("restaurants").document(restaurantId)
                .collection("delivery_settings").document("default")
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "freeDeliveryThresholdClp" to freeDeliveryThresholdClp.coerceIn(0, 1000000),
                        "conflictResolutionMode" to conflictResolutionMode,
                        "coverageHoursText" to coverageHoursText.trim().ifBlank { "09:00 - 23:30" }.take(60),
                        "deliveryPaused" to deliveryPaused,
                        "providerType" to providerType,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "restaurantId" to restaurantId,
                        "ownerId" to uid,
                        "freeDeliveryThresholdClp" to freeDeliveryThresholdClp.coerceIn(0, 1000000),
                        "conflictResolutionMode" to conflictResolutionMode,
                        "coverageHoursText" to coverageHoursText.trim().ifBlank { "09:00 - 23:30" }.take(60),
                        "deliveryPaused" to deliveryPaused,
                        "providerType" to providerType,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- MENU ITEMS ---

    fun observeMenuItems(restaurantId: String, uid: String): Flow<List<MenuItem>> = flow {
        val path = "restaurants/$restaurantId/menu_items"
        emitAll(
            db.collection("restaurants").document(restaurantId)
                .collection("menu_items")
                .whereEqualTo("restaurantId", restaurantId)
                .snapshots()
                .map { snap -> snap.toObjects(MenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveMenuItem(
        restaurantId: String,
        item: MenuItem
    ): Result<String> {
        var path = "restaurants/$restaurantId/menu_items"
        return try {
            val uid = requireUserId()
            require(item.name.trim().length in 2..80) { "Nombre de plato inválido (2..80)" }
            require(item.priceClp in 100..500000) { "Precio debe estar entre $100 y $500.000 CLP" }
            val ref = if (item.id.isNotBlank()) {
                db.collection("restaurants").document(restaurantId).collection("menu_items").document(item.id)
            } else {
                db.collection("restaurants").document(restaurantId).collection("menu_items").document()
            }
            path = ref.path
            val safeCategory = item.category.trim().let { if (it.length < 2) "Principales" else it.take(40) }
            if (item.id.isBlank()) {
                ref.set(
                    mapOf(
                        "restaurantId" to restaurantId,
                        "ownerId" to uid,
                        "name" to item.name.trim().take(80),
                        "description" to item.description.trim().take(300),
                        "category" to safeCategory,
                        "priceClp" to item.priceClp,
                        "available" to item.available,
                        "imageBase64" to item.imageBase64.take(160000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to item.name.trim().take(80),
                        "description" to item.description.trim().take(300),
                        "category" to safeCategory,
                        "priceClp" to item.priceClp,
                        "available" to item.available,
                        "imageBase64" to item.imageBase64.take(160000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItem(restaurantId: String, itemId: String): Result<Unit> {
        val path = "restaurants/$restaurantId/menu_items/$itemId"
        return try {
            requireUserId()
            db.collection("restaurants").document(restaurantId)
                .collection("menu_items").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ORDERS (WITH BACKEND-VERIFIED ZONE CALCULATION BEFORE SUBMISSION) ---

    fun observeCustomerOrders(customerId: String): Flow<List<Order>> = flow {
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereEqualTo("customerId", customerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(OperationType.LIST, path, customerId)
        )
    }

    fun observeRestaurantOrders(ownerId: String): Flow<List<Order>> = flow {
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereEqualTo("restaurantOwnerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(OperationType.LIST, path, ownerId)
        )
    }

    fun observeAllOrdersForAdmin(adminUid: String): Flow<List<Order>> = flow {
        val path = "orders"
        emitAll(
            db.collection("orders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(OperationType.LIST, path, adminUid)
        )
    }

    /**
     * Re-validates restaurant zones, prices, and settings directly from Firestore before writing the order,
     * ensuring the delivery tariff cannot be tampered with by stale client state.
     */
    suspend fun placeOrderWithServerRevalidation(
        customerName: String,
        restaurant: Restaurant,
        items: List<OrderItem>,
        deliveryAddress: String,
        deliveryCommune: String,
        deliveryLat: Double,
        deliveryLng: Double,
        paymentMethod: String = "WEBPAY_PLUS",
        customerRut: String = ""
    ): Result<String> {
        var path = "orders"
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty() && items.size <= 40) { "Carrito vacío o excede 40 ítems" }
            require(deliveryAddress.trim().length in 3..200) { "Dirección de entrega inválida" }
            val safePaymentMethod = if (paymentMethod in listOf(
                    "WEBPAY_PLUS",
                    "MERCADO_PAGO_CL",
                    "FLOW_CL",
                    "TRANSFERENCIA",
                    "EFECTIVO"
                )
            ) paymentMethod else "WEBPAY_PLUS"
            val safeRut = customerRut.trim().take(20)

            val restRef = db.collection("restaurants").document(restaurant.id)
            val zones = restRef.collection("delivery_zones")
                .whereEqualTo("restaurantId", restaurant.id)
                .get().await()
                .toObjects(DeliveryZone::class.java)
            val prices = restRef.collection("delivery_zone_prices")
                .whereEqualTo("restaurantId", restaurant.id)
                .get().await()
                .toObjects(DeliveryZonePrice::class.java)
            val settings = restRef.collection("delivery_settings")
                .whereEqualTo("restaurantId", restaurant.id)
                .get().await()
                .toObjects(DeliverySettings::class.java)
                .firstOrNull()
            val location = restRef.collection("restaurant_locations")
                .whereEqualTo("restaurantId", restaurant.id)
                .get().await()
                .toObjects(RestaurantLocation::class.java)
                .firstOrNull()

            val subtotalClp = items.sumOf { it.unitPriceClp * it.quantity }
            val coverage = com.example.geo.DeliveryZoneEngine.evaluateDeliveryCoverage(
                customerLat = deliveryLat,
                customerLng = deliveryLng,
                subtotalClp = subtotalClp,
                zones = zones,
                zonePrices = prices,
                settings = settings,
                restaurantLocation = location
            )

            when (coverage) {
                is com.example.model.DeliveryCoverageResult.OutOfCoverage -> {
                    return Result.failure(IllegalStateException(coverage.message))
                }
                is com.example.model.DeliveryCoverageResult.Paused -> {
                    return Result.failure(IllegalStateException(coverage.message))
                }
                is com.example.model.DeliveryCoverageResult.Covered -> {
                    if (coverage.missingForMinOrderClp > 0) {
                        return Result.failure(
                            IllegalStateException(
                                "Pedido mínimo para ${coverage.zone.name}: faltan ${com.example.geo.DeliveryZoneEngine.formatClp(coverage.missingForMinOrderClp)}"
                            )
                        )
                    }
                    val totalClp = subtotalClp + coverage.finalDeliveryFeeClp
                    val commissionClp = ((subtotalClp * restaurant.commissionRatePct) / 100.0).toInt().coerceAtLeast(0)
                    val netAmountClp = kotlin.math.round(totalClp / 1.19).toInt().coerceAtLeast(0)
                    val ivaClp = (totalClp - netAmountClp).coerceAtLeast(0)
                    val orderRef = db.collection("orders").document()
                    val receiptFolio = "BOL-${orderRef.id.take(6).uppercase()}"
                    path = orderRef.path
                    orderRef.set(
                        mapOf(
                            "customerId" to uid,
                            "customerName" to customerName.trim().ifBlank { "Cliente MESA GO" }.take(80),
                            "restaurantId" to restaurant.id,
                            "restaurantName" to restaurant.name.take(80),
                            "restaurantOwnerId" to restaurant.ownerId,
                            "items" to items.map {
                                mapOf(
                                    "itemId" to it.itemId,
                                    "name" to it.name,
                                    "quantity" to it.quantity,
                                    "unitPriceClp" to it.unitPriceClp
                                )
                            },
                            "subtotalClp" to subtotalClp,
                            "deliveryFeeClp" to coverage.finalDeliveryFeeClp,
                            "totalClp" to totalClp,
                            "commissionClp" to commissionClp,
                            "zoneId" to coverage.zone.id,
                            "zoneName" to coverage.zone.name,
                            "deliveryAddress" to deliveryAddress.trim().take(200),
                            "deliveryCommune" to deliveryCommune.trim().take(80),
                            "deliveryLat" to deliveryLat,
                            "deliveryLng" to deliveryLng,
                            "estimatedMinutes" to coverage.estimatedMinutes,
                            "status" to "PENDING",
                            "receiptFolio" to receiptFolio,
                            "netAmountClp" to netAmountClp,
                            "ivaClp" to ivaClp,
                            "paymentMethod" to safePaymentMethod,
                            "customerRut" to safeRut,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    Result.success(orderRef.id)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: String): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            require(newStatus in listOf("PENDING", "CONFIRMED", "PREPARING", "ON_THE_WAY", "DELIVERED", "CANCELLED"))
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SUBSCRIPTION PLANS & SUPERADMIN PLATFORM SETTINGS ---

    fun observeSubscriptionPlans(uid: String): Flow<List<SubscriptionPlan>> = flow {
        val path = "subscription_plans"
        emitAll(
            db.collection("subscription_plans")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubscriptionPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.priceClp }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveSubscriptionPlan(plan: SubscriptionPlan): Result<Unit> {
        val path = "subscription_plans/${plan.id}"
        return try {
            requireUserId()
            require(plan.id.isNotBlank())
            val ref = db.collection("subscription_plans").document(plan.id)
            val snap = ref.get().await()
            val payload = mapOf(
                "name" to plan.name.trim().take(40),
                "priceClp" to plan.priceClp.coerceIn(0, 500000),
                "commissionPct" to plan.commissionPct.coerceIn(0.0, 30.0),
                "maxZones" to plan.maxZones.coerceIn(1, 100),
                "maxMenuItems" to plan.maxMenuItems.coerceIn(1, 500),
                "featuresSummary" to plan.featuresSummary.trim().take(300),
                "active" to plan.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) ref.update(payload).await() else ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observePlatformSettings(uid: String): Flow<PlatformSettings?> = flow {
        val path = "platform_settings/global"
        emitAll(
            db.collection("platform_settings").document("global")
                .snapshots()
                .map { snap -> snap.toObject(PlatformSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(OperationType.GET, path, uid)
        )
    }

    suspend fun savePlatformSettings(settings: PlatformSettings): Result<Unit> {
        val path = "platform_settings/global"
        return try {
            requireUserId()
            val ref = db.collection("platform_settings").document("global")
            val snap = ref.get().await()
            val payload = mapOf(
                "defaultCommissionPct" to settings.defaultCommissionPct.coerceIn(0.0, 30.0),
                "activePromoCode" to settings.activePromoCode.trim().take(40),
                "activePromoDiscountPct" to settings.activePromoDiscountPct.coerceIn(0, 100),
                "paymentGatewayProvider" to settings.paymentGatewayProvider,
                "paymentGatewayEndpoint" to settings.paymentGatewayEndpoint.trim().take(250),
                "gatewayConfigured" to settings.gatewayConfigured,
                "mapProviderDefault" to settings.mapProviderDefault,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) ref.update(payload).await() else ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
