package com.example

import com.example.engine.PlayerInputs
import com.example.engine.RaceSimulationEngine
import com.example.engine.WorldBuilder
import com.example.model.GameMode
import com.example.model.GarageVehicle
import com.example.model.VehicleCatalog
import com.example.model.VehicleCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RacingEngineTest {

    @Test
    fun catalogHasCarsAndBikesWithUpgradeScaling() {
        val cars = VehicleCatalog.vehicles.filter { it.category == VehicleCategory.CAR }
        val bikes = VehicleCatalog.vehicles.filter { it.category == VehicleCategory.BIKE }
        assertEquals(4, cars.size)
        assertEquals(3, bikes.size)

        val spec = VehicleCatalog.specById("vortex_gtr")
        val stock = GarageVehicle(vehicleId = spec.id, unlocked = true)
        val upgraded = stock.copy(
            engineLevel = 5L,
            turboLevel = 5L,
            tiresLevel = 5L,
            suspensionLevel = 5L,
            nitroLevel = 5L,
            aeroLevel = 2L
        )
        val stockStats = VehicleCatalog.computeEffectiveStats(spec, stock)
        val maxStats = VehicleCatalog.computeEffectiveStats(spec, upgraded)

        assertTrue(maxStats.topSpeedKmh > stockStats.topSpeedKmh)
        assertTrue(maxStats.acceleration > stockStats.acceleration)
        assertTrue(maxStats.handling > stockStats.handling)
        assertTrue(maxStats.nitroPower > stockStats.nitroPower)
    }

    @Test
    fun openWorldHasRoadsSpeedTrapsAndDriftArena() {
        val openWorld = WorldBuilder.getWorld(GameMode.OPEN_WORLD)
        assertTrue(openWorld.roadSegments.isNotEmpty())
        assertTrue(openWorld.speedTraps.size >= 4)
        assertTrue(openWorld.driftArenaCenter != null)
        assertTrue(WorldBuilder.isPointOnRoad(openWorld.startPosition, openWorld))
    }

    @Test
    fun superbikeAcceleratesAndLeansIntoTurn() {
        val world = WorldBuilder.getWorld(GameMode.OPEN_WORLD)
        val bikeSpec = VehicleCatalog.specById("kuroi_r1000")
        val stats = VehicleCatalog.computeEffectiveStats(bikeSpec, null)
        val engine = RaceSimulationEngine(
            world = world,
            playerSpec = bikeSpec,
            playerStats = stats,
            playerPaint = VehicleCatalog.paintById(bikeSpec.defaultPaintId),
            playerRim = VehicleCatalog.rims.first(),
            playerAeroLevel = 1,
            playerUnderglow = VehicleCatalog.underglows.first()
        )

        val inputs = PlayerInputs(steer = 0.85f, throttle = 1.0f, brake = 0f, nitro = true)
        repeat(60) {
            engine.step(0.016f, inputs, userSensitivity = 1f, tractionAssist = true, userZoom = 1f)
        }

        assertTrue("Bike should accelerate", engine.telemetry.speedKmh > 80)
        assertTrue("Bike should lean into right turn", abs(engine.leanAngleDeg) > 15f)
        assertTrue("Nitro should deplete when active", engine.telemetry.nitroRatio < 1.0f)
    }

    @Test
    fun meshesBuildForAllVehiclesAndWorlds() {
        val stage = com.example.engine3d.WorldMeshBuilder.buildGarageStage()
        assertTrue(stage.skyDomeMesh.vertexCount > 0)
        assertTrue(stage.floorMesh.vertexCount > 0)
        assertTrue(stage.turntableMesh.vertexCount > 0)
        assertTrue(stage.propsMesh.vertexCount > 0)
        assertTrue(stage.neonRingMesh.vertexCount > 0)

        for (spec in VehicleCatalog.vehicles) {
            val mesh = com.example.engine3d.VehicleMeshBuilder.build(
                spec = spec,
                paint = VehicleCatalog.paintById(spec.defaultPaintId),
                rim = VehicleCatalog.rims.first(),
                aeroLevel = 2,
                underglow = VehicleCatalog.underglows.last()
            )
            assertTrue("${spec.id} chassis missing", mesh.chassisMesh.vertexCount > 0)
            assertTrue("${spec.id} glass missing", mesh.glassMesh.vertexCount > 0)
            assertTrue("${spec.id} wheel missing", mesh.wheelMesh.vertexCount > 0)
            assertTrue("${spec.id} shadow missing", mesh.shadowQuadMesh.vertexCount > 0)
            assertTrue("${spec.id} headlight cone missing", mesh.headlightConeMesh.vertexCount > 0)
            assertTrue(mesh.underglowMesh != null)
        }

        for (mode in GameMode.entries) {
            val worldMeshes = com.example.engine3d.WorldMeshBuilder.buildWorld(
                WorldBuilder.getWorld(mode),
                com.example.model.LightingMode.DUSK
            )
            assertTrue("${mode.name} skyDome missing", worldMeshes.skyDomeMesh.vertexCount > 0)
            assertTrue("${mode.name} horizon missing", worldMeshes.horizonMesh.vertexCount > 0)
            assertTrue("${mode.name} terrain missing", worldMeshes.terrainMesh.vertexCount > 0)
            assertTrue("${mode.name} road missing", worldMeshes.roadMesh.vertexCount > 0)
            assertTrue("${mode.name} curb missing", worldMeshes.curbMesh.vertexCount > 0)
        }
    }

    @Test
    fun glbAssetAndLinearColorMathAreValid() {
        val ferrariFile = java.io.File("src/main/assets/models/ferrari.glb")
        assertTrue("ferrari.glb asset must exist", ferrariFile.exists() && ferrariFile.length() > 100_000L)
        assertTrue("ferrari.glb should stay lightweight (<2.5 MB) for smooth rendering", ferrariFile.length() < 2_500_000L)
        val raw = ferrariFile.readBytes()
        val header = java.nio.ByteBuffer.wrap(raw, 0, 20)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, header.getInt()) // "glTF"
        assertEquals(2, header.getInt())
        assertTrue(header.getInt() > 100_000)
        val jsonLen = header.getInt()
        header.getInt() // JSON chunk type
        val jsonChunk = String(raw, 20, jsonLen, Charsets.UTF_8)
        assertTrue("ferrari.glb must be uncompressed for Filament", !jsonChunk.contains("KHR_draco_mesh_compression"))
        assertTrue("ferrari.glb must retain articulated wheels", jsonChunk.contains("wheel_fl") && jsonChunk.contains("wheel_fr"))
        assertTrue("ferrari.glb must retain Body_Color material", jsonChunk.contains("Body_Color"))

        assertEquals(0f, com.example.engine3d.GlbBinaryBuilder.srgbToLinear(0f), 0.001f)
        assertEquals(1f, com.example.engine3d.GlbBinaryBuilder.srgbToLinear(1f), 0.001f)
        assertTrue(com.example.engine3d.GlbBinaryBuilder.srgbToLinear(0.5f) < 0.25f)
    }
}
