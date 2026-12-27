package com.example

import com.example.geo.DeliveryZoneEngine
import com.example.model.DeliveryCoverageResult
import com.example.model.DeliverySettings
import com.example.model.DeliveryZone
import com.example.model.DeliveryZonePrice
import com.example.model.GeoVertex
import com.example.model.RestaurantLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryZoneEngineTest {

    private val centroPolygon = DeliveryZone(
        id = "z_centro",
        restaurantId = "r1",
        name = "Zona 1: Centro",
        zoneType = "POLYGON",
        vertices = listOf(
            GeoVertex(-33.43, -70.66),
            GeoVertex(-33.43, -70.63),
            GeoVertex(-33.46, -70.63),
            GeoVertex(-33.46, -70.66)
        ),
        estimatedMinutes = 25,
        priority = 1,
        active = true,
        temporarilyDisabled = false,
        scheduleStart = "00:00",
        scheduleEnd = "23:59"
    )

    private val norteRadius = DeliveryZone(
        id = "z_norte",
        restaurantId = "r1",
        name = "Zona 2: Sector Norte",
        zoneType = "RADIUS",
        centerLat = -33.41,
        centerLng = -70.64,
        radiusMeters = 2000.0,
        estimatedMinutes = 35,
        priority = 2,
        active = true,
        temporarilyDisabled = false,
        scheduleStart = "00:00",
        scheduleEnd = "23:59"
    )

    private val prices = listOf(
        DeliveryZonePrice(zoneId = "z_centro", restaurantId = "r1", deliveryPriceClp = 1500, minOrderClp = 5000),
        DeliveryZonePrice(zoneId = "z_norte", restaurantId = "r1", deliveryPriceClp = 2000, minOrderClp = 8000)
    )

    private val settings = DeliverySettings(
        restaurantId = "r1",
        freeDeliveryThresholdClp = 25000,
        conflictResolutionMode = "HIGHEST_PRIORITY",
        deliveryPaused = false
    )

    @Test
    fun `point inside polygon resolves exact zone and tariff`() {
        assertTrue(DeliveryZoneEngine.isPointInPolygon(-33.445, -70.645, centroPolygon.vertices))
        val res = DeliveryZoneEngine.evaluateDeliveryCoverage(
            customerLat = -33.445,
            customerLng = -70.645,
            subtotalClp = 10000,
            zones = listOf(centroPolygon, norteRadius),
            zonePrices = prices,
            settings = settings,
            restaurantLocation = RestaurantLocation(lat = -33.44, lng = -70.64),
            nowHhMm = "13:00"
        )
        assertTrue(res is DeliveryCoverageResult.Covered)
        val covered = res as DeliveryCoverageResult.Covered
        assertEquals("z_centro", covered.zone.id)
        assertEquals(1500, covered.finalDeliveryFeeClp)
        assertFalse(covered.freeDeliveryApplied)
    }

    @Test
    fun `free delivery threshold zeroes fee when subtotal meets threshold`() {
        val res = DeliveryZoneEngine.evaluateDeliveryCoverage(
            customerLat = -33.445,
            customerLng = -70.645,
            subtotalClp = 26000,
            zones = listOf(centroPolygon),
            zonePrices = prices,
            settings = settings,
            restaurantLocation = null,
            nowHhMm = "13:00"
        ) as DeliveryCoverageResult.Covered
        assertTrue(res.freeDeliveryApplied)
        assertEquals(0, res.finalDeliveryFeeClp)
    }

    @Test
    fun `point outside all zones returns exact out of coverage message`() {
        val res = DeliveryZoneEngine.evaluateDeliveryCoverage(
            customerLat = -33.60,
            customerLng = -70.80,
            subtotalClp = 15000,
            zones = listOf(centroPolygon, norteRadius),
            zonePrices = prices,
            settings = settings,
            restaurantLocation = null,
            nowHhMm = "13:00"
        )
        assertTrue(res is DeliveryCoverageResult.OutOfCoverage)
        assertEquals(
            "Lo sentimos, todavía no tenemos cobertura de delivery para tu ubicación",
            (res as DeliveryCoverageResult.OutOfCoverage).message
        )
    }
}
