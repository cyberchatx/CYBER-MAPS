package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.VehicleProfileValidator
import com.example.ui.components.SafetyNoticeStrip
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleProfilesScreen(
    profiles: List<VehicleProfile>,
    isNavigating: Boolean,
    onBack: () -> Unit,
    onActivate: (String) -> Unit,
    onSave: (VehicleProfile) -> Unit,
    onDelete: (VehicleProfile) -> Unit,
) {
    BackHandler(onBack = onBack)
    var editingProfile by remember { mutableStateOf<VehicleProfile?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Fahrzeugprofile") },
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
            SafetyNoticeStrip(
                text = "Sicherheitsregel: Keine Lkw-Route ohne vollständiges, validiertes Profil (Höhe, Breite, Länge, Gewicht, Achslast, Achszahl, Geschwindigkeit).",
                accent = MaterialTheme.colorScheme.tertiary,
            )

            if (!isNavigating) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            editingProfile = VehicleProfile(
                                id = UUID.randomUUID().toString(),
                                name = "",
                                type = VehicleType.TRUCK,
                                topSpeedKmh = VehicleProfile.DEFAULT_TRUCK_TOP_SPEED_KMH,
                            )
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f).height(52.dp).testTag("add_truck_profile_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Neuer Lkw")
                    }
                    OutlinedButton(
                        onClick = {
                            editingProfile = VehicleProfile(
                                id = UUID.randomUUID().toString(),
                                name = "",
                                type = VehicleType.AUTO,
                                topSpeedKmh = VehicleProfile.DEFAULT_AUTO_TOP_SPEED_KMH,
                            )
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f).height(52.dp).testTag("add_car_profile_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Neuer Pkw")
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(profiles, key = { it.id }) { profile ->
                    val validation = VehicleProfileValidator.validate(profile)
                    val isValid = validation is ProfileValidationResult.Valid
                    val isTruck = profile.type == VehicleType.TRUCK
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vehicle_card_${profile.id}")
                            .clickable(enabled = !isNavigating) { onActivate(profile.id) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (profile.isActive) 2.dp else 1.dp,
                            color = when {
                                !isValid -> MaterialTheme.colorScheme.error
                                profile.isActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isTruck) Icons.Filled.LocalShipping else Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = if (isTruck) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(profile.name, style = MaterialTheme.typography.titleMedium)
                                    if (profile.isActive) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Aktiv",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = profile.shortSummary(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!isValid && validation is ProfileValidationResult.Invalid) {
                                    Text(
                                        text = "Unvollständig: ${validation.errors.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            if (!isNavigating) {
                                TextButtonCompact(text = "Bearbeiten") {
                                    editingProfile = profile
                                    showEditor = true
                                }
                                if (profiles.size > 1) {
                                    IconButton(
                                        onClick = { onDelete(profile) },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Profil löschen",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor && editingProfile != null) {
        ModalBottomSheet(
            onDismissRequest = { showEditor = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            VehicleProfileEditorSheet(
                initial = editingProfile!!,
                onCancel = { showEditor = false },
                onConfirm = { saved ->
                    onSave(saved)
                    showEditor = false
                },
            )
        }
    }
}

@Composable
private fun TextButtonCompact(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = Modifier.height(48.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun VehicleProfileEditorSheet(
    initial: VehicleProfile,
    onCancel: () -> Unit,
    onConfirm: (VehicleProfile) -> Unit,
) {
    var type by remember { mutableStateOf(initial.type) }
    var name by remember { mutableStateOf(initial.name) }
    var height by remember { mutableStateOf(initial.heightMeters?.toString() ?: "") }
    var width by remember { mutableStateOf(initial.widthMeters?.toString() ?: "") }
    var length by remember { mutableStateOf(initial.lengthMeters?.toString() ?: "") }
    var weight by remember { mutableStateOf(initial.weightTons?.toString() ?: "") }
    var axleLoad by remember { mutableStateOf(initial.axleLoadTons?.toString() ?: "") }
    var axleCount by remember { mutableStateOf(initial.axleCount?.toString() ?: "") }
    var hazmat by remember { mutableStateOf(initial.hazmat) }
    var topSpeed by remember { mutableStateOf(initial.topSpeedKmh.toString()) }
    var useTruckRoute by remember { mutableStateOf(initial.useTruckRoute.toString()) }
    var validationErrors by remember { mutableStateOf<List<String>>(emptyList()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (type == VehicleType.TRUCK) "Lkw-Profil bearbeiten" else "Pkw-Profil bearbeiten",
            style = MaterialTheme.typography.headlineMedium,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = type == VehicleType.TRUCK,
                onClick = {
                    type = VehicleType.TRUCK
                    if (topSpeed == "130") topSpeed = "80"
                },
                label = { Text("Lkw (Valhalla truck)") },
                modifier = Modifier.height(48.dp),
            )
            FilterChip(
                selected = type == VehicleType.AUTO,
                onClick = {
                    type = VehicleType.AUTO
                    if (topSpeed == "80") topSpeed = "130"
                },
                label = { Text("Pkw (auto)") },
                modifier = Modifier.height(48.dp),
            )
        }

        if (type == VehicleType.TRUCK) {
            OutlinedButton(
                onClick = {
                    name = if (name.isBlank()) "Sattelzug 40t EU" else name
                    height = "4.0"
                    width = "2.55"
                    length = "16.5"
                    weight = "40.0"
                    axleLoad = "10.0"
                    axleCount = "5"
                    topSpeed = "80"
                    useTruckRoute = "0.85"
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("EU-Standardmaße (40 t / 4,0 m) vorbelegen – bitte prüfen!")
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Fahrzeugname *") },
            modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
            singleLine = true,
        )

        if (type == VehicleType.TRUCK) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(height, { height = it }, "Höhe (m) *", Modifier.weight(1f).testTag("truck_height_input"))
                DecimalField(width, { width = it }, "Breite (m) *", Modifier.weight(1f).testTag("truck_width_input"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(length, { length = it }, "Länge (m) *", Modifier.weight(1f).testTag("truck_length_input"))
                DecimalField(weight, { weight = it }, "Gewicht (t) *", Modifier.weight(1f).testTag("truck_weight_input"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(axleLoad, { axleLoad = it }, "Achslast (t) *", Modifier.weight(1f).testTag("truck_axle_load_input"))
                OutlinedTextField(
                    value = axleCount,
                    onValueChange = { axleCount = it.filter(Char::isDigit) },
                    label = { Text("Achszahl *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("truck_axle_count_input"),
                    singleLine = true,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Gefahrgut (ADR / hazmat)", style = MaterialTheme.typography.titleMedium)
                Switch(checked = hazmat, onCheckedChange = { hazmat = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = topSpeed,
                    onValueChange = { topSpeed = it.filter(Char::isDigit) },
                    label = { Text("Höchstgeschw. (km/h)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                DecimalField(useTruckRoute, { useTruckRoute = it }, "Lkw-Vorzug (0–1)", Modifier.weight(1f))
            }
        } else {
            OutlinedTextField(
                value = topSpeed,
                onValueChange = { topSpeed = it.filter(Char::isDigit) },
                label = { Text("Höchstgeschwindigkeit (km/h)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }

        if (validationErrors.isNotEmpty()) {
            SafetyNoticeStrip(
                text = "Pflichtangaben prüfen: ${validationErrors.joinToString(", ")}",
                accent = MaterialTheme.colorScheme.error,
                icon = Icons.Filled.Warning,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(52.dp),
            ) {
                Text("Abbrechen")
            }
            Button(
                onClick = {
                    val candidate = VehicleProfile(
                        id = initial.id,
                        name = name.trim(),
                        type = type,
                        heightMeters = if (type == VehicleType.TRUCK) height.toFlexibleDouble() else null,
                        widthMeters = if (type == VehicleType.TRUCK) width.toFlexibleDouble() else null,
                        lengthMeters = if (type == VehicleType.TRUCK) length.toFlexibleDouble() else null,
                        weightTons = if (type == VehicleType.TRUCK) weight.toFlexibleDouble() else null,
                        axleLoadTons = if (type == VehicleType.TRUCK) axleLoad.toFlexibleDouble() else null,
                        axleCount = if (type == VehicleType.TRUCK) axleCount.toIntOrNull() else null,
                        hazmat = if (type == VehicleType.TRUCK) hazmat else false,
                        topSpeedKmh = topSpeed.toIntOrNull()
                            ?: if (type == VehicleType.TRUCK) VehicleProfile.DEFAULT_TRUCK_TOP_SPEED_KMH else VehicleProfile.DEFAULT_AUTO_TOP_SPEED_KMH,
                        useTruckRoute = useTruckRoute.toFlexibleDouble() ?: VehicleProfile.DEFAULT_USE_TRUCK_ROUTE,
                        isActive = true,
                    )
                    when (val res = VehicleProfileValidator.validate(candidate)) {
                        is ProfileValidationResult.Valid -> onConfirm(candidate)
                        is ProfileValidationResult.Invalid -> validationErrors = res.errors
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp).testTag("save_vehicle_profile_button"),
            ) {
                Text("Speichern & aktivieren")
            }
        }
    }
}

@Composable
private fun DecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
        singleLine = true,
    )
}

private fun String.toFlexibleDouble(): Double? =
    trim().replace(',', '.').toDoubleOrNull()
