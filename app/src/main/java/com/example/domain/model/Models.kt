package com.example.domain.model

import java.util.UUID

data class GeoPoint(
    val lat: Double,
    val lon: Double,
)

enum class VehicleType {
    AUTO,
    TRUCK,
}

data class VehicleProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: VehicleType,
    val heightMeters: Double? = null,
    val widthMeters: Double? = null,
    val lengthMeters: Double? = null,
    val weightTons: Double? = null,
    val axleLoadTons: Double? = null,
    val axleCount: Int? = null,
    val hazmat: Boolean = false,
    val topSpeedKmh: Int = if (type == VehicleType.TRUCK) DEFAULT_TRUCK_TOP_SPEED_KMH else DEFAULT_AUTO_TOP_SPEED_KMH,
    val useTruckRoute: Double = DEFAULT_USE_TRUCK_ROUTE,
    val isActive: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun shortSummary(): String {
        return when (type) {
            VehicleType.AUTO -> "Pkw · max. $topSpeedKmh km/h"
            VehicleType.TRUCK -> buildString {
                append("Lkw")
                heightMeters?.let { append(" · %.2f m H".format(java.util.Locale.GERMANY, it)) }
                weightTons?.let { append(" · %.1f t".format(java.util.Locale.GERMANY, it)) }
                axleCount?.let { append(" · ${it}A") }
                if (hazmat) append(" · ADR")
            }
        }
    }

    companion object {
        const val DEFAULT_TRUCK_TOP_SPEED_KMH = 80
        const val DEFAULT_AUTO_TOP_SPEED_KMH = 130
        const val DEFAULT_USE_TRUCK_ROUTE = 0.85
    }
}

data class RouteAvoidOptions(
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    val avoidHighways: Boolean = false,
    val avoidUnpaved: Boolean = true,
    val includeAlternates: Boolean = true,
)

enum class RouteWarningType {
    DESTINATION_ONLY,
    HEIGHT_RESTRICTION,
    WIDTH_RESTRICTION,
    LENGTH_RESTRICTION,
    WEIGHT_RESTRICTION,
    AXLE_LOAD_RESTRICTION,
    HAZMAT_RESTRICTION,
    MAP_DATA_NOTICE,
}

data class RouteWarning(
    val type: RouteWarningType,
    val title: String,
    val message: String,
    val severityCritical: Boolean = false,
    val location: GeoPoint? = null,
)

data class RouteManeuver(
    val index: Int,
    val type: Int,
    val instruction: String,
    val streetNames: List<String>,
    val lengthKm: Double,
    val timeSeconds: Double,
    val beginShapeIndex: Int,
    val endShapeIndex: Int,
    val verbalInstruction: String,
)

data class RoadRestriction(
    val id: String,
    val label: String,
    val location: GeoPoint,
    val maxHeightMeters: Double? = null,
    val maxWidthMeters: Double? = null,
    val maxLengthMeters: Double? = null,
    val maxWeightTons: Double? = null,
    val maxAxleLoadTons: Double? = null,
    val hazmatForbidden: Boolean = false,
    val destinationOnlyForHgv: Boolean = false,
)

data class ComputedRoute(
    val id: String,
    val summaryLabel: String,
    val distanceKm: Double,
    val durationSeconds: Double,
    val points: List<GeoPoint>,
    val maneuvers: List<RouteManeuver>,
    val warnings: List<RouteWarning>,
    val profileSnapshot: VehicleProfile,
    val avoidOptions: RouteAvoidOptions,
    val isAlternate: Boolean = false,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val destinationName: String = "",
    val originName: String = "",
)

enum class TruckPoiType(val labelDe: String) {
    PARKING("Lkw-Parkplatz"),
    REST_AREA("Rastplatz"),
    FUEL("Tankstelle"),
}

data class TruckPoi(
    val id: String,
    val name: String,
    val type: TruckPoiType,
    val location: GeoPoint,
    val capacityInfo: String? = null,
)

data class SearchResult(
    val id: String,
    val title: String,
    val subtitle: String,
    val location: GeoPoint,
    val countryCode: String? = null,
)

data class FavoritePlace(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val address: String,
    val location: GeoPoint,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

enum class SearchRegionScope(val labelDe: String, val countryCodes: List<String>) {
    DACH("DACH (DE, AT, CH)", listOf("DE", "AT", "CH")),
    EUROPE("Europa (erweitert)", emptyList()),
}

data class ServerConfig(
    val valhallaBaseUrl: String = DEFAULT_VALHALLA_URL,
    val photonBaseUrl: String = DEFAULT_PHOTON_URL,
    val mapStyleDarkUrl: String = DEFAULT_MAP_STYLE_DARK_URL,
    val mapStyleLightUrl: String = DEFAULT_MAP_STYLE_LIGHT_URL,
    val mapterhornTileJsonUrl: String = DEFAULT_MAPTERHORN_TILEJSON_URL,
    val overpassUrl: String = DEFAULT_OVERPASS_URL,
    val searchScope: SearchRegionScope = SearchRegionScope.DACH,
    val nightMode: Boolean = true,
    val ttsEnabled: Boolean = true,
    val simulationModeEnabled: Boolean = false,
) {
    companion object {
        const val DEFAULT_VALHALLA_URL = "https://valhalla1.openstreetmap.de"
        const val DEFAULT_PHOTON_URL = "https://photon.komoot.io"
        const val DEFAULT_MAP_STYLE_DARK_URL = "https://tiles.openfreemap.org/styles/dark"
        const val DEFAULT_MAP_STYLE_LIGHT_URL = "https://tiles.openfreemap.org/styles/liberty"
        const val DEFAULT_MAPTERHORN_TILEJSON_URL = "https://tiles.mapterhorn.com/tilejson.json"
        const val DEFAULT_OVERPASS_URL = "https://overpass-api.de/api/interpreter"
    }
}

sealed interface RoutingResult {
    data class Success(
        val primary: ComputedRoute,
        val alternates: List<ComputedRoute>,
    ) : RoutingResult

    data class Failure(val error: NavigationError) : RoutingResult
}

sealed interface NavigationError {
    val title: String
    val message: String

    data class IncompleteTruckProfile(
        val missingFields: List<String>,
    ) : NavigationError {
        override val title = "Lkw-Profil unvollständig"
        override val message = "Keine Lkw-Route ohne vollständige Pflichtangaben: ${missingFields.joinToString(", ")}."
    }

    data class NoSuitableRoute(
        override val message: String,
        val isTruck: Boolean,
    ) : NavigationError {
        override val title = if (isTruck) "Keine zulässige Lkw-Route" else "Keine Route gefunden"
    }

    data class RestrictionBlocked(
        override val title: String = "Route durch Fahrzeugbeschränkung blockiert",
        override val message: String,
    ) : NavigationError

    data class OfflineNoNetwork(
        override val title: String = "Kein Netzwerk",
        override val message: String = "Keine Internetverbindung. Eine bereits geladene Route bleibt offline verfügbar.",
    ) : NavigationError

    data class ServerUnavailable(
        override val title: String = "Routing-Server nicht erreichbar",
        override val message: String,
        val httpCode: Int? = null,
    ) : NavigationError

    data class InvalidServerUrl(
        override val title: String = "Ungültige Server-URL",
        override val message: String = "Bitte eine gültige HTTPS-Serveradresse in den Einstellungen prüfen.",
    ) : NavigationError
}
