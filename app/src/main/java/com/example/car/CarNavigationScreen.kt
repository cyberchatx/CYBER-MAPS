package com.example.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Alert
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.CarText
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.model.Distance
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.CyberMapsContainer
import com.example.R
import com.example.domain.model.RouteManeuver
import com.example.domain.navigation.RestAlertLevel
import com.example.navigation.CarCommand
import com.example.navigation.SharedNavSnapshot
import kotlinx.coroutines.launch
import java.util.TimeZone

/**
 * Haupt-Navigationsbildschirm für Android Auto (NavigationTemplate).
 * - Synchronisiert Turn-by-Turn-Anweisungen, Reststrecke/ETA und Trip mit dem Head-Unit-Cluster.
 * - Zeigt Warnungen (4,5-h-Lenkzeitpause, Lkw-Anlieger/Ziel-Beschränkung) als In-Context-Alert.
 * - Implementiert onAutoDriveEnabled() für die automatische Google-Play-Prüfsimulation.
 */
class CarNavigationScreen(
    carContext: CarContext,
    private val surfaceRenderer: CarMapSurfaceRenderer,
) : Screen(carContext), DefaultLifecycleObserver {

    private val hub = CyberMapsContainer.navigationHub
    private val navigationManager = carContext.getCarService(NavigationManager::class.java)
    private var snapshot: SharedNavSnapshot = hub.snapshot.value
    private var wasNavigating: Boolean = false
    private var lastAlertId: Int = 0
    private var lastRestAlert: RestAlertLevel = RestAlertLevel.NONE

    init {
        lifecycle.addObserver(this)
        lifecycleScope.launch {
            hub.snapshot.collect { next ->
                snapshot = next
                surfaceRenderer.updateSnapshot(next)
                syncNavigationManager(next)
                maybeShowSafetyAlert(next)
                invalidate()
            }
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        navigationManager.setNavigationManagerCallback(
            object : NavigationManagerCallback {
                override fun onStopNavigation() {
                    hub.sendCommand(CarCommand.StopNavigation)
                }

                override fun onAutoDriveEnabled() {
                    hub.update { it.copy(autoDriveRequested = true) }
                    hub.sendCommand(CarCommand.EnableAutoDriveSimulation)
                }
            }
        )
    }

    override fun onDestroy(owner: LifecycleOwner) {
        runCatching { navigationManager.clearNavigationManagerCallback() }
    }

    override fun onGetTemplate(): Template {
        val builder = NavigationTemplate.Builder()
            .setBackgroundColor(CarColor.PRIMARY)
            .setActionStrip(buildActionStrip())
            .setMapActionStrip(buildMapActionStrip())

        val route = snapshot.primaryRoute
        if (snapshot.isNavigating && route != null) {
            val maneuver = snapshot.currentManeuver
            val distMeters = snapshot.distanceToManeuverMeters.coerceAtLeast(0.0)
            val step = buildCarStep(maneuver)
            val distance = toCarDistance(distMeters)

            val routingInfo = RoutingInfo.Builder()
                .setCurrentStep(step, distance)
                .build()

            val remKm = snapshot.gpsState?.remainingDistanceKm ?: route.distanceKm
            val remSec = snapshot.remainingDurationSeconds.toLong().coerceAtLeast(0L)
            val arrivalMillis = System.currentTimeMillis() + remSec * 1000L
            val estimate = TravelEstimate.Builder(
                toCarDistance(remKm * 1000.0),
                DateTimeWithZone.create(arrivalMillis, TimeZone.getDefault()),
            )
                .setRemainingTimeSeconds(remSec)
                .setRemainingDistanceColor(CarColor.GREEN)
                .build()

            builder
                .setNavigationInfo(routingInfo)
                .setDestinationTravelEstimate(estimate)
        } else {
            val profileLabel = snapshot.activeProfile?.shortSummary() ?: "Kein Profil gewählt"
            val message = if (snapshot.lastError != null) {
                "${snapshot.lastError?.title}: ${snapshot.lastError?.message}"
            } else {
                "Cyber Maps X™ · $profileLabel"
            }
            builder.setNavigationInfo(
                androidx.car.app.navigation.model.MessageInfo.Builder(message)
                    .setText("Kartendaten können lückenhaft sein – Verkehrsschilder haben Vorrang.")
                    .setImage(
                        CarIcon.Builder(
                            IconCompat.createWithResource(carContext, R.drawable.ic_launcher_foreground)
                        ).build()
                    )
                    .build()
            )
        }

        return builder.build()
    }

    private fun buildActionStrip(): ActionStrip {
        val strip = ActionStrip.Builder()
        if (snapshot.isNavigating) {
            strip.addAction(
                Action.Builder()
                    .setTitle("Stopp")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener {
                        hub.sendCommand(CarCommand.StopNavigation)
                    }
                    .build()
            )
        } else {
            strip.addAction(
                Action.Builder()
                    .setTitle("Suche")
                    .setOnClickListener {
                        screenManager.push(CarSearchScreen(carContext))
                    }
                    .build()
            )
            strip.addAction(
                Action.Builder()
                    .setTitle("Profil")
                    .setOnClickListener {
                        screenManager.push(CarVehicleProfilesScreen(carContext))
                    }
                    .build()
            )
        }

        val poiIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_car_parking)
        ).build()
        val soundRes = if (snapshot.ttsEnabled) R.drawable.ic_car_sound_on else R.drawable.ic_car_sound_off
        val soundIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, soundRes)
        ).build()

        strip.addAction(
            Action.Builder()
                .setIcon(poiIcon)
                .setOnClickListener {
                    screenManager.push(CarFavoritesAndPoisScreen(carContext))
                }
                .build()
        )
        strip.addAction(
            Action.Builder()
                .setIcon(soundIcon)
                .setOnClickListener {
                    hub.sendCommand(CarCommand.ToggleTts)
                }
                .build()
        )
        return strip.build()
    }

    private fun buildMapActionStrip(): ActionStrip {
        // Android Auto Vorschrift: MapActionStrip erlaubt ausschließlich Icon-Actions (0 benutzerdefinierte Titel)
        val zoomInIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_car_zoom_in)
        ).build()
        val zoomOutIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_car_zoom_out)
        ).build()
        val recenterIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_car_recenter)
        ).build()

        return ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setIcon(zoomInIcon)
                    .setOnClickListener { surfaceRenderer.zoomIn() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(zoomOutIcon)
                    .setOnClickListener { surfaceRenderer.zoomOut() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(recenterIcon)
                    .setOnClickListener { surfaceRenderer.recenter() }
                    .build()
            )
            .build()
    }

    private fun syncNavigationManager(state: SharedNavSnapshot) {
        runCatching {
            if (state.isNavigating && !wasNavigating) {
                wasNavigating = true
                navigationManager.navigationStarted()
            } else if (!state.isNavigating && wasNavigating) {
                wasNavigating = false
                navigationManager.navigationEnded()
            }

            if (state.isNavigating && state.primaryRoute != null) {
                val route = state.primaryRoute
                val step = buildCarStep(state.currentManeuver)
                val dist = toCarDistance(state.distanceToManeuverMeters)
                val remKm = state.gpsState?.remainingDistanceKm ?: route.distanceKm
                val remSec = state.remainingDurationSeconds.toLong().coerceAtLeast(0L)
                val destEst = TravelEstimate.Builder(
                    toCarDistance(remKm * 1000.0),
                    DateTimeWithZone.create(System.currentTimeMillis() + remSec * 1000L, TimeZone.getDefault()),
                )
                    .setRemainingTimeSeconds(remSec)
                    .build()

                val stepEst = TravelEstimate.Builder(
                    dist,
                    DateTimeWithZone.create(
                        System.currentTimeMillis() + (state.currentManeuver?.timeSeconds?.toLong() ?: 30L) * 1000L,
                        TimeZone.getDefault(),
                    ),
                )
                    .setRemainingTimeSeconds((state.currentManeuver?.timeSeconds?.toLong() ?: 30L).coerceAtLeast(0L))
                    .build()

                val trip = Trip.Builder()
                    .addStep(step, stepEst)
                    .addDestination(
                        androidx.car.app.navigation.model.Destination.Builder()
                            .setName(route.destinationName.ifBlank { "Ziel" })
                            .build(),
                        destEst,
                    )
                    .setCurrentRoad(state.currentManeuver?.streetNames?.firstOrNull().orEmpty())
                    .build()

                navigationManager.updateTrip(trip)
            }
        }
    }

    private fun maybeShowSafetyAlert(state: SharedNavSnapshot) {
        val rest = state.restState
        if (rest.alertLevel != lastRestAlert && rest.alertLevel != RestAlertLevel.NONE) {
            lastRestAlert = rest.alertLevel
            val title = if (rest.alertLevel == RestAlertLevel.REQUIRED_NOW) {
                "4,5 Std. Lenkzeit erreicht"
            } else {
                "Bald Pause einlegen"
            }
            val alert = Alert.Builder(++lastAlertId, CarText.create(title), 10_000L)
                .setSubtitle(CarText.create("45 Min. Pause – ersetzt keinen Tachographen."))
                .addAction(
                    Action.Builder()
                        .setTitle("OK")
                        .setOnClickListener { }
                        .build()
                )
                .build()
            runCatching {
                carContext.getCarService(AppManager::class.java).showAlert(alert)
            }
        }
    }

    private fun buildCarStep(maneuver: RouteManeuver?): Step {
        val carType = mapValhallaManeuverType(maneuver?.type ?: 0)
        val carManeuver = Maneuver.Builder(carType).build()
        return Step.Builder(maneuver?.instruction ?: "Der Route folgen")
            .setManeuver(carManeuver)
            .setRoad(maneuver?.streetNames?.firstOrNull().orEmpty())
            .build()
    }

    private fun mapValhallaManeuverType(valhallaType: Int): Int {
        return when (valhallaType) {
            4, 5, 6 -> Maneuver.TYPE_DESTINATION
            9, 10 -> Maneuver.TYPE_TURN_NORMAL_RIGHT
            11 -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
            12 -> Maneuver.TYPE_U_TURN_LEFT
            13 -> Maneuver.TYPE_U_TURN_RIGHT
            14 -> Maneuver.TYPE_TURN_SLIGHT_LEFT
            15, 16 -> Maneuver.TYPE_TURN_NORMAL_LEFT
            26, 27 -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW
            else -> Maneuver.TYPE_STRAIGHT
        }
    }

    private fun toCarDistance(meters: Double): Distance {
        return if (meters >= 1000.0) {
            Distance.create(meters / 1000.0, Distance.UNIT_KILOMETERS)
        } else {
            Distance.create(meters.coerceAtLeast(0.0), Distance.UNIT_METERS)
        }
    }
}
