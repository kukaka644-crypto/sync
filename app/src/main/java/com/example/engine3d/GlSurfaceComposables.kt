package com.example.engine3d

import android.view.TextureView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.HudTelemetry
import com.example.engine.PlayerInputs
import com.example.engine.RaceSimulationEngine
import com.example.model.CameraViewMode
import com.example.model.LightingMode
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleSpec
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun Garage3DStageView(
    spec: VehicleSpec,
    paint: PaintFinish,
    rim: RimStyle,
    aeroLevel: Int,
    underglow: UnderglowOption,
    lightingMode: LightingMode = LightingMode.DUSK,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val controller = remember { FilamentGarageController(context) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(spec.id, paint.id, rim.id, aeroLevel, underglow.id, lightingMode) {
        controller.updateState(
            spec = spec,
            paint = paint,
            rim = rim,
            aeroLevel = aeroLevel,
            underglow = underglow,
            lightingMode = lightingMode
        )
    }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.onResume()
                Lifecycle.Event.ON_PAUSE -> controller.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.destroy()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { controller.isUserOrbitingGarage = true },
                    onDragEnd = { controller.isUserOrbitingGarage = false },
                    onDragCancel = { controller.isUserOrbitingGarage = false },
                    onHorizontalDrag = { _, dragAmount ->
                        controller.garageOrbitYawDeg = (controller.garageOrbitYawDeg - dragAmount * 0.45f) % 360f
                    }
                )
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = true
                    controller.attach(this)
                }
            }
        )
    }
}

@Composable
fun Race3DViewport(
    engine: RaceSimulationEngine,
    inputs: PlayerInputs,
    lightingMode: LightingMode,
    cameraViewMode: CameraViewMode,
    steeringSensitivity: Float,
    tractionAssist: Boolean,
    cameraZoom: Float,
    isPaused: Boolean,
    telemetryFlow: MutableStateFlow<HudTelemetry>,
    frameTickFlow: MutableStateFlow<Int>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val controller = remember(engine) {
        var tick = 0
        FilamentRaceController(context) { hud ->
            telemetryFlow.value = hud
            tick++
            if (tick % 2 == 0) {
                frameTickFlow.value = tick
            }
        }.apply {
            raceEngine = engine
        }
    }

    controller.raceEngine = engine
    controller.liveInputs = inputs
    controller.lightingMode = lightingMode
    controller.cameraViewMode = cameraViewMode
    controller.steeringSensitivity = steeringSensitivity
    controller.tractionAssist = tractionAssist
    controller.userCameraZoom = cameraZoom
    controller.isPaused = isPaused

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.onResume()
                Lifecycle.Event.ON_PAUSE -> controller.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.destroy()
        }
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                controller.attach(this)
            }
        }
    )
}
