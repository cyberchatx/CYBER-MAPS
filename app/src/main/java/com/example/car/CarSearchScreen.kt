package com.example.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.example.CyberMapsContainer
import com.example.domain.model.SearchResult
import com.example.navigation.CarCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Photon-Suche (DACH / Europa) für Android Auto.
 * Das Tastaturlimit während der Fahrt wird automatisch durch den Android-Auto-Host erzwungen.
 */
class CarSearchScreen(carContext: CarContext) : Screen(carContext) {

    private val repository = CyberMapsContainer.getRepository(carContext)
    private val hub = CyberMapsContainer.navigationHub
    private var results: List<SearchResult> = emptyList()
    private var isSearching: Boolean = false
    private var searchJob: Job? = null

    override fun onGetTemplate(): Template {
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("Mindestens 2 Zeichen eingeben (Photon DACH/Europa).")

        results.take(6).forEach { item ->
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(item.title)
                    .addText(item.subtitle.ifBlank { "Ziel übernehmen" })
                    .setOnClickListener {
                        hub.sendCommand(CarCommand.NavigateToPoint(item.title, item.location))
                        CarToast.makeText(carContext, "Berechne Route: ${item.title}", CarToast.LENGTH_SHORT).show()
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {
                    runSearch(searchText)
                }

                override fun onSearchSubmitted(searchText: String) {
                    runSearch(searchText, immediate = true)
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setSearchHint("Zieladresse suchen…")
            .setShowKeyboardByDefault(false)
            .setLoading(isSearching)
            .setItemList(listBuilder.build())
            .build()
    }

    private fun runSearch(query: String, immediate: Boolean = false) {
        searchJob?.cancel()
        if (query.trim().length < 2) {
            results = emptyList()
            isSearching = false
            invalidate()
            return
        }
        searchJob = lifecycleScope.launch {
            if (!immediate) delay(300)
            isSearching = true
            invalidate()
            val bias = hub.snapshot.value.gpsState?.matchedPoint
            repository.searchPlaces(query, bias).fold(
                onSuccess = { results = it },
                onFailure = { results = emptyList() },
            )
            isSearching = false
            invalidate()
        }
    }
}
