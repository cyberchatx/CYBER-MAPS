package com.example.navigation

import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RouteManeuver
import com.example.domain.model.TruckPoi
import com.example.domain.model.VehicleProfile
import com.example.domain.navigation.DrivingRestState
import com.example.domain.navigation.MatchedGpsState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Gemeinsamer Echtzeit-Zustand zwischen Smartphone-UI und Android-Auto-Head-Unit.
 * Alle Daten bleiben rein lokal im Arbeitsspeicher (DSGVO).
 */
data class SharedNavSnapshot(
    val activeProfile: VehicleProfile? = null,
    val primaryRoute: ComputedRoute? = null,
    val alternateRoutes: List<ComputedRoute> = emptyList(),
    val truckPois: List<TruckPoi> = emptyList(),
    val gpsState: MatchedGpsState? = null,
    val currentManeuver: RouteManeuver? = null,
    val distanceToManeuverMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val isNavigating: Boolean = false,
    val isOnline: Boolean = true,
    val hasGpsSignal: Boolean = false,
    val isSimulatingGps: Boolean = false,
    val autoDriveRequested: Boolean = false,
    val restState: DrivingRestState = DrivingRestState(),
    val lastError: NavigationError? = null,
    val ttsEnabled: Boolean = true,
)

sealed interface CarCommand {
    data object StopNavigation : CarCommand
    data object StartNavigation : CarCommand
    data object ToggleTts : CarCommand
    data object EnableAutoDriveSimulation : CarCommand
    data class ActivateProfile(val profileId: String) : CarCommand
    data class NavigateToPoint(val label: String, val location: GeoPoint) : CarCommand
}

class NavigationStateHub {
    private val _snapshot = MutableStateFlow(SharedNavSnapshot())
    val snapshot: StateFlow<SharedNavSnapshot> = _snapshot.asStateFlow()

    private val _commands = MutableSharedFlow<CarCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<CarCommand> = _commands.asSharedFlow()

    fun update(transform: (SharedNavSnapshot) -> SharedNavSnapshot) {
        _snapshot.update(transform)
    }

    fun sendCommand(command: CarCommand) {
        _commands.tryEmit(command)
    }
}
