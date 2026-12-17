package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.ControlSettings
import com.example.model.GameMode
import com.example.model.RaceRecord
import com.example.model.SteeringMode
import com.example.model.VehicleCatalog
import com.example.ui.viewmodel.GarageSnapshot
import java.util.Locale

@Composable
fun CareerScreen(
    snapshot: GarageSnapshot,
    settings: ControlSettings,
    onSteeringModeChange: (SteeringMode) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onTractionAssistChange: (Boolean) -> Unit,
    onCameraZoomChange: (Float) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = snapshot.profile

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Career Telemetry Summary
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
                    Text(
                        text = "DRIVER TELEMETRY • ${profile.driverName.uppercase()}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile("RACES", profile.totalRaces.toString(), Modifier.weight(1f))
                        StatTile("WINS", profile.totalWins.toString(), Modifier.weight(1f))
                        StatTile(
                            "BEST LAP",
                            if (profile.bestLapMs > 0L) formatRaceMs(profile.bestLapMs) else "--:--.--",
                            Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile("BEST DRIFT", profile.bestDriftScore.toString(), Modifier.weight(1f))
                        StatTile(
                            "FREE ROAM",
                            String.format(Locale.US, "%.1f KM", profile.openWorldDistanceKm),
                            Modifier.weight(1f)
                        )
                        StatTile("CREDITS", "${profile.credits} CR", Modifier.weight(1f))
                    }
                }
            }
        }

        // 2. Smooth Control & Physics Calibration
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
                    Text(
                        text = "CONTROLS & DRIVING ASSIST",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Controls: On-Screen Touch Buttons (Left / Right / Brake / Throttle / NOS)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Steering Sensitivity", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                String.format(Locale.US, "%.1fx", settings.steeringSensitivity),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Slider(
                            value = settings.steeringSensitivity,
                            onValueChange = onSensitivityChange,
                            valueRange = 0.6f..1.5f
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Chase Camera Zoom", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                String.format(Locale.US, "%.2fx", settings.cameraZoom),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Slider(
                            value = settings.cameraZoom,
                            onValueChange = onCameraZoomChange,
                            valueRange = 0.75f..1.35f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Traction & Drift Control", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Smooths oversteer on high-power cars",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.tractionAssist,
                            onCheckedChange = onTractionAssistChange
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tactile Haptics", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Feedback on nitro boost & collisions",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.hapticsEnabled,
                            onCheckedChange = onHapticsChange
                        )
                    }
                }
            }
        }

        // 3. Recent Sessions
        item {
            Text(
                text = "RECENT RACE & FREE ROAM LOGS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (snapshot.records.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                ) {
                    Text(
                        text = "No sessions completed yet. Launch a Grand Prix race or Pacific Coast Open World drive to record telemetry!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(snapshot.records, key = { it.id.ifEmpty { "${it.totalTimeMs}_${it.topSpeedKmh}" } }) { rec ->
                RaceRecordRow(record = rec)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun RaceRecordRow(record: RaceRecord) {
    val mode = GameMode.fromRaw(record.mode)
    val vehicle = VehicleCatalog.specById(record.vehicleId)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(mode.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${vehicle.name} • Top ${record.topSpeedKmh} KM/H • Drift ${record.driftScore}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (record.bestLapMs > 0L) {
                    Text(
                        text = "Best Lap: ${formatRaceMs(record.bestLapMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (record.position > 0L) {
                    Text(
                        text = "P${record.position}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (record.position == 1L) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = "ROAM",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = "+${record.creditsEarned} CR",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

fun formatRaceMs(ms: Long): String {
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val hundredths = (ms % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, hundredths)
}
