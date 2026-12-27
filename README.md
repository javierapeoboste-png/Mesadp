# MESA GO — Plataforma SaaS Multi-Restaurante con Mapa Real y Zonas de Delivery

Plataforma SaaS multi-tenant para restaurantes en Chile y Latinoamérica con aplicación Android nativa (Kotlin + Jetpack Compose), base de datos en tiempo real (Firebase Firestore + Google Sign-In), mapa interactivo real (OpenStreetMap + Nominatim Geocoding), backend Node.js/TypeScript y esquema PostgreSQL.

## Módulos Principales

1. **Mapa Real y Gestión Inteligente de Zonas de Delivery (`MAPA Y ZONAS DE DELIVERY`)**
   - Mapa interactivo real con OpenStreetMap (`osmdroid`) y geocodificación real de calles, comunas y sectores (Nominatim + Android `Geocoder`).
   - Ubicación exacta del restaurante (`restaurant_locations`), dibujo libre de polígonos sobre el mapa (`DIBUJAR ZONA`), zonas por radio de distancia (`CREAR ZONA`), colores, tarifas en CLP, pedido mínimo, tiempo estimado, horarios y prioridad ante superposición.
   - Vista previa de cobertura y cálculo automático en carrito con mensaje explícito fuera de cobertura: *"Lo sentimos, todavía no tenemos cobertura de delivery para tu ubicación"*.
2. **Tienda Digital Multi-Tenant & Carrito**
   - Catálogo en tiempo real por restaurante, búsqueda de dirección con sugerencias, pin en el mapa, envío gratis por monto mínimo y validación previa al confirmar pedido.
3. **Panel de Restaurante y Pedidos**
   - Gestión multi-local, menú digital, cola de pedidos en vivo (`PENDING` -> `CONFIRMED` -> `PREPARING` -> `ON_THE_WAY` -> `DELIVERED`) y suscripciones.
4. **SuperAdmin & Suscripciones Chile**
   - Planes configurables: **BÁSICO ($9.990/mes)**, **PROFESIONAL ($19.990/mes)**, **PREMIUM ($29.990/mes)**.
   - Integración preparada para **Transbank Webpay Plus**, **Mercado Pago Chile** y **Flow.cl**.

## Proveedores Cartográficos, API Keys y Costos

| Proveedor | Uso en MESA GO | API Key | Costo Estimado | Restricciones |
|---|---|---|---|---|
| **OpenStreetMap + Nominatim** *(activo por defecto)* | Tiles y geocodificación en Android | No requiere API key (requiere `User-Agent` válido) | Gratuito (uso razonable ~1 req/s en Nominatim; para alto volumen usar servidor Nominatim propio o Photon) | Sin clave en el APK; respetando límites de tráfico OSM |
| **Google Maps Platform** *(opcional)* | Maps SDK for Android + Places/Geocoding | `GOOGLE_MAPS_API_KEY` en AI Studio Secrets | USD $200 crédito mensual gratis; luego pago por carga de mapa y geocodificación | Restringir la key en Google Cloud por **Package Name** + **SHA-1** de firma |
| **Mapbox** *(opcional)* | Mapbox Maps SDK + Geocoding | `MAPBOX_ACCESS_TOKEN` | Hasta 25.000 MAU móviles gratis/mes | Restringir el token por Package Name y scopes públicos |

## Compilación Android (APK y AAB)

### Requisitos
- JDK 17+
- Android SDK (compileSdk 37, minSdk 24, targetSdk 37)

### Comandos
```bash
# Ejecutar tests unitarios (incluye motor geoespacial Ray-Casting y Haversine)
./gradlew :app:testDebugUnitTest

# Generar APK de pruebas
./gradlew :app:assembleDebug
# Salida: app/build/outputs/apk/debug/app-debug.apk

# Generar AAB firmado para Google Play Console
./gradlew :app:bundleRelease
# Salida: app/build/outputs/bundle/release/app-release.aab
```

Para compilación automática en GitHub, revisa `.github/workflows/android-build.yml`.

## Base de Datos PostgreSQL y Backend Node.js

- Esquema y migración inicial con `delivery_zones`, `delivery_zone_prices`, `restaurant_locations`, `delivery_addresses`, `delivery_settings`, `restaurants`, `orders`, `subscription_plans`: `database/migrations/001_initial_schema.sql`.
- Servidor backend Express/TypeScript con validación geoespacial en servidor y endpoint para pasarela chilena: `backend/src/server.ts`.
