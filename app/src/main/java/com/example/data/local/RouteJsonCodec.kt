package com.example.data.local

import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteManeuver
import com.example.domain.model.RouteWarning
import com.example.domain.model.RouteWarningType
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.domain.safety.PolylineCodec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Serialisiert die aktive Route inkl. aller Manöver, Warnungen und des exakten
 * Fahrzeugprofil-Snapshots vollständig offline in Room (DSGVO-lokal).
 */
object RouteJsonCodec {

    fun encodeRoute(route: ComputedRoute): String {
        val obj = JSONObject()
        obj.put("id", route.id)
        obj.put("summaryLabel", route.summaryLabel)
        obj.put("distanceKm", route.distanceKm)
        obj.put("durationSeconds", route.durationSeconds)
        obj.put("polyline6", PolylineCodec.encode(route.points, 6))
        obj.put("isAlternate", route.isAlternate)
        obj.put("fetchedAtMillis", route.fetchedAtMillis)
        obj.put("originName", route.originName)
        obj.put("destinationName", route.destinationName)

        obj.put("profile", JSONObject().apply {
            val p = route.profileSnapshot
            put("id", p.id)
            put("name", p.name)
            put("type", p.type.name)
            p.heightMeters?.let { put("heightMeters", it) }
            p.widthMeters?.let { put("widthMeters", it) }
            p.lengthMeters?.let { put("lengthMeters", it) }
            p.weightTons?.let { put("weightTons", it) }
            p.axleLoadTons?.let { put("axleLoadTons", it) }
            p.axleCount?.let { put("axleCount", it) }
            put("hazmat", p.hazmat)
            put("topSpeedKmh", p.topSpeedKmh)
            put("useTruckRoute", p.useTruckRoute)
        })

        obj.put("avoid", JSONObject().apply {
            put("avoidTolls", route.avoidOptions.avoidTolls)
            put("avoidFerries", route.avoidOptions.avoidFerries)
            put("avoidHighways", route.avoidOptions.avoidHighways)
            put("avoidUnpaved", route.avoidOptions.avoidUnpaved)
            put("includeAlternates", route.avoidOptions.includeAlternates)
        })

        val mArr = JSONArray()
        route.maneuvers.forEach { m ->
            mArr.put(JSONObject().apply {
                put("index", m.index)
                put("type", m.type)
                put("instruction", m.instruction)
                put("streetNames", JSONArray(m.streetNames))
                put("lengthKm", m.lengthKm)
                put("timeSeconds", m.timeSeconds)
                put("beginShapeIndex", m.beginShapeIndex)
                put("endShapeIndex", m.endShapeIndex)
                put("verbalInstruction", m.verbalInstruction)
            })
        }
        obj.put("maneuvers", mArr)

        val wArr = JSONArray()
        route.warnings.forEach { w ->
            wArr.put(JSONObject().apply {
                put("type", w.type.name)
                put("title", w.title)
                put("message", w.message)
                put("severityCritical", w.severityCritical)
                w.location?.let {
                    put("lat", it.lat)
                    put("lon", it.lon)
                }
            })
        }
        obj.put("warnings", wArr)

        return obj.toString()
    }

    fun decodeRoute(jsonText: String): ComputedRoute? {
        return runCatching {
            val obj = JSONObject(jsonText)
            val pObj = obj.getJSONObject("profile")
            val profile = VehicleProfile(
                id = pObj.getString("id"),
                name = pObj.getString("name"),
                type = VehicleType.valueOf(pObj.getString("type")),
                heightMeters = pObj.optDoubleOrNull("heightMeters"),
                widthMeters = pObj.optDoubleOrNull("widthMeters"),
                lengthMeters = pObj.optDoubleOrNull("lengthMeters"),
                weightTons = pObj.optDoubleOrNull("weightTons"),
                axleLoadTons = pObj.optDoubleOrNull("axleLoadTons"),
                axleCount = if (pObj.has("axleCount")) pObj.getInt("axleCount") else null,
                hazmat = pObj.optBoolean("hazmat", false),
                topSpeedKmh = pObj.optInt("topSpeedKmh", 80),
                useTruckRoute = pObj.optDouble("useTruckRoute", 0.85),
                isActive = true,
            )

            val aObj = obj.getJSONObject("avoid")
            val avoid = RouteAvoidOptions(
                avoidTolls = aObj.optBoolean("avoidTolls", false),
                avoidFerries = aObj.optBoolean("avoidFerries", false),
                avoidHighways = aObj.optBoolean("avoidHighways", false),
                avoidUnpaved = aObj.optBoolean("avoidUnpaved", true),
                includeAlternates = aObj.optBoolean("includeAlternates", true),
            )

            val maneuvers = mutableListOf<RouteManeuver>()
            val mArr = obj.optJSONArray("maneuvers") ?: JSONArray()
            for (i in 0 until mArr.length()) {
                val m = mArr.getJSONObject(i)
                val streets = mutableListOf<String>()
                m.optJSONArray("streetNames")?.let { sArr ->
                    for (s in 0 until sArr.length()) streets += sArr.optString(s)
                }
                maneuvers += RouteManeuver(
                    index = m.optInt("index", i),
                    type = m.optInt("type", 0),
                    instruction = m.optString("instruction", ""),
                    streetNames = streets,
                    lengthKm = m.optDouble("lengthKm", 0.0),
                    timeSeconds = m.optDouble("timeSeconds", 0.0),
                    beginShapeIndex = m.optInt("beginShapeIndex", 0),
                    endShapeIndex = m.optInt("endShapeIndex", 0),
                    verbalInstruction = m.optString("verbalInstruction", ""),
                )
            }

            val warnings = mutableListOf<RouteWarning>()
            val wArr = obj.optJSONArray("warnings") ?: JSONArray()
            for (i in 0 until wArr.length()) {
                val w = wArr.getJSONObject(i)
                val loc = if (w.has("lat") && w.has("lon")) {
                    GeoPoint(w.getDouble("lat"), w.getDouble("lon"))
                } else {
                    null
                }
                warnings += RouteWarning(
                    type = runCatching { RouteWarningType.valueOf(w.getString("type")) }
                        .getOrDefault(RouteWarningType.MAP_DATA_NOTICE),
                    title = w.optString("title", ""),
                    message = w.optString("message", ""),
                    severityCritical = w.optBoolean("severityCritical", false),
                    location = loc,
                )
            }

            ComputedRoute(
                id = obj.getString("id"),
                summaryLabel = obj.optString("summaryLabel", "Offline-Route"),
                distanceKm = obj.getDouble("distanceKm"),
                durationSeconds = obj.getDouble("durationSeconds"),
                points = PolylineCodec.decode(obj.optString("polyline6", ""), 6),
                maneuvers = maneuvers,
                warnings = warnings,
                profileSnapshot = profile,
                avoidOptions = avoid,
                isAlternate = obj.optBoolean("isAlternate", false),
                fetchedAtMillis = obj.optLong("fetchedAtMillis", System.currentTimeMillis()),
                originName = obj.optString("originName", ""),
                destinationName = obj.optString("destinationName", ""),
            )
        }.getOrNull()
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        return if (has(key) && !isNull(key)) optDouble(key) else null
    }
}
