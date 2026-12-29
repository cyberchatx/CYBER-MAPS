package com.example.domain.safety

import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType

sealed interface ProfileValidationResult {
    data object Valid : ProfileValidationResult
    data class Invalid(val errors: List<String>) : ProfileValidationResult
}

/**
 * Prüft sämtliche Pflichtfelder vor jeder Routenberechnung.
 * Für Lkw-Profile ist eine Route ohne vollständige, plausible Maße strikt gesperrt.
 */
object VehicleProfileValidator {

    fun validate(profile: VehicleProfile?): ProfileValidationResult {
        if (profile == null) {
            return ProfileValidationResult.Invalid(listOf("Kein aktives Fahrzeugprofil ausgewählt"))
        }

        val errors = mutableListOf<String>()

        if (profile.name.isBlank()) {
            errors += "Fahrzeugname"
        }

        when (profile.type) {
            VehicleType.AUTO -> {
                if (profile.topSpeedKmh !in 20..250) {
                    errors += "Höchstgeschwindigkeit (20–250 km/h)"
                }
            }

            VehicleType.TRUCK -> {
                val h = profile.heightMeters
                if (h == null || h <= 0.0 || h > 6.0) {
                    errors += "Höhe in m (0,1–6,0)"
                }
                val w = profile.widthMeters
                if (w == null || w <= 0.0 || w > 4.0) {
                    errors += "Breite in m (0,1–4,0)"
                }
                val l = profile.lengthMeters
                if (l == null || l <= 0.0 || l > 35.0) {
                    errors += "Länge in m (0,1–35,0)"
                }
                val weight = profile.weightTons
                if (weight == null || weight <= 0.0 || weight > 100.0) {
                    errors += "Gesamtgewicht in t (0,1–100,0)"
                }
                val axleLoad = profile.axleLoadTons
                if (axleLoad == null || axleLoad <= 0.0 || axleLoad > 25.0) {
                    errors += "Achslast in t (0,1–25,0)"
                } else if (weight != null && axleLoad > weight) {
                    errors += "Achslast darf Gesamtgewicht nicht übersteigen"
                }
                val axleCount = profile.axleCount
                if (axleCount == null || axleCount !in 2..20) {
                    errors += "Achszahl (2–20)"
                }
                if (profile.topSpeedKmh !in 20..120) {
                    errors += "Höchstgeschwindigkeit Lkw (20–120 km/h)"
                }
                if (profile.useTruckRoute !in 0.0..1.0) {
                    errors += "Lkw-Routenpräferenz (0,0–1,0)"
                }
            }
        }

        return if (errors.isEmpty()) {
            ProfileValidationResult.Valid
        } else {
            ProfileValidationResult.Invalid(errors)
        }
    }
}
