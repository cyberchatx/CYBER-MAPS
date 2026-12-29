package com.example.domain.safety

import com.example.domain.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Decoder/Encoder für Valhalla-Polylines (Precision 1e6) sowie präzise
 * Geodäsie-Helfer für Map-Matching, Distanzen und Kursberechnung.
 */
object PolylineCodec {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun decode(encoded: String, precision: Int = 6): List<GeoPoint> {
        if (encoded.isEmpty()) return emptyList()
        val factor = 10.0.pow(precision)
        val result = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0L
        var lon = 0L

        while (index < encoded.length) {
            var shift = 0
            var chunk = 0L
            do {
                if (index >= encoded.length) return result
                val b = encoded[index++].code - 63
                chunk = chunk or ((b and 0x1F).toLong() shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if ((chunk and 1L) != 0L) (chunk shr 1).inv() else (chunk shr 1)
            lat += dLat

            shift = 0
            chunk = 0L
            do {
                if (index >= encoded.length) return result
                val b = encoded[index++].code - 63
                chunk = chunk or ((b and 0x1F).toLong() shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLon = if ((chunk and 1L) != 0L) (chunk shr 1).inv() else (chunk shr 1)
            lon += dLon

            result.add(GeoPoint(lat / factor, lon / factor))
        }
        return result
    }

    fun encode(points: List<GeoPoint>, precision: Int = 6): String {
        if (points.isEmpty()) return ""
        val factor = 10.0.pow(precision)
        val sb = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L

        for (p in points) {
            val lat = Math.round(p.lat * factor)
            val lon = Math.round(p.lon * factor)
            encodeValue(lat - lastLat, sb)
            encodeValue(lon - lastLon, sb)
            lastLat = lat
            lastLon = lon
        }
        return sb.toString()
    }

    private fun encodeValue(value: Long, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else (value shl 1)
        while (v >= 0x20) {
            sb.append((((0x20L or (v and 0x1FL)) + 63L)).toInt().toChar())
            v = v shr 5
        }
        sb.append((v + 63L).toInt().toChar())
    }

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = (b.lat - a.lat) * PI / 180.0
        val dLon = (b.lon - a.lon) * PI / 180.0
        val lat1 = a.lat * PI / 180.0
        val lat2 = b.lat * PI / 180.0
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2.0 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1.0 - h))
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val lat1 = from.lat * PI / 180.0
        val lat2 = to.lat * PI / 180.0
        val dLon = (to.lon - from.lon) * PI / 180.0
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val deg = atan2(y, x) * 180.0 / PI
        return ((deg + 360.0) % 360.0).toFloat()
    }

    /**
     * Berechnet den kürzesten Abstand eines Punktes zu einem Liniensegment (in Metern)
     * inklusive projiziertem Punkt auf dem Segment.
     */
    fun projectPointToSegment(
        p: GeoPoint,
        a: GeoPoint,
        b: GeoPoint,
    ): Pair<GeoPoint, Double> {
        val cosLat = cos(((a.lat + b.lat) * 0.5) * PI / 180.0)
        val ax = (a.lon - p.lon) * cosLat
        val ay = a.lat - p.lat
        val bx = (b.lon - p.lon) * cosLat
        val by = b.lat - p.lat
        val dx = bx - ax
        val dy = by - ay
        val denom = dx * dx + dy * dy
        val t = if (denom == 0.0) 0.0 else (-(ax * dx + ay * dy) / denom).coerceIn(0.0, 1.0)
        val proj = GeoPoint(
            lat = a.lat + t * (b.lat - a.lat),
            lon = a.lon + t * (b.lon - a.lon),
        )
        return proj to distanceMeters(p, proj)
    }
}
