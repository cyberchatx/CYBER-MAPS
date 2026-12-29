package com.example.car

import android.content.Intent
import android.content.res.Configuration
import androidx.car.app.Screen
import androidx.car.app.Session
import com.example.CyberMapsContainer
import com.example.domain.model.GeoPoint
import com.example.navigation.CarCommand

/**
 * Android Auto Session für Cyber Maps X™.
 * Verarbeitet auch geo:- und Google-Assistant-Navigations-Intents.
 */
class CyberMapsCarSession : Session() {

    private lateinit var surfaceRenderer: CarMapSurfaceRenderer

    override fun onCreateScreen(intent: Intent): Screen {
        surfaceRenderer = CarMapSurfaceRenderer(carContext)
        lifecycle.addObserver(surfaceRenderer)
        handleNavigationIntent(intent)
        return CarNavigationScreen(carContext, surfaceRenderer)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNavigationIntent(intent)
    }

    override fun onCarConfigurationChanged(newConfiguration: Configuration) {
        super.onCarConfigurationChanged(newConfiguration)
        if (::surfaceRenderer.isInitialized) {
            surfaceRenderer.updateSnapshot(CyberMapsContainer.navigationHub.snapshot.value)
        }
    }

    private fun handleNavigationIntent(intent: Intent) {
        val uri = intent.data ?: return
        if (uri.scheme != "geo") return
        val coords = uri.schemeSpecificPart.substringBefore('?').split(',')
        if (coords.size < 2) return
        val lat = coords[0].toDoubleOrNull() ?: return
        val lon = coords[1].toDoubleOrNull() ?: return
        val label = uri.getQueryParameter("q")?.substringAfter('(')?.substringBefore(')')
            ?.ifBlank { null } ?: "Sprachziel"
        CyberMapsContainer.navigationHub.sendCommand(
            CarCommand.NavigateToPoint(label, GeoPoint(lat, lon))
        )
    }
}
