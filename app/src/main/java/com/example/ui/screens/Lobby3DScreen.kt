package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlSettings
import com.example.engine3d.Garage3DStageView
import com.example.model.GameMode
import com.example.model.GarageVehicle
import com.example.model.LightingMode
import com.example.model.SteeringMode
import com.example.model.UpgradeType
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import com.example.ui.viewmodel.GarageSnapshot
import kotlin.math.roundToInt

private enum class LobbyOverlayPanel {
    NONE,
    CUSTOMIZE,
    EVENTS,
    CAREER_SETTINGS
}

@Composable
fun Lobby3DScreen(
    snapshot: GarageSnapshot,
    settings: ControlSettings,
    isGuest: Boolean,
    onAccountAction: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onPurchaseVehicle: (String) -> Unit,
    onUpgradeVehicle: (String, UpgradeType, Int) -> Unit,
    onCustomizeVehicle: (String, String, String, Int, String) -> Unit,
    onLightingChange: (LightingMode) -> Unit,
    onSteeringModeChange: (SteeringMode) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onTractionAssistChange: (Boolean) -> Unit,
    onCameraZoomChange: (Float) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onLaunchMode: (GameMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeVehicleId = snapshot.profile.selectedVehicleId
    var inspectedVehicleId by remember(activeVehicleId) { mutableStateOf(activeVehicleId) }
    var selectedMode by remember { mutableStateOf(GameMode.CIRCUIT_CAR) }
    var vehicleFilter by remember { mutableStateOf<VehicleCategory?>(null) }
    var activeOverlay by remember { mutableStateOf(LobbyOverlayPanel.NONE) }
    var incompatiblePrompt by remember { mutableStateOf<GameMode?>(null) }

    val inspectedSpec = VehicleCatalog.specById(inspectedVehicleId)
    val inspectedOwned = snapshot.ownedVehicles[inspectedVehicleId]?.takeIf { it.unlocked }
    val inspectedStats = VehicleCatalog.computeEffectiveStats(inspectedSpec, inspectedOwned)
    val paint = VehicleCatalog.paintById(inspectedOwned?.paintId ?: inspectedSpec.defaultPaintId)
    val rim = VehicleCatalog.rimById(inspectedOwned?.rimId ?: "track_forged")
    val aero = (inspectedOwned?.aeroLevel ?: 0L).toInt().coerceIn(0, 2)
    val glow = VehicleCatalog.underglowById(inspectedOwned?.underglowId ?: "none")

    val filteredVehicles = remember(vehicleFilter) {
        if (vehicleFilter == null) VehicleCatalog.vehicles
        else VehicleCatalog.vehicles.filter { it.category == vehicleFilter }
    }

    BackHandler(enabled = activeOverlay != LobbyOverlayPanel.NONE) {
        activeOverlay = LobbyOverlayPanel.NONE
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D14))
    ) {
        val isLandscape = maxWidth > maxHeight

        // 1. FULL-BLEED 3D GARAGE TURNTABLE SHOWROOM
        Garage3DStageView(
            spec = inspectedSpec,
            paint = paint,
            rim = rim,
            aeroLevel = aero,
            underglow = glow,
            lightingMode = settings.lightingMode,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle studio vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xAA07090F),
                        0.22f to Color.Transparent,
                        0.68f to Color.Transparent,
                        1.0f to Color(0xDD07090F)
                    )
                )
        )

        // 2. FLOATING TOP SHOWROOM BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color(0xB80D111A),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isGuest) "${snapshot.profile.driverName} • GUEST" else snapshot.profile.driverName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onAccountAction,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(if (isGuest) "guest_to_signin_button" else "sign_out_button")
                    ) {
                        Icon(
                            imageVector = if (isGuest) Icons.AutoMirrored.Filled.Login else Icons.AutoMirrored.Filled.Logout,
                            contentDescription = stringResource(if (isGuest) R.string.btn_switch_account else R.string.btn_sign_out),
                            tint = if (isGuest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = Color(0xCC1B160B),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f), MaterialTheme.shapes.small)
                ) {
                    Text(
                        text = "${snapshot.profile.credits} CR",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    color = Color(0xB80D111A),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                ) {
                    IconButton(
                        onClick = {
                            val next = when (settings.lightingMode) {
                                LightingMode.DAY -> LightingMode.DUSK
                                LightingMode.DUSK -> LightingMode.NIGHT
                                LightingMode.NIGHT -> LightingMode.DAY
                            }
                            onLightingChange(next)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.WbTwilight,
                            contentDescription = "Cycle Track Lighting",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                Surface(
                    color = Color(0xB80D111A),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                ) {
                    IconButton(
                        onClick = { activeOverlay = LobbyOverlayPanel.CAREER_SETTINGS },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nav_career")
                    ) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = stringResource(R.string.tab_career),
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // 3. SLEEK LEFT VEHICLE SPECS & STAT BARS CARD (Stays clear of 3D vehicle & bottom dock)
        if (activeOverlay == LobbyOverlayPanel.NONE || activeOverlay == LobbyOverlayPanel.CUSTOMIZE) {
            val vpScore = (
                inspectedStats.topSpeedKmh * 1.4f +
                    inspectedStats.accelRating * 220f +
                    inspectedStats.handlingRating * 140f +
                    inspectedStats.nitroRating * 110f
                ).roundToInt()
            val classRank = when {
                vpScore >= 720 -> "S" to Color(0xFFE11D48)
                vpScore >= 630 -> "A" to Color(0xFF22C55E)
                vpScore >= 540 -> "B" to Color(0xFF00E5FF)
                else -> "C" to Color(0xFFF59E0B)
            }

            Surface(
                color = Color(0xC2090D14),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 60.dp, start = 14.dp)
                    .width(232.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), MaterialTheme.shapes.medium)
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (inspectedSpec.category == VehicleCategory.CAR) {
                                        Icons.Filled.DirectionsCar
                                    } else {
                                        Icons.Filled.TwoWheeler
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = inspectedSpec.manufacturer.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = inspectedSpec.name.uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // VP & Class Rank Badge (like Pagani Zonda R 778 VP / Class A)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$vpScore VP",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(classRank.second)
                            ) {
                                Text(
                                    text = classRank.first,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    MiniTelemetryBar("TOP SPEED", "${inspectedStats.topSpeedKmh.roundToInt()}", inspectedStats.speedRating, Color(0xFF22C55E))
                    MiniTelemetryBar("ACCELERATION", "${(inspectedStats.accelRating * 100).roundToInt()}", inspectedStats.accelRating, Color(0xFF00E5FF))
                    MiniTelemetryBar("NITRO", "${(inspectedStats.nitroRating * 100).roundToInt()}", inspectedStats.nitroRating, Color(0xFFF59E0B))
                    MiniTelemetryBar("HANDLING", "${(inspectedStats.handlingRating * 100).roundToInt()}", inspectedStats.handlingRating, Color(0xFF34D399))

                    if (activeOverlay == LobbyOverlayPanel.NONE) {
                        if (inspectedOwned != null) {
                            OutlinedButton(
                                onClick = { activeOverlay = LobbyOverlayPanel.CUSTOMIZE },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("nav_garage")
                            ) {
                                Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CUSTOMIZE & UPGRADE", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Button(
                                onClick = { onPurchaseVehicle(inspectedSpec.id) },
                                enabled = snapshot.profile.credits >= inspectedSpec.price,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("buy_vehicle_${inspectedSpec.id}")
                            ) {
                                Text("UNLOCK ${inspectedSpec.price} CR", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            if (activeOverlay == LobbyOverlayPanel.NONE) {
                Surface(
                    color = Color(0x990D111A),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 60.dp, end = 14.dp)
                ) {
                    Text(
                        text = "${settings.lightingMode.label.uppercase()} • DRAG TO SPIN 360°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // 4. COMPACT BOTTOM ASPHALT / HORIZON LOBBY DOCK
        AnimatedVisibility(
            visible = activeOverlay == LobbyOverlayPanel.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Horizontal Showroom Vehicle Carousel
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(filteredVehicles, key = { it.id }) { spec ->
                        val owned = snapshot.ownedVehicles[spec.id]?.takeIf { it.unlocked }
                        val isInspected = spec.id == inspectedVehicleId
                        val isSelected = spec.id == activeVehicleId
                        val vPaint = VehicleCatalog.paintById(owned?.paintId ?: spec.defaultPaintId)

                        Surface(
                            color = if (isInspected) Color(0xEE182030) else Color(0xCC0D111A),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .width(146.dp)
                                .clip(MaterialTheme.shapes.small)
                                .border(
                                    width = if (isInspected) 2.dp else 1.dp,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.secondary
                                        isInspected -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.outline
                                    },
                                    shape = MaterialTheme.shapes.small
                                )
                                .clickable {
                                    inspectedVehicleId = spec.id
                                    if (owned != null) {
                                        onSelectVehicle(spec.id)
                                    }
                                }
                                .testTag("garage_card_${spec.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(vPaint.primaryColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    )
                                    if (owned == null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(12.dp))
                                            Text("${spec.price}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                        }
                                    } else if (isSelected) {
                                        Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                                    } else {
                                        Text(spec.category.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(
                                    text = spec.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Class Filter Pills + Event Selector + RACE CTA in one crisp bottom bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLandscape) {
                        ClassFilterChip("ALL", vehicleFilter == null) { vehicleFilter = null }
                        ClassFilterChip("CARS", vehicleFilter == VehicleCategory.CAR) { vehicleFilter = VehicleCategory.CAR }
                        ClassFilterChip("BIKES", vehicleFilter == VehicleCategory.BIKE) { vehicleFilter = VehicleCategory.BIKE }
                    }

                    Surface(
                        color = Color(0xDD111622),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                            .clickable { activeOverlay = LobbyOverlayPanel.EVENTS }
                            .testTag("open_event_selector_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedMode == GameMode.OPEN_WORLD) Icons.Filled.Explore else Icons.Filled.Flag,
                                contentDescription = "Select Event",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("EVENT • CHANGE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = selectedMode.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color.Transparent,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .height(52.dp)
                            .width(148.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF22C55E), Color(0xFF15803D))
                                )
                            )
                            .border(1.5.dp, Color(0xFF86EFAC), MaterialTheme.shapes.medium)
                            .clickable {
                                val activeSpec = VehicleCatalog.specById(activeVehicleId)
                                val req = selectedMode.requiredCategory
                                if (req != null && activeSpec.category != req) {
                                    incompatiblePrompt = selectedMode
                                } else {
                                    onLaunchMode(selectedMode)
                                }
                            }
                            .testTag("launch_race_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (selectedMode == GameMode.OPEN_WORLD) "DRIVE" else "RACE",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // 5. LIVE 3D CUSTOMIZER & UPGRADE TRAY (Side drawer in landscape so 3D vehicle stays 100% visible!)
        AnimatedVisibility(
            visible = activeOverlay == LobbyOverlayPanel.CUSTOMIZE && inspectedOwned != null,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
            modifier = Modifier.align(if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter)
        ) {
            if (inspectedOwned != null) {
                LiveCustomizeOverlay(
                    spec = inspectedSpec,
                    owned = inspectedOwned,
                    credits = snapshot.profile.credits,
                    isLandscape = isLandscape,
                    onUpgrade = { type, lvl -> onUpgradeVehicle(inspectedSpec.id, type, lvl) },
                    onCustomize = { p, r, a, g -> onCustomizeVehicle(inspectedSpec.id, p, r, a, g) },
                    onClose = { activeOverlay = LobbyOverlayPanel.NONE }
                )
            }
        }

        // 6. WORLD EVENTS & TRACKS PICKER OVERLAY
        AnimatedVisibility(
            visible = activeOverlay == LobbyOverlayPanel.EVENTS,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            EventSelectorOverlay(
                selectedMode = selectedMode,
                onSelectEvent = { mode ->
                    selectedMode = mode
                    activeOverlay = LobbyOverlayPanel.NONE
                },
                onLaunchDirect = { mode ->
                    selectedMode = mode
                    activeOverlay = LobbyOverlayPanel.NONE
                    val activeSpec = VehicleCatalog.specById(activeVehicleId)
                    val req = mode.requiredCategory
                    if (req != null && activeSpec.category != req) {
                        incompatiblePrompt = mode
                    } else {
                        onLaunchMode(mode)
                    }
                },
                onClose = { activeOverlay = LobbyOverlayPanel.NONE }
            )
        }

        // 7. CAREER & CONTROLS MODAL OVERLAY
        AnimatedVisibility(
            visible = activeOverlay == LobbyOverlayPanel.CAREER_SETTINGS,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = Color(0xF20A0D14),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("CAREER & CONTROLS", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                        IconButton(
                            onClick = { activeOverlay = LobbyOverlayPanel.NONE },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Career", tint = Color.White)
                        }
                    }
                    CareerScreen(
                        snapshot = snapshot,
                        settings = settings,
                        onSteeringModeChange = onSteeringModeChange,
                        onSensitivityChange = onSensitivityChange,
                        onTractionAssistChange = onTractionAssistChange,
                        onCameraZoomChange = onCameraZoomChange,
                        onHapticsChange = onHapticsChange,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    incompatiblePrompt?.let { mode ->
        val req = mode.requiredCategory!!
        val matchingOwned = snapshot.ownedVehicles.values
            .filter { it.unlocked }
            .map { VehicleCatalog.specById(it.vehicleId) }
            .firstOrNull { it.category == req }

        AlertDialog(
            onDismissRequest = { incompatiblePrompt = null },
            title = { Text("${req.name} Class Required", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = if (matchingOwned != null) {
                        "${mode.title} is restricted to ${req.name}s. Switch to ${matchingOwned.name} and launch?"
                    } else {
                        "Unlock a ${req.name} in the 3D Showroom first to enter this championship."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                if (matchingOwned != null) {
                    Button(
                        onClick = {
                            onSelectVehicle(matchingOwned.id)
                            inspectedVehicleId = matchingOwned.id
                            incompatiblePrompt = null
                            onLaunchMode(mode)
                        }
                    ) {
                        Text("Switch & Launch")
                    }
                } else {
                    Button(onClick = {
                        vehicleFilter = req
                        incompatiblePrompt = null
                    }) {
                        Text("Browse ${req.name}s")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { incompatiblePrompt = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MiniTelemetryBar(
    label: String,
    valueText: String,
    progress: Float,
    accent: Color
) {
    val animated by animateFloatAsState(targetValue = progress.coerceIn(0.06f, 1f), label = label)
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color(0xFF1A2232))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.75f), accent)
                        )
                    )
            )
        }
    }
}

@Composable
private fun ClassFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color(0xB30D111A),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.small)
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                MaterialTheme.shapes.small
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun LiveCustomizeOverlay(
    spec: VehicleSpec,
    owned: GarageVehicle,
    credits: Long,
    isLandscape: Boolean,
    onUpgrade: (UpgradeType, Int) -> Unit,
    onCustomize: (String, String, Int, String) -> Unit,
    onClose: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }

    Surface(
        color = Color(0xEB0B0F17),
        shape = MaterialTheme.shapes.large,
        modifier = if (isLandscape) {
            Modifier
                .fillMaxWidth(0.45f)
                .fillMaxHeight()
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
        } else {
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClassFilterChip("PAINT & AERO", tab == 0) { tab = 0 }
                    ClassFilterChip("UPGRADES", tab == 1) { tab = 1 }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Customizer", tint = Color.White)
                }
            }

            if (tab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("METALLIC & MATTE PAINTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VehicleCatalog.paints.forEach { paint ->
                                val isSelected = paint.id == owned.paintId
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(paint.primaryColor)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onCustomize(paint.id, owned.rimId, owned.aeroLevel.toInt(), owned.underglowId)
                                        }
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Filled.Check, contentDescription = paint.name, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("WHEELS & RIMS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VehicleCatalog.rims.forEach { rim ->
                                val selected = rim.id == owned.rimId
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color(0xFF151B27),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .border(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                        .clickable {
                                            onCustomize(owned.paintId, rim.id, owned.aeroLevel.toInt(), owned.underglowId)
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text(rim.name, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("AERO SPOILER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Stock" to 0, "Sport Wing" to 1, "GT Carbon" to 2).forEach { (label, level) ->
                                val selected = owned.aeroLevel.toInt() == level
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f) else Color(0xFF151B27),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .border(1.dp, if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                        .clickable {
                                            onCustomize(owned.paintId, owned.rimId, level, owned.underglowId)
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("UNDERGLOW NEON", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VehicleCatalog.underglows.forEach { glow ->
                                val selected = glow.id == owned.underglowId
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f) else Color(0xFF151B27),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .border(1.dp, if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                        .clickable {
                                            onCustomize(owned.paintId, owned.rimId, owned.aeroLevel.toInt(), glow.id)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(glow.color ?: Color(0xFF334155))
                                        )
                                        Text(glow.name, style = MaterialTheme.typography.labelMedium, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(UpgradeType.entries) { type ->
                        val lvl = owned.levelFor(type)
                        val isMax = lvl >= 5
                        val cost = type.levelCost(lvl)
                        Surface(
                            color = Color(0xFF141A26),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${type.label} • Stage $lvl/5", style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(type.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(
                                    onClick = { onUpgrade(type, lvl) },
                                    enabled = !isMax && credits >= cost,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("upgrade_${spec.id}_${type.name}")
                                ) {
                                    Text(
                                        text = if (isMax) "MAX" else "$cost CR",
                                        style = MaterialTheme.typography.labelMedium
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

@Composable
private fun EventSelectorOverlay(
    selectedMode: GameMode,
    onSelectEvent: (GameMode) -> Unit,
    onLaunchDirect: (GameMode) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = Color(0xF0090C13),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("WORLD EVENTS & TRACKS", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text("3D Chase Cam • AI Championship & Open World", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Events", tint = Color.White)
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(GameMode.entries) { mode ->
                    val isSelected = mode == selectedMode
                    val bannerRes = when (mode) {
                        GameMode.OPEN_WORLD -> R.drawable.img_map_openworld_1797360785980
                        GameMode.CIRCUIT_BIKE -> R.drawable.img_hero_motorsport_1797360785277
                        else -> R.drawable.img_map_circuit_1797360786544
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = MaterialTheme.shapes.large
                            )
                            .clickable { onSelectEvent(mode) }
                            .testTag("mode_card_${mode.name}")
                    ) {
                        Box(modifier = Modifier.height(132.dp)) {
                            Image(
                                painter = painterResource(id = bannerRes),
                                contentDescription = mode.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.horizontalGradient(listOf(Color(0xE6090C13), Color(0x88090C13))))
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = mode.requiredCategory?.name ?: "OPEN CLASS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = "+${mode.rewardBase} CR BASE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mode.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                        Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Button(onClick = { onLaunchDirect(mode) }, modifier = Modifier.height(48.dp)) {
                                        Text(if (mode == GameMode.OPEN_WORLD) "DRIVE" else "RACE")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
