package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ComputedRoute
import com.example.domain.model.TruckPoi
import com.example.domain.model.TruckPoiType
import com.example.domain.model.VehicleType
import com.example.domain.navigation.RestAlertLevel
import com.example.ui.CyberMapsUiState
import com.example.ui.CyberMapsViewModel
import com.example.ui.components.ActiveProfileBanner
import com.example.ui.components.CyberMapView
import com.example.ui.components.SafetyNoticeStrip
import com.example.ui.components.TurnInstructionBanner
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapNavigationScreen(
    uiState: CyberMapsUiState,
    onOpenSearch: () -> Unit,
    onOpenVehicles: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggle3D: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleTts: () -> Unit,
    onMapAvailable: (Boolean) -> Unit,
    onSelectAlternate: (ComputedRoute) -> Unit,
    onRequestStartNav: () -> Unit,
    onConfirmStartNav: () -> Unit,
    onDismissPreStart: () -> Unit,
    onStopNavigation: () -> Unit,
    onClearRoute: () -> Unit,
    onClearError: () -> Unit,
    onClearBanner: () -> Unit,
    onLoadPois: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var recenterTrigger by remember { mutableIntStateOf(0) }
    var showPoisSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // Vollbild-3D-Karte (MapLibre GL JS + OpenFreeMap + Mapterhorn + Offline-Fallback)
        CyberMapView(
            serverConfig = uiState.serverConfig,
            primaryRoute = uiState.primaryRoute,
            alternateRoutes = uiState.alternateRoutes,
            truckPois = uiState.truckPois,
            gpsState = uiState.gpsState,
            isNavigating = uiState.isNavigating,
            map3DEnabled = uiState.map3DEnabled,
            recenterTrigger = recenterTrigger,
            onMapAvailable = onMapAvailable,
            modifier = Modifier.fillMaxSize(),
        )

        // Obere HUD-Steuerung (Statusbar-Safe-Area)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.isNavigating) {
                TurnInstructionBanner(
                    maneuver = uiState.currentManeuver,
                    distanceMeters = uiState.distanceToManeuverMeters,
                )
            } else {
                // Marken- & Status-Zeile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.brand_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = onToggleNightMode,
                            modifier = Modifier.size(48.dp).testTag("toggle_day_night_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            ),
                        ) {
                            Icon(
                                imageVector = if (uiState.serverConfig.nightMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = "Tag-/Nachtmodus wechseln",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.size(48.dp).testTag("open_settings_button"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Einstellungen und Quellenangaben",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Aktives Fahrzeugprofil immer groß sichtbar
                ActiveProfileBanner(
                    profile = uiState.activeProfile,
                    onClick = onOpenVehicles,
                )
            }

            // Simulationsmodus-Warnung (immer deutlich sichtbar!)
            AnimatedVisibility(visible = uiState.isSimulatingGps || uiState.serverConfig.simulationModeEnabled) {
                SafetyNoticeStrip(
                    text = "SICHERHEITS-SIMULATIONSMODUS AKTIV – GPS-Daten werden nur simuliert (Testbetrieb).",
                    accent = MaterialTheme.colorScheme.tertiary,
                )
            }

            // Offline- / Kein-GPS-Warnungen
            AnimatedVisibility(visible = !uiState.isOnline) {
                SafetyNoticeStrip(
                    text = if (uiState.primaryRoute != null) {
                        "Offline-Modus: Aktive Route inkl. Abbiegehinweisen bleibt vollständig verfügbar."
                    } else {
                        "Kein Netzwerk – Suche und neue Routenberechnung nicht verfügbar."
                    },
                    accent = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Filled.WifiOff,
                )
            }

            AnimatedVisibility(visible = !uiState.hasGpsSignal && !uiState.isSimulatingGps && !uiState.serverConfig.simulationModeEnabled) {
                SafetyNoticeStrip(
                    text = "Kein GPS-Signal – Standortbestimmung ausstehend oder Berechtigung erforderlich.",
                    accent = MaterialTheme.colorScheme.error,
                    icon = Icons.Filled.GpsOff,
                )
            }

            // Lenkzeit-Warnung (4,5 h -> 45 Min. Pause)
            AnimatedVisibility(visible = uiState.restState.alertLevel != RestAlertLevel.NONE) {
                uiState.restState.alertMessage?.let { msg ->
                    SafetyNoticeStrip(
                        text = msg,
                        accent = if (uiState.restState.alertLevel == RestAlertLevel.REQUIRED_NOW) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                    )
                }
            }

            // Kritische Routenwarnungen (z.B. Anlieger/Ziel-Beschränkung)
            uiState.primaryRoute?.warnings?.firstOrNull { it.severityCritical }?.let { critical ->
                SafetyNoticeStrip(
                    text = "${critical.title}: ${critical.message}",
                    accent = MaterialTheme.colorScheme.error,
                )
            }

            // Routing-Fehler (z.B. keine zulässige Lkw-Route – kein Pkw-Fallback!)
            uiState.routingError?.let { error ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = error.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = error.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onClearError,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Fehler schließen")
                        }
                    }
                }
            }

            // Status-Banner
            uiState.statusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    modifier = Modifier.clickable(onClick = onClearBanner),
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        // Rechte Werkzeugleiste (3D, TTS, Zentrieren, Lkw-POIs) – alle ≥ 48 dp!
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalIconButton(
                onClick = onToggle3D,
                modifier = Modifier.size(50.dp).testTag("toggle_3d_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (uiState.map3DEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                    },
                    contentColor = if (uiState.map3DEnabled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ),
            ) {
                Icon(Icons.Filled.Terrain, contentDescription = "3D-Gelände und Gebäude umschalten")
            }

            FilledTonalIconButton(
                onClick = onToggleTts,
                modifier = Modifier.size(50.dp).testTag("toggle_tts_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ),
            ) {
                Icon(
                    imageVector = if (uiState.serverConfig.ttsEnabled) {
                        Icons.AutoMirrored.Filled.VolumeUp
                    } else {
                        Icons.AutoMirrored.Filled.VolumeOff
                    },
                    contentDescription = "Sprachansagen umschalten",
                    tint = if (uiState.serverConfig.ttsEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            FilledTonalIconButton(
                onClick = { recenterTrigger++ },
                modifier = Modifier.size(50.dp).testTag("recenter_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.GpsFixed,
                    contentDescription = "Auf Fahrzeug zentrieren",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            if (uiState.primaryRoute != null) {
                FilledTonalIconButton(
                    onClick = {
                        showPoisSheet = true
                        onLoadPois()
                    },
                    modifier = Modifier.size(50.dp).testTag("open_pois_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalParking,
                        contentDescription = "Lkw-Parkplätze, Rastplätze und Tankstellen",
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        // Untere Haupt-Bedienleiste (Navigationsbar-Safe-Area)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Pflicht-Hinweis (kompakt)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            ) {
                Text(
                    text = stringResource(R.string.disclaimer_short) + " · © OpenStreetMap / OpenFreeMap / Mapterhorn",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            if (uiState.isNavigating) {
                // Aktives Cockpit-HUD – KEINE Texteingabe! Große Tasten!
                ActiveDrivingBottomHud(
                    uiState = uiState,
                    onStop = onStopNavigation,
                    onOpenPois = {
                        showPoisSheet = true
                        onLoadPois()
                    },
                )
            } else {
                // Routenvorschau oder Zielsuche-Button
                uiState.primaryRoute?.let { route ->
                    RoutePreviewCard(
                        route = route,
                        alternates = uiState.alternateRoutes,
                        onSelectAlternate = onSelectAlternate,
                        onStart = onRequestStartNav,
                        onClear = onClearRoute,
                    )
                }

                // Große Such-Taste (nur im Stand sichtbar; während Fahrt komplett gesperrt)
                Button(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("open_search_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.primaryRoute == null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (uiState.primaryRoute == null) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    ),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (uiState.primaryRoute == null) {
                            "Ziel & Zwischenstopps suchen"
                        } else {
                            "Ziel ändern / Optionen"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }

    // Großer Bestätigungsdialog VOR JEDEM Start mit aktivem Fahrzeugprofil!
    if (uiState.showPreStartConfirmDialog && uiState.primaryRoute != null) {
        val route = uiState.primaryRoute
        val p = route.profileSnapshot
        AlertDialog(
            onDismissRequest = onDismissPreStart,
            containerColor = MaterialTheme.colorScheme.surface,
            icon = {
                Icon(
                    imageVector = if (p.type == VehicleType.TRUCK) Icons.Filled.LocalShipping else Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = if (p.type == VehicleType.TRUCK) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
            },
            title = {
                Text(
                    text = "Profil vor Start prüfen",
                    style = MaterialTheme.typography.headlineMedium,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.5.dp,
                            if (p.type == VehicleType.TRUCK) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(p.name, style = MaterialTheme.typography.titleLarge)
                            Text(p.shortSummary(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            if (p.type == VehicleType.TRUCK) {
                                Text(
                                    text = "Länge: %.1f m · Breite: %.2f m · Achslast: %.1f t".format(
                                        Locale.GERMANY,
                                        p.lengthMeters ?: 0.0,
                                        p.widthMeters ?: 0.0,
                                        p.axleLoadTons ?: 0.0,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Text(
                        text = "Strecke: %.1f km · ca. %s".format(
                            Locale.GERMANY,
                            route.distanceKm,
                            CyberMapsViewModel.formatDuration(route.durationSeconds),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.disclaimer_short),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmStartNav,
                    modifier = Modifier.height(52.dp).testTag("confirm_start_navigation_button"),
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Jetzt starten")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissPreStart,
                    modifier = Modifier.height(52.dp),
                ) {
                    Text("Abbrechen")
                }
            },
        )
    }

    // POIs entlang der Route (OpenStreetMap Overpass)
    if (showPoisSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPoisSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Lkw-POIs entlang der Route (OSM)",
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (uiState.isLoadingPois) {
                    Text("Lade Parkplätze, Rastplätze und Tankstellen …", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (uiState.truckPois.isEmpty()) {
                    Text(
                        text = "Keine POIs im aktuellen Korridor gefunden (oder offline).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        items(uiState.truckPois, key = { it.id }) { poi ->
                            PoiListItem(poi = poi)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDrivingBottomHud(
    uiState: CyberMapsUiState,
    onStop: () -> Unit,
    onOpenPois: () -> Unit,
) {
    val speedKmh = (uiState.gpsState?.speedKmh ?: 0.0).toInt()
    val maxSpeed = uiState.primaryRoute?.profileSnapshot?.topSpeedKmh ?: 80
    val isSpeeding = speedKmh > maxSpeed + 2

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Geschwindigkeits-Badge
                Surface(
                    shape = CircleShape,
                    color = if (isSpeeding) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        2.5.dp,
                        if (isSpeeding) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.size(72.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "$speedKmh",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (isSpeeding) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "km/h",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Restdauer & Reststrecke
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = CyberMapsViewModel.formatDuration(uiState.remainingDurationSeconds),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text(
                        text = "%.1f km · %s".format(
                            Locale.GERMANY,
                            uiState.gpsState?.remainingDistanceKm ?: uiState.primaryRoute?.distanceKm ?: 0.0,
                            uiState.primaryRoute?.profileSnapshot?.shortSummary() ?: "",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.driving_input_blocked),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Große Stopp-Taste
                Button(
                    onClick = onStop,
                    modifier = Modifier
                        .height(58.dp)
                        .testTag("stop_navigation_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Stopp", style = MaterialTheme.typography.titleMedium)
                }
            }

            // Schnellzugriff POIs (Rast/Parken/Tanken)
            OutlinedButton(
                onClick = onOpenPois,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Filled.LocalParking, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Lkw-Parkplätze / Rastplätze / Tankstellen (${uiState.truckPois.size})")
            }
        }
    }
}

@Composable
private fun RoutePreviewCard(
    route: ComputedRoute,
    alternates: List<ComputedRoute>,
    onSelectAlternate: (ComputedRoute) -> Unit,
    onStart: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = CyberMapsViewModel.formatDuration(route.durationSeconds),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "%.1f km · %s".format(Locale.GERMANY, route.distanceKm, route.destinationName.ifBlank { "Offline-Route" }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalIconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Route verwerfen")
                }
            }

            if (alternates.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(alternates, key = { it.id }) { alt ->
                        OutlinedButton(
                            onClick = { onSelectAlternate(alt) },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = "${alt.summaryLabel}: %.1f km".format(Locale.GERMANY, alt.distanceKm),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("start_navigation_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ),
            ) {
                Icon(Icons.Filled.Navigation, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Navigation starten (${route.profileSnapshot.type.name})",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun PoiListItem(poi: TruckPoi) {
    val icon = when (poi.type) {
        TruckPoiType.PARKING -> Icons.Filled.LocalParking
        TruckPoiType.REST_AREA -> Icons.Filled.Restaurant
        TruckPoiType.FUEL -> Icons.Filled.LocalGasStation
    }
    val tint = when (poi.type) {
        TruckPoiType.PARKING -> MaterialTheme.colorScheme.primary
        TruckPoiType.REST_AREA -> MaterialTheme.colorScheme.secondary
        TruckPoiType.FUEL -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(tint.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = poi.type.labelDe, tint = tint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(poi.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = listOfNotNull(poi.type.labelDe, poi.capacityInfo).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
