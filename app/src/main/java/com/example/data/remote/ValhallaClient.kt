package com.example.data.remote

import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RoadRestriction
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.RouteManeuver
import com.example.domain.model.RouteWarning
import com.example.domain.model.RoutingResult
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.domain.safety.PolylineCodec
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.RestrictionViolationException
import com.example.domain.safety.RoutingSafetyGuard
import com.example.domain.safety.ValhallaRequestBuilder
import com.example.domain.safety.VehicleProfileValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Echter Valhalla-Routing-Client (DSGVO: ohne Logging von Koordinaten oder Anfrageinhalten).
 * Sicherheitsregel: Kein stiller Rückfall von TRUCK auf AUTO bei Fehlern oder HTTP 400/442.
 */
class ValhallaClient(
    private val httpClient: OkHttpClient = defaultPrivacyClient(),
) {
    suspend fun computeRoute(
        baseUrl: String,
        origin: GeoPoint,
        waypoints: List<GeoPoint>,
        destination: GeoPoint,
        originName: String,
        destinationName: String,
        profile: VehicleProfile,
        avoid: RouteAvoidOptions,
        knownRestrictions: List<RoadRestriction> = emptyList(),
    ): RoutingResult = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://")) {
            return@withContext RoutingResult.Failure(NavigationError.InvalidServerUrl())
        }

        // 1. Pflichtfeld-Validierung vor Netzwerkaufruf
        when (val validation = VehicleProfileValidator.validate(profile)) {
            is ProfileValidationResult.Invalid -> {
                return@withContext RoutingResult.Failure(
                    NavigationError.IncompleteTruckProfile(validation.errors)
                )
            }
            ProfileValidationResult.Valid -> Unit
        }

        val requestJson = ValhallaRequestBuilder.buildRouteRequestJson(
            origin = origin,
            waypoints = waypoints,
            destination = destination,
            profile = profile,
            avoid = avoid,
        ).getOrElse {
            return@withContext RoutingResult.Failure(
                NavigationError.IncompleteTruckProfile(listOf(it.message ?: "Unbekannter Profilfehler"))
            )
        }

        val request = Request.Builder()
            .url("$cleanBase/route")
            .header("Accept", "application/json")
            .header("User-Agent", "CyberMapsX/1.0 (Android; DSGVO-NoTracking)")
            .post(requestJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val responseBody: String
        val statusCode: Int
        try {
            httpClient.newCall(request).execute().use { response ->
                statusCode = response.code
                responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext mapHttpError(statusCode, responseBody, profile.type)
                }
            }
        } catch (ioe: IOException) {
            return@withContext RoutingResult.Failure(NavigationError.OfflineNoNetwork())
        } catch (e: Exception) {
            return@withContext RoutingResult.Failure(
                NavigationError.ServerUnavailable(
                    message = "Verbindung zum Valhalla-Server fehlgeschlagen (${e.localizedMessage ?: "Unbekannter Fehler"})."
                )
            )
        }

        parseValhallaResponse(
            jsonText = responseBody,
            profile = profile,
            avoid = avoid,
            originName = originName,
            destinationName = destinationName,
            knownRestrictions = knownRestrictions,
        )
    }

    internal fun parseValhallaResponse(
        jsonText: String,
        profile: VehicleProfile,
        avoid: RouteAvoidOptions,
        originName: String,
        destinationName: String,
        knownRestrictions: List<RoadRestriction>,
    ): RoutingResult {
        return try {
            val root = JSONObject(jsonText)
            val mainTrip = root.optJSONObject("trip")
                ?: return RoutingResult.Failure(
                    NavigationError.NoSuitableRoute(
                        message = if (profile.type == VehicleType.TRUCK) {
                            "Keine zulässige Lkw-Route gefunden. Sicherheitsregel: Kein Ausweichen auf Pkw-Routing."
                        } else {
                            "Keine passende Pkw-Route gefunden."
                        },
                        isTruck = profile.type == VehicleType.TRUCK,
                    )
                )

            val primary = parseTripObject(
                trip = mainTrip,
                profile = profile,
                avoid = avoid,
                isAlternate = false,
                label = "Hauptroute",
                originName = originName,
                destinationName = destinationName,
                knownRestrictions = knownRestrictions,
            ).getOrElse { err ->
                return when (err) {
                    is RestrictionViolationException -> RoutingResult.Failure(err.error)
                    else -> RoutingResult.Failure(
                        NavigationError.NoSuitableRoute(
                            message = err.message ?: "Route konnte nicht geprüft werden.",
                            isTruck = profile.type == VehicleType.TRUCK,
                        )
                    )
                }
            }

            val alternates = mutableListOf<ComputedRoute>()
            val altArray = root.optJSONArray("alternates")
            if (altArray != null) {
                for (i in 0 until altArray.length()) {
                    val altTrip = altArray.optJSONObject(i)?.optJSONObject("trip") ?: continue
                    val altRoute = parseTripObject(
                        trip = altTrip,
                        profile = profile,
                        avoid = avoid,
                        isAlternate = true,
                        label = "Alternative ${i + 1}",
                        originName = originName,
                        destinationName = destinationName,
                        knownRestrictions = knownRestrictions,
                    ).getOrNull()
                    // Alternativen, die gegen Lkw-Beschränkungen verstoßen, werden verworfen!
                    if (altRoute != null) {
                        alternates += altRoute
                    }
                }
            }

            RoutingResult.Success(primary = primary, alternates = alternates)
        } catch (e: Exception) {
            RoutingResult.Failure(
                NavigationError.ServerUnavailable(
                    message = "Antwort des Routing-Servers konnte nicht verarbeitet werden."
                )
            )
        }
    }

    private fun parseTripObject(
        trip: JSONObject,
        profile: VehicleProfile,
        avoid: RouteAvoidOptions,
        isAlternate: Boolean,
        label: String,
        originName: String,
        destinationName: String,
        knownRestrictions: List<RoadRestriction>,
    ): Result<ComputedRoute> {
        val legs = trip.optJSONArray("legs")
            ?: return Result.failure(IllegalStateException("Keine Routenabschnitte vorhanden"))

        val allPoints = mutableListOf<GeoPoint>()
        val allManeuvers = mutableListOf<RouteManeuver>()
        var totalKm = 0.0
        var totalSec = 0.0
        var maneuverCounter = 0

        for (i in 0 until legs.length()) {
            val leg = legs.getJSONObject(i)
            val summary = leg.optJSONObject("summary")
            totalKm += summary?.optDouble("length", 0.0) ?: 0.0
            totalSec += summary?.optDouble("time", 0.0) ?: 0.0

            val shape = leg.optString("shape", "")
            val legPoints = PolylineCodec.decode(shape, precision = 6)
            val shapeOffset = if (allPoints.isNotEmpty() && legPoints.isNotEmpty()) {
                allPoints.size - 1
            } else {
                allPoints.size
            }
            if (allPoints.isNotEmpty() && legPoints.isNotEmpty()) {
                allPoints.addAll(legPoints.drop(1))
            } else {
                allPoints.addAll(legPoints)
            }

            val maneuversArr = leg.optJSONArray("maneuvers")
            if (maneuversArr != null) {
                for (m in 0 until maneuversArr.length()) {
                    val mo = maneuversArr.getJSONObject(m)
                    val streetNames = mutableListOf<String>()
                    mo.optJSONArray("street_names")?.let { sArr ->
                        for (s in 0 until sArr.length()) {
                            streetNames += sArr.optString(s)
                        }
                    }
                    allManeuvers += RouteManeuver(
                        index = maneuverCounter++,
                        type = mo.optInt("type", 0),
                        instruction = mo.optString("instruction", "Weiterfahren"),
                        streetNames = streetNames,
                        lengthKm = mo.optDouble("length", 0.0),
                        timeSeconds = mo.optDouble("time", 0.0),
                        beginShapeIndex = mo.optInt("begin_shape_index", 0) + shapeOffset,
                        endShapeIndex = mo.optInt("end_shape_index", 0) + shapeOffset,
                        verbalInstruction = mo.optString(
                            "verbal_pre_transition_instruction",
                            mo.optString("instruction", "Weiterfahren"),
                        ),
                    )
                }
            }
        }

        val restrictionWarnings = RoutingSafetyGuard.evaluateRouteRestrictions(
            points = allPoints,
            profile = profile,
            restrictions = knownRestrictions,
        ).getOrElse { return Result.failure(it) }

        val destWarnings = RoutingSafetyGuard.extractDestinationOnlyWarnings(
            allManeuvers.map { it.instruction }
        )
        val mergedWarnings = (destWarnings + restrictionWarnings).distinctBy { "${it.type}_${it.title}" }

        return Result.success(
            ComputedRoute(
                id = UUID.randomUUID().toString(),
                summaryLabel = label,
                distanceKm = totalKm,
                durationSeconds = totalSec,
                points = allPoints,
                maneuvers = allManeuvers,
                warnings = mergedWarnings,
                profileSnapshot = profile,
                avoidOptions = avoid,
                isAlternate = isAlternate,
                originName = originName,
                destinationName = destinationName,
            )
        )
    }

    private fun mapHttpError(
        code: Int,
        body: String,
        vehicleType: VehicleType,
    ): RoutingResult.Failure {
        val errorMsg = runCatching { JSONObject(body).optString("error", "") }.getOrDefault("")
        val errorCode = runCatching { JSONObject(body).optInt("error_code", -1) }.getOrDefault(-1)

        return when {
            code == 429 -> RoutingResult.Failure(
                NavigationError.ServerUnavailable(
                    title = "Rate-Limit erreicht",
                    message = "Zu viele Anfragen in kurzer Zeit. Bitte einen Moment warten oder eigenen Server nutzen.",
                    httpCode = 429,
                )
            )

            code == 400 && (errorCode == 442 || errorMsg.contains("path", ignoreCase = true) || errorMsg.contains("route", ignoreCase = true)) ->
                RoutingResult.Failure(
                    NavigationError.NoSuitableRoute(
                        message = if (vehicleType == VehicleType.TRUCK) {
                            "Keine zulässige Lkw-Route mit diesen Maßen/Gewichten gefunden. Sicherheitsregel: Es erfolgt kein Ausweichen auf Pkw-Routing und keine Lockerung der Vorgaben."
                        } else {
                            "Keine Route zwischen Start und Ziel gefunden."
                        },
                        isTruck = vehicleType == VehicleType.TRUCK,
                    )
                )

            code in 500..599 -> RoutingResult.Failure(
                NavigationError.ServerUnavailable(
                    message = "Valhalla-Server meldet Fehler HTTP $code. Bitte später erneut versuchen.",
                    httpCode = code,
                )
            )

            else -> RoutingResult.Failure(
                NavigationError.ServerUnavailable(
                    message = errorMsg.ifBlank { "Routing fehlgeschlagen (HTTP $code)." },
                    httpCode = code,
                )
            )
        }
    }

    companion object {
        fun defaultPrivacyClient(): OkHttpClient {
            // DSGVO: bewusst KEIN HttpLoggingInterceptor!
            return OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
