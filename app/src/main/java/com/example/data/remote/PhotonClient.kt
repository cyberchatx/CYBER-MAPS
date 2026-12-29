package com.example.data.remote

import com.example.domain.model.GeoPoint
import com.example.domain.model.SearchRegionScope
import com.example.domain.model.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Echter Photon Geocoding-Client (DACH oder Europa, Sprache: Deutsch).
 * DSGVO: kein Logging von Suchanfragen oder Standorten.
 */
class PhotonClient(
    private val httpClient: OkHttpClient = ValhallaClient.defaultPrivacyClient(),
) {
    suspend fun search(
        baseUrl: String,
        query: String,
        scope: SearchRegionScope,
        biasLocation: GeoPoint? = null,
        limit: Int = 8,
    ): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val cleanBase = baseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Nur HTTPS-Photon-URLs zulässig."))
        }

        val urlBuilder = "$cleanBase/api/".toHttpUrlOrNull()?.newBuilder()
            ?: return@withContext Result.failure(IllegalArgumentException("Ungültige Photon-URL."))

        urlBuilder.addQueryParameter("q", trimmed)
        urlBuilder.addQueryParameter("lang", "de")
        urlBuilder.addQueryParameter("limit", limit.toString())
        scope.countryCodes.forEach { code ->
            urlBuilder.addQueryParameter("countrycode", code)
        }
        if (biasLocation != null) {
            urlBuilder.addQueryParameter("lat", biasLocation.lat.toString())
            urlBuilder.addQueryParameter("lon", biasLocation.lon.toString())
            urlBuilder.addQueryParameter("zoom", "10")
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .header("User-Agent", "CyberMapsX/1.0 (Android; DSGVO-NoTracking)")
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Suche fehlgeschlagen (HTTP ${response.code})"))
                }
                val body = response.body?.string().orEmpty()
                Result.success(parseFeatures(body, scope))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseFeatures(
        jsonText: String,
        scope: SearchRegionScope,
    ): List<SearchResult> {
        val root = JSONObject(jsonText)
        val features = root.optJSONArray("features") ?: return emptyList()
        val allowed = scope.countryCodes.map { it.uppercase() }.toSet()
        val results = mutableListOf<SearchResult>()

        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0)
            val lat = coords.optDouble(1)

            val props = feature.optJSONObject("properties") ?: continue
            val cc = props.optString("countrycode", "").uppercase()
            if (allowed.isNotEmpty() && cc.isNotEmpty() && cc !in allowed) {
                continue
            }

            val name = props.optString("name", "").ifBlank {
                listOfNotNull(
                    props.optString("street").takeIf { it.isNotBlank() },
                    props.optString("housenumber").takeIf { it.isNotBlank() },
                ).joinToString(" ")
            }.ifBlank {
                props.optString("city", "Unbekannter Ort")
            }

            val subtitleParts = buildList {
                val street = props.optString("street", "")
                val house = props.optString("housenumber", "")
                if (street.isNotBlank() && !name.contains(street)) {
                    add("$street $house".trim())
                }
                val postcode = props.optString("postcode", "")
                val city = props.optString("city", "")
                val cityLine = "$postcode $city".trim()
                if (cityLine.isNotBlank() && cityLine != name) add(cityLine)
                val country = props.optString("country", "")
                if (country.isNotBlank()) add(country)
            }

            val osmId = props.optLong("osm_id", i.toLong())
            results += SearchResult(
                id = "${props.optString("osm_type", "n")}_$osmId",
                title = name,
                subtitle = subtitleParts.joinToString(" · "),
                location = GeoPoint(lat = lat, lon = lon),
                countryCode = cc.ifBlank { null },
            )
        }
        return results
    }
}
