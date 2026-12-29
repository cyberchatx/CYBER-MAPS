package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.RoundaboutLeft
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.RouteManeuver
import com.example.domain.model.VehicleProfile
import com.example.domain.model.VehicleType
import com.example.domain.safety.ProfileValidationResult
import com.example.domain.safety.VehicleProfileValidator
import com.example.ui.CyberMapsViewModel
import java.util.Locale

@Composable
fun ActiveProfileBanner(
    profile: VehicleProfile?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val validation = VehicleProfileValidator.validate(profile)
    val isTruck = profile?.type == VehicleType.TRUCK
    val isValid = validation is ProfileValidationResult.Valid

    val borderColor = when {
        !isValid -> MaterialTheme.colorScheme.error
        isTruck -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val accentColor = borderColor

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_profile_banner")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.5.dp, borderColor.copy(alpha = 0.85f)),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(accentColor.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isTruck) Icons.Filled.LocalShipping else Icons.Filled.DirectionsCar,
                    contentDescription = if (isTruck) "Lkw-Profil" else "Pkw-Profil",
                    tint = accentColor,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isValid) "AKTIVES FAHRZEUGPROFIL" else "PROFIL UNVOLLSTÄNDIG",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
                Text(
                    text = profile?.name ?: "Kein Profil gewählt",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        profile == null -> "Tippen zum Anlegen"
                        !isValid && validation is ProfileValidationResult.Invalid ->
                            "Fehlt: ${validation.errors.take(2).joinToString(", ")}"
                        profile.type == VehicleType.TRUCK ->
                            "H %.2f m · B %.2f m · L %.1f m · %.1f t · %d A%s".format(
                                Locale.GERMANY,
                                profile.heightMeters ?: 0.0,
                                profile.widthMeters ?: 0.0,
                                profile.lengthMeters ?: 0.0,
                                profile.weightTons ?: 0.0,
                                profile.axleCount ?: 0,
                                if (profile.hazmat) " · ADR" else "",
                            )
                        else -> "Pkw · max. ${profile.topSpeedKmh} km/h"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (isValid) Icons.AutoMirrored.Filled.ArrowForward else Icons.Filled.Warning,
                contentDescription = "Profile öffnen",
                tint = accentColor,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
fun TurnInstructionBanner(
    maneuver: RouteManeuver?,
    distanceMeters: Double,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("turn_instruction_banner"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        tonalElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = maneuverIcon(maneuver?.type ?: 0),
                    contentDescription = "Abbiegehinweis",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = CyberMapsViewModel.formatDistanceMeters(distanceMeters),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = maneuver?.instruction ?: "Der markierten Route folgen",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val street = maneuver?.streetNames?.firstOrNull()
                if (!street.isNullOrBlank()) {
                    Text(
                        text = street,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun SafetyNoticeStrip(
    text: String,
    accent: Color,
    icon: ImageVector = Icons.Filled.Warning,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun maneuverIcon(type: Int): ImageVector {
    return when (type) {
        4, 5, 6 -> Icons.Filled.Flag
        9, 10, 11 -> Icons.Filled.TurnRight
        12, 13 -> Icons.Filled.UTurnLeft
        14, 15, 16 -> Icons.Filled.TurnLeft
        26, 27 -> Icons.Filled.RoundaboutLeft
        else -> Icons.Filled.Straight
    }
}
