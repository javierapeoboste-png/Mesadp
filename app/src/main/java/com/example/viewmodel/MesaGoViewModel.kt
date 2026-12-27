package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MesaGoRepository
import com.example.geo.DeliveryZoneEngine
import com.example.model.CartItem
import com.example.model.DeliveryAddress
import com.example.model.DeliveryCoverageResult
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
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.network.GeocodedSuggestion
import com.example.network.GeocodingService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MesaGoViewModel(
    private val repository: MesaGoRepository,
    private val geocodingService: GeocodingService,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String
) : ViewModel() {

    val isSuperAdmin: Boolean = currentUserEmail.equals("javierapeoboste@gmail.com", ignoreCase = true)

    private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(tag, "Stream error", rootError)
                emit(UiState.Error(rootError.message ?: "Error al sincronizar datos"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserName,
                email = currentUserEmail,
                role = "CUSTOMER"
            )
        }
    }

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("ProfileVM")

    val activeRestaurants: StateFlow<UiState<List<Restaurant>>> =
        repository.observeActiveRestaurants(currentUserId).toUiState("ActiveRestVM")

    val ownerRestaurants: StateFlow<UiState<List<Restaurant>>> =
        repository.observeOwnerRestaurants(currentUserId).toUiState("OwnerRestVM")

    val savedAddresses: StateFlow<UiState<List<DeliveryAddress>>> =
        repository.observeSavedAddresses(currentUserId).toUiState("SavedAddrVM")

    val customerOrders: StateFlow<UiState<List<Order>>> =
        repository.observeCustomerOrders(currentUserId).toUiState("CustOrdersVM")

    val restaurantOrders: StateFlow<UiState<List<Order>>> =
        repository.observeRestaurantOrders(currentUserId).toUiState("RestOrdersVM")

    val subscriptionPlans: StateFlow<UiState<List<SubscriptionPlan>>> =
        repository.observeSubscriptionPlans(currentUserId).toUiState("PlansVM")

    val platformSettings: StateFlow<UiState<PlatformSettings?>> =
        repository.observePlatformSettings(currentUserId).toUiState("PlatformVM")

    val adminRestaurants: StateFlow<UiState<List<Restaurant>>> =
        if (isSuperAdmin) {
            repository.observeAllRestaurantsForAdmin(currentUserId).toUiState("AdminRestVM")
        } else {
            MutableStateFlow<UiState<List<Restaurant>>>(UiState.Success(emptyList())).asStateFlow()
        }

    val adminOrders: StateFlow<UiState<List<Order>>> =
        if (isSuperAdmin) {
            repository.observeAllOrdersForAdmin(currentUserId).toUiState("AdminOrdersVM")
        } else {
            MutableStateFlow<UiState<List<Order>>>(UiState.Success(emptyList())).asStateFlow()
        }

    // --- STOREFRONT SELECTION & CART ---
    private val _selectedStoreRestaurantId = MutableStateFlow<String?>(null)
    val selectedStoreRestaurantId: StateFlow<String?> = _selectedStoreRestaurantId.asStateFlow()

    private val _selectedOwnerRestaurantId = MutableStateFlow<String?>(null)
    val selectedOwnerRestaurantId: StateFlow<String?> = _selectedOwnerRestaurantId.asStateFlow()

    val storeMenuItems: StateFlow<List<MenuItem>> = _selectedStoreRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMenuItems(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storeZones: StateFlow<List<DeliveryZone>> = _selectedStoreRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDeliveryZones(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storeZonePrices: StateFlow<List<DeliveryZonePrice>> = _selectedStoreRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDeliveryZonePrices(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storeDeliverySettings: StateFlow<DeliverySettings?> = _selectedStoreRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(null)
            else repository.observeDeliverySettings(rid, currentUserId).catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val storeLocation: StateFlow<RestaurantLocation?> = _selectedStoreRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(null)
            else repository.observeRestaurantLocations(rid, currentUserId)
                .map { it.firstOrNull() }
                .catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // --- OWNER TENANT OBSERVATION ---
    val ownerMenuItems: StateFlow<List<MenuItem>> = _selectedOwnerRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMenuItems(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerZones: StateFlow<List<DeliveryZone>> = _selectedOwnerRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDeliveryZones(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerZonePrices: StateFlow<List<DeliveryZonePrice>> = _selectedOwnerRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(emptyList())
            else repository.observeDeliveryZonePrices(rid, currentUserId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ownerDeliverySettings: StateFlow<DeliverySettings?> = _selectedOwnerRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(null)
            else repository.observeDeliverySettings(rid, currentUserId).catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val ownerLocation: StateFlow<RestaurantLocation?> = _selectedOwnerRestaurantId
        .flatMapLatest { rid ->
            if (rid.isNullOrBlank()) flowOf(null)
            else repository.observeRestaurantLocations(rid, currentUserId)
                .map { it.firstOrNull() }
                .catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // --- CART & DELIVERY COVERAGE EVALUATION ---
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _customerDeliveryAddress = MutableStateFlow<DeliveryAddress?>(null)
    val customerDeliveryAddress: StateFlow<DeliveryAddress?> = _customerDeliveryAddress.asStateFlow()

    val cartSubtotalClp: StateFlow<Int> = _cartItems
        .map { list -> list.sumOf { it.menuItem.priceClp * it.quantity } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val storeCoverageResult: StateFlow<DeliveryCoverageResult?> = combine(
        _customerDeliveryAddress,
        cartSubtotalClp,
        storeZones,
        storeZonePrices,
        combine(storeDeliverySettings, storeLocation) { s, l -> s to l }
    ) { addr, subtotal, zones, prices, (settings, location) ->
        if (addr == null) null
        else DeliveryZoneEngine.evaluateDeliveryCoverage(
            customerLat = addr.lat,
            customerLng = addr.lng,
            subtotalClp = subtotal,
            zones = zones,
            zonePrices = prices,
            settings = settings,
            restaurantLocation = location
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // --- GEOCODING ---
    private val _geocodeSuggestions = MutableStateFlow<List<GeocodedSuggestion>>(emptyList())
    val geocodeSuggestions: StateFlow<List<GeocodedSuggestion>> = _geocodeSuggestions.asStateFlow()

    private val _isGeocoding = MutableStateFlow(false)
    val isGeocoding: StateFlow<Boolean> = _isGeocoding.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun clearMessage() {
        _actionMessage.value = null
    }

    private val _selectedFallbackRestaurant = MutableStateFlow<Restaurant?>(null)
    val selectedFallbackRestaurant: StateFlow<Restaurant?> = _selectedFallbackRestaurant.asStateFlow()

    fun selectStoreRestaurant(restaurantId: String?) {
        if (_selectedStoreRestaurantId.value != restaurantId) {
            _selectedStoreRestaurantId.value = restaurantId
            _cartItems.value = emptyList()
            if (restaurantId == null) {
                _selectedFallbackRestaurant.value = null
            }
        }
    }

    fun openStoreByCodeOrUri(rawInput: String) {
        val cleaned = rawInput.trim()
            .removePrefix("mesago://tienda/")
            .removePrefix("https://mesago.app/tienda/")
            .removePrefix("http://mesago.app/tienda/")
            .substringBefore("?")
            .trim('/')
        if (cleaned.isBlank()) {
            _actionMessage.value = "Ingresa un código o enlace de tienda válido."
            return
        }
        viewModelScope.launch {
            val activeList = (activeRestaurants.value as? UiState.Success)?.data.orEmpty()
            val localMatch = activeList.firstOrNull { it.id.equals(cleaned, ignoreCase = false) }
            if (localMatch != null) {
                _selectedFallbackRestaurant.value = localMatch
                selectStoreRestaurant(localMatch.id)
                return@launch
            }
            _isBusy.value = true
            val res = repository.getRestaurantById(cleaned)
            _isBusy.value = false
            res.onSuccess { rest ->
                if (rest != null) {
                    _selectedFallbackRestaurant.value = rest
                    selectStoreRestaurant(rest.id)
                    _actionMessage.value = "Catálogo cargado: ${rest.name}"
                } else {
                    _actionMessage.value = "No se encontró ninguna tienda con el código \"$cleaned\"."
                }
            }.onFailure {
                _actionMessage.value = "No se pudo abrir la tienda \"$cleaned\"."
            }
        }
    }

    fun selectOwnerRestaurant(restaurantId: String?) {
        _selectedOwnerRestaurantId.value = restaurantId
    }

    fun addToCart(item: MenuItem) {
        val current = _cartItems.value.toMutableList()
        val idx = current.indexOfFirst { it.menuItem.id == item.id }
        if (idx >= 0) {
            val existing = current[idx]
            current[idx] = existing.copy(quantity = existing.quantity + 1)
        } else {
            current.add(CartItem(item, 1))
        }
        _cartItems.value = current
    }

    fun removeFromCart(itemId: String) {
        val current = _cartItems.value.toMutableList()
        val idx = current.indexOfFirst { it.menuItem.id == itemId }
        if (idx >= 0) {
            val existing = current[idx]
            if (existing.quantity > 1) {
                current[idx] = existing.copy(quantity = existing.quantity - 1)
            } else {
                current.removeAt(idx)
            }
            _cartItems.value = current
        }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    fun searchAddress(query: String) {
        viewModelScope.launch {
            _isGeocoding.value = true
            val res = geocodingService.searchAddresses(query, restrictToChile = true)
            _isGeocoding.value = false
            res.onSuccess { list ->
                _geocodeSuggestions.value = list
                if (list.isEmpty()) {
                    _actionMessage.value = "No se encontraron direcciones para \"$query\". Intenta agregar comuna o ciudad."
                }
            }.onFailure { err ->
                _actionMessage.value = "Error buscando dirección: ${err.localizedMessage ?: "sin conexión"}"
            }
        }
    }

    fun clearSuggestions() {
        _geocodeSuggestions.value = emptyList()
    }

    fun selectCustomerMapPoint(lat: Double, lng: Double, label: String = "Ubicación seleccionada") {
        viewModelScope.launch {
            _isGeocoding.value = true
            val geo = geocodingService.reverseGeocode(lat, lng)
            _isGeocoding.value = false
            _customerDeliveryAddress.value = DeliveryAddress(
                userId = currentUserId,
                label = label,
                formattedAddress = geo.displayName,
                commune = geo.commune,
                lat = geo.lat,
                lng = geo.lng,
                validated = true
            )
        }
    }

    fun selectCustomerSuggestion(suggestion: GeocodedSuggestion, label: String = "Entrega") {
        _geocodeSuggestions.value = emptyList()
        val addr = DeliveryAddress(
            userId = currentUserId,
            label = label,
            formattedAddress = suggestion.displayName,
            commune = suggestion.commune,
            lat = suggestion.lat,
            lng = suggestion.lng,
            validated = true
        )
        _customerDeliveryAddress.value = addr
        viewModelScope.launch {
            repository.saveDeliveryAddress(addr)
        }
    }

    fun setCustomerSavedAddress(address: DeliveryAddress) {
        _customerDeliveryAddress.value = address
    }

    fun placeOrder(
        restaurant: Restaurant,
        paymentMethod: String = "WEBPAY_PLUS",
        customerRut: String = "",
        onOrderCreated: (String) -> Unit
    ) {
        val addr = _customerDeliveryAddress.value
        if (addr == null) {
            _actionMessage.value = "Selecciona una dirección de entrega en el mapa antes de confirmar."
            return
        }
        val items = _cartItems.value.map {
            OrderItem(
                itemId = it.menuItem.id,
                name = it.menuItem.name,
                quantity = it.quantity,
                unitPriceClp = it.menuItem.priceClp
            )
        }
        if (items.isEmpty()) {
            _actionMessage.value = "Tu carrito está vacío."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.placeOrderWithServerRevalidation(
                customerName = currentUserName.ifBlank { "Cliente MESA GO" },
                restaurant = restaurant,
                items = items,
                deliveryAddress = addr.formattedAddress,
                deliveryCommune = addr.commune,
                deliveryLat = addr.lat,
                deliveryLng = addr.lng,
                paymentMethod = paymentMethod,
                customerRut = customerRut
            )
            _isBusy.value = false
            res.onSuccess { orderId ->
                _cartItems.value = emptyList()
                val folio = "BOL-${orderId.take(6).uppercase()}"
                _actionMessage.value = "Pedido confirmado · Boleta $folio generada"
                onOrderCreated(orderId)
            }.onFailure { err ->
                _actionMessage.value = err.message ?: "No se pudo confirmar el pedido"
            }
        }
    }

    fun updateOrderStatus(orderId: String, status: String) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status)
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error actualizando pedido" }
        }
    }

    // --- RESTAURANT ADMIN ACTIONS ---

    fun createRestaurant(
        name: String,
        category: String,
        description: String,
        phone: String,
        address: String,
        commune: String,
        lat: Double,
        lng: Double,
        logoBase64: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createRestaurant(name, category, description, phone, address, commune, lat, lng, logoBase64)
            _isBusy.value = false
            res.onSuccess { newId ->
                _selectedOwnerRestaurantId.value = newId
                repository.updateUserRole("RESTAURANT_OWNER")
                _actionMessage.value = "Restaurante creado y ubicado en el mapa."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error creando restaurante"
            }
        }
    }

    fun updateRestaurantLogo(restaurantId: String, logoBase64: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateRestaurantLogo(restaurantId, logoBase64)
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = if (logoBase64.isBlank()) "Logo eliminado." else "Logo del restaurante actualizado."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error actualizando logo"
            }
        }
    }

    fun updateRestaurantPinOnMap(restaurantId: String, lat: Double, lng: Double) {
        viewModelScope.launch {
            _isBusy.value = true
            val geo = geocodingService.reverseGeocode(lat, lng)
            val res = repository.saveRestaurantLocation(
                restaurantId = restaurantId,
                address = geo.shortAddress,
                commune = geo.commune,
                city = geo.city,
                lat = lat,
                lng = lng
            )
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = "Ubicación del restaurante actualizada: ${geo.shortAddress}"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error guardando ubicación"
            }
        }
    }

    fun saveRestaurantPinFromSuggestion(restaurantId: String, suggestion: GeocodedSuggestion) {
        viewModelScope.launch {
            _geocodeSuggestions.value = emptyList()
            _isBusy.value = true
            val res = repository.saveRestaurantLocation(
                restaurantId = restaurantId,
                address = suggestion.shortAddress,
                commune = suggestion.commune,
                city = suggestion.city,
                lat = suggestion.lat,
                lng = suggestion.lng
            )
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = "Dirección exacta guardada: ${suggestion.shortAddress}"
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error guardando dirección"
            }
        }
    }

    fun saveDeliveryZone(
        restaurantId: String,
        zone: DeliveryZone,
        priceClp: Int,
        minOrderClp: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveDeliveryZoneWithPrice(restaurantId, zone, priceClp, minOrderClp)
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = "Zona \"${zone.name}\" guardada correctamente."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error guardando zona"
            }
        }
    }

    fun toggleZoneActive(restaurantId: String, zone: DeliveryZone, price: DeliveryZonePrice?) {
        saveDeliveryZone(
            restaurantId = restaurantId,
            zone = zone.copy(active = !zone.active),
            priceClp = price?.deliveryPriceClp ?: 1500,
            minOrderClp = price?.minOrderClp ?: 0
        )
    }

    fun toggleZoneTempDisabled(restaurantId: String, zone: DeliveryZone, price: DeliveryZonePrice?) {
        saveDeliveryZone(
            restaurantId = restaurantId,
            zone = zone.copy(temporarilyDisabled = !zone.temporarilyDisabled),
            priceClp = price?.deliveryPriceClp ?: 1500,
            minOrderClp = price?.minOrderClp ?: 0
        )
    }

    fun deleteDeliveryZone(restaurantId: String, zoneId: String) {
        viewModelScope.launch {
            repository.deleteDeliveryZone(restaurantId, zoneId)
                .onSuccess { _actionMessage.value = "Zona eliminada." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error eliminando zona" }
        }
    }

    fun createStarterFourZones(restaurantId: String, location: RestaurantLocation?) {
        val lat = location?.lat ?: -33.4489
        val lng = location?.lng ?: -70.6693
        val commune = location?.commune ?: "Santiago"
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createStarterFourZonesAroundLocation(restaurantId, lat, lng, commune)
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = "Se crearon 4 zonas configurables (Centro, Norte, Sur y Lejano) sobre tu ubicación."
            }.onFailure {
                _actionMessage.value = it.localizedMessage ?: "Error creando zonas iniciales"
            }
        }
    }

    fun saveDeliverySettings(
        restaurantId: String,
        freeDeliveryThresholdClp: Int,
        conflictResolutionMode: String,
        coverageHoursText: String,
        deliveryPaused: Boolean,
        providerType: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveDeliverySettings(
                restaurantId,
                freeDeliveryThresholdClp,
                conflictResolutionMode,
                coverageHoursText,
                deliveryPaused,
                providerType
            )
            _isBusy.value = false
            res.onSuccess { _actionMessage.value = "Configuración avanzada de delivery guardada." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error guardando configuración" }
        }
    }

    fun saveMenuItem(restaurantId: String, item: MenuItem) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveMenuItem(restaurantId, item)
            _isBusy.value = false
            res.onSuccess { _actionMessage.value = "Producto guardado en el menú." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error guardando producto" }
        }
    }

    fun deleteMenuItem(restaurantId: String, itemId: String) {
        viewModelScope.launch {
            repository.deleteMenuItem(restaurantId, itemId)
                .onSuccess { _actionMessage.value = "Producto eliminado." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error eliminando producto" }
        }
    }

    // --- SUPERADMIN ACTIONS ---

    fun initializeDefaultPlans() {
        if (!isSuperAdmin) return
        viewModelScope.launch {
            _isBusy.value = true
            val defaults = listOf(
                SubscriptionPlan(
                    id = "BASIC",
                    name = "BÁSICO",
                    priceClp = 9990,
                    commissionPct = 8.0,
                    maxZones = 4,
                    maxMenuItems = 40,
                    featuresSummary = "Tienda digital, mapa real de cobertura, hasta 4 zonas y pedidos en tiempo real.",
                    active = true
                ),
                SubscriptionPlan(
                    id = "PRO",
                    name = "PROFESIONAL",
                    priceClp = 19990,
                    commissionPct = 5.0,
                    maxZones = 15,
                    maxMenuItems = 150,
                    featuresSummary = "Todo Básico + hasta 15 zonas, prioridades avanzadas, envíos gratis por monto y horarios.",
                    active = true
                ),
                SubscriptionPlan(
                    id = "PREMIUM",
                    name = "PREMIUM",
                    priceClp = 29990,
                    commissionPct = 2.5,
                    maxZones = 50,
                    maxMenuItems = 500,
                    featuresSummary = "Zonas ilimitadas (50+), menor comisión (2.5%), multi-sucursal y soporte prioritario.",
                    active = true
                )
            )
            defaults.forEach { repository.saveSubscriptionPlan(it) }
            repository.savePlatformSettings(
                PlatformSettings(
                    id = "global",
                    defaultCommissionPct = 8.0,
                    activePromoCode = "MESAGO10",
                    activePromoDiscountPct = 10,
                    paymentGatewayProvider = "WEBPAY_PLUS",
                    paymentGatewayEndpoint = "",
                    gatewayConfigured = false,
                    mapProviderDefault = "OPENSTREETMAP"
                )
            )
            _isBusy.value = false
            _actionMessage.value = "Planes SaaS y configuración global inicializados."
        }
    }

    fun saveSubscriptionPlan(plan: SubscriptionPlan) {
        viewModelScope.launch {
            repository.saveSubscriptionPlan(plan)
                .onSuccess { _actionMessage.value = "Plan ${plan.name} actualizado." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error actualizando plan" }
        }
    }

    fun savePlatformSettings(settings: PlatformSettings) {
        viewModelScope.launch {
            repository.savePlatformSettings(settings)
                .onSuccess { _actionMessage.value = "Configuración global guardada." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error guardando plataforma" }
        }
    }

    fun updateRestaurantSubscriptionPlan(restaurantId: String, planId: String, status: String) {
        viewModelScope.launch {
            repository.updateRestaurantSubscription(restaurantId, planId, status)
                .onSuccess { _actionMessage.value = "Suscripción actualizada al plan $planId." }
                .onFailure { _actionMessage.value = it.localizedMessage ?: "Error actualizando suscripción" }
        }
    }

    fun showInfoMessage(message: String) {
        _actionMessage.value = message
    }
}
