package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.drawMotorsportVehicle
import com.example.model.GameMode
import com.example.model.LightingMode
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import com.example.ui.viewmodel.GarageSnapshot

@Composable
fun HomeHubScreen(
    snapshot: GarageSnapshot,
    selectedLighting: LightingMode,
    onLightingChange: (LightingMode) -> Unit,
    onOpenGarage: () -> Unit,
    onQuickSwitchVehicle: (String) -> Unit,
    onLaunchMode: (GameMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSpec = VehicleCatalog.specById(snapshot.profile.selectedVehicleId)
    val activeGarage = snapshot.ownedVehicles[activeSpec.id]
    val activeStats = VehicleCatalog.computeEffectiveStats(activeSpec, activeGarage)
    val activePaint = VehicleCatalog.paintById(activeGarage?.paintId ?: activeSpec.defaultPaintId)
    val activeRim = VehicleCatalog.rimById(activeGarage?.rimId ?: "track_forged")
    val activeGlow = VehicleCatalog.underglowById(activeGarage?.underglowId ?: "none")

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Active Machine Spotlight Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE MACHINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = activeSpec.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${activeSpec.category.name} • ${activeStats.topSpeedKmh.toInt()} KM/H PEAK",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(width = 110.dp, height = 64.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawMotorsportVehicle(
                                    spec = activeSpec,
                                    paint = activePaint,
                                    rim = activeRim,
                                    aeroLevel = (activeGarage?.aeroLevel ?: 0L).toInt(),
                                    underglow = activeGlow,
                                    position = Offset(size.width / 2f, size.height / 2f),
                                    headingRad = -0.35f,
                                    scale = 1.35f,
                                    lightingMode = LightingMode.DAY
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenGarage,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_garage_button")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CUSTOMIZE GARAGE", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 2. Atmosphere / Time of Day Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbTwilight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "TRACK ATMOSPHERE & LIGHTING",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LightingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedLighting == mode,
                            onClick = { onLightingChange(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. Game Mode Cards (Car GP, Superbike GP, Alpine Pass, Open World)
        item {
            Text(
                text = "SELECT EVENT OR FREE ROAM",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(GameMode.entries) { mode ->
            val classMismatch = mode.requiredCategory != null && mode.requiredCategory != activeSpec.category
            val fallbackId = if (mode.requiredCategory == VehicleCategory.BIKE) {
                snapshot.ownedVehicles.values.firstOrNull {
                    it.unlocked && VehicleCatalog.specById(it.vehicleId).category == VehicleCategory.BIKE
                }?.vehicleId ?: "kuroi_r1000"
            } else {
                snapshot.ownedVehicles.values.firstOrNull {
                    it.unlocked && VehicleCatalog.specById(it.vehicleId).category == VehicleCategory.CAR
                }?.vehicleId ?: "vortex_gtr"
            }
            val fallbackName = VehicleCatalog.specById(fallbackId).name

            EventModeCard(
                mode = mode,
                classMismatch = classMismatch,
                fallbackVehicleName = fallbackName,
                onSwitchAndPlay = {
                    onQuickSwitchVehicle(fallbackId)
                    onLaunchMode(mode)
                },
                onLaunch = { onLaunchMode(mode) }
            )
        }
    }
}

@Composable
private fun EventModeCard(
    mode: GameMode,
    classMismatch: Boolean,
    fallbackVehicleName: String,
    onSwitchAndPlay: () -> Unit,
    onLaunch: () -> Unit
) {
    val bannerRes = when (mode) {
        GameMode.OPEN_WORLD -> R.drawable.img_map_openworld_1797360785980
        GameMode.CIRCUIT_BIKE -> R.drawable.img_hero_motorsport_1797360785277
        else -> R.drawable.img_map_circuit_1797360786544
    }

    val badgeIcon = when (mode) {
        GameMode.CIRCUIT_CAR -> Icons.Filled.DirectionsCar
        GameMode.CIRCUIT_BIKE -> Icons.Filled.TwoWheeler
        GameMode.OPEN_WORLD -> Icons.Filled.Explore
        GameMode.CANYON_SPRINT -> Icons.Filled.Speed
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .clickable { if (!classMismatch) onLaunch() }
            .testTag("mode_card_${mode.name.lowercase()}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                Image(
                    painter = painterResource(id = bannerRes),
                    contentDescription = mode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x330A0C10), Color(0xEE0A0C10))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = when (mode.requiredCategory) {
                                    VehicleCategory.CAR -> "CARS ONLY"
                                    VehicleCategory.BIKE -> "BIKES ONLY"
                                    null -> if (mode == GameMode.OPEN_WORLD) "OPEN WORLD" else "ANY CLASS"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.9f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (mode == GameMode.OPEN_WORLD) "BONUS CR" else "+${mode.rewardBase} CR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = mode.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = mode.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(modifier = Modifier.padding(12.dp)) {
                if (classMismatch) {
                    OutlinedButton(
                        onClick = onSwitchAndPlay,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("switch_launch_${mode.name.lowercase()}")
                    ) {
                        Text("SWITCH TO $fallbackVehicleName & RACE", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onLaunch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("launch_${mode.name.lowercase()}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (mode == GameMode.OPEN_WORLD) "ENTER OPEN WORLD" else "START RACE",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
