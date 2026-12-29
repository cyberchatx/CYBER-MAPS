package com.example.domain.navigation

import com.example.domain.model.GeoPoint
import com.example.domain.safety.PolylineCodec
import kotlin.math.abs

data class RawGpsFix(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDegrees: Float,
    val timestampMillis: Long,
)

data class MatchedGpsState(
    val rawPoint: GeoPoint,
    val matchedPoint: GeoPoint,
    val segmentIndex: Int,
    val crossTrackDistanceMeters: Double,
    val speedKmh: Double,
    val bearingDegrees: Float,
    val isOffRoute: Boolean,
    val triggerReroute: Boolean,
    val remainingDistanceKm: Double,
    val timestampMillis: Long,
)

/**
 * GPS-Ausreißerfilter (Genauigkeit + Geschwindigkeitssprung + exponentielle Glättung)
 * kombiniert mit Map-Matching auf der aktiven Route und Off-Route-Erkennung.
 */
class LocationFilterAndMatcher(
    private val maxAccuracyMeters: Float = 55f,
    private val maxPlausibleSpeedKmh: Double = 220.0,
    private val offRouteThresholdMeters: Double = 45.0,
    private val offRouteConsecutiveRequired: Int = 3,
    private val smoothingAlpha: Double = 0.65,
) {
    private var lastFiltered: RawGpsFix? = null
    private var offRouteStreak: Int = 0

    fun reset() {
        lastFiltered = null
        offRouteStreak = 0
    }

    fun processFix(
        raw: RawGpsFix,
        routePoints: List<GeoPoint>,
    ): MatchedGpsState? {
        // 1. Ungenaue Fixes verwerfen
        if (raw.accuracyMeters > maxAccuracyMeters || raw.accuracyMeters < 0f) {
            return null
        }

        // 2. Implausible Geschwindigkeitssprünge filtern (Teleportations-Ausreißer)
        val prev = lastFiltered
        val filteredPoint: GeoPoint
        val bearing: Float
        if (prev != null && raw.timestampMillis > prev.timestampMillis) {
            val dtSec = (raw.timestampMillis - prev.timestampMillis) / 1000.0
            val dist = PolylineCodec.distanceMeters(prev.point, raw.point)
            val impliedKmh = (dist / dtSec) * 3.6
            if (dtSec > 0.2 && impliedKmh > maxPlausibleSpeedKmh) {
                return null
            }
            // Exponentielle Glättung für ruhige 3D-Kamera
            filteredPoint = GeoPoint(
                lat = prev.point.lat + smoothingAlpha * (raw.point.lat - prev.point.lat),
                lon = prev.point.lon + smoothingAlpha * (raw.point.lon - prev.point.lon),
            )
            bearing = if (raw.bearingDegrees > 0f) {
                raw.bearingDegrees
            } else if (dist > 2.0) {
                PolylineCodec.bearingDegrees(prev.point, filteredPoint)
            } else {
                prev.bearingDegrees
            }
        } else {
            filteredPoint = raw.point
            bearing = raw.bearingDegrees
        }

        lastFiltered = raw.copy(point = filteredPoint, bearingDegrees = bearing)

        val speedKmh = (raw.speedMps * 3.6).coerceAtLeast(0.0)

        // 3. Map-Matching auf aktive Routen-Polyline
        if (routePoints.size < 2) {
            return MatchedGpsState(
                rawPoint = raw.point,
                matchedPoint = filteredPoint,
                segmentIndex = 0,
                crossTrackDistanceMeters = 0.0,
                speedKmh = speedKmh,
                bearingDegrees = bearing,
                isOffRoute = false,
                triggerReroute = false,
                remainingDistanceKm = 0.0,
                timestampMillis = raw.timestampMillis,
            )
        }

        var bestIndex = 0
        var bestDist = Double.MAX_VALUE
        var bestProjected = filteredPoint

        for (i in 0 until routePoints.lastIndex) {
            val (proj, dist) = PolylineCodec.projectPointToSegment(
                filteredPoint,
                routePoints[i],
                routePoints[i + 1],
            )
            if (dist < bestDist) {
                bestDist = dist
                bestIndex = i
                bestProjected = proj
            }
        }

        val isOffRoute = bestDist > offRouteThresholdMeters
        if (isOffRoute) {
            offRouteStreak++
        } else {
            offRouteStreak = 0
        }

        val triggerReroute = offRouteStreak >= offRouteConsecutiveRequired
        if (triggerReroute) {
            offRouteStreak = 0
        }

        // Reststrecke entlang der Polyline ab projiziertem Punkt
        var remainingMeters = PolylineCodec.distanceMeters(bestProjected, routePoints[bestIndex + 1])
        for (i in (bestIndex + 1) until routePoints.lastIndex) {
            remainingMeters += PolylineCodec.distanceMeters(routePoints[i], routePoints[i + 1])
        }

        val snapBearing = if (bestIndex < routePoints.lastIndex && !isOffRoute && speedKmh < 5.0) {
            PolylineCodec.bearingDegrees(routePoints[bestIndex], routePoints[bestIndex + 1])
        } else if (abs(bearing) < 0.01f && bestIndex < routePoints.lastIndex) {
            PolylineCodec.bearingDegrees(routePoints[bestIndex], routePoints[bestIndex + 1])
        } else {
            bearing
        }

        return MatchedGpsState(
            rawPoint = raw.point,
            matchedPoint = if (isOffRoute) filteredPoint else bestProjected,
            segmentIndex = bestIndex,
            crossTrackDistanceMeters = bestDist,
            speedKmh = speedKmh,
            bearingDegrees = snapBearing,
            isOffRoute = isOffRoute,
            triggerReroute = triggerReroute,
            remainingDistanceKm = remainingMeters / 1000.0,
            timestampMillis = raw.timestampMillis,
        )
    }
}
