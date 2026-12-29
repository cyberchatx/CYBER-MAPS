package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.CyberMapsRepository
import com.example.domain.model.ComputedRoute
import com.example.domain.model.FavoritePlace
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteManeuver
import com.example.domain.model.RoutingResult
import com.example.domain.model.SearchResult
import com.example.domain.model.ServerConfig
import com.example.domain.model.TruckPoi
import com.example.domain.model.VehicleProfile
import com.example.domain.navigation.DrivingRestState
import com.example.domain.navigation.DrivingRestTracker
import com.example.domain.navigation.GpsSimulationEngine
import com.example.domain.navigation.LocationFilterAndMatcher
import com.example.domain.navigation.MatchedGpsState
import com.example.domain.navigation.RawGpsFix
import com.example.domain.navigation.RestAlertLevel
import com.example.domain.safety.PolylineCodec
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.RoutingSafetyGuard
import com.example.domain.safety.VehicleProfileValidator
import com.example.navigation.GermanTtsManager
import com.example.navigation.NavigationForegroundService
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class RouteWaypointItem(
    val id: String,
    val label: String,
    val location: GeoPoint,
)

data class CyberMapsUiState(
    val profiles: List<VehicleProfile> = emptyList(),
    val activeProfile: VehicleProfile? = null,
    val favorites: List<FavoritePlace> = emptyList(),
    val serverConfig: ServerConfig = ServerConfig(),
    val avoidOptions: RouteAvoidOptions = RouteAvoidOptions(),
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val selectedDestination: SearchResult? = null,
    val waypoints: List<RouteWaypointItem> = emptyList(),
    val primaryRoute: ComputedRoute? = null,
    val alternateRoutes: List<ComputedRoute> = emptyList(),
    val truckPois: List<TruckPoi> = emptyList(),
    val isLoadingPois: Boolean = false,
    val isCalculatingRoute: Boolean = false,
    val routingError: NavigationError? = null,
    val isNavigating: Boolean = false,
    val showPreStartConfirmDialog: Boolean = false,
    val gpsState: MatchedGpsState? = null,
    val hasGpsSignal: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val isOnline: Boolean = true,
    val map3DEnabled: Boolean = true,
    val mapAvailable: Boolean = true,
    val currentManeuver: RouteManeuver? = null,
    val distanceToManeuverMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val restState: DrivingRestState = DrivingRestState(),
    val isRerouting: Boolean = false,
    val statusBanner: String? = null,
    val isSimulatingGps: Boolean = false,
)

class CyberMapsViewModel(
    private val appContext: Context,
    private val repository: CyberMapsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CyberMapsUiState())
    val uiState: StateFlow<CyberMapsUiState> = _uiState.asStateFlow()

    private val ttsManager = GermanTtsManager(appContext)
    private val locationFilter = LocationFilterAndMatcher()
    private val restTracker = DrivingRestTracker()
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    private var searchJob: Job? = null
    private var simJob: Job? = null
    private var locationCallback: LocationCallback? = null
    private var lastAnnouncedManeuverIndex: Int = -1
    private var lastRestAlertLevel: RestAlertLevel = RestAlertLevel.NONE
    private var lastKnownRawPoint: GeoPoint? = null

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfilesIfEmpty()
        }
        viewModelScope.launch {
            repository.profiles.collect { list ->
                val active = list.firstOrNull { it.isActive } ?: list.firstOrNull()
                _uiState.update { it.copy(profiles = list, activeProfile = active) }
            }
        }
        viewModelScope.launch {
            repository.favorites.collect { favs ->
                _uiState.update { it.copy(favorites = favs) }
            }
        }
        viewModelScope.launch {
            repository.serverConfig.collect { cfg ->
                ttsManager.isEnabled = cfg.ttsEnabled
                _uiState.update { it.copy(serverConfig = cfg) }
            }
        }
        viewModelScope.launch {
            repository.cachedActiveRoute.collect { cached ->
                if (cached != null && _uiState.value.primaryRoute == null) {
                    _uiState.update {
                        it.copy(
                            primaryRoute = cached,
                            currentManeuver = cached.maneuvers.firstOrNull(),
                            remainingDurationSeconds = cached.durationSeconds,
                            statusBanner = "Gespeicherte Offline-Route geladen (${cached.profileSnapshot.shortSummary()})",
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            _uiState.collect { state ->
                com.example.CyberMapsContainer.navigationHub.update {
                    it.copy(
                        activeProfile = state.activeProfile,
                        primaryRoute = state.primaryRoute,
                        alternateRoutes = state.alternateRoutes,
                        truckPois = state.truckPois,
                        gpsState = state.gpsState,
                        currentManeuver = state.currentManeuver,
                        distanceToManeuverMeters = state.distanceToManeuverMeters,
                        remainingDurationSeconds = state.remainingDurationSeconds,
                        isNavigating = state.isNavigating,
                        isOnline = state.isOnline,
                        hasGpsSignal = state.hasGpsSignal,
                        isSimulatingGps = state.isSimulatingGps,
                        restState = state.restState,
                        lastError = state.routingError,
                        ttsEnabled = state.serverConfig.ttsEnabled,
                    )
                }
            }
        }
        viewModelScope.launch {
            com.example.CyberMapsContainer.navigationHub.commands.collect { cmd ->
                when (cmd) {
                    com.example.navigation.CarCommand.StopNavigation -> stopNavigation()
                    com.example.navigation.CarCommand.StartNavigation -> confirmAndStartNavigation()
                    com.example.navigation.CarCommand.ToggleTts -> toggleTts()
                    com.example.navigation.CarCommand.EnableAutoDriveSimulation -> {
                        val route = _uiState.value.primaryRoute
                        if (route != null) {
                            confirmAndStartNavigation()
                            startGpsSimulation(route)
                        }
                    }
                    is com.example.navigation.CarCommand.ActivateProfile -> activateVehicleProfile(cmd.profileId)
                    is com.example.navigation.CarCommand.NavigateToPoint -> {
                        selectDestination(
                            SearchResult(
                                id = "car_${System.currentTimeMillis()}",
                                title = cmd.label,
                                subtitle = "Android Auto Ziel",
                                location = cmd.location,
                            )
                        )
                        calculateRoute()
                    }
                }
            }
        }
        refreshNetworkStatus()
    }

    fun refreshNetworkStatus() {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val online = cm?.activeNetwork?.let { net ->
            cm.getNetworkCapabilities(net)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } ?: false
        _uiState.update { it.copy(isOnline = online) }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startRealGpsUpdates()
        }
    }

    fun onMapAvailabilityChanged(available: Boolean) {
        _uiState.update { it.copy(mapAvailable = available) }
    }

    fun toggle3D() {
        _uiState.update { it.copy(map3DEnabled = !it.map3DEnabled) }
    }

    fun toggleNightMode() {
        viewModelScope.launch {
            repository.setNightMode(!_uiState.value.serverConfig.nightMode)
        }
    }

    fun toggleTts() {
        viewModelScope.launch {
            val next = !_uiState.value.serverConfig.ttsEnabled
            ttsManager.isEnabled = next
            repository.setTtsEnabled(next)
        }
    }

    fun updateAvoidOptions(options: RouteAvoidOptions) {
        _uiState.update { it.copy(avoidOptions = options) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun clearRoutingError() {
        _uiState.update { it.copy(routingError = null) }
    }

    // ---- Fahrzeugprofile ----

    fun saveVehicleProfile(profile: VehicleProfile, setActive: Boolean = true) {
        viewModelScope.launch {
            repository.saveProfile(profile, setActive = setActive)
            _uiState.update { it.copy(statusBanner = "Fahrzeugprofil „${profile.name}“ gespeichert.") }
        }
    }

    fun activateVehicleProfile(id: String) {
        if (_uiState.value.isNavigating) {
            _uiState.update {
                it.copy(statusBanner = "Profilwechsel während aktiver Navigation gesperrt. Erst Navigation beenden.")
            }
            return
        }
        viewModelScope.launch {
            repository.activateProfile(id)
            _uiState.update { it.copy(routingError = null) }
        }
    }

    fun deleteVehicleProfile(profile: VehicleProfile) {
        viewModelScope.launch {
            repository.deleteProfile(profile)
        }
    }

    // ---- Suche (während der Fahrt gesperrt!) ----

    fun onSearchQueryChanged(query: String) {
        if (_uiState.value.isNavigating) {
            _uiState.update { it.copy(searchError = "Keine Texteingabe während der Fahrt.") }
            return
        }
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // Debounce
            refreshNetworkStatus()
            if (!_uiState.value.isOnline) {
                _uiState.update {
                    it.copy(isSearching = false, searchError = "Kein Netzwerk – Suche offline nicht verfügbar.")
                }
                return@launch
            }
            _uiState.update { it.copy(isSearching = true) }
            val res = repository.searchPlaces(query, lastKnownRawPoint)
            res.fold(
                onSuccess = { items ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchResults = items,
                            searchError = if (items.isEmpty()) "Keine Treffer im Suchbereich gefunden." else null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchError = "Suche fehlgeschlagen: ${err.localizedMessage ?: "Server nicht erreichbar"}",
                        )
                    }
                },
            )
        }
    }

    fun selectDestination(result: SearchResult) {
        _uiState.update {
            it.copy(
                selectedDestination = result,
                searchQuery = result.title,
                searchResults = emptyList(),
                routingError = null,
            )
        }
    }

    fun addWaypoint(result: SearchResult) {
        if (_uiState.value.isNavigating) return
        val wp = RouteWaypointItem(
            id = "${result.id}_${System.currentTimeMillis()}",
            label = result.title,
            location = result.location,
        )
        _uiState.update { it.copy(waypoints = it.waypoints + wp, searchResults = emptyList()) }
    }

    fun removeWaypoint(id: String) {
        if (_uiState.value.isNavigating) return
        _uiState.update { it.copy(waypoints = it.waypoints.filterNot { wp -> wp.id == id }) }
    }

    fun saveFavoriteFromResult(result: SearchResult) {
        viewModelScope.launch {
            repository.saveFavorite(
                FavoritePlace(
                    id = result.id,
                    name = result.title,
                    address = result.subtitle,
                    location = result.location,
                )
            )
            _uiState.update { it.copy(statusBanner = "Favorit „${result.title}“ lokal gespeichert.") }
        }
    }

    fun deleteFavorite(id: String) {
        viewModelScope.launch { repository.deleteFavorite(id) }
    }

    fun useFavoriteAsDestination(fav: FavoritePlace) {
        selectDestination(
            SearchResult(
                id = fav.id,
                title = fav.name,
                subtitle = fav.address,
                location = fav.location,
            )
        )
    }

    // ---- Routing ----

    fun calculateRoute(overrideOrigin: GeoPoint? = null) {
        val state = _uiState.value
        val dest = state.selectedDestination ?: return
        val profile = state.activeProfile

        // Sicherheitsregel: Keine Lkw-Route ohne vollständiges, validiertes Profil!
        when (val validation = VehicleProfileValidator.validate(profile)) {
            is ProfileValidationResult.Invalid -> {
                _uiState.update {
                    it.copy(
                        routingError = NavigationError.IncompleteTruckProfile(validation.errors),
                        isCalculatingRoute = false,
                    )
                }
                return
            }
            ProfileValidationResult.Valid -> Unit
        }
        val validProfile = requireNotNull(profile)

        refreshNetworkStatus()
        if (!_uiState.value.isOnline) {
            _uiState.update {
                it.copy(
                    routingError = NavigationError.OfflineNoNetwork(),
                    isCalculatingRoute = false,
                )
            }
            return
        }

        // Startpunkt: echtes GPS oder falls kein Fix vorliegt, klar gemeldeter Fallback?
        // Nein! Ohne GPS fordern wir explizit Startpunkt oder GPS-Signal (keine stillen Fake-Koordinaten).
        val origin = overrideOrigin ?: lastKnownRawPoint
        if (origin == null) {
            _uiState.update {
                it.copy(
                    statusBanner = "Kein GPS-Startpunkt vorhanden. Bitte GPS aktivieren oder im Modus „Startpunkt wählen“ starten.",
                    routingError = NavigationError.NoSuitableRoute(
                        message = "Ohne aktuellen GPS-Standort kann keine Route berechnet werden. Bitte GPS aktivieren oder den Test-Simulationsmodus in den Einstellungen prüfen.",
                        isTruck = false,
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCalculatingRoute = true, routingError = null) }
            val result = repository.computeAndValidateRoute(
                origin = origin,
                waypoints = state.waypoints.map { it.location },
                destination = dest.location,
                originName = "Aktueller Standort",
                destinationName = dest.title,
                profile = validProfile,
                avoid = state.avoidOptions,
            )
            when (result) {
                is RoutingResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            primaryRoute = result.primary,
                            alternateRoutes = result.alternates,
                            currentManeuver = result.primary.maneuvers.firstOrNull(),
                            remainingDurationSeconds = result.primary.durationSeconds,
                            routingError = null,
                            showPreStartConfirmDialog = true,
                        )
                    }
                    loadPoisAlongCurrentRoute()
                }
                is RoutingResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            routingError = result.error,
                        )
                    }
                }
            }
        }
    }

    fun selectAlternateRoute(route: ComputedRoute) {
        val state = _uiState.value
        val previous = state.primaryRoute
        val remainingAlts = state.alternateRoutes.filterNot { it.id == route.id } +
            listOfNotNull(previous?.copy(isAlternate = true))
        _uiState.update {
            it.copy(
                primaryRoute = route.copy(isAlternate = false),
                alternateRoutes = remainingAlts,
                currentManeuver = route.maneuvers.firstOrNull(),
                remainingDurationSeconds = route.durationSeconds,
            )
        }
        viewModelScope.launch {
            repository.cacheActiveRoute(route)
        }
    }

    fun loadPoisAlongCurrentRoute() {
        val route = _uiState.value.primaryRoute ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPois = true) }
            repository.loadTruckPoisAlongRoute(route.points).fold(
                onSuccess = { pois ->
                    _uiState.update { it.copy(truckPois = pois, isLoadingPois = false) }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingPois = false) }
                },
            )
        }
    }

    fun requestStartNavigation() {
        val route = _uiState.value.primaryRoute ?: return
        val validation = VehicleProfileValidator.validate(route.profileSnapshot)
        if (validation is ProfileValidationResult.Invalid) {
            _uiState.update {
                it.copy(routingError = NavigationError.IncompleteTruckProfile(validation.errors))
            }
            return
        }
        _uiState.update { it.copy(showPreStartConfirmDialog = true) }
    }

    fun dismissPreStartDialog() {
        _uiState.update { it.copy(showPreStartConfirmDialog = false) }
    }

    fun confirmAndStartNavigation() {
        val route = _uiState.value.primaryRoute ?: return
        locationFilter.reset()
        restTracker.reset()
        lastAnnouncedManeuverIndex = -1
        lastRestAlertLevel = RestAlertLevel.NONE

        _uiState.update {
            it.copy(
                showPreStartConfirmDialog = false,
                isNavigating = true,
                currentManeuver = route.maneuvers.firstOrNull(),
                remainingDurationSeconds = route.durationSeconds,
                restState = restTracker.currentState(),
            )
        }

        val profileBadge = route.profileSnapshot.shortSummary()
        NavigationForegroundService.startOrUpdate(
            appContext,
            title = "Cyber Maps X · $profileBadge",
            body = route.maneuvers.firstOrNull()?.instruction ?: "Navigation gestartet",
        )

        ttsManager.speak(
            "Navigation gestartet mit Profil ${route.profileSnapshot.name}. " +
                "Bitte Verkehrsschilder stets vorrangig beachten.",
            flush = true,
        )

        val criticalWarning = route.warnings.firstOrNull { it.severityCritical }
        if (criticalWarning != null) {
            ttsManager.speak(criticalWarning.message, flush = false)
        }

        if (_uiState.value.serverConfig.simulationModeEnabled) {
            startGpsSimulation(route)
        }
    }

    fun stopNavigation() {
        simJob?.cancel()
        simJob = null
        NavigationForegroundService.stop(appContext)
        _uiState.update {
            it.copy(
                isNavigating = false,
                isSimulatingGps = false,
                isRerouting = false,
            )
        }
    }

    fun clearActiveRoute() {
        stopNavigation()
        viewModelScope.launch { repository.clearCachedRoute() }
        _uiState.update {
            it.copy(
                primaryRoute = null,
                alternateRoutes = emptyList(),
                truckPois = emptyList(),
                currentManeuver = null,
                routingError = null,
            )
        }
    }

    // ---- Echtes GPS & GPS-Simulation ----

    @SuppressLint("MissingPermission")
    private fun startRealGpsUpdates() {
        if (locationCallback != null) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
            .setMinUpdateIntervalMillis(1000L)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                if (_uiState.value.isSimulatingGps) return
                val loc = result.lastLocation ?: return
                val fix = RawGpsFix(
                    point = GeoPoint(loc.latitude, loc.longitude),
                    accuracyMeters = loc.accuracy,
                    speedMps = loc.speed,
                    bearingDegrees = loc.bearing,
                    timestampMillis = loc.time,
                )
                handleIncomingGpsFix(fix)
            }
        }
        locationCallback = callback
        runCatching {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        }
    }

    fun startGpsSimulation(route: ComputedRoute) {
        simJob?.cancel()
        _uiState.update { it.copy(isSimulatingGps = true, hasGpsSignal = true) }
        val speed = route.profileSnapshot.topSpeedKmh.coerceAtMost(80).toDouble()
        val fixes = GpsSimulationEngine(route.points, speedKmh = speed, stepMeters = 55.0)
            .generateFixes(System.currentTimeMillis())

        simJob = viewModelScope.launch {
            for (fix in fixes) {
                if (!_uiState.value.isNavigating) break
                handleIncomingGpsFix(fix)
                delay(900)
            }
            _uiState.update { it.copy(isSimulatingGps = false) }
        }
    }

    fun handleIncomingGpsFix(raw: RawGpsFix) {
        lastKnownRawPoint = raw.point
        val state = _uiState.value
        val route = state.primaryRoute

        val matched = locationFilter.processFix(raw, route?.points.orEmpty()) ?: return

        val nextRest = if (state.isNavigating) {
            restTracker.onFix(matched.speedKmh, raw.timestampMillis)
        } else {
            state.restState
        }

        if (nextRest.alertLevel != lastRestAlertLevel && nextRest.alertMessage != null) {
            lastRestAlertLevel = nextRest.alertLevel
            ttsManager.speak(nextRest.alertMessage, flush = false)
        }

        var activeManeuver = state.currentManeuver
        var distToNext = state.distanceToManeuverMeters
        var remDuration = state.remainingDurationSeconds

        if (route != null && route.points.size >= 2) {
            val found = route.maneuvers.firstOrNull { m ->
                m.endShapeIndex >= matched.segmentIndex
            } ?: route.maneuvers.lastOrNull()
            activeManeuver = found

            if (found != null) {
                val targetIdx = found.endShapeIndex.coerceIn(0, route.points.lastIndex)
                distToNext = PolylineCodec.distanceMeters(matched.matchedPoint, route.points[targetIdx])
                if (state.isNavigating && found.index != lastAnnouncedManeuverIndex && distToNext < 800.0) {
                    lastAnnouncedManeuverIndex = found.index
                    val distLabel = if (distToNext >= 100.0) {
                        "In ${(distToNext / 50).toInt() * 50} Metern"
                    } else {
                        "Jetzt"
                    }
                    ttsManager.speak("$distLabel: ${found.verbalInstruction}")
                }
            }

            val ratio = if (route.distanceKm > 0.0) {
                (matched.remainingDistanceKm / route.distanceKm).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            remDuration = route.durationSeconds * ratio

            if (state.isNavigating) {
                val distText = formatDistanceMeters(distToNext)
                NavigationForegroundService.startOrUpdate(
                    appContext,
                    title = "$distText · ${route.profileSnapshot.shortSummary()}",
                    body = found?.instruction ?: "Der Route folgen",
                )
            }
        }

        _uiState.update {
            it.copy(
                gpsState = matched,
                hasGpsSignal = true,
                currentManeuver = activeManeuver,
                distanceToManeuverMeters = distToNext,
                remainingDurationSeconds = remDuration,
                restState = nextRest,
            )
        }

        if (state.isNavigating && matched.triggerReroute && route != null && !state.isRerouting) {
            performSafeReroute(matched.matchedPoint, route)
        }
    }

    /**
     * Neuberechnung mit exakt demselben gelockten Fahrzeugprofil!
     * Sicherheitsregel: niemals Pkw-Fallback, niemals Lockerung von Maßen.
     */
    private fun performSafeReroute(currentLocation: GeoPoint, originalRoute: ComputedRoute) {
        val dest = _uiState.value.selectedDestination?.location ?: originalRoute.points.lastOrNull() ?: return
        val lockedProfile = originalRoute.profileSnapshot
        if (!RoutingSafetyGuard.assertSameProfileForReroute(originalRoute, lockedProfile)) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isRerouting = true, statusBanner = "Route wird mit identischem Fahrzeugprofil neu berechnet …") }
            ttsManager.speak("Route wird mit identischem Fahrzeugprofil neu berechnet.", flush = true)
            val result = repository.computeAndValidateRoute(
                origin = currentLocation,
                waypoints = emptyList(),
                destination = dest,
                originName = "Aktueller Standort",
                destinationName = originalRoute.destinationName,
                profile = lockedProfile,
                avoid = originalRoute.avoidOptions,
            )
            when (result) {
                is RoutingResult.Success -> {
                    lastAnnouncedManeuverIndex = -1
                    _uiState.update {
                        it.copy(
                            isRerouting = false,
                            primaryRoute = result.primary,
                            alternateRoutes = result.alternates,
                            currentManeuver = result.primary.maneuvers.firstOrNull(),
                            remainingDurationSeconds = result.primary.durationSeconds,
                            statusBanner = "Neu berechnet (${lockedProfile.shortSummary()})",
                        )
                    }
                }
                is RoutingResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isRerouting = false,
                            routingError = result.error,
                        )
                    }
                    ttsManager.speak("Achtung: Keine zulässige Ersatzroute für dieses Fahrzeugprofil gefunden.")
                }
            }
        }
    }

    fun updateServerConfig(config: ServerConfig) {
        viewModelScope.launch {
            repository.updateServerConfig(config)
            _uiState.update { it.copy(statusBanner = "Server-Konfiguration lokal gespeichert.") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        simJob?.cancel()
        locationCallback?.let { runCatching { fusedClient.removeLocationUpdates(it) } }
        ttsManager.shutdown()
    }

    companion object {
        fun formatDistanceMeters(meters: Double): String {
            return if (meters >= 1000.0) {
                "%.1f km".format(Locale.GERMANY, meters / 1000.0)
            } else {
                val rounded = ((meters / 10.0).toInt() * 10).coerceAtLeast(0)
                "$rounded m"
            }
        }

        fun formatDuration(seconds: Double): String {
            val totalMin = (seconds / 60.0).toInt().coerceAtLeast(0)
            val h = totalMin / 60
            val m = totalMin % 60
            return if (h > 0) "${h} Std. ${m} Min." else "$m Min."
        }
    }
}

class CyberMapsViewModelFactory(
    private val context: Context,
    private val repository: CyberMapsRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return CyberMapsViewModel(context.applicationContext, repository) as T
    }
}
