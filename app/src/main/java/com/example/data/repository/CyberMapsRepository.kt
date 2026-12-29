package com.example.data.repository

import com.example.data.local.CachedRouteEntity
import com.example.data.local.CyberMapsDatabase
import com.example.data.local.FavoritePlaceEntity
import com.example.data.local.RouteJsonCodec
import com.example.data.local.SettingsStore
import com.example.data.local.VehicleProfileEntity
import com.example.data.remote.OverpassPoiClient
import com.example.data.remote.PhotonClient
import com.example.data.remote.ValhallaClient
import com.example.domain.model.ComputedRoute
import com.example.domain.model.FavoritePlace
import com.example.domain.model.GeoPoint
import com.example.domain.model.RoadRestriction
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RoutingResult
import com.example.domain.model.SearchResult
import com.example.domain.model.ServerConfig
import com.example.domain.model.TruckPoi
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class CyberMapsRepository(
    private val database: CyberMapsDatabase,
    private val settingsStore: SettingsStore,
    private val valhallaClient: ValhallaClient = ValhallaClient(),
    private val photonClient: PhotonClient = PhotonClient(),
    private val overpassPoiClient: OverpassPoiClient = OverpassPoiClient(),
) {
    val profiles: Flow<List<VehicleProfile>> =
        database.vehicleProfileDao().observeAll().map { list -> list.map { it.toDomain() } }

    val favorites: Flow<List<FavoritePlace>> =
        database.favoritePlaceDao().observeAll().map { list -> list.map { it.toDomain() } }

    val cachedActiveRoute: Flow<ComputedRoute?> =
        database.cachedRouteDao().observeActiveRoute().map { entity ->
            entity?.let { RouteJsonCodec.decodeRoute(it.routeJson) }
        }

    val serverConfig: Flow<ServerConfig> = settingsStore.serverConfig

    suspend fun ensureDefaultProfilesIfEmpty() {
        val existing = database.vehicleProfileDao().getAllOnce()
        if (existing.isEmpty()) {
            // Standard EU-Fahrzeugklassen (jederzeit editierbar; vor jedem Start groß angezeigt)
            val defaultCar = VehicleProfile(
                id = "preset_pkw_standard",
                name = "Pkw Standard (EU)",
                type = VehicleType.AUTO,
                topSpeedKmh = VehicleProfile.DEFAULT_AUTO_TOP_SPEED_KMH,
                isActive = true,
            )
            database.vehicleProfileDao().upsert(defaultCar.toEntity())
        }
    }

    suspend fun saveProfile(profile: VehicleProfile, setActive: Boolean = false) {
        val entity = profile.copy(
            isActive = if (setActive) true else profile.isActive,
            updatedAtMillis = System.currentTimeMillis(),
        ).toEntity()
        database.vehicleProfileDao().upsert(entity)
        if (setActive) {
            database.vehicleProfileDao().setActive(profile.id)
        }
    }

    suspend fun activateProfile(id: String) {
        database.vehicleProfileDao().setActive(id)
    }

    suspend fun deleteProfile(profile: VehicleProfile) {
        database.vehicleProfileDao().delete(profile.toEntity())
        val remaining = database.vehicleProfileDao().getAllOnce()
        if (remaining.isNotEmpty() && remaining.none { it.isActive }) {
            database.vehicleProfileDao().setActive(remaining.first().id)
        }
    }

    suspend fun saveFavorite(place: FavoritePlace) {
        database.favoritePlaceDao().upsert(place.toEntity())
    }

    suspend fun deleteFavorite(id: String) {
        database.favoritePlaceDao().deleteById(id)
    }

    suspend fun cacheActiveRoute(route: ComputedRoute) {
        val encoded = RouteJsonCodec.encodeRoute(route)
        database.cachedRouteDao().saveActiveRoute(
            CachedRouteEntity(
                slot = "active",
                routeJson = encoded,
                originName = route.originName,
                destinationName = route.destinationName,
                distanceKm = route.distanceKm,
                durationSeconds = route.durationSeconds,
                profileName = route.profileSnapshot.name,
                profileType = route.profileSnapshot.type.name,
                savedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearCachedRoute() {
        database.cachedRouteDao().clearActiveRoute()
    }

    suspend fun computeAndValidateRoute(
        origin: GeoPoint,
        waypoints: List<GeoPoint>,
        destination: GeoPoint,
        originName: String,
        destinationName: String,
        profile: VehicleProfile,
        avoid: RouteAvoidOptions,
        knownRestrictions: List<RoadRestriction> = emptyList(),
    ): RoutingResult {
        val config = settingsStore.serverConfig.first()
        val result = valhallaClient.computeRoute(
            baseUrl = config.valhallaBaseUrl,
            origin = origin,
            waypoints = waypoints,
            destination = destination,
            originName = originName,
            destinationName = destinationName,
            profile = profile,
            avoid = avoid,
            knownRestrictions = knownRestrictions,
        )
        if (result is RoutingResult.Success) {
            cacheActiveRoute(result.primary)
        }
        return result
    }

    suspend fun searchPlaces(
        query: String,
        biasLocation: GeoPoint? = null,
    ): Result<List<SearchResult>> {
        val config = settingsStore.serverConfig.first()
        return photonClient.search(
            baseUrl = config.photonBaseUrl,
            query = query,
            scope = config.searchScope,
            biasLocation = biasLocation,
        )
    }

    suspend fun loadTruckPoisAlongRoute(routePoints: List<GeoPoint>): Result<List<TruckPoi>> {
        val config = settingsStore.serverConfig.first()
        return overpassPoiClient.fetchTruckPoisAlongRoute(
            overpassUrl = config.overpassUrl,
            routePoints = routePoints,
        )
    }

    suspend fun updateServerConfig(config: ServerConfig) = settingsStore.updateConfig(config)
    suspend fun setNightMode(enabled: Boolean) = settingsStore.setNightMode(enabled)
    suspend fun setTtsEnabled(enabled: Boolean) = settingsStore.setTtsEnabled(enabled)
    suspend fun setSimulationMode(enabled: Boolean) = settingsStore.setSimulationMode(enabled)

    private fun VehicleProfileEntity.toDomain() = VehicleProfile(
        id = id,
        name = name,
        type = runCatching { VehicleType.valueOf(type) }.getOrDefault(VehicleType.AUTO),
        heightMeters = heightMeters,
        widthMeters = widthMeters,
        lengthMeters = lengthMeters,
        weightTons = weightTons,
        axleLoadTons = axleLoadTons,
        axleCount = axleCount,
        hazmat = hazmat,
        topSpeedKmh = topSpeedKmh,
        useTruckRoute = useTruckRoute,
        isActive = isActive,
        updatedAtMillis = updatedAtMillis,
    )

    private fun VehicleProfile.toEntity() = VehicleProfileEntity(
        id = id,
        name = name,
        type = type.name,
        heightMeters = heightMeters,
        widthMeters = widthMeters,
        lengthMeters = lengthMeters,
        weightTons = weightTons,
        axleLoadTons = axleLoadTons,
        axleCount = axleCount,
        hazmat = hazmat,
        topSpeedKmh = topSpeedKmh,
        useTruckRoute = useTruckRoute,
        isActive = isActive,
        updatedAtMillis = updatedAtMillis,
    )

    private fun FavoritePlaceEntity.toDomain() = FavoritePlace(
        id = id,
        name = name,
        address = address,
        location = GeoPoint(lat, lon),
        createdAtMillis = createdAtMillis,
    )

    private fun FavoritePlace.toEntity() = FavoritePlaceEntity(
        id = id,
        name = name,
        address = address,
        lat = location.lat,
        lon = location.lon,
        createdAtMillis = createdAtMillis,
    )
}
