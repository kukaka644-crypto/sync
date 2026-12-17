package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ControlSettings
import com.example.engine.HudTelemetry
import com.example.engine.PlayerInputs
import com.example.engine.RaceSimulationEngine
import com.example.engine.WorldBuilder
import com.example.engine3d.Race3DViewport
import com.example.model.CameraViewMode
import com.example.model.GameMode
import com.example.model.GarageVehicle
import com.example.model.LightingMode
import com.example.model.RaceRecord
import com.example.model.SteeringMode
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import kotlin.math.abs

@Composable
fun RaceScreen(
    mode: GameMode,
    vehicleId: String,
    garageVehicle: GarageVehicle?,
    settings: ControlSettings,
    onToggleLighting: (LightingMode) -> Unit,
    onToggleCameraView: (CameraViewMode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleSteeringMode: (SteeringMode) -> Unit,
    onSessionCompleted: (RaceRecord, Boolean, Double) -> Unit,
    onExitWithoutSave: () -> Unit
) {
    val haptics = LocalHapticFeedback.current

    val spec = remember(vehicleId) { VehicleCatalog.specById(vehicleId) }
    val stats = remember(spec, garageVehicle) { VehicleCatalog.computeEffectiveStats(spec, garageVehicle) }
    val paint = remember(garageVehicle, spec) {
        VehicleCatalog.paintById(garageVehicle?.paintId ?: spec.defaultPaintId)
    }
    val rim = remember(garageVehicle) {
        VehicleCatalog.rimById(garageVehicle?.rimId ?: "track_forged")
    }
    val aero = (garageVehicle?.aeroLevel ?: 0L).toInt().coerceIn(0, 2)
    val glow = remember(garageVehicle) {
        VehicleCatalog.underglowById(garageVehicle?.underglowId ?: "none")
    }

    val engine = remember(mode, vehicleId) {
        val world = WorldBuilder.getWorld(mode)
        RaceSimulationEngine(
            world = world,
            playerSpec = spec,
            playerStats = stats,
            playerPaint = paint,
            playerRim = rim,
            playerAeroLevel = aero,
            playerUnderglow = glow
        )
    }

    var isPaused by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }

    val telemetryFlow = remember(engine) { MutableStateFlow(engine.telemetry) }
    val frameTickFlow = remember(engine) { MutableStateFlow(0) }
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    val frameTick by frameTickFlow.collectAsStateWithLifecycle()

    // On-screen touch button states only (no tilt-to-steer)
    var leftBtnHeld by remember { mutableStateOf(false) }
    var rightBtnHeld by remember { mutableStateOf(false) }
    var throttleHeld by remember { mutableStateOf(false) }
    var brakeHeld by remember { mutableStateOf(false) }
    var nitroHeld by remember { mutableStateOf(false) }

    BackHandler {
        if (showSummary) {
            onExitWithoutSave()
        } else {
            isPaused = !isPaused
        }
    }

    var prevTrapCount by remember(engine) { mutableStateOf(0) }
    LaunchedEffect(telemetry.speedTrapsCleared, telemetry.isRaceFinished, settings.hapticsEnabled) {
        if (settings.hapticsEnabled && telemetry.speedTrapsCleared > prevTrapCount) {
            prevTrapCount = telemetry.speedTrapsCleared
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (telemetry.isRaceFinished && !showSummary) {
            showSummary = true
        }
    }

    val activeSteer = (if (rightBtnHeld) 1f else 0f) - (if (leftBtnHeld) 1f else 0f)
    val liveInputs = PlayerInputs(
        steer = activeSteer,
        throttle = if (throttleHeld) 1f else 0f,
        brake = if (brakeHeld) 1f else 0f,
        nitro = nitroHeld
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C10))
    ) {
        // 1. Live 60 FPS Textured 3D OpenGL World & Chase Camera
        Race3DViewport(
            engine = engine,
            inputs = liveInputs,
            lightingMode = settings.lightingMode,
            cameraViewMode = settings.cameraViewMode,
            steeringSensitivity = settings.steeringSensitivity,
            tractionAssist = settings.tractionAssist,
            cameraZoom = settings.cameraZoom,
            isPaused = isPaused || showSummary,
            telemetryFlow = telemetryFlow,
            frameTickFlow = frameTickFlow,
            modifier = Modifier.fillMaxSize()
        )

        // Speed / Nitro Edge Shockwave Vignette
        if (engine.isNitroActive || telemetry.speedKmh > 255) {
            val edgeAlpha = if (engine.isNitroActive) 0.28f else 0.14f
            val edgeColor = if (engine.isNitroActive) Color(0xFF00E5FF) else Color(0xFFE11D48)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, edgeColor.copy(alpha = edgeAlpha)),
                            radius = 1050f
                        )
                    )
            )
        }

        // 2. Slim Landscape Motorsport Top HUD + Minimap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xBA0A0C10),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                    ) {
                        IconButton(
                            onClick = { isPaused = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pause_race_button")
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Color.White)
                        }
                    }

                    // Camera Angle Switcher (Chase / Close / Hood)
                    Surface(
                        color = Color(0xBA0A0C10),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                            .clickable {
                                val next = when (settings.cameraViewMode) {
                                    CameraViewMode.CHASE_FAR -> CameraViewMode.CHASE_CLOSE
                                    CameraViewMode.CHASE_CLOSE -> CameraViewMode.HOOD
                                    CameraViewMode.HOOD -> CameraViewMode.CHASE_FAR
                                }
                                onToggleCameraView(next)
                            }
                            .testTag("camera_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = "Camera Angle", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Text(settings.cameraViewMode.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }

                    // Day / Dusk / Night Lighting Toggle
                    Surface(
                        color = Color(0xBA0A0C10),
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
                                onToggleLighting(next)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.WbTwilight, contentDescription = "Toggle Lighting", tint = MaterialTheme.colorScheme.tertiary)
                        }
                    }

                    // Position / Lap / Timer Pill
                    Surface(
                        color = Color(0xBA0A0C10),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (engine.world.isClosedCircuit) {
                                Column {
                                    Text("POS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${telemetry.position}/${telemetry.totalRacers}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                                }
                                Column {
                                    Text("LAP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${telemetry.lap}/${telemetry.totalLaps}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                                }
                                Column {
                                    Text("TIME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatRaceMs(telemetry.currentLapMs), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                            } else {
                                Column {
                                    Text("FREE ROAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    Text(String.format(Locale.US, "%.2f KM", telemetry.distanceKm), style = MaterialTheme.typography.titleMedium, color = Color.White)
                                }
                                Column {
                                    Text("TRAPS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${telemetry.speedTrapsCleared}/${engine.world.speedTraps.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                                }
                            }
                        }
                    }
                }

                if (telemetry.isDrifting && telemetry.driftComboScore > 5) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "DRIFT +${telemetry.driftComboScore}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                telemetry.bannerMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Minimap + Open World Bank Button
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!engine.world.isClosedCircuit) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { showSummary = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Text("BANK", style = MaterialTheme.typography.labelSmall, color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                RaceMinimap(engine = engine, frameTick = frameTick)
            }
        }

        // 3. Countdown Overlay (3.. 2.. 1..)
        if (engine.countdownSec > 0f && !isPaused) {
            val num = kotlin.math.ceil(engine.countdownSec.toDouble()).toInt().coerceIn(1, 3)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = Color(0xAA0A0C10),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(96.dp)
                        .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = num.toString(),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 4. On-Screen Touch Controls Only (Left Turn, Right Turn | Tachometer | Brake, NOS, Throttle/Power)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Left Thumb: Left Turn & Right Turn Buttons
            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SteerPaddleButton(
                    isLeft = true,
                    held = leftBtnHeld,
                    onHeldChange = { leftBtnHeld = it },
                    modifier = Modifier.testTag("steer_left_button")
                )
                SteerPaddleButton(
                    isLeft = false,
                    held = rightBtnHeld,
                    onHeldChange = { rightBtnHeld = it },
                    modifier = Modifier.testTag("steer_right_button")
                )
            }

            // Bottom Center: Sleek Digital Tachometer & Speedometer
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                DigitalTachometerHud(
                    telemetry = telemetry,
                    isBike = spec.category == VehicleCategory.BIKE
                )
            }

            // Right Thumb: Brake Pedal, Radial Nitro Core, and Throttle / Power Pedal
            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                HoldPedalBox(
                    label = "BRAKE",
                    held = brakeHeld,
                    activeBrush = Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFF7F1D1D))),
                    idleBorder = Color(0xFFEF4444),
                    holeRows = 2,
                    width = 74.dp,
                    height = 76.dp,
                    onHeldChange = { brakeHeld = it },
                    modifier = Modifier.testTag("pedal_brake")
                )

                NitroGaugeButton(
                    nitroRatio = telemetry.nitroRatio,
                    held = nitroHeld,
                    isFiring = engine.isNitroActive,
                    onHeldChange = { nitroHeld = it },
                    modifier = Modifier.testTag("pedal_nitro")
                )

                HoldPedalBox(
                    label = "POWER",
                    held = throttleHeld,
                    activeBrush = Brush.verticalGradient(listOf(Color(0xFF22C55E), Color(0xFF047857))),
                    idleBorder = Color(0xFF38BDF8),
                    holeRows = 3,
                    width = 82.dp,
                    height = 104.dp,
                    onHeldChange = { throttleHeld = it },
                    modifier = Modifier.testTag("pedal_gas")
                )
            }
        }

        // 5. Pause Overlay
        if (isPaused && !showSummary) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0A0C10)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth(0.56f)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("SESSION PAUSED", style = MaterialTheme.typography.headlineSmall)
                        Text(mode.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Button(
                            onClick = { isPaused = false },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("RESUME", style = MaterialTheme.typography.labelLarge)
                        }

                        if (!engine.world.isClosedCircuit) {
                            Button(
                                onClick = {
                                    isPaused = false
                                    showSummary = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("FINISH & BANK CREDITS", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        OutlinedButton(
                            onClick = onExitWithoutSave,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("EXIT TO 3D GARAGE", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 6. Post-Race / Session Summary Modal
        if (showSummary) {
            val creditsEarned = remember(telemetry) { engine.calculateFinalCredits() }
            val isWin = engine.world.isClosedCircuit && telemetry.position == 1
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xDD0A0C10)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (engine.world.isClosedCircuit) {
                                if (isWin) "VICTORY • P1" else "RACE COMPLETE • P${telemetry.position}"
                            } else {
                                "OPEN WORLD SESSION LOGGED"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (isWin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                        )
                        Text(spec.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryBox("TOP SPEED", "${telemetry.topSpeedKmh} KM/H", Modifier.weight(1f))
                            SummaryBox("DRIFT PTS", "${telemetry.totalDriftScore}", Modifier.weight(1f))
                            SummaryBox(
                                if (engine.world.isClosedCircuit) "BEST LAP" else "DISTANCE",
                                if (engine.world.isClosedCircuit) {
                                    if (telemetry.bestLapMs > 0L) formatRaceMs(telemetry.bestLapMs) else formatRaceMs(telemetry.totalTimeMs)
                                } else {
                                    String.format(Locale.US, "%.2f KM", telemetry.distanceKm)
                                },
                                Modifier.weight(1f)
                            )
                            SummaryBox("REWARD", "+$creditsEarned CR", Modifier.weight(1f))
                        }

                        Button(
                            onClick = {
                                val record = RaceRecord(
                                    mode = mode.name,
                                    vehicleId = vehicleId,
                                    position = if (engine.world.isClosedCircuit) telemetry.position.toLong() else 0L,
                                    bestLapMs = telemetry.bestLapMs,
                                    totalTimeMs = telemetry.totalTimeMs,
                                    topSpeedKmh = telemetry.topSpeedKmh.toLong(),
                                    driftScore = telemetry.totalDriftScore,
                                    creditsEarned = creditsEarned
                                )
                                onSessionCompleted(record, isWin, telemetry.distanceKm)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("collect_race_rewards_button")
                        ) {
                            Text("COLLECT +$creditsEarned CR & EXIT", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SteerPaddleButton(
    isLeft: Boolean,
    held: Boolean,
    onHeldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(targetValue = if (held) 0.92f else 1f, label = "steerScale")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 82.dp, height = 82.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (held) {
                    Brush.verticalGradient(listOf(Color(0xCC00E5FF), Color(0xCC0284C7)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xB81E293B), Color(0xCC0B101B)))
                }
            )
            .border(
                width = if (held) 2.5.dp else 1.5.dp,
                color = if (held) Color.White else Color(0x8838BDF8),
                shape = RoundedCornerShape(18.dp)
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onHeldChange(anyPressed)
                        event.changes.forEach { it.consume() }
                        if (!anyPressed && event.type == PointerEventType.Release) break
                    }
                }
            }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (isLeft) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (isLeft) "Turn Left" else "Turn Right",
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = if (isLeft) "LEFT" else "RIGHT",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.9f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun NitroGaugeButton(
    nitroRatio: Float,
    held: Boolean,
    isFiring: Boolean,
    onHeldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val nitroReady = nitroRatio > 0.08f
    val scale by animateFloatAsState(targetValue = if (held) 0.91f else 1f, label = "nosScale")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (isFiring) {
                    Brush.radialGradient(listOf(Color(0xDD00E5FF), Color(0xCC0F172A)))
                } else {
                    Brush.radialGradient(listOf(Color(0xCC1E293B), Color(0xDD090D16)))
                }
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onHeldChange(anyPressed)
                        event.changes.forEach { it.consume() }
                        if (!anyPressed && event.type == PointerEventType.Release) break
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            drawArc(
                color = Color(0xFF334155),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            )
            val sweep = 270f * nitroRatio.coerceIn(0f, 1f)
            drawArc(
                color = when {
                    isFiring -> Color(0xFFFFB703)
                    nitroReady -> Color(0xFF00E5FF)
                    else -> Color(0xFF64748B)
                },
                startAngle = 135f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Bolt,
                contentDescription = "Nitro Boost",
                tint = if (isFiring) Color.White else if (nitroReady) Color(0xFF00E5FF) else Color.Gray,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "NOS",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HoldPedalBox(
    label: String,
    held: Boolean,
    activeBrush: Brush,
    idleBorder: Color,
    holeRows: Int,
    width: Dp,
    height: Dp,
    onHeldChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(targetValue = if (held) 0.93f else 1f, label = label)
    val pedalShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = width, height = height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(pedalShape)
            .background(
                if (held) activeBrush else Brush.verticalGradient(listOf(Color(0xC2334155), Color(0xD4111827)))
            )
            .border(if (held) 2.5.dp else 1.5.dp, if (held) Color.White else idleBorder.copy(alpha = 0.85f), pedalShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onHeldChange(anyPressed)
                        event.changes.forEach { it.consume() }
                        if (!anyPressed && event.type == PointerEventType.Release) break
                    }
                }
            }
    ) {
        // Perforated metallic pedal holes (matching Race Max Pro pedal silhouettes)
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp)) {
            val cols = 2
            val dx = size.width / (cols + 1)
            val dy = size.height / (holeRows + 2)
            for (r in 1..holeRows) {
                for (c in 1..cols) {
                    drawCircle(
                        color = Color(0x8807090F),
                        radius = 4.2.dp.toPx(),
                        center = Offset(c * dx, r * dy)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 7.dp)
        )
    }
}

@Composable
private fun DigitalTachometerHud(
    telemetry: HudTelemetry,
    isBike: Boolean
) {
    Surface(
        color = Color(0xB80A0C10),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
            ) {
                Text(
                    text = "G${telemetry.gear}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = telemetry.speedKmh.toString().padStart(3, '0'),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = "KM/H",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Canvas(modifier = Modifier.size(width = 96.dp, height = 5.dp)) {
                    drawRect(color = Color(0xFF1E293B))
                    val rpmW = size.width * telemetry.rpmRatio.coerceIn(0f, 1f)
                    val rpmColor = when {
                        telemetry.rpmRatio > 0.88f -> Color(0xFFFF1744)
                        telemetry.rpmRatio > 0.65f -> Color(0xFFF59E0B)
                        else -> Color(0xFF10B981)
                    }
                    drawRect(color = rpmColor, size = Size(rpmW, size.height))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (isBike) "LEAN ${abs(telemetry.leanOrGForce).toInt()}°" else "NOS ${(telemetry.nitroRatio * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Canvas(modifier = Modifier.size(width = 58.dp, height = 5.dp)) {
                    drawRect(color = Color(0xFF1E293B))
                    drawRect(
                        color = Color(0xFF00E5FF),
                        size = Size(size.width * telemetry.nitroRatio.coerceIn(0f, 1f), size.height)
                    )
                }
            }
        }
    }
}

@Composable
private fun RaceMinimap(
    engine: RaceSimulationEngine,
    frameTick: Int
) {
    Surface(
        color = Color(0xB30A0C10),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .size(78.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            val world = engine.world
            val sx = size.width / world.worldWidth
            val sy = size.height / world.worldHeight

            for (seg in world.roadSegments) {
                drawLine(
                    color = Color(0xFF475569),
                    start = Offset(seg.p1.x * sx, seg.p1.y * sy),
                    end = Offset(seg.p2.x * sx, seg.p2.y * sy),
                    strokeWidth = 2.2f
                )
            }
            for (trap in world.speedTraps) {
                drawCircle(
                    color = Color(0xFF00E5FF),
                    radius = 2.4f,
                    center = Offset(trap.position.x * sx, trap.position.y * sy)
                )
            }
            for (ai in engine.rivals) {
                drawCircle(
                    color = Color(0xFFF59E0B),
                    radius = 2.8f,
                    center = Offset(ai.x * sx, ai.y * sy)
                )
            }
            drawCircle(
                color = Color(0xFFE11D48),
                radius = 4.0f,
                center = Offset(engine.playerX * sx, engine.playerY * sy)
            )
            drawCircle(
                color = Color.White,
                radius = 4.0f,
                center = Offset(engine.playerX * sx, engine.playerY * sy),
                style = Stroke(width = 1.2f)
            )
        }
    }
}

@Composable
private fun SummaryBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
