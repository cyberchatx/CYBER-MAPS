package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SearchRegionScope
import com.example.domain.model.ServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cyberSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cyber_maps_settings"
)

class SettingsStore(private val context: Context) {

    val serverConfig: Flow<ServerConfig> = context.cyberSettingsDataStore.data.map { prefs ->
        val scopeRaw = prefs[KEY_SEARCH_SCOPE] ?: SearchRegionScope.DACH.name
        val scope = runCatching { SearchRegionScope.valueOf(scopeRaw) }
            .getOrDefault(SearchRegionScope.DACH)

        ServerConfig(
            valhallaBaseUrl = prefs[KEY_VALHALLA_URL] ?: ServerConfig.DEFAULT_VALHALLA_URL,
            photonBaseUrl = prefs[KEY_PHOTON_URL] ?: ServerConfig.DEFAULT_PHOTON_URL,
            mapStyleDarkUrl = prefs[KEY_MAP_DARK_URL] ?: ServerConfig.DEFAULT_MAP_STYLE_DARK_URL,
            mapStyleLightUrl = prefs[KEY_MAP_LIGHT_URL] ?: ServerConfig.DEFAULT_MAP_STYLE_LIGHT_URL,
            mapterhornTileJsonUrl = prefs[KEY_TERRAIN_URL] ?: ServerConfig.DEFAULT_MAPTERHORN_TILEJSON_URL,
            overpassUrl = prefs[KEY_OVERPASS_URL] ?: ServerConfig.DEFAULT_OVERPASS_URL,
            searchScope = scope,
            nightMode = prefs[KEY_NIGHT_MODE] ?: true,
            ttsEnabled = prefs[KEY_TTS_ENABLED] ?: true,
            simulationModeEnabled = prefs[KEY_SIMULATION_MODE] ?: false,
        )
    }

    suspend fun updateConfig(config: ServerConfig) {
        context.cyberSettingsDataStore.edit { prefs ->
            prefs[KEY_VALHALLA_URL] = config.valhallaBaseUrl.trim().trimEnd('/')
            prefs[KEY_PHOTON_URL] = config.photonBaseUrl.trim().trimEnd('/')
            prefs[KEY_MAP_DARK_URL] = config.mapStyleDarkUrl.trim()
            prefs[KEY_MAP_LIGHT_URL] = config.mapStyleLightUrl.trim()
            prefs[KEY_TERRAIN_URL] = config.mapterhornTileJsonUrl.trim()
            prefs[KEY_OVERPASS_URL] = config.overpassUrl.trim()
            prefs[KEY_SEARCH_SCOPE] = config.searchScope.name
            prefs[KEY_NIGHT_MODE] = config.nightMode
            prefs[KEY_TTS_ENABLED] = config.ttsEnabled
            prefs[KEY_SIMULATION_MODE] = config.simulationModeEnabled
        }
    }

    suspend fun setNightMode(enabled: Boolean) {
        context.cyberSettingsDataStore.edit { it[KEY_NIGHT_MODE] = enabled }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.cyberSettingsDataStore.edit { it[KEY_TTS_ENABLED] = enabled }
    }

    suspend fun setSimulationMode(enabled: Boolean) {
        context.cyberSettingsDataStore.edit { it[KEY_SIMULATION_MODE] = enabled }
    }

    companion object {
        private val KEY_VALHALLA_URL = stringPreferencesKey("valhalla_base_url")
        private val KEY_PHOTON_URL = stringPreferencesKey("photon_base_url")
        private val KEY_MAP_DARK_URL = stringPreferencesKey("map_style_dark_url")
        private val KEY_MAP_LIGHT_URL = stringPreferencesKey("map_style_light_url")
        private val KEY_TERRAIN_URL = stringPreferencesKey("mapterhorn_tilejson_url")
        private val KEY_OVERPASS_URL = stringPreferencesKey("overpass_url")
        private val KEY_SEARCH_SCOPE = stringPreferencesKey("search_region_scope")
        private val KEY_NIGHT_MODE = booleanPreferencesKey("night_mode")
        private val KEY_TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        private val KEY_SIMULATION_MODE = booleanPreferencesKey("simulation_mode")
    }
}
