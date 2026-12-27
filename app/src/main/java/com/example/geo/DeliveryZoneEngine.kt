package com.example.geo

import com.example.model.DeliveryCoverageResult
import com.example.model.DeliverySettings
import com.example.model.DeliveryZone
import com.example.model.DeliveryZonePrice
import com.example.model.GeoVertex
import com.example.model.RestaurantLocation
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object DeliveryZoneEngine {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun formatClp(amount: Int): String {
        val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-CL"))
        return "$${formatter.format(amount)}"
    }

    /**
     * Ray-casting algorithm to determine if (lat, lng) lies inside a polygon.
     */
    fun isPointInPolygon(lat: Double, lng: Double, vertices: List<GeoVertex>): Boolean {
        if (vertices.size < 3) return false
        var inside = false
        var j = vertices.size - 1
        for (i in vertices.indices) {
            val xi = vertices[i].lat
            val yi = vertices[i].lng
            val xj = vertices[j].lat
            val yj = vertices[j].lng

            val intersect = ((yi > lng) != (yj > lng)) &&
                (lat < (xj - xi) * (lng - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Haversine great-circle distance between two WGS84 coordinates in meters.
     */
    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Generates a geodesic circle polygon for rendering radius delivery zones on maps.
     */
    fun circleToPolygon(
        centerLat: Double,
        centerLng: Double,
        radiusMeters: Double,
        steps: Int = 36
    ): List<GeoVertex> {
        if (radiusMeters <= 0.0) return emptyList()
        val latRad = Math.toRadians(centerLat)
        val d = radiusMeters / EARTH_RADIUS_METERS
        return (0 until steps).map { idx ->
            val bearing = 2.0 * PI * idx / steps
            val destLat = Math.asin(
                sin(latRad) * cos(d) + cos(latRad) * sin(d) * cos(bearing)
            )
            val destLng = Math.toRadians(centerLng) + atan2(
                sin(bearing) * sin(d) * cos(latRad),
                cos(d) - sin(latRad) * sin(destLat)
            )
            GeoVertex(
                lat = Math.toDegrees(destLat),
                lng = Math.toDegrees(destLng)
            )
        }
    }

    fun isWithinSchedule(scheduleStart: String, scheduleEnd: String, nowHhMm: String? = null): Boolean {
        val current = nowHhMm ?: currentHhMm()
        val startMins = parseHhMm(scheduleStart) ?: return true
        val endMins = parseHhMm(scheduleEnd) ?: return true
        val curMins = parseHhMm(current) ?: return true
        return if (startMins <= endMins) {
            curMins in startMins..endMins
        } else {
            // Overnight schedule (e.g. 18:00 - 02:00)
            curMins >= startMins || curMins <= endMins
        }
    }

    private fun currentHhMm(): String {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val m = cal.get(Calendar.MINUTE)
        return "%02d:%02d".format(h, m)
    }

    private fun parseHhMm(value: String): Int? {
        val parts = value.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    /**
     * Evaluates delivery coverage, resolves zone priority conflicts, checks minimum order
     * and free-delivery thresholds, and computes exact CLP delivery pricing.
     */
    fun evaluateDeliveryCoverage(
        customerLat: Double,
        customerLng: Double,
        subtotalClp: Int,
        zones: List<DeliveryZone>,
        zonePrices: List<DeliveryZonePrice>,
        settings: DeliverySettings?,
        restaurantLocation: RestaurantLocation?,
        nowHhMm: String? = null
    ): DeliveryCoverageResult {
        if (settings?.deliveryPaused == true) {
            return DeliveryCoverageResult.Paused()
        }

        val priceByZoneId = zonePrices.associateBy { it.zoneId }

        val matchingCandidates = zones.mapNotNull { zone ->
            if (!zone.active || zone.temporarilyDisabled) return@mapNotNull null
            if (!isWithinSchedule(zone.scheduleStart, zone.scheduleEnd, nowHhMm)) return@mapNotNull null

            val inside = when (zone.zoneType) {
                "RADIUS" -> {
                    distanceMeters(customerLat, customerLng, zone.centerLat, zone.centerLng) <= zone.radiusMeters
                }
                else -> {
                    isPointInPolygon(customerLat, customerLng, zone.vertices)
                }
            }
            if (!inside) return@mapNotNull null

            val price = priceByZoneId[zone.id] ?: DeliveryZonePrice(
                zoneId = zone.id,
                restaurantId = zone.restaurantId,
                ownerId = zone.ownerId,
                deliveryPriceClp = 1500,
                minOrderClp = 0,
                currency = "CLP"
            )
            val distFromStore = if (restaurantLocation != null) {
                distanceMeters(customerLat, customerLng, restaurantLocation.lat, restaurantLocation.lng)
            } else {
                distanceMeters(customerLat, customerLng, zone.centerLat, zone.centerLng)
            }
            Triple(zone, price, distFromStore)
        }

        if (matchingCandidates.isEmpty()) {
            return DeliveryCoverageResult.OutOfCoverage()
        }

        val mode = settings?.conflictResolutionMode ?: "HIGHEST_PRIORITY"
        val winner = when (mode) {
            "LOWEST_PRICE" -> matchingCandidates.minWithOrNull(
                compareBy<Triple<DeliveryZone, DeliveryZonePrice, Double>> { it.second.deliveryPriceClp }
                    .thenBy { it.first.priority }
            )
            "CLOSEST_DISTANCE" -> matchingCandidates.minWithOrNull(
                compareBy<Triple<DeliveryZone, DeliveryZonePrice, Double>> { it.third }
                    .thenBy { it.first.priority }
            )
            else -> matchingCandidates.minWithOrNull(
                compareBy<Triple<DeliveryZone, DeliveryZonePrice, Double>> { it.first.priority }
                    .thenBy { it.second.deliveryPriceClp }
            )
        } ?: return DeliveryCoverageResult.OutOfCoverage()

        val (zone, zonePrice, distMeters) = winner
        val threshold = settings?.freeDeliveryThresholdClp ?: 0
        val freeApplied = threshold > 0 && subtotalClp >= threshold
        val finalFee = if (freeApplied) 0 else zonePrice.deliveryPriceClp
        val missingMin = (zonePrice.minOrderClp - subtotalClp).coerceAtLeast(0)

        return DeliveryCoverageResult.Covered(
            zone = zone,
            zonePrice = zonePrice,
            finalDeliveryFeeClp = finalFee,
            freeDeliveryApplied = freeApplied,
            missingForMinOrderClp = missingMin,
            estimatedMinutes = zone.estimatedMinutes,
            distanceMeters = distMeters
        )
    }

    /**
     * Builds a rectangle/diamond polygon around a coordinate center for quick starter zones.
     */
    fun createPolygonAround(
        centerLat: Double,
        centerLng: Double,
        latDelta: Double,
        lngDelta: Double
    ): List<GeoVertex> = listOf(
        GeoVertex(centerLat + latDelta, centerLng - lngDelta),
        GeoVertex(centerLat + latDelta, centerLng + lngDelta),
        GeoVertex(centerLat - latDelta, centerLng + lngDelta),
        GeoVertex(centerLat - latDelta, centerLng - lngDelta)
    )
}
