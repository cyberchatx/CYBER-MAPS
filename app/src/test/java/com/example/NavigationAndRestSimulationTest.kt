package com.example

import com.example.domain.model.GeoPoint
import com.example.domain.navigation.DrivingRestTracker
import com.example.domain.navigation.GpsSimulationEngine
import com.example.domain.navigation.LocationFilterAndMatcher
import com.example.domain.navigation.RawGpsFix
import com.example.domain.navigation.RestAlertLevel
import com.example.domain.safety.PolylineCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAndRestSimulationTest {

    @Test
    fun polylineCodecRoundTripPreservesCoordinates() {
        val original = listOf(
            GeoPoint(52.520008, 13.404954),
            GeoPoint(51.339695, 12.373075),
            GeoPoint(48.135125, 11.581981),
        )
        val encoded = PolylineCodec.encode(original, 6)
        val decoded = PolylineCodec.decode(encoded, 6)
        assertEquals(original.size, decoded.size)
        for (i in original.indices) {
            assertEquals(original[i].lat, decoded[i].lat, 1e-5)
            assertEquals(original[i].lon, decoded[i].lon, 1e-5)
        }
    }

    @Test
    fun gpsFilterDropsInaccurateAndTeleportFixesAndTriggersRerouteAfterThreeOffRouteFixes() {
        val route = listOf(
            GeoPoint(50.0000, 8.0000),
            GeoPoint(50.0100, 8.0000),
        )
        val filter = LocationFilterAndMatcher(
            maxAccuracyMeters = 40f,
            offRouteThresholdMeters = 45.0,
            offRouteConsecutiveRequired = 3,
        )

        // Guter erster Fix auf Route
        val good = filter.processFix(
            RawGpsFix(GeoPoint(50.0010, 8.0000), accuracyMeters = 5f, speedMps = 20f, bearingDegrees = 0f, timestampMillis = 1_000L),
            route,
        )
        assertNotNull(good)
        assertTrue(!good!!.isOffRoute)

        // Ungenauer Fix wird verworfen
        val noisy = filter.processFix(
            RawGpsFix(GeoPoint(50.0020, 8.0000), accuracyMeters = 120f, speedMps = 20f, bearingDegrees = 0f, timestampMillis = 2_000L),
            route,
        )
        assertNull(noisy)

        // Teleportations-Ausreißer (> 220 km/h) wird verworfen
        val teleport = filter.processFix(
            RawGpsFix(GeoPoint(50.5000, 8.5000), accuracyMeters = 5f, speedMps = 20f, bearingDegrees = 0f, timestampMillis = 3_000L),
            route,
        )
        assertNull(teleport)

        // 3 aufeinanderfolgende Off-Route-Fixes (~100m östlich) lösen Neuberechnung aus
        val offPoint = GeoPoint(50.0015, 8.0020)
        val o1 = filter.processFix(RawGpsFix(offPoint, 5f, 18f, 90f, 15_000L), route)
        val o2 = filter.processFix(RawGpsFix(offPoint, 5f, 18f, 90f, 20_000L), route)
        val o3 = filter.processFix(RawGpsFix(offPoint, 5f, 18f, 90f, 25_000L), route)

        assertTrue(o1!!.isOffRoute && !o1.triggerReroute)
        assertTrue(o2!!.isOffRoute && !o2.triggerReroute)
        assertTrue(o3!!.isOffRoute && o3.triggerReroute)
    }

    @Test
    fun simulatedGpsJourneyMatchesRouteAndReducesRemainingDistance() {
        val route = listOf(
            GeoPoint(49.0069, 8.4037),
            GeoPoint(49.0169, 8.4037),
            GeoPoint(49.0269, 8.4037),
        )
        val fixes = GpsSimulationEngine(route, speedKmh = 72.0, stepMeters = 100.0).generateFixes()
        assertTrue("Simulator muss mehrere Wegpunkte erzeugen", fixes.size >= 10)

        val matcher = LocationFilterAndMatcher()
        var firstRemaining = 0.0
        var lastRemaining = Double.MAX_VALUE
        fixes.forEachIndexed { idx, fix ->
            val matched = matcher.processFix(fix, route)
            assertNotNull(matched)
            assertTrue("Simulierte Fahrt muss auf Route bleiben", !matched!!.isOffRoute)
            if (idx == 0) firstRemaining = matched.remainingDistanceKm
            lastRemaining = matched.remainingDistanceKm
        }
        assertTrue("Restdistanz muss sinken ($firstRemaining -> $lastRemaining)", lastRemaining < firstRemaining)
        assertTrue("Geglättete Restdistanz am Ziel muss < 100 m sein (war $lastRemaining km)", lastRemaining < 0.1)
    }

    @Test
    fun drivingRestTrackerWarnsAt45HoursAndResetsAfter45MinBreak() {
        val tracker = DrivingRestTracker()
        var t = 0L
        val step = 15L * 60L * 1000L // 15 Min.

        // 4,0 h Fahrt -> UPCOMING_SOON
        repeat(17) {
            tracker.onFix(speedKmh = 75.0, timestampMillis = t)
            t += step
        }
        assertEquals(RestAlertLevel.UPCOMING_SOON, tracker.currentState().alertLevel)

        // weitere 30 Min. (gesamt 4,5 h) -> REQUIRED_NOW
        repeat(2) {
            tracker.onFix(speedKmh = 75.0, timestampMillis = t)
            t += step
        }
        val required = tracker.currentState()
        assertEquals(RestAlertLevel.REQUIRED_NOW, required.alertLevel)
        assertTrue(required.alertMessage!!.contains("45 Min."))
        assertTrue(required.disclaimer.contains("Tachographen"))

        // 45 Min. Pause (Stillstand) -> Reset
        repeat(4) {
            tracker.onFix(speedKmh = 0.0, timestampMillis = t)
            t += step
        }
        assertEquals(RestAlertLevel.NONE, tracker.currentState().alertLevel)
    }
}
