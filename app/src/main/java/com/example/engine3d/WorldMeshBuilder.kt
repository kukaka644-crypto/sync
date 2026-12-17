package com.example.engine3d

import androidx.compose.ui.graphics.Color
import com.example.engine.PropKind
import com.example.engine.WorldMapData
import com.example.model.LightingMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

const val WORLD_TO_3D = 0.08f

data class World3DMeshes(
    val skyDomeMesh: GlMesh,
    val horizonMesh: GlMesh,
    val terrainMesh: GlMesh,
    val roadMesh: GlMesh,
    val curbMesh: GlMesh,
    val propsMesh: GlMesh,
    val facadeMesh: GlMesh,
    val billboardMesh: GlMesh,
    val neonGateMesh: GlMesh
)

data class GarageStageMeshes(
    val skyDomeMesh: GlMesh,
    val floorMesh: GlMesh,
    val turntableMesh: GlMesh,
    val propsMesh: GlMesh,
    val billboardMesh: GlMesh,
    val neonRingMesh: GlMesh
)

object WorldMeshBuilder {

    fun buildGarageStage(): GarageStageMeshes {
        val sky = MeshBuilder(640)
        sky.addSkyDome(
            radius = 90f,
            horizonColor = Color(0xFF161D2B),
            midSkyColor = Color(0xFF0C101A),
            zenithColor = Color(0xFF05070C)
        )

        val floor = MeshBuilder(80)
        // UV-mapped dark slate studio floor (rendered blended over live planar reflection!)
        floor.addQuadUV(
            -36f, 0f, 36f, 0f, 16f,
            36f, 0f, 36f, 16f, 16f,
            36f, 0f, -36f, 16f, 0f,
            -36f, 0f, -36f, 0f, 0f,
            Color(0xFF283040)
        )

        val turntable = MeshBuilder(240)
        // Ultra-low-profile brushed slate showroom plinth so car sits tight to reflective floor
        turntable.addCylinderY(0f, 0.004f, 0f, 3.65f, 3.50f, 0.035f, 44, Color(0xFF1E2636), Color(0xFF131823))

        // Studio Garage Architectural Pillars, Overhead Softbox Trusses, Glass Bay & Tool Chests
        val props = MeshBuilder(420)
        val wallColor = Color(0xFF121722)
        val pillarColor = Color(0xFF1E2738)
        for (x in listOf(-11f, -5.8f, 5.8f, 11f)) {
            props.addBox(x, 3.8f, -10.5f, 0.65f, 7.6f, 0.65f, pillarColor)
            props.addBox(x, 3.8f, 10.5f, 0.65f, 7.6f, 0.65f, pillarColor)
        }
        // Studio back wall + overhead lighting trusses
        props.addBox(0f, 3.8f, -11.4f, 24f, 7.6f, 0.5f, wallColor)
        props.addBox(0f, 6.9f, -10.2f, 22f, 0.45f, 0.65f, pillarColor)
        props.addBox(0f, 6.9f, 0f, 17f, 0.30f, 0.65f, wallColor)

        // Pit bay tool chest & tire stacks
        props.addBox(-7.8f, 0.72f, -8.8f, 2.3f, 1.44f, 0.85f, Color(0xFFB91C1C), Color(0xFF334155), Color(0xFF991B1B))
        props.addCylinderY(7.4f, 0f, -8.6f, 0.55f, 0.55f, 1.45f, 14, Color(0xFF12151C), Color(0xFF1D222E))

        // Garage Showroom Event Posters on studio wall
        val billboards = MeshBuilder(40)
        billboards.addQuadUV(
            -4.2f, 4.4f, -11.08f, 0f, 0f,
            -0.6f, 4.4f, -11.08f, 1f, 0f,
            -0.6f, 2.2f, -11.08f, 1f, 1f,
            -4.2f, 2.2f, -11.08f, 0f, 1f,
            Color.White
        )
        billboards.addQuadUV(
            0.8f, 4.4f, -11.08f, 0f, 0f,
            4.4f, 4.4f, -11.08f, 1f, 0f,
            4.4f, 2.2f, -11.08f, 1f, 1f,
            0.8f, 2.2f, -11.08f, 0f, 1f,
            Color.White
        )

        val neon = MeshBuilder(280)
        val steps = 44
        for (i in 0 until steps) {
            val a0 = (i * 2.0 * PI / steps).toFloat()
            val a1 = ((i + 1) * 2.0 * PI / steps).toFloat()
            // Subtle crisp white-cyan turntable hairline ring
            val rIn = 3.44f
            val rOut = 3.50f
            neon.addQuad(
                cos(a0) * rIn, 0.042f, sin(a0) * rIn,
                cos(a1) * rIn, 0.042f, sin(a1) * rIn,
                cos(a1) * rOut, 0.042f, sin(a1) * rOut,
                cos(a0) * rOut, 0.042f, sin(a0) * rOut,
                Color(0xFF38BDF8)
            )
            // Outer subtle silver-slate studio perimeter line
            val cIn = 4.95f
            val cOut = 4.99f
            neon.addQuad(
                cos(a0) * cIn, 0.015f, sin(a0) * cIn,
                cos(a1) * cIn, 0.015f, sin(a1) * cIn,
                cos(a1) * cOut, 0.015f, sin(a1) * cOut,
                cos(a0) * cOut, 0.015f, sin(a0) * cOut,
                Color(0xFF64748B)
            )
        }
        // Studio overhead softbox light strips (bright white/cyan studio ceiling banks)
        neon.addBox(0f, 6.72f, 0f, 9.2f, 0.08f, 0.36f, Color(0xFFF1F5F9))
        neon.addBox(-3.6f, 6.72f, 2.2f, 6.4f, 0.08f, 0.24f, Color(0xFFE0F2FE))
        neon.addBox(3.6f, 6.72f, -2.2f, 6.4f, 0.08f, 0.24f, Color(0xFFE0F2FE))
        neon.addBox(0f, 6.6f, -9.8f, 14f, 0.12f, 0.14f, Color(0xFF38BDF8))
        neon.addBox(-5.8f, 3.6f, -10.1f, 0.10f, 5.6f, 0.10f, Color(0xFFE11D48))
        neon.addBox(5.8f, 3.6f, -10.1f, 0.10f, 5.6f, 0.10f, Color(0xFFE11D48))

        return GarageStageMeshes(
            skyDomeMesh = sky.buildBuffer(),
            floorMesh = floor.buildBuffer(),
            turntableMesh = turntable.buildBuffer(),
            propsMesh = props.buildBuffer(),
            billboardMesh = billboards.buildBuffer(),
            neonRingMesh = neon.buildBuffer()
        )
    }

    fun buildWorld(world: WorldMapData, lightingMode: LightingMode): World3DMeshes {
        val w3 = world.worldWidth * WORLD_TO_3D
        val h3 = world.worldHeight * WORLD_TO_3D
        val cx = w3 * 0.5f
        val cz = h3 * 0.5f

        // 1. Atmospheric Sky Dome + Sun/Moon Glow
        val sky = MeshBuilder(640)
        val (horizonCol, midCol, zenithCol) = when (lightingMode) {
            LightingMode.DAY -> Triple(Color(0xFFAAD4F5), Color(0xFF4791DB), Color(0xFF174E96))
            LightingMode.DUSK -> Triple(Color(0xFFEB7D4B), Color(0xFF6B3A69), Color(0xFF161A38))
            LightingMode.NIGHT -> Triple(Color(0xFF192642), Color(0xFF0A1120), Color(0xFF03060C))
        }
        sky.addSkyDome(radius = 420f, horizonColor = horizonCol, midSkyColor = midCol, zenithColor = zenithCol)
        val sunColor = when (lightingMode) {
            LightingMode.DAY -> Color(0xFFFFF7CC)
            LightingMode.DUSK -> Color(0xFFFFA952)
            LightingMode.NIGHT -> Color(0xFFD6E8FF)
        }
        val sunY = if (lightingMode == LightingMode.DUSK) 62f else 132f
        sky.addBox(240f, sunY, -290f, 36f, 36f, 4f, sunColor)

        // 2. Distant Horizon Mountain Peaks & Skyline Ring
        val horizon = MeshBuilder(420)
        val mountainCol = when (lightingMode) {
            LightingMode.DAY -> Color(0xFF3E5870)
            LightingMode.DUSK -> Color(0xFF37273D)
            LightingMode.NIGHT -> Color(0xFF0D1422)
        }
        val ringDist = maxOf(w3, h3) * 0.82f + 95f
        val peaks = 36
        for (i in 0 until peaks) {
            val a0 = (i * 2.0 * PI / peaks).toFloat()
            val a1 = ((i + 1) * 2.0 * PI / peaks).toFloat()
            val aMid = (a0 + a1) * 0.5f
            val peakH = 26f + ((i * 37) % 34).toFloat()
            val x0 = cx + cos(a0) * ringDist; val z0 = cz + sin(a0) * ringDist
            val x1 = cx + cos(a1) * ringDist; val z1 = cz + sin(a1) * ringDist
            val xm = cx + cos(aMid) * (ringDist - 6f); val zm = cz + sin(aMid) * (ringDist - 6f)
            horizon.addTriangle(x0, -2f, z0, xm, peakH, zm, x1, -2f, z1, mountainCol)
        }

        // 3. UV-Tiled Terrain, Sandy Coast & Shimmering Ocean
        val terrain = MeshBuilder(120)
        val grassColor = when (lightingMode) {
            LightingMode.DAY -> Color(0xFF2D5A38)
            LightingMode.DUSK -> Color(0xFF213C35)
            LightingMode.NIGHT -> Color(0xFF101B24)
        }
        val shore3 = world.oceanShoreX?.let { it * WORLD_TO_3D }
        val landWidth = shore3 ?: (w3 + 120f)
        terrain.addQuadUV(
            -120f, 0f, h3 + 120f, 0f, 28f,
            landWidth, 0f, h3 + 120f, 28f, 28f,
            landWidth, 0f, -120f, 28f, 0f,
            -120f, 0f, -120f, 0f, 0f,
            grassColor
        )
        if (shore3 != null) {
            val sandColor = if (lightingMode == LightingMode.NIGHT) Color(0xFF332E24) else Color(0xFFCBB186)
            terrain.addQuadUV(
                shore3 - 10f, 0.015f, h3 + 120f, 0f, 24f,
                shore3 + 2.5f, 0.015f, h3 + 120f, 2f, 24f,
                shore3 + 2.5f, 0.015f, -120f, 2f, 0f,
                shore3 - 10f, 0.015f, -120f, 0f, 0f,
                sandColor
            )
            val oceanColor = when (lightingMode) {
                LightingMode.DAY -> Color(0xFF0284C7)
                LightingMode.DUSK -> Color(0xFF15466B)
                LightingMode.NIGHT -> Color(0xFF05182E)
            }
            terrain.addQuadUV(
                shore3 + 2.5f, -0.04f, h3 + 120f, 0f, 24f,
                w3 + 160f, -0.04f, h3 + 120f, 20f, 24f,
                w3 + 160f, -0.04f, -120f, 20f, 0f,
                shore3 + 2.5f, -0.04f, -120f, 0f, 0f,
                oceanColor
            )
        }

        // 4. UV-Mapped Asphalt Roads + Sidewalks + Guardrails + Streetlights + Turn Chevrons
        val road = MeshBuilder(world.roadSegments.size * 12 + 120)
        val curbAndRail = MeshBuilder(world.roadSegments.size * 64 + 420)
        val neon = MeshBuilder(640)
        val billboardsMb = MeshBuilder(240)
        val asphaltTint = when (lightingMode) {
            LightingMode.DAY -> Color(0xFFD8E0EA)
            LightingMode.DUSK -> Color(0xFFC2C8D6)
            LightingMode.NIGHT -> Color(0xFF8C94A6)
        }
        val shoulderColor = Color(0xFF3E485A)
        val railColor = Color(0xFF94A3B8)
        val poleColor = Color(0xFF334155)

        world.driftArenaCenter?.let { c ->
            val ax = c.x * WORLD_TO_3D
            val az = c.y * WORLD_TO_3D
            val r = world.driftArenaRadius * WORLD_TO_3D
            road.addCylinderY(ax, 0.01f, az, r, r, 0.03f, 32, shoulderColor, Color(0xFF384152))
        }

        var vCursor = 0f
        for ((idx, seg) in world.roadSegments.withIndex()) {
            val x1 = seg.p1.x * WORLD_TO_3D
            val z1 = seg.p1.y * WORLD_TO_3D
            val x2 = seg.p2.x * WORLD_TO_3D
            val z2 = seg.p2.y * WORLD_TO_3D
            val dx = x2 - x1
            val dz = z2 - z1
            val len = hypot(dx, dz)
            if (len < 0.01f) continue
            val nx = -dz / len
            val nz = dx / len
            val hw = seg.halfWidth * WORLD_TO_3D
            val curbHw = hw + 1.35f

            val ex = (dx / len) * 0.55f
            val ez = (dz / len) * 0.55f
            val v0 = vCursor
            val v1 = vCursor + (len / 7.5f)
            vCursor = v1

            val curbColor = if (seg.isCurvedApex) {
                if (idx % 2 == 0) Color(0xFFEF4444) else Color(0xFFF8FAFC)
            } else {
                shoulderColor
            }
            curbAndRail.addQuad(
                x1 - ex + nx * curbHw, 0.025f, z1 - ez + nz * curbHw,
                x2 + ex + nx * curbHw, 0.025f, z2 + ez + nz * curbHw,
                x2 + ex - nx * curbHw, 0.025f, z2 + ez - nz * curbHw,
                x1 - ex - nx * curbHw, 0.025f, z1 - ez - nz * curbHw,
                curbColor
            )

            road.addQuadUV(
                x1 - ex + nx * hw, 0.045f, z1 - ez + nz * hw, 0f, v0,
                x2 + ex + nx * hw, 0.045f, z2 + ez + nz * hw, 0f, v1,
                x2 + ex - nx * hw, 0.045f, z2 + ez - nz * hw, 1f, v1,
                x1 - ex - nx * hw, 0.045f, z1 - ez - nz * hw, 1f, v0,
                asphaltTint
            )

            val railDist = curbHw + 0.55f
            val mxL = (x1 + x2) * 0.5f + nx * railDist
            val mzL = (z1 + z2) * 0.5f + nz * railDist
            val mxR = (x1 + x2) * 0.5f - nx * railDist
            val mzR = (z1 + z2) * 0.5f - nz * railDist

            if (seg.isCurvedApex && idx % 2 == 0) {
                // Guardrail posts + glowing turn chevron markers
                curbAndRail.addBox(mxL, 0.45f, mzL, 0.32f, 0.78f, 0.32f, railColor)
                curbAndRail.addBox(mxR, 0.45f, mzR, 0.32f, 0.78f, 0.32f, railColor)
                neon.addBox(mxL, 0.92f, mzL, 0.48f, 0.24f, 0.48f, Color(0xFF00E5FF))
                neon.addBox(mxR, 0.92f, mzR, 0.48f, 0.24f, 0.48f, Color(0xFFE11D48))
            } else if (idx % 5 == 0) {
                // Curved Boulevard Streetlights with overhanging arms & lit lamp heads
                curbAndRail.addBox(mxL, 2.5f, mzL, 0.22f, 5.0f, 0.22f, poleColor)
                curbAndRail.addBox(mxR, 2.5f, mzR, 0.22f, 5.0f, 0.22f, poleColor)
                val armLx = mxL - nx * 0.85f
                val armLz = mzL - nz * 0.85f
                val armRx = mxR + nx * 0.85f
                val armRz = mzR + nz * 0.85f
                curbAndRail.addBox((mxL + armLx) * 0.5f, 4.95f, (mzL + armLz) * 0.5f, 1.4f, 0.14f, 0.14f, poleColor)
                curbAndRail.addBox((mxR + armRx) * 0.5f, 4.95f, (mzR + armRz) * 0.5f, 1.4f, 0.14f, 0.14f, poleColor)
                neon.addBox(armLx, 4.86f, armLz, 0.55f, 0.14f, 0.45f, Color(0xFFE0F7FA))
                neon.addBox(armRx, 4.86f, armRz, 0.55f, 0.14f, 0.45f, Color(0xFFE0F7FA))

                // Vertical colorful street banners every 10 segments (like Race Max Pro boulevard)
                if (idx % 10 == 0) {
                    val bannerCol = if (idx % 20 == 0) Color(0xFFE11D48) else Color(0xFF00E5FF)
                    neon.addBox(mxL - nx * 0.45f, 3.2f, mzL - nz * 0.45f, 0.45f, 1.35f, 0.14f, bannerCol)
                }
            }

            // Overhead Highway Billboards every 34 segments along straights
            if (idx > 6 && idx % 34 == 0 && !seg.isCurvedApex) {
                val bx = (x1 + x2) * 0.5f - nx * (railDist + 2.8f)
                val bz = (z1 + z2) * 0.5f - nz * (railDist + 2.8f)
                curbAndRail.addBox(bx, 3.6f, bz, 0.55f, 7.2f, 0.55f, Color(0xFF1E293B))
                val fw = 4.6f
                val bx0 = bx - nx * fw
                val bz0 = bz - nz * fw
                val bx1 = bx + nx * fw
                val bz1 = bz + nz * fw
                // Double-sided UV billboard sign
                billboardsMb.addQuadUV(
                    bx0, 8.2f, bz0, 0f, 0f,
                    bx1, 8.2f, bz1, 1f, 0f,
                    bx1, 4.8f, bz1, 1f, 1f,
                    bx0, 4.8f, bz0, 0f, 1f,
                    Color.White
                )
                billboardsMb.addQuadUV(
                    bx1, 8.2f, bz1, 0f, 0f,
                    bx0, 8.2f, bz0, 1f, 0f,
                    bx0, 4.8f, bz0, 1f, 1f,
                    bx1, 4.8f, bz1, 0f, 1f,
                    Color.White
                )
            }
        }

        // Start/Finish Checkered Strip & 3D Timing Gantry
        if (world.isClosedCircuit) {
            val sx = world.startPosition.x * WORLD_TO_3D
            val sz = world.startPosition.y * WORLD_TO_3D
            val hw = world.roadHalfWidth * WORLD_TO_3D
            val h = world.startHeadingRad
            val fx = cos(h)
            val fz = sin(h)
            val rx = -fz
            val rz = fx

            val stripes = 12
            val stripeW = (hw * 2f) / stripes
            for (i in 0 until stripes) {
                val o0 = -hw + i * stripeW
                val o1 = o0 + stripeW
                val c = if (i % 2 == 0) Color.White else Color(0xFF0F172A)
                curbAndRail.addQuad(
                    sx + rx * o0 - fx * 0.9f, 0.06f, sz + rz * o0 - fz * 0.9f,
                    sx + rx * o1 - fx * 0.9f, 0.06f, sz + rz * o1 - fz * 0.9f,
                    sx + rx * o1 + fx * 0.9f, 0.06f, sz + rz * o1 + fz * 0.9f,
                    sx + rx * o0 + fx * 0.9f, 0.06f, sz + rz * o0 + fz * 0.9f,
                    c
                )
            }

            val gxL = sx - rx * (hw + 1.4f)
            val gzL = sz - rz * (hw + 1.4f)
            val gxR = sx + rx * (hw + 1.4f)
            val gzR = sz + rz * (hw + 1.4f)
            curbAndRail.addBox(gxL, 3.4f, gzL, 0.9f, 6.8f, 0.9f, Color(0xFF1E293B))
            curbAndRail.addBox(gxR, 3.4f, gzR, 0.9f, 6.8f, 0.9f, Color(0xFF1E293B))
            val midX = (gxL + gxR) * 0.5f
            val midZ = (gzL + gzR) * 0.5f
            val barHalf = hw + 1.8f
            billboardsMb.addQuadUV(
                midX - rx * barHalf, 7.2f, midZ - rz * barHalf, 0f, 0f,
                midX + rx * barHalf, 7.2f, midZ + rz * barHalf, 1f, 0f,
                midX + rx * barHalf, 5.2f, midZ + rz * barHalf, 1f, 1f,
                midX - rx * barHalf, 5.2f, midZ - rz * barHalf, 0f, 1f,
                Color.White
            )
            billboardsMb.addQuadUV(
                midX + rx * barHalf, 7.2f, midZ + rz * barHalf, 0f, 0f,
                midX - rx * barHalf, 7.2f, midZ - rz * barHalf, 1f, 0f,
                midX - rx * barHalf, 5.2f, midZ - rz * barHalf, 1f, 1f,
                midX + rx * barHalf, 5.2f, midZ + rz * barHalf, 0f, 1f,
                Color.White
            )
        }

        // 3D Speed Trap Laser Portals
        for (trap in world.speedTraps) {
            val tx = trap.position.x * WORLD_TO_3D
            val tz = trap.position.y * WORLD_TO_3D
            neon.addCylinderY(tx - 6.5f, 0f, tz, 0.38f, 0.28f, 5.0f, 8, Color(0xFF00E5FF))
            neon.addCylinderY(tx + 6.5f, 0f, tz, 0.38f, 0.28f, 5.0f, 8, Color(0xFF00E5FF))
            neon.addBox(tx, 5.0f, tz, 13.6f, 0.50f, 0.50f, Color(0xFF00E5FF))
        }

        // 5. Rich 3D World Scenery Props + UV-Mapped Lit Buildings
        val propsMb = MeshBuilder(world.props.size * 64 + 120)
        val facadeMb = MeshBuilder(360)
        for ((idx, prop) in world.props.withIndex()) {
            val px = prop.position.x * WORLD_TO_3D
            val pz = prop.position.y * WORLD_TO_3D
            val r = prop.radius * WORLD_TO_3D
            when (prop.kind) {
                PropKind.PINE_TREE -> {
                    propsMb.addCylinderY(px, 0f, pz, 0.42f, 0.24f, 2.2f, 6, Color(0xFF5C3A21))
                    val leaf = if (lightingMode == LightingMode.NIGHT) Color(0xFF103322) else Color(0xFF1B6E3A)
                    val leafTop = if (lightingMode == LightingMode.NIGHT) Color(0xFF15422B) else Color(0xFF228B48)
                    propsMb.addCylinderY(px, 1.7f, pz, r * 1.02f, 0.25f, 3.4f, 8, leaf)
                    propsMb.addCylinderY(px, 3.6f, pz, r * 0.80f, 0.18f, 3.2f, 8, leafTop)
                    propsMb.addCylinderY(px, 5.5f, pz, r * 0.52f, 0.05f, 2.6f, 8, leafTop)
                }
                PropKind.PALM_TREE -> {
                    propsMb.addCylinderY(px, 0f, pz, 0.38f, 0.20f, 6.8f, 6, Color(0xFF7A5638))
                    val frond = if (lightingMode == LightingMode.NIGHT) Color(0xFF155E34) else Color(0xFF22C55E)
                    propsMb.addCylinderY(px, 6.4f, pz, r * 1.05f, 0.22f, 1.1f, 7, frond)
                    propsMb.addCylinderY(px, 7.1f, pz, r * 0.72f, 0.10f, 1.2f, 7, frond)
                }
                PropKind.GRANDSTAND -> {
                    propsMb.addBox(px, 1.8f, pz, r * 1.9f, 3.6f, 5.8f, Color(0xFF2E3A4D))
                    propsMb.addBox(px, 3.9f, pz, r * 2.0f, 0.45f, 6.2f, Color(0xFFE11D48))
                    if (lightingMode != LightingMode.DAY) {
                        neon.addBox(px, 5.6f, pz, 0.8f, 0.4f, 3.8f, Color(0xFFE0F2FE))
                    }
                }
                PropKind.BUILDING -> {
                    val towerH = if (r < 8.0f) 9.5f + ((idx * 5) % 9).toFloat() else 19f + ((idx * 11) % 18).toFloat()
                    val bw = r * 1.45f
                    val bd = r * 1.45f
                    val tint = when (lightingMode) {
                        LightingMode.DAY -> Color(0xFFD6DFEE)
                        LightingMode.DUSK -> Color(0xFFC4CAE0)
                        LightingMode.NIGHT -> Color(0xFFAEC0E0)
                    }
                    addUvBuilding(facadeMb, px, pz, bw, towerH, bd, tint)
                    // Storefront rooftop accent light strip
                    neon.addBox(
                        px,
                        towerH + 0.25f,
                        pz,
                        bw * 0.96f,
                        0.34f,
                        bd * 0.96f,
                        if (idx % 2 == 0) Color(0xFF00E5FF) else Color(0xFFE11D48)
                    )
                }
                PropKind.ROCK_OUTCROP -> {
                    propsMb.addCylinderY(px, 0f, pz, r * 1.0f, r * 0.45f, r * 1.25f, 7, Color(0xFF5A687A))
                }
            }
        }

        return World3DMeshes(
            skyDomeMesh = sky.buildBuffer(),
            horizonMesh = horizon.buildBuffer(),
            terrainMesh = terrain.buildBuffer(),
            roadMesh = road.buildBuffer(),
            curbMesh = curbAndRail.buildBuffer(),
            propsMesh = propsMb.buildBuffer(),
            facadeMesh = facadeMb.buildBuffer(),
            billboardMesh = billboardsMb.buildBuffer(),
            neonGateMesh = neon.buildBuffer()
        )
    }

    private fun addUvBuilding(
        mb: MeshBuilder,
        cx: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        tint: Color
    ) {
        val hx = sx * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val z0 = cz - hz; val z1 = cz + hz
        val uRep = (sx / 6f).coerceIn(1f, 3f)
        val vRep = (sy / 8f).coerceIn(1f, 4f)
        // Roof
        mb.addQuad(x0, sy, z1, x1, sy, z1, x1, sy, z0, x0, sy, z0, Color(0xFF1E293B))
        // Front (+Z)
        mb.addQuadUV(x0, 0f, z1, 0f, vRep, x1, 0f, z1, uRep, vRep, x1, sy, z1, uRep, 0f, x0, sy, z1, 0f, 0f, tint)
        // Back (-Z)
        mb.addQuadUV(x1, 0f, z0, 0f, vRep, x0, 0f, z0, uRep, vRep, x0, sy, z0, uRep, 0f, x1, sy, z0, 0f, 0f, tint)
        // Right (+X)
        mb.addQuadUV(x1, 0f, z1, 0f, vRep, x1, 0f, z0, uRep, vRep, x1, sy, z0, uRep, 0f, x1, sy, z1, 0f, 0f, tint)
        // Left (-X)
        mb.addQuadUV(x0, 0f, z0, 0f, vRep, x0, 0f, z1, uRep, vRep, x0, sy, z1, uRep, 0f, x0, sy, z0, 0f, 0f, tint)
    }
}
