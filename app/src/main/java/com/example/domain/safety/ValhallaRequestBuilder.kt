package com.example.domain.safety

import com.example.domain.model.GeoPoint
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import org.json.JSONArray
import org.json.JSONObject

/**
 * Erstellt die exakte Valhalla-/route-Anfrage für Pkw ("auto") oder Lkw ("truck").
 * Sicherheitsregel: Für VehicleType.TRUCK wird ausschließlich costing="truck" mit allen
 * Pflichtparametern verwendet – ein stiller Rückfall auf "auto" ist ausgeschlossen.
 */
object ValhallaRequestBuilder {

    fun buildRouteRequestJson(
        origin: GeoPoint,
        waypoints: List<GeoPoint>,
        destination: GeoPoint,
        profile: VehicleProfile,
        avoid: RouteAvoidOptions,
    ): Result<String> {
        val validation = VehicleProfileValidator.validate(profile)
        if (validation is ProfileValidationResult.Invalid) {
            return Result.failure(
                IllegalArgumentException(
                    "Unvollständiges Fahrzeugprofil: ${validation.errors.joinToString(", ")}"
                )
            )
        }

        val locations = JSONArray().apply {
            put(pointJson(origin, "break"))
            waypoints.forEach { put(pointJson(it, "through")) }
            put(pointJson(destination, "break"))
        }

        val costing = when (profile.type) {
            VehicleType.AUTO -> "auto"
            VehicleType.TRUCK -> "truck"
        }

        val costingOptions = JSONObject()
        when (profile.type) {
            VehicleType.AUTO -> {
                costingOptions.put("auto", JSONObject().apply {
                    put("top_speed", profile.topSpeedKmh)
                    put("use_tolls", if (avoid.avoidTolls) 0.0 else 0.5)
                    put("use_ferry", if (avoid.avoidFerries) 0.0 else 0.5)
                    put("use_highways", if (avoid.avoidHighways) 0.0 else 1.0)
                    put("use_tracks", if (avoid.avoidUnpaved) 0.0 else 0.5)
                })
            }

            VehicleType.TRUCK -> {
                costingOptions.put("truck", JSONObject().apply {
                    put("height", requireNotNull(profile.heightMeters))
                    put("width", requireNotNull(profile.widthMeters))
                    put("length", requireNotNull(profile.lengthMeters))
                    put("weight", requireNotNull(profile.weightTons))
                    put("axle_load", requireNotNull(profile.axleLoadTons))
                    put("axle_count", requireNotNull(profile.axleCount))
                    put("hazmat", profile.hazmat)
                    put("top_speed", profile.topSpeedKmh)
                    put("use_truck_route", profile.useTruckRoute)
                    put("use_tolls", if (avoid.avoidTolls) 0.0 else 0.5)
                    put("use_ferry", if (avoid.avoidFerries) 0.0 else 0.5)
                    put("use_highways", if (avoid.avoidHighways) 0.0 else 1.0)
                    put("use_tracks", if (avoid.avoidUnpaved) 0.0 else 0.2)
                    // Anlieger-/Ziel-Beschränkungen möglichst meiden, außer Ziel liegt darin
                    put("destination_only_penalty", 300.0)
                    put("private_access_penalty", 600.0)
                })
            }
        }

        val payload = JSONObject().apply {
            put("locations", locations)
            put("costing", costing)
            put("costing_options", costingOptions)
            put("units", "kilometers")
            put("language", "de-DE")
            put("directions_type", "instructions")
            put("alternates", if (avoid.includeAlternates) 2 else 0)
        }

        return Result.success(payload.toString())
    }

    private fun pointJson(point: GeoPoint, type: String): JSONObject {
        return JSONObject().apply {
            put("lat", point.lat)
            put("lon", point.lon)
            put("type", type)
        }
    }
}
