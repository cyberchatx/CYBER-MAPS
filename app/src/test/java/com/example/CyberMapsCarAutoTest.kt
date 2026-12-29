package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import com.example.car.CarMapSurfaceRenderer
import com.example.car.CarNavigationScreen
import com.example.car.CyberMapsCarAppService
import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteManeuver
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CyberMapsCarAutoTest {

    @Test
    fun manifestDeclaresAndroidAutoMetadataPermissionsAndNavigationService() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val appInfo = pm.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
        val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        val meta = appInfo.metaData
        assertNotNull("com.google.android.gms.car.application meta-data fehlt", meta)
        assertTrue(meta.containsKey("com.google.android.gms.car.application"))
        assertTrue(meta.containsKey("androidx.car.app.minCarApiLevel"))

        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue("NAVIGATION_TEMPLATES permission fehlt", perms.contains("androidx.car.app.NAVIGATION_TEMPLATES"))
        assertTrue("ACCESS_SURFACE permission fehlt", perms.contains("androidx.car.app.ACCESS_SURFACE"))
        assertTrue("MAP_TEMPLATES permission fehlt", perms.contains("androidx.car.app.MAP_TEMPLATES"))

        val serviceInfo = pm.getServiceInfo(
            ComponentName(context, CyberMapsCarAppService::class.java),
            0,
        )
        assertTrue("CyberMapsCarAppService muss exported=true sein", serviceInfo.exported)
    }

    @Test
    fun carNavigationScreenBuildsNavigationTemplateWithActiveTruckRoute() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testCarContext = TestCarContext.createCarContext(context)
        val hub = CyberMapsContainer.navigationHub
        val truck = VehicleProfile(
            id = "aa_truck",
            name = "Scania R500",
            type = VehicleType.TRUCK,
            heightMeters = 4.0,
            widthMeters = 2.55,
            lengthMeters = 16.5,
            weightTons = 40.0,
            axleLoadTons = 10.0,
            axleCount = 5,
            isActive = true,
        )
        val route = ComputedRoute(
            id = "aa_route",
            summaryLabel = "Hauptroute",
            distanceKm = 82.0,
            durationSeconds = 3900.0,
            points = listOf(GeoPoint(50.11, 8.68), GeoPoint(50.60, 8.95)),
            maneuvers = listOf(
                RouteManeuver(0, 10, "Rechts abbiegen auf A5", listOf("A5"), 2.0, 120.0, 0, 1, "Rechts abbiegen")
            ),
            warnings = emptyList(),
            profileSnapshot = truck,
            avoidOptions = RouteAvoidOptions(),
            destinationName = "Gießen",
        )
        hub.update {
            it.copy(
                activeProfile = truck,
                primaryRoute = route,
                currentManeuver = route.maneuvers.first(),
                distanceToManeuverMeters = 350.0,
                remainingDurationSeconds = 3900.0,
                isNavigating = true,
            )
        }

        val renderer = CarMapSurfaceRenderer(testCarContext)
        val screen = CarNavigationScreen(testCarContext, renderer)
        val template = screen.onGetTemplate()

        assertTrue("Template muss NavigationTemplate sein", template is NavigationTemplate)
        val navTemplate = template as NavigationTemplate
        assertNotNull("NavigationInfo darf nicht null sein", navTemplate.navigationInfo)
        assertNotNull("DestinationTravelEstimate muss gesetzt sein", navTemplate.destinationTravelEstimate)
        assertNotNull("ActionStrip muss gesetzt sein", navTemplate.actionStrip)
        assertNotNull("MapActionStrip muss gesetzt sein", navTemplate.mapActionStrip)

        // Reset shared hub after test
        hub.update { com.example.navigation.SharedNavSnapshot() }
        assertEquals(false, hub.snapshot.value.isNavigating)
    }
}
