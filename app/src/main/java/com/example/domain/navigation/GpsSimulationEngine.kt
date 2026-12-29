package com.example.domain.navigation

import com.example.domain.model.GeoPoint
import com.example.domain.safety.PolylineCodec

/**
 * Deterministischer GPS-Simulator entlang einer berechneten Route.
 * Dient sowohl für automatisierte End-to-End-Tests als auch für den explizit
 * gekennzeichneten „GPS-Simulationsmodus“ ohne physisches GPS-Signal.
 */
class GpsSimulationEngine(
    private val routePoints: List<GeoPoint>,
    private val speedKmh: Double = 72.0,
    private val stepMeters: Double = 60.0,
) {
    fun generateFixes(startTimestampMillis: Long = 1_700_000_000_000L): List<RawGpsFix> {
        if (routePoints.size < 2) return emptyList()

        val speedMps = (speedKmh / 3.6).coerceAtLeast(1.0)
        val fixes = mutableListOf<RawGpsFix>()
        var currentTime = startTimestampMillis

        fixes += RawGpsFix(
            point = routePoints.first(),
            accuracyMeters = 4.0f,
            speedMps = speedMps.toFloat(),
            bearingDegrees = PolylineCodec.bearingDegrees(routePoints[0], routePoints[1]),
            timestampMillis = currentTime,
        )

        for (i in 0 until routePoints.lastIndex) {
            val a = routePoints[i]
            val b = routePoints[i + 1]
            val segLen = PolylineCodec.distanceMeters(a, b)
            if (segLen < 1.0) continue
            val bearing = PolylineCodec.bearingDegrees(a, b)
            val steps = (segLen / stepMeters).toInt().coerceAtLeast(1)
            for (s in 1..steps) {
                val frac = s.toDouble() / steps.toDouble()
                val pt = GeoPoint(
                    lat = a.lat + frac * (b.lat - a.lat),
                    lon = a.lon + frac * (b.lon - a.lon),
                )
                val stepDist = segLen / steps
                currentTime += ((stepDist / speedMps) * 1000.0).toLong().coerceAtLeast(500L)
                fixes += RawGpsFix(
                    point = pt,
                    accuracyMeters = 4.5f,
                    speedMps = speedMps.toFloat(),
                    bearingDegrees = bearing,
                    timestampMillis = currentTime,
                )
            }
        }
        return fixes
    }
}
