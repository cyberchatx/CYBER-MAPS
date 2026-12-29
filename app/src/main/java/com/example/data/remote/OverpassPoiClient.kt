package com.example.data.remote

import com.example.domain.model.GeoPoint
import com.example.domain.model.TruckPoi
import com.example.domain.model.TruckPoiType
import com.example.domain.safety.PolylineCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Lädt echte Lkw-Parkplätze, Rastplätze und Tankstellen aus OpenStreetMap (Overpass API)
 * entlang der aktuellen Route.
 */
class OverpassPoiClient(
    private val httpClient: OkHttpClient = ValhallaClient.defaultPrivacyClient(),
) {
    suspend fun fetchTruckPoisAlongRoute(
        overpassUrl: String,
        routePoints: List<GeoPoint>,
        maxResults: Int = 25,
    ): Result<List<TruckPoi>> = withContext(Dispatchers.IO) {
        if (routePoints.size < 2) return@withContext Result.success(emptyList())
        if (!overpassUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Nur HTTPS-Overpass-URLs zulässig."))
        }

        // Begrenzte Bounding Box um den nächsten Routenabschnitt (max. ~60 km um Mitte/Start)
        val sample = if (routePoints.size > 80) routePoints.take(80) else routePoints
        val minLat = sample.minOf { it.lat } - 0.04
        val maxLat = sample.maxOf { it.lat } + 0.04
        val minLon = sample.minOf { it.lon } - 0.05
        val maxLon = sample.maxOf { it.lon } + 0.05

        val ql = """
            [out:json][timeout:12];
            (
              node["amenity"="parking"]["hgv"~"yes|designated"]($minLat,$minLon,$maxLat,$maxLon);
              node["highway"="rest_area"]($minLat,$minLon,$maxLat,$maxLon);
              node["highway"="services"]($minLat,$minLon,$maxLat,$maxLon);
              node["amenity"="fuel"]["hgv"~"yes|designated"]($minLat,$minLon,$maxLat,$maxLon);
            );
            out body 40;
        """.trimIndent()

        val request = Request.Builder()
            .url(overpassUrl.trim())
            .header("User-Agent", "CyberMapsX/1.0 (Android; DSGVO-NoTracking)")
            .post(FormBody.Builder().add("data", ql).build())
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("POI-Abruf fehlgeschlagen (HTTP ${response.code})"))
                }
                val body = response.body?.string().orEmpty()
                val pois = parseOverpassJson(body, routePoints).take(maxResults)
                Result.success(pois)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseOverpassJson(
        jsonText: String,
        routePoints: List<GeoPoint>,
    ): List<TruckPoi> {
        val root = JSONObject(jsonText)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val pois = mutableListOf<TruckPoi>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val lat = el.optDouble("lat", Double.NaN)
            val lon = el.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val tags = el.optJSONObject("tags") ?: continue

            val type = when {
                tags.optString("amenity") == "fuel" -> TruckPoiType.FUEL
                tags.optString("highway") in setOf("rest_area", "services") -> TruckPoiType.REST_AREA
                else -> TruckPoiType.PARKING
            }

            val name = tags.optString("name").ifBlank {
                tags.optString("brand").ifBlank { type.labelDe }
            }
            val capacity = tags.optString("capacity:hgv")
                .ifBlank { tags.optString("capacity") }
                .takeIf { it.isNotBlank() }
                ?.let { "$it Plätze" }

            val loc = GeoPoint(lat, lon)
            // Nur POIs innerhalb von ca. 5 km Korridor um die Route behalten
            val near = routePoints.indices.step((routePoints.size / 40).coerceAtLeast(1))
                .any { PolylineCodec.distanceMeters(loc, routePoints[it]) <= 5_000.0 }
            if (!near) continue

            pois += TruckPoi(
                id = "${el.optString("type", "node")}_${el.optLong("id", i.toLong())}",
                name = name,
                type = type,
                location = loc,
                capacityInfo = capacity,
            )
        }
        return pois
    }
}
