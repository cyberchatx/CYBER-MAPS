package com.example.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.example.CyberMapsContainer
import com.example.domain.model.VehicleProfile
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.VehicleProfileValidator
import com.example.navigation.CarCommand
import kotlinx.coroutines.launch

/**
 * Fahrzeugprofil-Auswahl für Android Auto.
 * Sicherheitsregel: Unvollständige Lkw-Profile können nicht aktiviert werden.
 */
class CarVehicleProfilesScreen(carContext: CarContext) : Screen(carContext) {

    private val repository = CyberMapsContainer.getRepository(carContext)
    private val hub = CyberMapsContainer.navigationHub
    private var profiles: List<VehicleProfile> = emptyList()

    init {
        lifecycleScope.launch {
            repository.profiles.collect { list ->
                profiles = list
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Keine Fahrzeugprofile gespeichert – bitte auf dem Smartphone anlegen.")

        profiles.forEach { profile ->
            val validation = VehicleProfileValidator.validate(profile)
            val isValid = validation is ProfileValidationResult.Valid
            val statusPrefix = if (profile.isActive) "✓ Aktiv · " else ""
            val subtitle = when {
                !isValid && validation is ProfileValidationResult.Invalid ->
                    "GESPERRT – Fehlt: ${validation.errors.take(2).joinToString(", ")}"
                else -> statusPrefix + profile.shortSummary()
            }

            listBuilder.addItem(
                Row.Builder()
                    .setTitle(profile.name)
                    .addText(subtitle)
                    .setOnClickListener {
                        if (hub.snapshot.value.isNavigating) {
                            CarToast.makeText(
                                carContext,
                                "Profilwechsel während der Fahrt gesperrt.",
                                CarToast.LENGTH_SHORT,
                            ).show()
                            return@setOnClickListener
                        }
                        if (!isValid) {
                            CarToast.makeText(
                                carContext,
                                "Lkw-Profil unvollständig – bitte auf dem Smartphone ergänzen.",
                                CarToast.LENGTH_LONG,
                            ).show()
                            return@setOnClickListener
                        }
                        lifecycleScope.launch {
                            repository.activateProfile(profile.id)
                            hub.sendCommand(CarCommand.ActivateProfile(profile.id))
                            CarToast.makeText(
                                carContext,
                                "Profil aktiv: ${profile.name}",
                                CarToast.LENGTH_SHORT,
                            ).show()
                            screenManager.pop()
                        }
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("Fahrzeugprofile")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
