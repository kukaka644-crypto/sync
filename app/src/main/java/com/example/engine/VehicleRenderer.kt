package com.example.engine

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.LightingMode
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-craft 2.5D motorsport vehicle renderer used identically in the 60 FPS race engine
 * and the Garage Showroom turntable. Forward direction is +X (0 rad).
 */
fun DrawScope.drawMotorsportVehicle(
    spec: VehicleSpec,
    paint: PaintFinish,
    rim: RimStyle,
    aeroLevel: Int,
    underglow: UnderglowOption,
    position: Offset,
    headingRad: Float,
    scale: Float = 1f,
    steerAngleRad: Float = 0f,
    leanAngleDeg: Float = 0f,
    isBraking: Boolean = false,
    isNitroActive: Boolean = false,
    wheelSpinRad: Float = 0f,
    lightingMode: LightingMode = LightingMode.DAY,
    flamePulse: Float = 1f
) {
    val deg = (headingRad * 180f / PI.toFloat())
    withTransform({
        translate(left = position.x, top = position.y)
        rotate(degrees = deg, pivot = Offset.Zero)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        if (spec.category == VehicleCategory.CAR) {
            drawCarChassis(
                spec = spec,
                paint = paint,
                rim = rim,
                aeroLevel = aeroLevel,
                underglow = underglow,
                steerAngleRad = steerAngleRad,
                isBraking = isBraking,
                isNitroActive = isNitroActive,
                wheelSpinRad = wheelSpinRad,
                lightingMode = lightingMode,
                flamePulse = flamePulse
            )
        } else {
            drawSuperbikeChassis(
                spec = spec,
                paint = paint,
                rim = rim,
                aeroLevel = aeroLevel,
                underglow = underglow,
                leanAngleDeg = leanAngleDeg,
                isBraking = isBraking,
                isNitroActive = isNitroActive,
                lightingMode = lightingMode,
                flamePulse = flamePulse
            )
        }
    }
}

private fun DrawScope.drawCarChassis(
    spec: VehicleSpec,
    paint: PaintFinish,
    rim: RimStyle,
    aeroLevel: Int,
    underglow: UnderglowOption,
    steerAngleRad: Float,
    isBraking: Boolean,
    isNitroActive: Boolean,
    wheelSpinRad: Float,
    lightingMode: LightingMode,
    flamePulse: Float
) {
    val length = 68f
    val width = 34f
    val halfL = length / 2f
    val halfW = width / 2f

    // 1. Dynamic Headlight Cones (Dusk / Night)
    if (lightingMode != LightingMode.DAY) {
        val beamAlpha = if (lightingMode == LightingMode.NIGHT) 0.42f else 0.20f
        for (side in listOf(-1f, 1f)) {
            val yOrigin = side * (halfW - 5.5f)
            val beamPath = Path().apply {
                moveTo(halfL - 2f, yOrigin)
                lineTo(halfL + 240f, yOrigin - 48f)
                lineTo(halfL + 240f, yOrigin + 48f)
                close()
            }
            drawPath(
                path = beamPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFFE0F2FE).copy(alpha = beamAlpha),
                        Color(0xFFE0F2FE).copy(alpha = 0f)
                    ),
                    startX = halfL,
                    endX = halfL + 240f
                )
            )
        }
    }

    // 2. Underglow Neon Aura
    if (underglow.color != null) {
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    underglow.color.copy(alpha = 0.52f),
                    underglow.color.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = Offset.Zero,
                radius = 52f
            ),
            topLeft = Offset(-halfL - 10f, -halfW - 10f),
            size = Size(length + 20f, width + 20f),
            cornerRadius = CornerRadius(18f, 18f)
        )
    }

    // 3. Soft Ground Drop Shadow
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.55f),
        topLeft = Offset(-halfL + 2f, -halfW + 3f),
        size = Size(length + 2f, width + 2f),
        cornerRadius = CornerRadius(12f, 12f)
    )

    // 4. Four Wheels (Front wheels pivot with steerAngleRad!)
    val wheelXFront = halfL - 13f
    val wheelXRear = -halfL + 13f
    val wheelY = halfW + 1.5f
    drawCarWheel(Offset(wheelXFront, -wheelY), steerAngleRad, rim, isBraking, wheelSpinRad)
    drawCarWheel(Offset(wheelXFront, wheelY), steerAngleRad, rim, isBraking, wheelSpinRad)
    drawCarWheel(Offset(wheelXRear, -wheelY), 0f, rim, isBraking, wheelSpinRad)
    drawCarWheel(Offset(wheelXRear, wheelY), 0f, rim, isBraking, wheelSpinRad)

    // 5. Nitro Exhaust Afterburner Flames
    if (isNitroActive) {
        val flameLen = 22f + 14f * flamePulse
        for (yOff in listOf(-7f, 7f)) {
            val flamePath = Path().apply {
                moveTo(-halfL, yOff - 3.5f)
                lineTo(-halfL - flameLen, yOff)
                lineTo(-halfL, yOff + 3.5f)
                close()
            }
            drawPath(
                path = flamePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, Color(0xFF00E5FF), Color(0xFFFF2E5B).copy(alpha = 0f)),
                    startX = -halfL - flameLen,
                    endX = -halfL
                )
            )
        }
    }

    // 6. Front Carbon Splitter (Aero 1+)
    if (aeroLevel >= 1) {
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(halfL - 6f, -halfW - 1f),
            size = Size(10f, width + 2f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }

    // 7. Sculpted Metallic Body Shell
    val bodyBrush = if (paint.isMatte) {
        Brush.verticalGradient(
            colors = listOf(paint.primaryColor, paint.primaryColor.copy(alpha = 0.85f), paint.primaryColor),
            startY = -halfW,
            endY = halfW
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                paint.primaryColor,
                paint.metallicHighlight.copy(alpha = 0.72f),
                paint.primaryColor,
                paint.primaryColor.copy(alpha = 0.78f)
            ),
            startY = -halfW,
            endY = halfW
        )
    }

    val bodyPath = Path().apply {
        moveTo(-halfL + 4f, -halfW + 3f)
        lineTo(halfL - 12f, -halfW + 1f)
        quadraticTo(halfL + 3f, -halfW + 5f, halfL + 3f, 0f)
        quadraticTo(halfL + 3f, halfW - 5f, halfL - 12f, halfW - 1f)
        lineTo(-halfL + 4f, halfW - 3f)
        quadraticTo(-halfL - 1f, halfW - 5f, -halfL - 1f, 0f)
        quadraticTo(-halfL - 1f, -halfW + 5f, -halfL + 4f, -halfW + 3f)
        close()
    }
    drawPath(path = bodyPath, brush = bodyBrush)
    drawPath(path = bodyPath, color = Color.White.copy(alpha = 0.16f), style = Stroke(width = 1.1f))

    // Racing stripe / hood vents for specific models
    if (spec.id == "apex_venom" || spec.id == "drift_king_s15") {
        drawRoundRect(
            color = paint.accentColor.copy(alpha = 0.85f),
            topLeft = Offset(4f, -3.5f),
            size = Size(22f, 7f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }

    // 8. Glass Canopy & Cabin Roof
    val cabinPath = Path().apply {
        moveTo(-14f, -halfW + 5.5f)
        lineTo(13f, -halfW + 7f)
        quadraticTo(21f, 0f, 13f, halfW - 7f)
        lineTo(-14f, halfW - 5.5f)
        quadraticTo(-20f, 0f, -14f, -halfW + 5.5f)
        close()
    }
    drawPath(
        path = cabinPath,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF334155), Color(0xFF090D16)),
            start = Offset(-16f, -10f),
            end = Offset(18f, 10f)
        )
    )
    // Roof panel
    drawRoundRect(
        color = if (spec.id == "apex_venom") Color(0xFF1E293B) else paint.primaryColor,
        topLeft = Offset(-12f, -halfW + 8.5f),
        size = Size(16f, width - 17f),
        cornerRadius = CornerRadius(4f, 4f)
    )

    // 9. Side Mirrors
    drawCircle(color = paint.accentColor, radius = 2.6f, center = Offset(9f, -halfW - 0.5f))
    drawCircle(color = paint.accentColor, radius = 2.6f, center = Offset(9f, halfW + 0.5f))

    // 10. LED Headlights & Brake Taillights
    val headlightColor = Color(0xFFF0F9FF)
    drawRoundRect(
        color = headlightColor,
        topLeft = Offset(halfL - 5.5f, -halfW + 4.5f),
        size = Size(5f, 4f),
        cornerRadius = CornerRadius(2f, 2f)
    )
    drawRoundRect(
        color = headlightColor,
        topLeft = Offset(halfL - 5.5f, halfW - 8.5f),
        size = Size(5f, 4f),
        cornerRadius = CornerRadius(2f, 2f)
    )

    val tailColor = if (isBraking) Color(0xFFFF1744) else Color(0xFF991B1B)
    drawRoundRect(
        color = tailColor,
        topLeft = Offset(-halfL + 1f, -halfW + 5f),
        size = Size(3.5f, 6f),
        cornerRadius = CornerRadius(1.5f, 1.5f)
    )
    drawRoundRect(
        color = tailColor,
        topLeft = Offset(-halfL + 1f, halfW - 11f),
        size = Size(3.5f, 6f),
        cornerRadius = CornerRadius(1.5f, 1.5f)
    )
    if (isBraking) {
        drawCircle(
            color = Color(0xFFFF1744).copy(alpha = 0.45f),
            radius = 9f,
            center = Offset(-halfL + 1f, -halfW + 8f)
        )
        drawCircle(
            color = Color(0xFFFF1744).copy(alpha = 0.45f),
            radius = 9f,
            center = Offset(-halfL + 1f, halfW - 8f)
        )
    }

    // 11. Rear Wing / Aero Kit
    if (aeroLevel == 1) {
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(-halfL - 1f, -halfW + 3.5f),
            size = Size(4.5f, width - 7f),
            cornerRadius = CornerRadius(1.5f, 1.5f)
        )
    } else if (aeroLevel >= 2) {
        // Carbon GT Swan-neck wing
        drawRoundRect(
            color = Color(0xFF090D16),
            topLeft = Offset(-halfL - 3.5f, -halfW - 1.5f),
            size = Size(7f, width + 3f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawLine(
            color = paint.accentColor,
            start = Offset(-halfL - 1f, -halfW - 1.5f),
            end = Offset(-halfL - 1f, halfW + 1.5f),
            strokeWidth = 1.4f
        )
    }
}

private fun DrawScope.drawCarWheel(
    center: Offset,
    angleRad: Float,
    rim: RimStyle,
    isBraking: Boolean,
    wheelSpinRad: Float
) {
    val deg = angleRad * 180f / PI.toFloat()
    rotate(degrees = deg, pivot = center) {
        drawRoundRect(
            color = Color(0xFF090A0F),
            topLeft = Offset(center.x - 7.5f, center.y - 3f),
            size = Size(15f, 6f),
            cornerRadius = CornerRadius(2.5f, 2.5f)
        )
        // Rim & glowing brake disc accent
        val rimHighlight = if (isBraking) Color(0xFFFF5252) else rim.rimColor
        drawLine(
            color = rimHighlight.copy(alpha = 0.85f),
            start = Offset(center.x - 4f, center.y + sin(wheelSpinRad) * 1.2f),
            end = Offset(center.x + 4f, center.y - sin(wheelSpinRad) * 1.2f),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSuperbikeChassis(
    spec: VehicleSpec,
    paint: PaintFinish,
    rim: RimStyle,
    aeroLevel: Int,
    underglow: UnderglowOption,
    leanAngleDeg: Float,
    isBraking: Boolean,
    isNitroActive: Boolean,
    lightingMode: LightingMode,
    flamePulse: Float
) {
    val leanFactor = (leanAngleDeg / 50f).coerceIn(-1f, 1f)
    val lateralShift = leanFactor * 8f
    val halfL = 29f

    // 1. Projector Headlight Cone
    if (lightingMode != LightingMode.DAY) {
        val beamAlpha = if (lightingMode == LightingMode.NIGHT) 0.45f else 0.22f
        val beamPath = Path().apply {
            moveTo(halfL, lateralShift * 0.5f)
            lineTo(halfL + 230f, -44f)
            lineTo(halfL + 230f, 44f)
            close()
        }
        drawPath(
            path = beamPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFE0F2FE).copy(alpha = beamAlpha), Color.Transparent),
                startX = halfL,
                endX = halfL + 230f
            )
        )
    }

    // 2. Underglow
    if (underglow.color != null) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(underglow.color.copy(alpha = 0.52f), Color.Transparent),
                center = Offset(0f, lateralShift * 0.4f),
                radius = 36f
            ),
            radius = 36f,
            center = Offset(0f, lateralShift * 0.4f)
        )
    }

    // 3. Ground Shadow (stays on asphalt while bike leans)
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.52f),
        topLeft = Offset(-halfL, -7f - leanFactor * 3f),
        size = Size(58f, 14f),
        cornerRadius = CornerRadius(7f, 7f)
    )

    // 4. Rear & Front Tires
    drawRoundRect(
        color = Color(0xFF0A0C10),
        topLeft = Offset(-halfL - 2f, -4.5f),
        size = Size(16f, 9f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = Color(0xFF0A0C10),
        topLeft = Offset(halfL - 13f, -3.5f + lateralShift * 0.25f),
        size = Size(15f, 7f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    // Rim stripes
    drawLine(
        color = rim.rimColor,
        start = Offset(-halfL + 2f, 0f),
        end = Offset(-halfL + 10f, 0f),
        strokeWidth = 2f
    )
    drawLine(
        color = rim.rimColor,
        start = Offset(halfL - 9f, lateralShift * 0.25f),
        end = Offset(halfL - 2f, lateralShift * 0.25f),
        strokeWidth = 2f
    )

    // 5. Nitro Exhaust Flame
    if (isNitroActive) {
        val flameLen = 24f + 14f * flamePulse
        val flamePath = Path().apply {
            moveTo(-halfL + 2f, lateralShift * 0.4f - 3.5f)
            lineTo(-halfL - flameLen, lateralShift * 0.4f)
            lineTo(-halfL + 2f, lateralShift * 0.4f + 3.5f)
            close()
        }
        drawPath(
            path = flamePath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color.White, Color(0xFF00E5FF), Color.Transparent),
                startX = -halfL - flameLen,
                endX = -halfL + 2f
            )
        )
    }

    // 6. Sculpted Superbike Fairing & Fuel Tank (shifted by lean)
    val fairingPath = Path().apply {
        moveTo(-halfL + 5f, lateralShift * 0.4f - 4.5f)
        lineTo(5f, lateralShift * 0.65f - 7.5f)
        lineTo(halfL - 3f, lateralShift * 0.4f - 3.5f)
        quadraticTo(halfL + 4f, lateralShift * 0.4f, halfL - 3f, lateralShift * 0.4f + 3.5f)
        lineTo(5f, lateralShift * 0.65f + 7.5f)
        lineTo(-halfL + 5f, lateralShift * 0.4f + 4.5f)
        close()
    }
    drawPath(
        path = fairingPath,
        brush = Brush.verticalGradient(
            colors = listOf(paint.primaryColor, paint.metallicHighlight, paint.primaryColor),
            startY = -10f + lateralShift,
            endY = 10f + lateralShift
        )
    )

    // MotoGP Aero Winglets
    if (aeroLevel >= 1) {
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(12f, lateralShift * 0.55f - 10.5f),
            size = Size(8f, 21f),
            cornerRadius = CornerRadius(2f, 2f)
        )
    }

    // Windscreen + LED Nose + Brake Tail
    drawCircle(
        color = Color(0xFFE0F2FE),
        radius = 2.6f,
        center = Offset(halfL - 2f, lateralShift * 0.4f)
    )
    drawCircle(
        color = if (isBraking) Color(0xFFFF1744) else Color(0xFF991B1B),
        radius = if (isBraking) 4.2f else 2.5f,
        center = Offset(-halfL + 5f, lateralShift * 0.4f)
    )

    // 7. Rider Torso & Full-Face Helmet Leaning Into Apex
    val riderY = lateralShift * 1.15f
    // Rider leather shoulders
    drawRoundRect(
        color = Color(0xFF111827),
        topLeft = Offset(-12f, riderY - 7f),
        size = Size(16f, 14f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    // Knee slider out on deep lean
    if (abs(leanAngleDeg) > 16f) {
        val kneeSide = if (leanAngleDeg > 0f) 1f else -1f
        drawCircle(
            color = paint.accentColor,
            radius = 3.2f,
            center = Offset(2f, riderY + kneeSide * 9f)
        )
    }
    // Rider Helmet with Visor
    drawCircle(
        color = paint.accentColor,
        radius = 6.2f,
        center = Offset(3f, riderY)
    )
    drawCircle(
        color = Color(0xFF0F172A),
        radius = 3.5f,
        center = Offset(6f, riderY)
    )
}
