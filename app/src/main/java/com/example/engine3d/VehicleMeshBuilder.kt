package com.example.engine3d

import androidx.compose.ui.graphics.Color
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class Vehicle3DMeshSet(
    val isBike: Boolean,
    val chassisMesh: GlMesh,
    val glassMesh: GlMesh,
    val wheelMesh: GlMesh,
    val frontWheelPos: List<Triple<Float, Float, Float>>,
    val rearWheelPos: List<Triple<Float, Float, Float>>,
    val flameMesh: GlMesh,
    val exhaustOffsets: List<Triple<Float, Float, Float>>,
    val underglowMesh: GlMesh?,
    val brakeLightMesh: GlMesh,
    val headlightMesh: GlMesh,
    val shadowQuadMesh: GlMesh,
    val headlightConeMesh: GlMesh
)

/**
 * Builds sleek, smooth-shaded 3D supercars & superbikes in local vehicle space:
 * +Z = forward, +Y = up, +X = right. Ground sits at Y = 0.
 */
object VehicleMeshBuilder {

    fun build(
        spec: VehicleSpec,
        paint: PaintFinish,
        rim: RimStyle,
        aeroLevel: Int,
        underglow: UnderglowOption
    ): Vehicle3DMeshSet {
        return if (spec.category == VehicleCategory.CAR) {
            buildCar(spec, paint, rim, aeroLevel, underglow)
        } else {
            buildSuperbike(spec, paint, rim, aeroLevel, underglow)
        }
    }

    private fun buildCar(
        spec: VehicleSpec,
        paint: PaintFinish,
        rim: RimStyle,
        aeroLevel: Int,
        underglow: UnderglowOption
    ): Vehicle3DMeshSet {
        val body = MeshBuilder(960)
        val glass = MeshBuilder(240)
        val primary = paint.primaryColor
        val accent = paint.accentColor
        val shine = paint.metallicHighlight
        val darkCarbon = Color(0xFF0E121A)
        val darkMetal = Color(0xFF1D2432)
        val chrome = Color(0xFFCBD5E1)
        val windowGlass = Color(0xFF0C1829)

        val isWidebody = spec.id == "drift_king_s15" || spec.id == "apex_venom"
        val isHypercar = spec.id == "apex_venom" || spec.id == "stradale_v8"
        val w = if (isWidebody) 1.05f else 0.97f
        val rearW = w * (if (isHypercar) 1.05f else 1.01f)
        val halfL = 2.34f

        // 12-Station smooth-shaded hypercar/GT hull (rear -Z -> front +Z)
        val hullStations = listOf(
            // Rear diffuser / tail edge
            BodyStation(-halfL, 0.22f, 0.56f, 0.77f, rearW * 0.78f, rearW * 0.89f, rearW * 0.75f, darkCarbon, primary, shine),
            // Rear tail shoulder
            BodyStation(-2.06f, 0.19f, 0.60f, 0.83f, rearW * 0.91f, rearW * 0.98f, rearW * 0.84f, darkCarbon, primary, shine),
            // Muscular rear wheel haunch peak
            BodyStation(-1.58f, 0.18f, 0.63f, 0.86f, rearW * 0.96f, rearW * 1.03f, rearW * 0.87f, darkCarbon, primary, shine),
            // Rear quarter intake taper
            BodyStation(-1.05f, 0.16f, 0.58f, 0.81f, w * 0.93f, w * 0.97f, w * 0.82f, darkCarbon, primary, primary),
            // Sculpted mid-door waist
            BodyStation(-0.35f, 0.15f, 0.51f, 0.74f, w * 0.91f, w * 0.90f, w * 0.82f, darkCarbon, primary, primary),
            // Forward door / A-pillar base
            BodyStation(0.45f, 0.16f, 0.53f, 0.74f, w * 0.92f, w * 0.93f, w * 0.82f, darkCarbon, primary, primary),
            // Front fender swell
            BodyStation(1.02f, 0.17f, 0.57f, 0.76f, w * 0.95f, w * 0.98f, w * 0.82f, darkCarbon, primary, shine),
            // Front wheel arch crest
            BodyStation(1.52f, 0.18f, 0.54f, 0.71f, w * 0.94f, w * 0.97f, w * 0.79f, darkCarbon, primary, shine),
            // Sleek sloped hood drop
            BodyStation(1.92f, 0.17f, 0.45f, 0.59f, w * 0.88f, w * 0.90f, w * 0.72f, darkCarbon, primary, shine),
            // Low front nose cone
            BodyStation(2.18f, 0.16f, 0.36f, 0.45f, w * 0.80f, w * 0.78f, w * 0.60f, darkCarbon, primary, primary),
            // Razor front splitter tip
            BodyStation(halfL, 0.15f, 0.27f, 0.33f, w * 0.70f, w * 0.65f, w * 0.46f, darkCarbon, darkMetal, darkCarbon)
        )
        body.addLoftedBody(hullStations, smoothNormals = true)

        // Recessed front honeycomb radiator intake & side air intake scoops
        body.addBox(0f, 0.28f, halfL - 0.04f, w * 1.04f, 0.14f, 0.08f, darkCarbon)
        body.addBox(-w * 0.93f, 0.43f, -0.74f, 0.06f, 0.20f, 0.58f, darkCarbon, darkCarbon, accent)
        body.addBox(w * 0.93f, 0.43f, -0.74f, 0.06f, 0.20f, 0.58f, darkCarbon, darkCarbon, accent)

        // Sculpted hood vent / center racing livery crest
        if (spec.id == "apex_venom" || spec.id == "vortex_gtr" || spec.id == "stradale_v8") {
            body.addTaperedBox(
                -0.25f, 0.25f, 0.88f, 1.98f, 0.68f,
                -0.19f, 0.19f, 0.96f, 1.90f, 0.73f,
                darkCarbon, accent
            )
        }

        // Sleek 6-Station Teardrop Glass Canopy (high gloss & environment reflection)
        val cabRearZ = if (isHypercar) -1.42f else -1.18f
        val cabFrontZ = if (isHypercar) 1.02f else 0.88f
        val roofH = if (isHypercar) 1.08f else 1.16f
        val roofColor = if (isHypercar) darkCarbon else primary
        val canopyStations = listOf(
            BodyStation(cabRearZ, 0.79f, 0.83f, 0.86f, w * 0.68f, w * 0.60f, w * 0.48f, windowGlass, windowGlass, darkCarbon),
            BodyStation(-0.85f, 0.78f, 0.92f, roofH * 0.93f, w * 0.73f, w * 0.63f, w * 0.51f, windowGlass, windowGlass, roofColor),
            BodyStation(-0.35f, 0.75f, 0.98f, roofH, w * 0.76f, w * 0.64f, w * 0.52f, windowGlass, windowGlass, roofColor),
            BodyStation(0.22f, 0.74f, 0.97f, roofH, w * 0.75f, w * 0.63f, w * 0.51f, windowGlass, windowGlass, roofColor),
            BodyStation(0.66f, 0.73f, 0.86f, 0.92f, w * 0.73f, w * 0.61f, w * 0.50f, windowGlass, windowGlass, windowGlass),
            BodyStation(cabFrontZ, 0.70f, 0.73f, 0.75f, w * 0.69f, w * 0.58f, w * 0.46f, windowGlass, windowGlass, windowGlass)
        )
        glass.addLoftedBody(canopyStations, smoothNormals = true)

        // Hypercar dorsal roof scoop
        if (spec.id == "apex_venom") {
            body.addTaperedBox(-0.12f, 0.12f, -0.92f, 0.05f, roofH - 0.02f, -0.07f, 0.07f, -0.84f, -0.04f, roofH + 0.12f, darkCarbon, accent)
        }

        // Low-slung Carbon Side Skirts (accent trim)
        body.addBox(-w * 0.95f, 0.16f, -0.02f, 0.07f, 0.06f, 2.05f, darkCarbon, accent, darkCarbon)
        body.addBox(w * 0.95f, 0.16f, -0.02f, 0.07f, 0.06f, 2.05f, darkCarbon, accent, darkCarbon)

        // Swept Aerodynamic Side Mirrors
        body.addBox(-w * 0.84f, 0.80f, 0.54f, 0.20f, 0.055f, 0.12f, darkCarbon, shine, accent)
        body.addBox(w * 0.84f, 0.80f, 0.54f, 0.20f, 0.055f, 0.12f, darkCarbon, shine, accent)

        // Aggressive Rear Diffuser Strakes + Quad Chrome Exhaust Tips
        for (fx in listOf(-0.44f, -0.18f, 0.18f, 0.44f)) {
            body.addBox(fx, 0.22f, -halfL + 0.02f, 0.035f, 0.16f, 0.18f, darkMetal)
        }
        for (ex in listOf(-0.54f, -0.36f, 0.36f, 0.54f)) {
            body.addBox(ex, 0.27f, -halfL - 0.04f, 0.10f, 0.09f, 0.14f, chrome, chrome, darkCarbon)
        }

        // Front Carbon Aero Splitter Lip & Dive Canards
        val splitterW = if (aeroLevel >= 1) w * 1.94f else w * 1.72f
        val splitterDepth = if (aeroLevel >= 1) 0.24f else 0.14f
        body.addBox(0f, 0.14f, halfL + 0.04f, splitterW, 0.04f, splitterDepth, darkCarbon, accent, darkCarbon)
        if (aeroLevel >= 2) {
            body.addBox(-w * 0.92f, 0.28f, halfL - 0.16f, 0.11f, 0.04f, 0.22f, accent)
            body.addBox(w * 0.92f, 0.28f, halfL - 0.16f, 0.11f, 0.04f, 0.22f, accent)
        }

        // Sculpted Rear GT Wing
        when (aeroLevel) {
            1 -> {
                body.addBox(-0.54f, 0.90f, -halfL + 0.22f, 0.05f, 0.20f, 0.13f, darkCarbon)
                body.addBox(0.54f, 0.90f, -halfL + 0.22f, 0.05f, 0.20f, 0.13f, darkCarbon)
                body.addBox(0f, 1.01f, -halfL + 0.18f, w * 1.76f, 0.045f, 0.26f, darkCarbon, accent, darkCarbon)
            }
            2 -> {
                body.addBox(-0.56f, 0.98f, -halfL + 0.22f, 0.05f, 0.36f, 0.16f, darkCarbon)
                body.addBox(0.56f, 0.98f, -halfL + 0.22f, 0.05f, 0.36f, 0.16f, darkCarbon)
                body.addBox(0f, 1.18f, -halfL + 0.14f, w * 2.04f, 0.05f, 0.34f, darkCarbon, darkCarbon, accent)
                body.addBox(-w * 1.02f, 1.17f, -halfL + 0.14f, 0.04f, 0.24f, 0.38f, accent)
                body.addBox(w * 1.02f, 1.17f, -halfL + 0.14f, 0.04f, 0.24f, 0.38f, accent)
            }
            else -> {
                // Sleek integrated ducktail spoiler
                body.addBox(0f, 0.80f, -halfL + 0.12f, w * 1.54f, 0.055f, 0.13f, darkCarbon, shine, accent)
            }
        }

        // Detailed Multi-Spoke Alloy Wheels with Brake Rotor & Tucked Caliper
        val wheelMb = buildRacingWheel(radius = 0.37f, width = 0.28f, rim = rim)

        // Glowing Full-Width LED Taillight Bar + Twin Afterburner Brake Lamps
        val brakeMb = MeshBuilder(48)
        brakeMb.addBox(-0.62f, 0.61f, -halfL - 0.01f, 0.44f, 0.075f, 0.04f, Color(0xFFFF1744))
        brakeMb.addBox(0.62f, 0.61f, -halfL - 0.01f, 0.44f, 0.075f, 0.04f, Color(0xFFFF1744))
        brakeMb.addBox(0f, 0.61f, -halfL - 0.01f, 0.88f, 0.03f, 0.03f, Color(0xFFFF3D57))

        // Crisp Twin-Projector LED Headlights + Swept DRL Blades
        val headMb = MeshBuilder(48)
        // Dark headlight bezels
        body.addBox(-0.64f, 0.48f, halfL - 0.16f, 0.34f, 0.09f, 0.24f, darkCarbon)
        body.addBox(0.64f, 0.48f, halfL - 0.16f, 0.34f, 0.09f, 0.24f, darkCarbon)
        // Bright crisp LED beams
        headMb.addBox(-0.64f, 0.48f, halfL - 0.06f, 0.30f, 0.055f, 0.05f, Color(0xFFE0F7FA))
        headMb.addBox(0.64f, 0.48f, halfL - 0.06f, 0.30f, 0.055f, 0.05f, Color(0xFFE0F7FA))

        val glowMesh = underglow.color?.let { c ->
            MeshBuilder(12).apply {
                addQuad(
                    -w * 1.18f, 0.062f, halfL * 0.96f,
                    w * 1.18f, 0.062f, halfL * 0.96f,
                    w * 1.18f, 0.062f, -halfL * 0.96f,
                    -w * 1.18f, 0.062f, -halfL * 0.96f,
                    c
                )
            }.buildBuffer()
        }

        val shadowQuad = MeshBuilder(8).apply {
            addQuadUV(
                -w * 1.35f, 0.058f, halfL * 1.16f, 0f, 1f,
                w * 1.35f, 0.058f, halfL * 1.16f, 1f, 1f,
                w * 1.35f, 0.058f, -halfL * 1.16f, 1f, 0f,
                -w * 1.35f, 0.058f, -halfL * 1.16f, 0f, 0f,
                Color.White
            )
        }.buildBuffer()

        val headlightCone = MeshBuilder(8).apply {
            addQuadUV(
                -w * 2.3f, 0.072f, halfL + 12.5f, 0f, 0f,
                w * 2.3f, 0.072f, halfL + 12.5f, 1f, 0f,
                w * 0.72f, 0.072f, halfL + 0.1f, 1f, 1f,
                -w * 0.72f, 0.072f, halfL + 0.1f, 0f, 1f,
                Color(0xFFE0F2FE)
            )
        }.buildBuffer()

        // Dual-stage Nitro Plasma + Fiery Core Flame
        val flameMb = MeshBuilder(48)
        flameMb.addTaperedBox(-0.10f, 0.10f, -1.25f, 0f, -0.07f, -0.01f, 0.01f, -1.25f, 0f, 0.07f, Color(0xFF00E5FF), Color(0xFF38BDF8))
        flameMb.addTaperedBox(-0.05f, 0.05f, -0.78f, 0.02f, -0.04f, -0.005f, 0.005f, -0.78f, 0.02f, 0.04f, Color(0xFFFFB703), Color.White)

        return Vehicle3DMeshSet(
            isBike = false,
            chassisMesh = body.buildBuffer(),
            glassMesh = glass.buildBuffer(),
            wheelMesh = wheelMb.buildBuffer(),
            frontWheelPos = listOf(
                Triple(-w + 0.09f, 0.37f, 1.46f),
                Triple(w - 0.09f, 0.37f, 1.46f)
            ),
            rearWheelPos = listOf(
                Triple(-w + 0.09f, 0.37f, -1.48f),
                Triple(w - 0.09f, 0.37f, -1.48f)
            ),
            flameMesh = flameMb.buildBuffer(),
            exhaustOffsets = listOf(Triple(-0.45f, 0.27f, -halfL - 0.06f), Triple(0.45f, 0.27f, -halfL - 0.06f)),
            underglowMesh = glowMesh,
            brakeLightMesh = brakeMb.buildBuffer(),
            headlightMesh = headMb.buildBuffer(),
            shadowQuadMesh = shadowQuad,
            headlightConeMesh = headlightCone
        )
    }

    private fun buildSuperbike(
        spec: VehicleSpec,
        paint: PaintFinish,
        rim: RimStyle,
        aeroLevel: Int,
        underglow: UnderglowOption
    ): Vehicle3DMeshSet {
        val body = MeshBuilder(560)
        val glass = MeshBuilder(80)
        val primary = paint.primaryColor
        val accent = paint.accentColor
        val shine = paint.metallicHighlight
        val darkCarbon = Color(0xFF10141D)
        val leather = Color(0xFF1A1F2B)
        val titanium = Color(0xFFCBD5E1)

        // Sculpted Lofted Superbike Tail -> Tank -> Aero Nose
        val bikeStations = listOf(
            BodyStation(-1.14f, 0.72f, 0.84f, 0.92f, 0.08f, 0.12f, 0.09f, darkCarbon, primary, accent),
            BodyStation(-0.62f, 0.64f, 0.76f, 0.85f, 0.14f, 0.18f, 0.14f, darkCarbon, primary, leather),
            BodyStation(-0.10f, 0.42f, 0.72f, 0.98f, 0.18f, 0.26f, 0.20f, darkCarbon, primary, shine),
            BodyStation(0.45f, 0.44f, 0.76f, 1.04f, 0.20f, 0.28f, 0.21f, darkCarbon, primary, shine),
            BodyStation(0.95f, 0.56f, 0.78f, 0.96f, 0.16f, 0.22f, 0.15f, darkCarbon, primary, primary),
            BodyStation(1.28f, 0.66f, 0.76f, 0.84f, 0.09f, 0.14f, 0.08f, darkCarbon, accent, primary)
        )
        body.addLoftedBody(bikeStations, smoothNormals = true)

        // Smoked Bubble Windscreen
        glass.addTaperedBox(-0.15f, 0.15f, 0.62f, 1.18f, 0.88f, -0.10f, 0.10f, 0.55f, 0.90f, 1.16f, Color(0xFF0E1D30), Color(0xFF1B3352))

        // Engine Cases, Belly Pan, Swingarm & Titanium Exhaust
        body.addBox(0f, 0.42f, 0.05f, 0.34f, 0.34f, 0.82f, darkCarbon)
        body.addBox(0f, 0.36f, -0.52f, 0.22f, 0.12f, 0.82f, titanium)
        body.addBox(0.20f, 0.46f, -0.68f, 0.09f, 0.10f, 0.72f, titanium)

        // Gold USD Front Forks & Clip-on Handlebars
        body.addBox(-0.13f, 0.64f, 0.86f, 0.055f, 0.66f, 0.07f, Color(0xFFF59E0B))
        body.addBox(0.13f, 0.64f, 0.86f, 0.055f, 0.66f, 0.07f, Color(0xFFF59E0B))
        body.addBox(0f, 0.95f, 0.64f, 0.66f, 0.05f, 0.06f, darkCarbon)

        // MotoGP Aero Winglets
        if (aeroLevel >= 1) {
            body.addBox(0f, 0.78f, 0.96f, 0.76f, 0.045f, 0.20f, darkCarbon, accent, darkCarbon)
        }
        if (aeroLevel >= 2) {
            body.addBox(0f, 0.95f, -0.98f, 0.38f, 0.05f, 0.22f, accent)
        }

        // Articulated MotoGP Rider
        body.addBox(-0.22f, 0.70f, -0.22f, 0.12f, 0.34f, 0.46f, leather)
        body.addBox(0.22f, 0.70f, -0.22f, 0.12f, 0.34f, 0.46f, leather)
        val riderStations = listOf(
            BodyStation(-0.56f, 0.88f, 1.02f, 1.12f, 0.16f, 0.18f, 0.13f, leather, primary, accent),
            BodyStation(-0.18f, 0.96f, 1.16f, 1.32f, 0.20f, 0.23f, 0.17f, leather, leather, primary),
            BodyStation(0.16f, 1.04f, 1.22f, 1.34f, 0.18f, 0.20f, 0.14f, leather, primary, leather)
        )
        body.addLoftedBody(riderStations, smoothNormals = true)
        body.addBox(-0.26f, 1.08f, 0.38f, 0.09f, 0.10f, 0.52f, leather)
        body.addBox(0.26f, 1.08f, 0.38f, 0.09f, 0.10f, 0.52f, leather)
        body.addBox(0f, 1.44f, 0.24f, 0.27f, 0.27f, 0.33f, accent, shine, primary)
        glass.addBox(0f, 1.43f, 0.39f, 0.24f, 0.13f, 0.06f, Color(0xFF0A1424))

        val wheelMb = buildRacingWheel(radius = 0.36f, width = 0.21f, rim = rim)

        val brakeMb = MeshBuilder(16)
        brakeMb.addBox(0f, 0.88f, -1.16f, 0.20f, 0.07f, 0.05f, Color(0xFFFF1744))

        val headMb = MeshBuilder(16)
        headMb.addBox(0f, 0.78f, 1.28f, 0.24f, 0.09f, 0.05f, Color(0xFFE0F7FA))

        val glowMesh = underglow.color?.let { c ->
            MeshBuilder(12).apply {
                addQuad(-0.56f, 0.062f, 1.18f, 0.56f, 0.062f, 1.18f, 0.56f, 0.062f, -1.18f, -0.56f, 0.062f, -1.18f, c)
            }.buildBuffer()
        }

        val shadowQuad = MeshBuilder(8).apply {
            addQuadUV(
                -0.75f, 0.058f, 1.45f, 0f, 1f,
                0.75f, 0.058f, 1.45f, 1f, 1f,
                0.75f, 0.058f, -1.45f, 1f, 0f,
                -0.75f, 0.058f, -1.45f, 0f, 0f,
                Color.White
            )
        }.buildBuffer()

        val headlightCone = MeshBuilder(8).apply {
            addQuadUV(
                -1.7f, 0.072f, 12.2f, 0f, 0f,
                1.7f, 0.072f, 12.2f, 1f, 0f,
                0.45f, 0.072f, 1.35f, 1f, 1f,
                -0.45f, 0.072f, 1.35f, 0f, 1f,
                Color(0xFFE0F2FE)
            )
        }.buildBuffer()

        val flameMb = MeshBuilder(40)
        flameMb.addTaperedBox(-0.08f, 0.08f, -1.08f, 0f, -0.06f, -0.01f, 0.01f, -1.08f, 0f, 0.06f, Color(0xFF00E5FF), Color(0xFF38BDF8))
        flameMb.addTaperedBox(-0.04f, 0.04f, -0.68f, 0.02f, -0.035f, -0.005f, 0.005f, -0.68f, 0.02f, 0.035f, Color(0xFFFFB703), Color.White)

        return Vehicle3DMeshSet(
            isBike = true,
            chassisMesh = body.buildBuffer(),
            glassMesh = glass.buildBuffer(),
            wheelMesh = wheelMb.buildBuffer(),
            frontWheelPos = listOf(Triple(0f, 0.36f, 0.96f)),
            rearWheelPos = listOf(Triple(0f, 0.36f, -0.94f)),
            flameMesh = flameMb.buildBuffer(),
            exhaustOffsets = listOf(Triple(0.20f, 0.46f, -1.06f)),
            underglowMesh = glowMesh,
            brakeLightMesh = brakeMb.buildBuffer(),
            headlightMesh = headMb.buildBuffer(),
            shadowQuadMesh = shadowQuad,
            headlightConeMesh = headlightCone
        )
    }

    private fun buildRacingWheel(radius: Float, width: Float, rim: RimStyle): MeshBuilder {
        val mb = MeshBuilder(380)
        // Outer low-profile rubber tire
        mb.addCylinderX(0f, 0f, 0f, radius = radius, width = width, segments = 24, treadColor = Color(0xFF0B0E14), faceColor = Color(0xFF141922))
        // Deep metallic alloy rim barrel
        mb.addCylinderX(0f, 0f, 0f, radius = radius * 0.72f, width = width + 0.014f, segments = 22, treadColor = rim.rimColor, faceColor = Color(0xFF0A0E16))
        // Ventilated steel brake disc inside rim
        mb.addCylinderX(0f, 0f, 0f, radius = radius * 0.54f, width = width * 0.55f, segments = 16, treadColor = Color(0xFF64748B), faceColor = Color(0xFF475569))
        // Crisp center lock hub
        mb.addCylinderX(0f, 0f, 0f, radius = radius * 0.20f, width = width + 0.028f, segments = 12, treadColor = rim.rimColor, faceColor = Color(0xFFE11D48))
        // Sleek slender radial alloy spokes (8-10 crisp spokes instead of chunky blocks)
        val spokes = rim.spokeCount.coerceIn(6, 10)
        for (i in 0 until spokes) {
            val ang = (i * 2.0 * PI / spokes).toFloat()
            val cy = cos(ang) * radius * 0.42f
            val cz = sin(ang) * radius * 0.42f
            mb.addBox(0f, cy, cz, width + 0.022f, 0.026f, 0.026f, rim.rimColor)
        }
        return mb
    }
}
