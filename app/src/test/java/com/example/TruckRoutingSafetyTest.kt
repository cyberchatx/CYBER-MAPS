package com.example

import com.example.data.remote.ValhallaClient
import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RoadRestriction
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteWarningType
import com.example.domain.model.RoutingResult
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.domain.safety.PolylineCodec
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.RoutingSafetyGuard
import com.example.domain.safety.ValhallaRequestBuilder
import com.example.domain.safety.VehicleProfileValidator
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TruckRoutingSafetyTest {

    private val completeTruck = VehicleProfile(
        id = "truck_40t",
        name = "Sattelzug 40t",
        type = VehicleType.TRUCK,
        heightMeters = 4.0,
        widthMeters = 2.55,
        lengthMeters = 16.5,
        weightTons = 40.0,
        axleLoadTons = 10.0,
        axleCount = 5,
        hazmat = true,
        topSpeedKmh = 80,
        useTruckRoute = 0.9,
        isActive = true,
    )

    @Test
    fun incompleteTruckProfileIsRejected() {
        val incomplete = completeTruck.copy(heightMeters = null, axleLoadTons = null)
        val result = VehicleProfileValidator.validate(incomplete)
        assertTrue(result is ProfileValidationResult.Invalid)
        val errors = (result as ProfileValidationResult.Invalid).errors
        assertTrue(errors.any { it.contains("Höhe") })
        assertTrue(errors.any { it.contains("Achslast") })

        val req = ValhallaRequestBuilder.buildRouteRequestJson(
            origin = GeoPoint(52.52, 13.40),
            waypoints = emptyList(),
            destination = GeoPoint(48.13, 11.58),
            profile = incomplete,
            avoid = RouteAvoidOptions(),
        )
        assertTrue("Unvollständiges Lkw-Profil darf keine Anfrage erzeugen", req.isFailure)
    }

    @Test
    fun valhallaRequestContainsAllMandatoryTruckFields() {
        val json = ValhallaRequestBuilder.buildRouteRequestJson(
            origin = GeoPoint(52.52, 13.40),
            waypoints = listOf(GeoPoint(51.05, 13.73)),
            destination = GeoPoint(48.13, 11.58),
            profile = completeTruck,
            avoid = RouteAvoidOptions(
                avoidTolls = true,
                avoidFerries = true,
                avoidHighways = false,
                avoidUnpaved = true,
                includeAlternates = true,
            ),
        ).getOrThrow()

        val root = JSONObject(json)
        assertEquals("truck", root.getString("costing"))
        assertEquals("de-DE", root.getString("language"))
        assertEquals(2, root.getInt("alternates"))
        assertEquals(3, root.getJSONArray("locations").length())

        val truck = root.getJSONObject("costing_options").getJSONObject("truck")
        assertEquals(4.0, truck.getDouble("height"), 0.001)
        assertEquals(2.55, truck.getDouble("width"), 0.001)
        assertEquals(16.5, truck.getDouble("length"), 0.001)
        assertEquals(40.0, truck.getDouble("weight"), 0.001)
        assertEquals(10.0, truck.getDouble("axle_load"), 0.001)
        assertEquals(5, truck.getInt("axle_count"))
        assertTrue(truck.getBoolean("hazmat"))
        assertEquals(80, truck.getInt("top_speed"))
        assertEquals(0.9, truck.getDouble("use_truck_route"), 0.001)
        assertEquals(0.0, truck.getDouble("use_tolls"), 0.001)
        assertEquals(0.0, truck.getDouble("use_ferry"), 0.001)
    }

    @Test
    fun fourMeterTruckMustNotPass38MeterBridge() {
        val routePoints = listOf(
            GeoPoint(50.1100, 8.6800),
            GeoPoint(50.1150, 8.6800),
            GeoPoint(50.1200, 8.6800),
        )
        val lowBridge = RoadRestriction(
            id = "bridge_38",
            label = "Bahnunterführung Nord (3,80 m)",
            location = GeoPoint(50.1150, 8.6801),
            maxHeightMeters = 3.8,
        )

        val evaluation = RoutingSafetyGuard.evaluateRouteRestrictions(
            points = routePoints,
            profile = completeTruck, // 4,0 m Höhe
            restrictions = listOf(lowBridge),
        )

        assertTrue("4,0-m-Lkw darf 3,8-m-Brücke NICHT passieren!", evaluation.isFailure)
        val msg = evaluation.exceptionOrNull()?.message.orEmpty()
        assertTrue(msg.contains("3,80"))
        assertTrue(msg.contains("4,00"))
    }

    @Test
    fun hazmatAndDestinationOnlyRestrictionsHandledCorrectly() {
        val routePoints = listOf(
            GeoPoint(48.1000, 11.5000),
            GeoPoint(48.1050, 11.5000),
        )
        val adrTunnel = RoadRestriction(
            id = "adr_tunnel",
            label = "Stadttunnel Süd",
            location = GeoPoint(48.1025, 11.5000),
            hazmatForbidden = true,
        )
        val adrResult = RoutingSafetyGuard.evaluateRouteRestrictions(routePoints, completeTruck, listOf(adrTunnel))
        assertTrue("ADR-Lkw darf keinen gesperrten Gefahrgut-Tunnel nutzen", adrResult.isFailure)

        val nonHazmatTruck = completeTruck.copy(hazmat = false)
        val destOnly = RoadRestriction(
            id = "anlieger",
            label = "Gewerbegebiet Ost",
            location = GeoPoint(48.1025, 11.5000),
            destinationOnlyForHgv = true,
        )
        val warningResult = RoutingSafetyGuard.evaluateRouteRestrictions(routePoints, nonHazmatTruck, listOf(destOnly))
        assertTrue(warningResult.isSuccess)
        val warnings = warningResult.getOrThrow()
        assertTrue(warnings.any { it.type == RouteWarningType.DESTINATION_ONLY && it.severityCritical })
    }

    @Test
    fun valhallaHttp442NeverFallsBackToAutoRouting() = runTest {
        var callCount = 0
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                callCount++
                val reqBody = okio.Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
                assertTrue("Es darf ausschließlich costing=truck angefragt werden!", reqBody.contains("\"costing\":\"truck\""))
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(400)
                    .message("Bad Request")
                    .body(
                        """{"error_code":442,"error":"No path could be found for input"}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            })
            .build()

        val client = ValhallaClient(fakeClient)
        val result = client.computeRoute(
            baseUrl = "https://valhalla.example.org",
            origin = GeoPoint(52.52, 13.40),
            waypoints = emptyList(),
            destination = GeoPoint(48.13, 11.58),
            originName = "Berlin",
            destinationName = "München",
            profile = completeTruck,
            avoid = RouteAvoidOptions(),
        )

        assertEquals("Darf keinen zweiten Fallback-Request senden!", 1, callCount)
        assertTrue(result is RoutingResult.Failure)
        val err = (result as RoutingResult.Failure).error
        assertTrue(err is NavigationError.NoSuitableRoute)
        assertTrue((err as NavigationError.NoSuitableRoute).isTruck)
        assertTrue(err.message.contains("kein Ausweichen auf Pkw-Routing"))
    }

    @Test
    fun valhallaResponseWithLowBridgeBlocksRoute() {
        val poly = PolylineCodec.encode(
            listOf(
                GeoPoint(50.1100, 8.6800),
                GeoPoint(50.1150, 8.6800),
                GeoPoint(50.1200, 8.6800),
            )
        )
        val fakeResponse = """
            {
              "trip": {
                "legs": [{
                  "summary": { "length": 1.2, "time": 90 },
                  "shape": "$poly",
                  "maneuvers": [{
                    "type": 1,
                    "instruction": "Geradeaus auf Nordstraße fahren.",
                    "length": 1.2,
                    "time": 90,
                    "begin_shape_index": 0,
                    "end_shape_index": 2
                  }]
                }]
              }
            }
        """.trimIndent()

        val result = ValhallaClient().parseValhallaResponse(
            jsonText = fakeResponse,
            profile = completeTruck,
            avoid = RouteAvoidOptions(),
            originName = "Start",
            destinationName = "Ziel",
            knownRestrictions = listOf(
                RoadRestriction("b1", "Brücke 3,8m", GeoPoint(50.1150, 8.6800), maxHeightMeters = 3.8)
            ),
        )
        assertTrue(result is RoutingResult.Failure)
        assertTrue((result as RoutingResult.Failure).error is NavigationError.RestrictionBlocked)
    }

    @Test
    fun rerouteGuardRejectsSilentProfileRelaxation() {
        val original = ComputedRoute(
            id = "r1",
            summaryLabel = "Hauptroute",
            distanceKm = 120.0,
            durationSeconds = 5400.0,
            points = listOf(GeoPoint(50.0, 8.0), GeoPoint(50.5, 8.5)),
            maneuvers = emptyList(),
            warnings = emptyList(),
            profileSnapshot = completeTruck,
            avoidOptions = RouteAvoidOptions(),
        )

        assertTrue(RoutingSafetyGuard.assertSameProfileForReroute(original, completeTruck))
        assertFalse(
            RoutingSafetyGuard.assertSameProfileForReroute(
                original,
                completeTruck.copy(type = VehicleType.AUTO),
            )
        )
        assertFalse(
            RoutingSafetyGuard.assertSameProfileForReroute(
                original,
                completeTruck.copy(heightMeters = 3.5),
            )
        )
    }
}
