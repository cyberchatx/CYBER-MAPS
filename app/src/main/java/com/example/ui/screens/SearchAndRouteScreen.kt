package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.FavoritePlace
import com.example.domain.model.RouteAvoidOptions
import com.example.domain.model.SearchResult
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.VehicleProfileValidator
import com.example.ui.CyberMapsUiState
import com.example.ui.components.ActiveProfileBanner
import com.example.ui.components.SafetyNoticeStrip

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchAndRouteScreen(
    uiState: CyberMapsUiState,
    onBack: () -> Unit,
    onOpenVehicles: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectDestination: (SearchResult) -> Unit,
    onAddWaypoint: (SearchResult) -> Unit,
    onRemoveWaypoint: (String) -> Unit,
    onSaveFavorite: (SearchResult) -> Unit,
    onUseFavorite: (FavoritePlace) -> Unit,
    onDeleteFavorite: (String) -> Unit,
    onUpdateAvoid: (RouteAvoidOptions) -> Unit,
    onCalculateRoute: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val profileValid = VehicleProfileValidator.validate(uiState.activeProfile) is ProfileValidationResult.Valid

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Ziel, Zwischenstopps & Optionen") },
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
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            // Großes aktives Fahrzeugprofil auch hier vor jeder Berechnung sichtbar
            ActiveProfileBanner(
                profile = uiState.activeProfile,
                onClick = onOpenVehicles,
            )

            if (uiState.isNavigating) {
                SafetyNoticeStrip(
                    text = stringResource(R.string.driving_input_blocked),
                    accent = MaterialTheme.colorScheme.error,
                )
            } else {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onQueryChange,
                    label = { Text("Zieladresse oder Ort suchen (${uiState.serverConfig.searchScope.labelDe})") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Suche leeren")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("destination_search_input"),
                    singleLine = true,
                )

                // Vermeidungen & Alternativen
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val opts = uiState.avoidOptions
                    FilterChip(
                        selected = opts.avoidTolls,
                        onClick = { onUpdateAvoid(opts.copy(avoidTolls = !opts.avoidTolls)) },
                        label = { Text("Maut meiden") },
                        modifier = Modifier.height(48.dp),
                    )
                    FilterChip(
                        selected = opts.avoidFerries,
                        onClick = { onUpdateAvoid(opts.copy(avoidFerries = !opts.avoidFerries)) },
                        label = { Text("Fähre meiden") },
                        modifier = Modifier.height(48.dp),
                    )
                    FilterChip(
                        selected = opts.avoidHighways,
                        onClick = { onUpdateAvoid(opts.copy(avoidHighways = !opts.avoidHighways)) },
                        label = { Text("Autobahn meiden") },
                        modifier = Modifier.height(48.dp),
                    )
                    FilterChip(
                        selected = opts.avoidUnpaved,
                        onClick = { onUpdateAvoid(opts.copy(avoidUnpaved = !opts.avoidUnpaved)) },
                        label = { Text("Unbefestigt meiden") },
                        modifier = Modifier.height(48.dp),
                    )
                    FilterChip(
                        selected = opts.includeAlternates,
                        onClick = { onUpdateAvoid(opts.copy(includeAlternates = !opts.includeAlternates)) },
                        label = { Text("Alternativen") },
                        modifier = Modifier.height(48.dp),
                    )
                }

                // Zwischenstopps
                if (uiState.waypoints.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Zwischenstopps", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        uiState.waypoints.forEachIndexed { idx, wp ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${idx + 1}. ${wp.label}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    IconButton(onClick = { onRemoveWaypoint(wp.id) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = "Zwischenstopp entfernen")
                                    }
                                }
                            }
                        }
                    }
                }

                // Route berechnen Button
                if (uiState.selectedDestination != null) {
                    Button(
                        onClick = {
                            onCalculateRoute()
                            onBack()
                        },
                        enabled = profileValid && !uiState.isCalculatingRoute,
                        modifier = Modifier.fillMaxWidth().height(56.dp).testTag("calculate_route_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        if (uiState.isCalculatingRoute) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Directions, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (profileValid) {
                                    "Route berechnen → ${uiState.selectedDestination.title}"
                                } else {
                                    "Profil unvollständig – Route gesperrt"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (uiState.isSearching) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Suche über Photon …", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                uiState.searchError?.let { err ->
                    SafetyNoticeStrip(text = err, accent = MaterialTheme.colorScheme.error)
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (uiState.searchResults.isNotEmpty()) {
                        items(uiState.searchResults, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth().clickable { onSelectDestination(item) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (item.subtitle.isNotBlank()) {
                                            Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    IconButton(onClick = { onAddWaypoint(item) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.AddLocationAlt, contentDescription = "Als Zwischenstopp hinzufügen")
                                    }
                                    IconButton(onClick = { onSaveFavorite(item) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.BookmarkBorder, contentDescription = "Als Favorit speichern")
                                    }
                                }
                            }
                        }
                    } else if (uiState.favorites.isNotEmpty()) {
                        item {
                            Text(
                                text = "Lokale Favoriten",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        items(uiState.favorites, key = { it.id }) { fav ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth().clickable { onUseFavorite(fav) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fav.name, style = MaterialTheme.typography.titleMedium)
                                        Text(fav.address, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onDeleteFavorite(fav.id) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Favorit löschen", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Text(
                                text = "Tippen Sie mindestens 2 Zeichen für Vorschläge aus Photon (DACH/Europa). Favoriten werden ausschließlich lokal gespeichert.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
