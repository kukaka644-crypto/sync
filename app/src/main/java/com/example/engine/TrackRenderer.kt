package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.LightingMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

fun DrawScope.renderRaceWorld(
    engine: RaceSimulationEngine,
    lightingMode: LightingMode
) {
    val world = engine.world
    val camX = engine.camX
    val camY = engine.camY
    val zoom = engine.camZoom
    val halfW = size.width / 2f
    val halfH = size.height / 2f

    // 1. Base Ground Backdrop
    val groundColor = when (lightingMode) {
        LightingMode.DAY -> if (world.oceanShoreX != null) Color(0xFF1F3B2C) else Color(0xFF1D3326)
        LightingMode.DUSK -> Color(0xFF172326)
        LightingMode.NIGHT -> Color(0xFF0A0E16)
    }
    drawRect(color = groundColor)

    withTransform({
        translate(left = halfW, top = halfH)
        scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
        translate(left = -camX, top = -camY)
    }) {
        // 2. Terrain grid & coastal ocean
        val gridAlpha = if (lightingMode == LightingMode.NIGHT) 0.05f else 0.09f
        val startGridX = ((camX - halfW / zoom) / 300f).toInt() * 300f
        val endGridX = camX + halfW / zoom + 300f
        val startGridY = ((camY - halfH / zoom) / 300f).toInt() * 300f
        val endGridY = camY + halfH / zoom + 300f

        var gx = startGridX
        while (gx <= endGridX) {
            drawLine(
                color = Color.White.copy(alpha = gridAlpha),
                start = Offset(gx, startGridY),
                end = Offset(gx, endGridY),
                strokeWidth = 2f
            )
            gx += 300f
        }
        var gy = startGridY
        while (gy <= endGridY) {
            drawLine(
                color = Color.White.copy(alpha = gridAlpha),
                start = Offset(startGridX, gy),
                end = Offset(endGridX, gy),
                strokeWidth = 2f
            )
            gy += 300f
        }

        world.oceanShoreX?.let { shoreX ->
            // Golden beach strip + Pacific Ocean water
            drawRect(
                color = if (lightingMode == LightingMode.NIGHT) Color(0xFF2B2822) else Color(0xFFB59E7A),
                topLeft = Offset(shoreX - 110f, 0f),
                size = Size(130f, world.worldHeight)
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = when (lightingMode) {
                        LightingMode.DAY -> listOf(Color(0xFF0284C7), Color(0xFF0369A1), Color(0xFF0C4A6E))
                        LightingMode.DUSK -> listOf(Color(0xFF0F4C75), Color(0xFF1B262C), Color(0xFF0B192C))
                        LightingMode.NIGHT -> listOf(Color(0xFF061A2E), Color(0xFF04101E), Color(0xFF020811))
                    },
                    startX = shoreX,
                    endX = world.worldWidth
                ),
                topLeft = Offset(shoreX, 0f),
                size = Size(world.worldWidth - shoreX, world.worldHeight)
            )
        }

        // 3. Drift Arena Pad (Open World)
        world.driftArenaCenter?.let { center ->
            drawCircle(
                color = Color(0xFF262B36),
                radius = world.driftArenaRadius,
                center = center
            )
            drawCircle(
                color = Color(0xFFE11D48).copy(alpha = 0.65f),
                radius = world.driftArenaRadius - 14f,
                center = center,
                style = Stroke(width = 8f)
            )
            drawCircle(
                color = Color(0xFFF59E0B).copy(alpha = 0.5f),
                radius = world.driftArenaRadius * 0.45f,
                center = center,
                style = Stroke(
                    width = 6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(28f, 20f))
                )
            )
        }

        // 4. Asphalt Road Layers
        val asphaltShoulder = Color(0xFF333B4A)
        val asphaltMain = when (lightingMode) {
            LightingMode.DAY -> Color(0xFF272C36)
            LightingMode.DUSK -> Color(0xFF212630)
            LightingMode.NIGHT -> Color(0xFF181C24)
        }

        // Outer curb / shoulder pass
        for (seg in world.roadSegments) {
            if (seg.isCurvedApex) {
                drawLine(
                    color = Color(0xFFDC2626),
                    start = seg.p1,
                    end = seg.p2,
                    strokeWidth = seg.halfWidth * 2f + 22f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFF8FAFC),
                    start = seg.p1,
                    end = seg.p2,
                    strokeWidth = seg.halfWidth * 2f + 22f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(26f, 26f))
                )
            } else {
                drawLine(
                    color = asphaltShoulder,
                    start = seg.p1,
                    end = seg.p2,
                    strokeWidth = seg.halfWidth * 2f + 14f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Main asphalt pass
        for (seg in world.roadSegments) {
            drawLine(
                color = asphaltMain,
                start = seg.p1,
                end = seg.p2,
                strokeWidth = seg.halfWidth * 2f,
                cap = StrokeCap.Round
            )
        }

        // Centerline dashed markings
        val centerLineColor = if (world.isClosedCircuit) {
            Color(0xFFFFFFFF).copy(alpha = 0.22f)
        } else {
            Color(0xFFF59E0B).copy(alpha = 0.72f)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(36f, 34f))
        for (seg in world.roadSegments) {
            drawLine(
                color = centerLineColor,
                start = seg.p1,
                end = seg.p2,
                strokeWidth = 4.5f,
                pathEffect = dash
            )
        }

        // 5. Start/Finish Checkered Line (Closed Circuits)
        if (world.isClosedCircuit) {
            val start = world.startPosition
            val hDeg = world.startHeadingRad * 180f / PI.toFloat()
            withTransform({
                translate(left = start.x, top = start.y)
                rotate(degrees = hDeg, pivot = Offset.Zero)
            }) {
                val hw = world.roadHalfWidth
                val sq = 16f
                var y = -hw
                var row = 0
                while (y < hw) {
                    drawRect(
                        color = if (row % 2 == 0) Color.White else Color.Black,
                        topLeft = Offset(-sq, y),
                        size = Size(sq, sq)
                    )
                    drawRect(
                        color = if (row % 2 == 0) Color.Black else Color.White,
                        topLeft = Offset(0f, y),
                        size = Size(sq, sq)
                    )
                    y += sq
                    row++
                }
            }
        }

        // 6. Speed Trap Laser Gates
        for (trap in world.speedTraps) {
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = 0.16f),
                radius = trap.radius,
                center = trap.position
            )
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = 0.75f),
                radius = trap.radius,
                center = trap.position,
                style = Stroke(width = 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f)))
            )
        }

        // 7. Tire Skidmarks
        for (skid in engine.skidMarks) {
            drawLine(
                color = Color(0xFF090A0E).copy(alpha = skid.alpha),
                start = Offset(skid.x1, skid.y1),
                end = Offset(skid.x2, skid.y2),
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
        }

        // 8. Particles (Smoke, Dust, Sparks)
        for (p in engine.particles) {
            val ratio = (p.life / p.maxLife).coerceIn(0f, 1f)
            val color = when (p.kind) {
                ParticleKind.SMOKE -> Color(0xFFE2E8F0).copy(alpha = ratio * 0.42f)
                ParticleKind.DUST -> Color(0xFFD6B98C).copy(alpha = ratio * 0.45f)
                ParticleKind.SPARK -> Color(0xFFFBBF24).copy(alpha = ratio)
                ParticleKind.FLAME -> Color(0xFF00E5FF).copy(alpha = ratio)
            }
            drawCircle(color = color, radius = p.radius, center = Offset(p.x, p.y))
        }

        // 9. Scenery Props (Trees, Grandstands, Buildings, Rocks)
        for (prop in world.props) {
            drawSceneryProp(prop, lightingMode)
        }

        // 10. AI Rivals / Open World Traffic
        for (ai in engine.rivals) {
            drawMotorsportVehicle(
                spec = ai.spec,
                paint = ai.paint,
                rim = ai.rim,
                aeroLevel = 1,
                underglow = com.example.model.VehicleCatalog.underglows.first(),
                position = Offset(ai.x, ai.y),
                headingRad = ai.headingRad,
                leanAngleDeg = ai.leanDeg,
                lightingMode = lightingMode
            )
        }

        // 11. Player Vehicle
        drawMotorsportVehicle(
            spec = engine.playerSpec,
            paint = engine.playerPaint,
            rim = engine.playerRim,
            aeroLevel = engine.playerAeroLevel,
            underglow = engine.playerUnderglow,
            position = Offset(engine.playerX, engine.playerY),
            headingRad = engine.headingRad,
            steerAngleRad = engine.steerVisualRad,
            leanAngleDeg = engine.leanAngleDeg,
            isBraking = engine.isBraking,
            isNitroActive = engine.isNitroActive,
            wheelSpinRad = engine.wheelSpinRad,
            lightingMode = lightingMode,
            flamePulse = engine.flamePulse
        )
    }

    // 12. Atmospheric Vignette & Dusk Warmth
    if (lightingMode == LightingMode.DUSK) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x33F59E0B), Color.Transparent, Color(0x440A0C10))
            )
        )
    } else if (lightingMode == LightingMode.NIGHT) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color(0x6604060A)),
                center = Offset(halfW, halfH),
                radius = size.maxDimension * 0.72f
            )
        )
    }
}

private fun DrawScope.drawSceneryProp(prop: SceneryProp, lightingMode: LightingMode) {
    val p = prop.position
    val r = prop.radius
    when (prop.kind) {
        PropKind.PINE_TREE -> {
            drawCircle(Color.Black.copy(alpha = 0.32f), radius = r, center = Offset(p.x + 12f, p.y + 12f))
            drawCircle(
                color = if (lightingMode == LightingMode.NIGHT) Color(0xFF0F291E) else Color(0xFF14532D),
                radius = r,
                center = p
            )
            drawCircle(
                color = if (lightingMode == LightingMode.NIGHT) Color(0xFF163D2B) else Color(0xFF166534),
                radius = r * 0.65f,
                center = Offset(p.x - 6f, p.y - 6f)
            )
        }
        PropKind.PALM_TREE -> {
            drawCircle(Color.Black.copy(alpha = 0.28f), radius = r * 0.8f, center = Offset(p.x + 16f, p.y + 14f))
            for (a in 0 until 6) {
                val ang = a * (PI / 3.0)
                val ex = p.x + cos(ang).toFloat() * r
                val ey = p.y + sin(ang).toFloat() * r
                drawLine(
                    color = if (lightingMode == LightingMode.NIGHT) Color(0xFF14532D) else Color(0xFF22C55E),
                    start = p,
                    end = Offset(ex, ey),
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(Color(0xFF78350F), radius = 8f, center = p)
        }
        PropKind.GRANDSTAND -> {
            drawRect(
                color = Color.Black.copy(alpha = 0.4f),
                topLeft = Offset(p.x - r + 10f, p.y - 34f + 10f),
                size = Size(r * 2f, 68f)
            )
            drawRect(
                color = Color(0xFF334155),
                topLeft = Offset(p.x - r, p.y - 34f),
                size = Size(r * 2f, 68f)
            )
            drawRect(
                color = Color(0xFFE11D48),
                topLeft = Offset(p.x - r, p.y - 34f),
                size = Size(r * 2f, 12f)
            )
        }
        PropKind.BUILDING -> {
            drawRect(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = Offset(p.x - r + 16f, p.y - r + 16f),
                size = Size(r * 2f, r * 2f)
            )
            drawRect(
                color = if (lightingMode == LightingMode.NIGHT) Color(0xFF1E293B) else Color(0xFF334155),
                topLeft = Offset(p.x - r, p.y - r),
                size = Size(r * 2f, r * 2f)
            )
            drawRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(p.x - r + 16f, p.y - r + 16f),
                size = Size(r * 2f - 32f, r * 2f - 32f),
                style = Stroke(width = 4f)
            )
        }
        PropKind.ROCK_OUTCROP -> {
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = r, center = Offset(p.x + 10f, p.y + 10f))
            drawCircle(Color(0xFF475569), radius = r, center = p)
            drawCircle(Color(0xFF64748B), radius = r * 0.6f, center = Offset(p.x - 8f, p.y - 8f))
        }
    }
}
