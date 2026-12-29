package com.example.domain.safety

import com.example.domain.model.ComputedRoute
import com.example.domain.model.GeoPoint
import com.example.domain.model.NavigationError
import com.example.domain.model.RoadRestriction
import com.example.domain.model.RouteWarning
import com.example.domain.model.RouteWarningType
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import java.util.Locale

/**
 * Unverhandelbare Sicherheitsprüfung für Lkw-Routen.
 * - Prüft reale Beschränkungen (z.B. darf ein 4,0-m-Lkw keine 3,8-m-Brücke passieren).
 * - Erkennt Anlieger-/Ziel-Durchfahrtsbeschränkungen und erzeugt deutliche Warnungen.
 * - Blockiert niemals stillschweigend oder lockert Maße auf Pkw-Routing.
 */
object RoutingSafetyGuard {

    private const val RESTRICTION_MATCH_RADIUS_METERS = 35.0

    val defaultMapDataNotice = RouteWarning(
        type = RouteWarningType.MAP_DATA_NOTICE,
        title = "Hinweis zu Kartendaten",
        message = "Kartendaten können lückenhaft sein – Verkehrsschilder und Brückenbeschilderung haben stets Vorrang.",
        severityCritical = false,
    )

    fun evaluateRouteRestrictions(
        points: List<GeoPoint>,
        profile: VehicleProfile,
        restrictions: List<RoadRestriction>,
    ): Result<List<RouteWarning>> {
        val warnings = mutableListOf<RouteWarning>()

        if (profile.type == VehicleType.TRUCK && restrictions.isNotEmpty() && points.size >= 2) {
            for (restriction in restrictions) {
                val hitsRoute = isNearRoute(restriction.location, points, RESTRICTION_MATCH_RADIUS_METERS)
                if (!hitsRoute) continue

                restriction.maxHeightMeters?.let { maxH ->
                    val vh = profile.heightMeters ?: return@let
                    if (vh > maxH) {
                        return Result.failure(
                            RestrictionViolationException(
                                NavigationError.RestrictionBlocked(
                                    title = "Höhenbeschränkung verletzt",
                                    message = "Lkw-Höhe %.2f m überschreitet %s (max. %.2f m). Route wird abgelehnt – kein Ausweichen auf Pkw-Routing."
                                        .format(Locale.GERMANY, vh, restriction.label, maxH)
                                )
                            )
                        )
                    }
                }

                restriction.maxWidthMeters?.let { maxW ->
                    val vw = profile.widthMeters ?: return@let
                    if (vw > maxW) {
                        return Result.failure(
                            RestrictionViolationException(
                                NavigationError.RestrictionBlocked(
                                    title = "Breitenbeschränkung verletzt",
                                    message = "Lkw-Breite %.2f m überschreitet %s (max. %.2f m). Route wird abgelehnt."
                                        .format(Locale.GERMANY, vw, restriction.label, maxW)
                                )
                            )
                        )
                    }
                }

                restriction.maxLengthMeters?.let { maxL ->
                    val vl = profile.lengthMeters ?: return@let
                    if (vl > maxL) {
                        return Result.failure(
                            RestrictionViolationException(
                                NavigationError.RestrictionBlocked(
                                    title = "Längenbeschränkung verletzt",
                                    message = "Lkw-Länge %.2f m überschreitet %s (max. %.2f m). Route wird abgelehnt."
                                        .format(Locale.GERMANY, vl, restriction.label, maxL)
                                )
                            )
                        )
                    }
                }

                restriction.maxWeightTons?.let { maxWeight ->
                    val vw = profile.weightTons ?: return@let
                    if (vw > maxWeight) {
                        return Result.failure(
                            RestrictionViolationException(
                                NavigationError.RestrictionBlocked(
                                    title = "Gewichtsbeschränkung verletzt",
                                    message = "Gesamtgewicht %.1f t überschreitet %s (max. %.1f t). Route wird abgelehnt."
                                        .format(Locale.GERMANY, vw, restriction.label, maxWeight)
                                )
                            )
                        )
                    }
                }

                restriction.maxAxleLoadTons?.let { maxAxle ->
                    val va = profile.axleLoadTons ?: return@let
                    if (va > maxAxle) {
                        return Result.failure(
                            RestrictionViolationException(
                                NavigationError.RestrictionBlocked(
                                    title = "Achslastbeschränkung verletzt",
                                    message = "Achslast %.1f t überschreitet %s (max. %.1f t). Route wird abgelehnt."
                                        .format(Locale.GERMANY, va, restriction.label, maxAxle)
                                )
                            )
                        )
                    }
                }

                if (restriction.hazmatForbidden && profile.hazmat) {
                    return Result.failure(
                        RestrictionViolationException(
                            NavigationError.RestrictionBlocked(
                                title = "Gefahrgut-Durchfahrtsverbot",
                                message = "Abschnitt %s ist für Gefahrgut (ADR) gesperrt. Route wird abgelehnt."
                                    .format(restriction.label)
                            )
                        )
                    )
                }

                if (restriction.destinationOnlyForHgv) {
                    warnings += RouteWarning(
                        type = RouteWarningType.DESTINATION_ONLY,
                        title = "Lkw-Fahrverbot (Anlieger / Ziel)",
                        message = "Abschnitt „${restriction.label}“ nur für Anlieger bzw. Lieferziel freigegeben. Beschilderung vor Ort prüfen!",
                        severityCritical = true,
                        location = restriction.location,
                    )
                }
            }
        }

        warnings += defaultMapDataNotice
        return Result.success(warnings)
    }

    /**
     * Prüft, ob eine Neuberechnung exakt dasselbe Fahrzeugprofil verwendet.
     * Verhindert stilles Umschalten von TRUCK auf AUTO oder Lockerung von Maßen.
     */
    fun assertSameProfileForReroute(
        originalRoute: ComputedRoute,
        requestedProfile: VehicleProfile,
    ): Boolean {
        val orig = originalRoute.profileSnapshot
        if (orig.type != requestedProfile.type) return false
        if (orig.type == VehicleType.TRUCK) {
            return orig.heightMeters == requestedProfile.heightMeters &&
                orig.widthMeters == requestedProfile.widthMeters &&
                orig.lengthMeters == requestedProfile.lengthMeters &&
                orig.weightTons == requestedProfile.weightTons &&
                orig.axleLoadTons == requestedProfile.axleLoadTons &&
                orig.axleCount == requestedProfile.axleCount &&
                orig.hazmat == requestedProfile.hazmat
        }
        return true
    }

    /**
     * Erkennt in Valhalla-Manöver-/Hinweistexten Hinweise auf Anlieger-/Ziel-Durchfahrt.
     */
    fun extractDestinationOnlyWarnings(instructions: List<String>): List<RouteWarning> {
        val keywords = listOf("anlieger", "lieferverkehr", "destination", "beschränkt", "restricted")
        val matches = instructions.filter { text ->
            val lower = text.lowercase(Locale.GERMANY)
            keywords.any { lower.contains(it) }
        }
        return if (matches.isEmpty()) {
            emptyList()
        } else {
            listOf(
                RouteWarning(
                    type = RouteWarningType.DESTINATION_ONLY,
                    title = "Lkw-Beschränkung / Anliegerfrei",
                    message = "Teilstück enthält möglicherweise eine Ziel-/Anliegerbeschränkung. Bitte Verkehrsschilder besonders beachten.",
                    severityCritical = true,
                )
            )
        }
    }

    private fun isNearRoute(
        target: GeoPoint,
        routePoints: List<GeoPoint>,
        radiusMeters: Double,
    ): Boolean {
        for (i in 0 until routePoints.lastIndex) {
            val (_, dist) = PolylineCodec.projectPointToSegment(target, routePoints[i], routePoints[i + 1])
            if (dist <= radiusMeters) return true
        }
        return false
    }
}

class RestrictionViolationException(val error: NavigationError.RestrictionBlocked) : RuntimeException(error.message)
