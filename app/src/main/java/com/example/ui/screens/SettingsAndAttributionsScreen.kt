package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.SearchRegionScope
import com.example.domain.model.ServerConfig
import com.example.ui.components.SafetyNoticeStrip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsAndAttributionsScreen(
    serverConfig: ServerConfig,
    onBack: () -> Unit,
    onSaveConfig: (ServerConfig) -> Unit,
) {
    BackHandler(onBack = onBack)

    var valhallaUrl by remember(serverConfig) { mutableStateOf(serverConfig.valhallaBaseUrl) }
    var photonUrl by remember(serverConfig) { mutableStateOf(serverConfig.photonBaseUrl) }
    var mapDarkUrl by remember(serverConfig) { mutableStateOf(serverConfig.mapStyleDarkUrl) }
    var mapLightUrl by remember(serverConfig) { mutableStateOf(serverConfig.mapStyleLightUrl) }
    var terrainUrl by remember(serverConfig) { mutableStateOf(serverConfig.mapterhornTileJsonUrl) }
    var overpassUrl by remember(serverConfig) { mutableStateOf(serverConfig.overpassUrl) }
    var scope by remember(serverConfig) { mutableStateOf(serverConfig.searchScope) }
    var nightMode by remember(serverConfig) { mutableStateOf(serverConfig.nightMode) }
    var ttsEnabled by remember(serverConfig) { mutableStateOf(serverConfig.ttsEnabled) }
    var simulationMode by remember(serverConfig) { mutableStateOf(serverConfig.simulationModeEnabled) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen & Quellen") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // DSGVO-Hinweis
            SafetyNoticeStrip(
                text = stringResource(R.string.gdpr_notice),
                accent = MaterialTheme.colorScheme.secondary,
                icon = Icons.Filled.Lock,
            )

            // Anzeige & Audio
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Darstellung & Sprachausgabe", style = MaterialTheme.typography.titleLarge)
                    ToggleRow("Dunkles Cyber-HUD (Nachtmodus)", nightMode) { nightMode = it }
                    ToggleRow("Sprachansagen (Deutsch TTS)", ttsEnabled) { ttsEnabled = it }
                    ToggleRow("GPS-Simulationsmodus (nur Test)", simulationMode) { simulationMode = it }
                }
            }

            // Suchbereich DACH / Europa
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Suchregion (Photon)", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchRegionScope.entries.forEach { region ->
                            FilterChip(
                                selected = scope == region,
                                onClick = { scope = region },
                                label = { Text(region.labelDe) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                }
            }

            // Konfigurierbare Server-URLs (HTTPS)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Server-URLs (nur HTTPS)", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(valhallaUrl, { valhallaUrl = it }, label = { Text("Valhalla Routing URL") }, modifier = Modifier.fillMaxWidth().testTag("valhalla_url_input"), singleLine = true)
                    OutlinedTextField(photonUrl, { photonUrl = it }, label = { Text("Photon Geocoder URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(mapDarkUrl, { mapDarkUrl = it }, label = { Text("OpenFreeMap Dark Style URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(mapLightUrl, { mapLightUrl = it }, label = { Text("OpenFreeMap Tag Style URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(terrainUrl, { terrainUrl = it }, label = { Text("Mapterhorn 3D-Terrain TileJSON") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(overpassUrl, { overpassUrl = it }, label = { Text("Overpass API URL (Lkw-POIs)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                val def = ServerConfig()
                                valhallaUrl = def.valhallaBaseUrl
                                photonUrl = def.photonBaseUrl
                                mapDarkUrl = def.mapStyleDarkUrl
                                mapLightUrl = def.mapStyleLightUrl
                                terrainUrl = def.mapterhornTileJsonUrl
                                overpassUrl = def.overpassUrl
                            },
                            modifier = Modifier.weight(1f).height(50.dp),
                        ) {
                            Text("Standardwerte")
                        }
                        Button(
                            onClick = {
                                onSaveConfig(
                                    ServerConfig(
                                        valhallaBaseUrl = valhallaUrl,
                                        photonBaseUrl = photonUrl,
                                        mapStyleDarkUrl = mapDarkUrl,
                                        mapStyleLightUrl = mapLightUrl,
                                        mapterhornTileJsonUrl = terrainUrl,
                                        overpassUrl = overpassUrl,
                                        searchScope = scope,
                                        nightMode = nightMode,
                                        ttsEnabled = ttsEnabled,
                                        simulationModeEnabled = simulationMode,
                                    )
                                )
                                onBack()
                            },
                            modifier = Modifier.weight(1f).height(50.dp).testTag("save_settings_button"),
                        ) {
                            Text("Speichern")
                        }
                    }
                }
            }

            // Pflicht-Quellenangaben
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("attributions_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pflicht-Quellenangaben", style = MaterialTheme.typography.titleLarge)
                    Text("• Kartendaten: © OpenStreetMap-Mitwirkende (ODbL)", style = MaterialTheme.typography.bodyMedium)
                    Text("• Vektorkarten: OpenFreeMap (openfreemap.org)", style = MaterialTheme.typography.bodyMedium)
                    Text("• 3D-Geländedaten: Mapterhorn (mapterhorn.com)", style = MaterialTheme.typography.bodyMedium)
                    Text("• 3D-Karten-Engine: MapLibre GL JS (BSD-3-Clause)", style = MaterialTheme.typography.bodyMedium)
                    Text("• Pkw-/Lkw-Routing: Valhalla Routing Engine (MIT)", style = MaterialTheme.typography.bodyMedium)
                    Text("• Adresssuche: Photon Geocoder by Komoot (Apache-2.0)", style = MaterialTheme.typography.bodyMedium)
                    Text("• Lkw-POIs: Overpass API / OpenStreetMap", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.disclaimer_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    Text(
                        text = stringResource(R.string.rest_disclaimer),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
