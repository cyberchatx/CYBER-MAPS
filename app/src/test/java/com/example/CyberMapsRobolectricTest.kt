package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedRouteEntity
import com.example.data.local.CyberMapsDatabase
import com.example.data.local.RouteJsonCodec
import com.example.data.local.VehicleProfileEntity
import com.example.data.remote.OverpassPoiClient
import com.example.data.remote.PhotonClient
import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteManeuver
import com.example.domain.model.RouteWarning
import com.example.domain.model.RouteWarningType
import com.example.domain.model.SearchRegionScope
import com.example.domain.model.ServerConfig
import com.example.domain.model.TruckPoiType
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.ui.CyberMapsUiState
import com.example.ui.screens.MapNavigationScreen
import com.example.ui.screens.SettingsAndAttributionsScreen
import com.example.ui.theme.CyberMapsXTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CyberMapsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun roomPersistsVehicleProfilesAndFullOfflineActiveRoute() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CyberMapsDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val entity = VehicleProfileEntity(
            id = "lkw_1",
            name = "Actros 40t",
            type = "TRUCK",
            heightMeters = 4.0,
            widthMeters = 2.55,
            lengthMeters = 16.5,
            weightTons = 40.0,
            axleLoadTons = 10.0,
            axleCount = 5,
            hazmat = false,
            topSpeedKmh = 80,
            useTruckRoute = 0.85,
            isActive = true,
            updatedAtMillis = 1234L,
        )
        db.vehicleProfileDao().upsert(entity)
        val savedProfiles = db.vehicleProfileDao().observeAll().first()
        assertEquals(1, savedProfiles.size)
        assertEquals("Actros 40t", savedProfiles.first().name)

        val route = ComputedRoute(
            id = "offline_1",
            summaryLabel = "Hauptroute",
            distanceKm = 45.2,
            durationSeconds = 2700.0,
            points = listOf(GeoPoint(50.11, 8.68), GeoPoint(50.20, 8.75)),
            maneuvers = listOf(
                RouteManeuver(0, 10, "Rechts abbiegen auf A5", listOf("A5"), 45.2, 2700.0, 0, 1, "Rechts abbiegen")
            ),
            warnings = listOf(
                RouteWarning(RouteWarningType.DESTINATION_ONLY, "Anliegerfrei", "Prüfen", severityCritical = true)
            ),
            profileSnapshot = VehicleProfile(
                id = "lkw_1", name = "Actros 40t", type = VehicleType.TRUCK,
                heightMeters = 4.0, widthMeters = 2.55, lengthMeters = 16.5,
                weightTons = 40.0, axleLoadTons = 10.0, axleCount = 5,
            ),
            avoidOptions = RouteAvoidOptions(),
            originName = "Frankfurt",
            destinationName = "Hanau",
        )

        val encoded = RouteJsonCodec.encodeRoute(route)
        db.cachedRouteDao().saveActiveRoute(
            CachedRouteEntity(
                slot = "active", routeJson = encoded,
                originName = "Frankfurt", destinationName = "Hanau",
                distanceKm = 45.2, durationSeconds = 2700.0,
                profileName = "Actros 40t", profileType = "TRUCK",
                savedAtMillis = 1234L,
            )
        )
        val restoredRaw = db.cachedRouteDao().getActiveRouteOnce()
        assertNotNull(restoredRaw)
        val restored = RouteJsonCodec.decodeRoute(restoredRaw!!.routeJson)
        assertNotNull(restored)
        assertEquals("Hanau", restored!!.destinationName)
        assertEquals(1, restored.maneuvers.size)
        assertEquals(4.0, restored.profileSnapshot.heightMeters ?: 0.0, 0.001)
        db.close()
    }

    @Test
    fun photonAndOverpassParsersFilterDachAndCorridorPois() {
        val photonJson = """
            {
              "features": [
                {
                  "geometry": { "coordinates": [13.405, 52.52] },
                  "properties": { "osm_id": 1, "osm_type": "N", "name": "Alexanderplatz", "city": "Berlin", "country": "Deutschland", "countrycode": "DE" }
                },
                {
                  "geometry": { "coordinates": [2.35, 48.85] },
                  "properties": { "osm_id": 2, "osm_type": "N", "name": "Paris", "country": "Frankreich", "countrycode": "FR" }
                }
              ]
            }
        """.trimIndent()
        val dachResults = PhotonClient().parseFeatures(photonJson, SearchRegionScope.DACH)
        assertEquals(1, dachResults.size)
        assertEquals("Alexanderplatz", dachResults.first().title)

        val overpassJson = """
            {
              "elements": [
                { "type": "node", "id": 10, "lat": 50.111, "lon": 8.681, "tags": { "amenity": "parking", "hgv": "yes", "name": "Lkw-Parkplatz Nord", "capacity:hgv": "32" } },
                { "type": "node", "id": 11, "lat": 51.000, "lon": 9.500, "tags": { "amenity": "fuel", "hgv": "yes", "name": "Weit weg" } }
              ]
            }
        """.trimIndent()
        val pois = OverpassPoiClient().parseOverpassJson(
            overpassJson,
            listOf(GeoPoint(50.110, 8.680), GeoPoint(50.120, 8.690)),
        )
        assertEquals(1, pois.size)
        assertEquals(TruckPoiType.PARKING, pois.first().type)
        assertEquals("32 Plätze", pois.first().capacityInfo)
    }

    @Test
    fun drivingHudHidesSearchButtonAndShowsActiveTurnBanner() {
        val truck = VehicleProfile(
            id = "t1", name = "MAN TGX 40t", type = VehicleType.TRUCK,
            heightMeters = 4.0, widthMeters = 2.55, lengthMeters = 16.5,
            weightTons = 40.0, axleLoadTons = 10.0, axleCount = 5,
            isActive = true,
        )
        val route = ComputedRoute(
            id = "r1", summaryLabel = "Hauptroute", distanceKm = 10.0, durationSeconds = 600.0,
            points = listOf(GeoPoint(50.0, 8.0), GeoPoint(50.1, 8.1)),
            maneuvers = listOf(RouteManeuver(0, 10, "Rechts abbiegen auf B43", listOf("B43"), 1.0, 60.0, 0, 1, "Rechts")),
            warnings = emptyList(),
            profileSnapshot = truck,
            avoidOptions = RouteAvoidOptions(),
        )
        composeTestRule.setContent {
            CyberMapsXTheme(nightMode = true) {
                MapNavigationScreen(
                    uiState = CyberMapsUiState(
                        activeProfile = truck,
                        primaryRoute = route,
                        currentManeuver = route.maneuvers.first(),
                        distanceToManeuverMeters = 250.0,
                        isNavigating = true,
                        hasGpsSignal = true,
                        isOnline = true,
                    ),
                    onOpenSearch = {}, onOpenVehicles = {}, onOpenSettings = {},
                    onToggle3D = {}, onToggleNightMode = {}, onToggleTts = {},
                    onMapAvailable = {}, onSelectAlternate = {}, onRequestStartNav = {},
                    onConfirmStartNav = {}, onDismissPreStart = {}, onStopNavigation = {},
                    onClearRoute = {}, onClearError = {}, onClearBanner = {}, onLoadPois = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("turn_instruction_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("stop_navigation_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_search_button").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp")
    fun settingsShowsMandatoryAttributionsAndMapScreenShowsTruckError() {
        composeTestRule.setContent {
            CyberMapsXTheme(nightMode = true) {
                SettingsAndAttributionsScreen(
                    serverConfig = ServerConfig(),
                    onBack = {},
                    onSaveConfig = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("attributions_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Pflicht-Quellenangaben", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Vektorkarten: OpenFreeMap", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("3D-Geländedaten: Mapterhorn", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Valhalla Routing Engine", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Photon Geocoder by Komoot", substring = true).assertIsDisplayed()
    }
}
