package com.example.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.example.CyberMapsContainer
import com.example.domain.model.FavoritePlace
import com.example.domain.model.TruckPoi
import com.example.navigation.CarCommand
import kotlinx.coroutines.launch

/**
 * Favoriten und OpenStreetMap-Lkw-POIs (Parkplätze, Rastplätze, Tankstellen) für Android Auto.
 */
class CarFavoritesAndPoisScreen(carContext: CarContext) : Screen(carContext) {

    private val repository = CyberMapsContainer.getRepository(carContext)
    private val hub = CyberMapsContainer.navigationHub
    private var favorites: List<FavoritePlace> = emptyList()
    private var pois: List<TruckPoi> = emptyList()

    init {
        lifecycleScope.launch {
            repository.favorites.collect {
                favorites = it
                invalidate()
            }
        }
        lifecycleScope.launch {
            hub.snapshot.collect { snap ->
                pois = snap.truckPois
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder()
            .setTitle("Favoriten & Lkw-POIs")
            .setHeaderAction(Action.BACK)

        val favList = ItemList.Builder()
            .setNoItemsMessage("Noch keine lokalen Favoriten gespeichert.")
        favorites.take(6).forEach { fav ->
            favList.addItem(
                Row.Builder()
                    .setTitle(fav.name)
                    .addText(fav.address.ifBlank { "Gespeicherter Favorit" })
                    .setOnClickListener {
                        hub.sendCommand(CarCommand.NavigateToPoint(fav.name, fav.location))
                        CarToast.makeText(carContext, "Berechne Route: ${fav.name}", CarToast.LENGTH_SHORT).show()
                        screenManager.pop()
                    }
                    .build()
            )
        }
        builder.addSectionedList(SectionedItemList.create(favList.build(), "Lokale Favoriten"))

        val poiList = ItemList.Builder()
            .setNoItemsMessage("Keine Lkw-POIs entlang der Route geladen.")
        pois.take(6).forEach { poi ->
            poiList.addItem(
                Row.Builder()
                    .setTitle(poi.name)
                    .addText(listOfNotNull(poi.type.labelDe, poi.capacityInfo).joinToString(" · "))
                    .setOnClickListener {
                        hub.sendCommand(CarCommand.NavigateToPoint(poi.name, poi.location))
                        CarToast.makeText(carContext, "Route zu ${poi.name}", CarToast.LENGTH_SHORT).show()
                        screenManager.pop()
                    }
                    .build()
            )
        }
        builder.addSectionedList(SectionedItemList.create(poiList.build(), "Lkw-Parkplätze / Rast / Tanken"))

        return builder.build()
    }
}
