package com.example.domain.navigation

enum class RestAlertLevel {
    NONE,
    UPCOMING_SOON, // ab 4h 00m Lenkzeit
    REQUIRED_NOW,  // ab 4h 30m Lenkzeit -> 45 Min. Pause
}

data class DrivingRestState(
    val continuousDrivingMillis: Long = 0L,
    val stationaryMillis: Long = 0L,
    val alertLevel: RestAlertLevel = RestAlertLevel.NONE,
    val alertMessage: String? = null,
    val disclaimer: String = "Nur Assistenzhinweis – ersetzt keinen gesetzlichen Tachographen.",
)

/**
 * Lenkzeit-Assistent nach EU-VO 561/2006 (Orientierungshilfe):
 * Nach 4,5 Stunden Lenkzeit Hinweis auf 45 Minuten Pause.
 */
class DrivingRestTracker {
    private var drivingMillis: Long = 0L
    private var stationaryMillis: Long = 0L
    private var lastTickMillis: Long? = null

    fun reset() {
        drivingMillis = 0L
        stationaryMillis = 0L
        lastTickMillis = null
    }

    fun onFix(speedKmh: Double, timestampMillis: Long): DrivingRestState {
        val last = lastTickMillis
        if (last != null && timestampMillis > last) {
            val delta = (timestampMillis - last).coerceAtMost(MAX_SINGLE_STEP_MILLIS)
            if (speedKmh >= MOVING_THRESHOLD_KMH) {
                drivingMillis += delta
                stationaryMillis = 0L
            } else {
                stationaryMillis += delta
                // Reset erst nach 45 Minuten ununterbrochener Stand-/Pausenzeit
                if (stationaryMillis >= REQUIRED_BREAK_MILLIS) {
                    drivingMillis = 0L
                }
            }
        }
        lastTickMillis = timestampMillis
        return currentState()
    }

    fun currentState(): DrivingRestState {
        val level = when {
            drivingMillis >= MAX_CONTINUOUS_DRIVING_MILLIS -> RestAlertLevel.REQUIRED_NOW
            drivingMillis >= WARNING_DRIVING_MILLIS -> RestAlertLevel.UPCOMING_SOON
            else -> RestAlertLevel.NONE
        }
        val msg = when (level) {
            RestAlertLevel.NONE -> null
            RestAlertLevel.UPCOMING_SOON ->
                "Lenkzeit-Hinweis: In Kürze 4,5 Std. erreicht – bald 45 Min. Pause planen (ersetzt keinen Tachographen)."
            RestAlertLevel.REQUIRED_NOW ->
                "Pausenhinweis: 4,5 Std. Lenkzeit erreicht – bitte 45 Min. Pause einlegen (nur Hilfe, ersetzt keinen Tachographen)."
        }
        return DrivingRestState(
            continuousDrivingMillis = drivingMillis,
            stationaryMillis = stationaryMillis,
            alertLevel = level,
            alertMessage = msg,
        )
    }

    companion object {
        const val MOVING_THRESHOLD_KMH = 3.0
        const val WARNING_DRIVING_MILLIS = 4L * 60L * 60L * 1000L // 4h 00m
        const val MAX_CONTINUOUS_DRIVING_MILLIS = (4L * 60L + 30L) * 60L * 1000L // 4h 30m
        const val REQUIRED_BREAK_MILLIS = 45L * 60L * 1000L // 45m
        private const val MAX_SINGLE_STEP_MILLIS = 30L * 60L * 1000L
    }
}
