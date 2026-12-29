package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.CyberMapsViewModel
import com.example.ui.CyberMapsViewModelFactory
import com.example.ui.screens.MapNavigationScreen
import com.example.ui.screens.SearchAndRouteScreen
import com.example.ui.screens.SettingsAndAttributionsScreen
import com.example.ui.screens.VehicleProfilesScreen
import com.example.ui.theme.CyberMapsXTheme
import kotlinx.coroutines.flow.MutableStateFlow

object CyberRoutes {
    const val ROUTE_MAP = "map_navigation"
    const val ROUTE_VEHICLES = "vehicle_profiles"
    const val ROUTE_SEARCH = "search_and_route"
    const val ROUTE_SETTINGS = "settings_and_attributions"
}

class MainActivity : ComponentActivity() {
    private val pendingGeoUri = MutableStateFlow<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.takeIf { it.scheme == "geo" }?.let { pendingGeoUri.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        intent?.data?.takeIf { it.scheme == "geo" }?.let { pendingGeoUri.value = it }

        val repository = CyberMapsContainer.getRepository(this)
        setContent {
            val viewModel: CyberMapsViewModel = viewModel(
                factory = CyberMapsViewModelFactory(applicationContext, repository)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val geoUri by pendingGeoUri.collectAsStateWithLifecycle()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { perms ->
                val fineGranted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
                val coarseGranted = perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                viewModel.onLocationPermissionResult(fineGranted || coarseGranted)
            }

            LaunchedEffect(geoUri) {
                val uri = geoUri ?: return@LaunchedEffect
                val coords = uri.schemeSpecificPart.substringBefore('?').split(',')
                if (coords.size >= 2) {
                    val lat = coords[0].toDoubleOrNull()
                    val lon = coords[1].toDoubleOrNull()
                    if (lat != null && lon != null) {
                        val label = uri.getQueryParameter("q")
                            ?.substringAfter('(')?.substringBefore(')')
                            ?.ifBlank { null } ?: "Sprachziel"
                        viewModel.selectDestination(
                            com.example.domain.model.SearchResult(
                                id = "geo_${System.currentTimeMillis()}",
                                title = label,
                                subtitle = "Navigationsziel",
                                location = com.example.domain.model.GeoPoint(lat, lon),
                            )
                        )
                    }
                }
                pendingGeoUri.value = null
            }

            LaunchedEffect(Unit) {
                val hasFine = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                val hasCoarse = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED

                if (hasFine || hasCoarse) {
                    viewModel.onLocationPermissionResult(true)
                } else {
                    val requested = buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    permissionLauncher.launch(requested.toTypedArray())
                }
            }

            CyberMapsXTheme(nightMode = uiState.serverConfig.nightMode) {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = CyberRoutes.ROUTE_MAP,
                ) {
                    composable(CyberRoutes.ROUTE_MAP) {
                        MapNavigationScreen(
                            uiState = uiState,
                            onOpenSearch = {
                                if (!uiState.isNavigating) {
                                    navController.navigate(CyberRoutes.ROUTE_SEARCH)
                                }
                            },
                            onOpenVehicles = {
                                navController.navigate(CyberRoutes.ROUTE_VEHICLES)
                            },
                            onOpenSettings = {
                                navController.navigate(CyberRoutes.ROUTE_SETTINGS)
                            },
                            onToggle3D = viewModel::toggle3D,
                            onToggleNightMode = viewModel::toggleNightMode,
                            onToggleTts = viewModel::toggleTts,
                            onMapAvailable = viewModel::onMapAvailabilityChanged,
                            onSelectAlternate = viewModel::selectAlternateRoute,
                            onRequestStartNav = viewModel::requestStartNavigation,
                            onConfirmStartNav = viewModel::confirmAndStartNavigation,
                            onDismissPreStart = viewModel::dismissPreStartDialog,
                            onStopNavigation = viewModel::stopNavigation,
                            onClearRoute = viewModel::clearActiveRoute,
                            onClearError = viewModel::clearRoutingError,
                            onClearBanner = viewModel::clearStatusBanner,
                            onLoadPois = viewModel::loadPoisAlongCurrentRoute,
                        )
                    }
                    composable(CyberRoutes.ROUTE_VEHICLES) {
                        VehicleProfilesScreen(
                            profiles = uiState.profiles,
                            isNavigating = uiState.isNavigating,
                            onBack = { navController.popBackStack() },
                            onActivate = viewModel::activateVehicleProfile,
                            onSave = { viewModel.saveVehicleProfile(it, setActive = true) },
                            onDelete = viewModel::deleteVehicleProfile,
                        )
                    }
                    composable(CyberRoutes.ROUTE_SEARCH) {
                        SearchAndRouteScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onOpenVehicles = { navController.navigate(CyberRoutes.ROUTE_VEHICLES) },
                            onQueryChange = viewModel::onSearchQueryChanged,
                            onSelectDestination = viewModel::selectDestination,
                            onAddWaypoint = viewModel::addWaypoint,
                            onRemoveWaypoint = viewModel::removeWaypoint,
                            onSaveFavorite = viewModel::saveFavoriteFromResult,
                            onUseFavorite = viewModel::useFavoriteAsDestination,
                            onDeleteFavorite = viewModel::deleteFavorite,
                            onUpdateAvoid = viewModel::updateAvoidOptions,
                            onCalculateRoute = { viewModel.calculateRoute() },
                        )
                    }
                    composable(CyberRoutes.ROUTE_SETTINGS) {
                        SettingsAndAttributionsScreen(
                            serverConfig = uiState.serverConfig,
                            onBack = { navController.popBackStack() },
                            onSaveConfig = viewModel::updateServerConfig,
                        )
                    }
                }
            }
        }
    }
}
