package com.example.engine3d

import android.content.Context
import android.opengl.Matrix
import androidx.compose.ui.graphics.Color
import com.example.engine.WorldMapData
import com.example.model.LightingMode
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleSpec
import com.google.android.filament.Engine
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Skybox
import com.google.android.filament.Texture
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

object FilamentRuntime {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    Filament.init()
                    Gltfio.init()
                    Utils.init()
                    initialized = true
                }
            }
        }
    }
}

object FilamentAssetCache {
    @Volatile
    private var ferrariBytes: ByteArray? = null

    fun getFerrariGlbBuffer(context: Context): ByteBuffer {
        val bytes = ferrariBytes ?: synchronized(this) {
            ferrariBytes ?: context.assets.open("models/ferrari.glb").use { it.readBytes() }.also {
                ferrariBytes = it
            }
        }
        return ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            flip()
        }
    }
}

data class FilamentEnvBundle(
    val cubemap: Texture,
    val indirectLight: IndirectLight,
    val skybox: Skybox
) {
    fun destroy(engine: Engine) {
        engine.destroySkybox(skybox)
        engine.destroyIndirectLight(indirectLight)
        engine.destroyTexture(cubemap)
    }
}

/**
 * Generates procedural 6-face studio & sky reflection cubemaps + spherical harmonics irradiance
 * so PBR car clearcoat, glass, and chrome rims reflect realistic overhead softboxes and horizons.
 */
object FilamentEnvironmentFactory {

    fun createStudioEnvironment(engine: Engine, lightingMode: LightingMode): FilamentEnvBundle {
        val size = 64
        val cubemap = buildCubemapTexture(engine, size) { dirX, dirY, dirZ ->
            sampleStudioEnvironment(dirX, dirY, dirZ, lightingMode)
        }
        val (sh, intensity) = when (lightingMode) {
            LightingMode.DAY -> studioSh(0.62f, 0.68f, 0.78f, 0.16f, 0.18f, 0.22f) to 38_000f
            LightingMode.DUSK -> studioSh(0.55f, 0.45f, 0.56f, 0.14f, 0.13f, 0.18f) to 34_000f
            LightingMode.NIGHT -> studioSh(0.42f, 0.52f, 0.72f, 0.10f, 0.12f, 0.18f) to 32_000f
        }
        val indirectLight = IndirectLight.Builder()
            .reflections(cubemap)
            .irradiance(3, sh)
            .intensity(intensity)
            .build(engine)
        val skybox = Skybox.Builder()
            .environment(cubemap)
            .build(engine)
        return FilamentEnvBundle(cubemap, indirectLight, skybox)
    }

    fun createWorldEnvironment(engine: Engine, lightingMode: LightingMode): FilamentEnvBundle {
        val size = 64
        val cubemap = buildCubemapTexture(engine, size) { dirX, dirY, dirZ ->
            sampleWorldEnvironment(dirX, dirY, dirZ, lightingMode)
        }
        val (sh, intensity) = when (lightingMode) {
            LightingMode.DAY -> studioSh(0.75f, 0.85f, 0.98f, 0.28f, 0.30f, 0.26f) to 42_000f
            LightingMode.DUSK -> studioSh(0.72f, 0.44f, 0.48f, 0.24f, 0.18f, 0.22f) to 35_000f
            LightingMode.NIGHT -> studioSh(0.24f, 0.34f, 0.56f, 0.10f, 0.13f, 0.20f) to 26_000f
        }
        val indirectLight = IndirectLight.Builder()
            .reflections(cubemap)
            .irradiance(3, sh)
            .intensity(intensity)
            .build(engine)
        val skybox = Skybox.Builder()
            .environment(cubemap)
            .build(engine)
        return FilamentEnvBundle(cubemap, indirectLight, skybox)
    }

    private fun buildCubemapTexture(
        engine: Engine,
        size: Int,
        sampleFn: (Float, Float, Float) -> IntArray
    ): Texture {
        val faceBytes = size * size * 4
        val buf = ByteBuffer.allocateDirect(faceBytes * 6).order(ByteOrder.nativeOrder())
        val offsets = IntArray(6)

        for (face in 0 until 6) {
            offsets[face] = face * faceBytes
            for (y in 0 until size) {
                val v = 1f - 2f * ((y + 0.5f) / size)
                for (x in 0 until size) {
                    val u = 2f * ((x + 0.5f) / size) - 1f
                    var dx = 0f
                    var dy = 0f
                    var dz = 0f
                    when (face) {
                        0 -> { dx = 1f; dy = v; dz = -u }   // +X
                        1 -> { dx = -1f; dy = v; dz = u }   // -X
                        2 -> { dx = u; dy = 1f; dz = -v }   // +Y
                        3 -> { dx = u; dy = -1f; dz = v }   // -Y
                        4 -> { dx = u; dy = v; dz = 1f }    // +Z
                        5 -> { dx = -u; dy = v; dz = -1f }  // -Z
                    }
                    val invLen = 1f / kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                    val rgb = sampleFn(dx * invLen, dy * invLen, dz * invLen)
                    buf.put(rgb[0].coerceIn(0, 255).toByte())
                    buf.put(rgb[1].coerceIn(0, 255).toByte())
                    buf.put(rgb[2].coerceIn(0, 255).toByte())
                    buf.put(255.toByte())
                }
            }
        }
        buf.flip()

        val tex = Texture.Builder()
            .width(size)
            .height(size)
            .levels(7)
            .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)

        val pbd = Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE)
        tex.setImage(engine, 0, pbd, offsets)
        tex.generateMipmaps(engine)
        return tex
    }

    private fun sampleStudioEnvironment(dx: Float, dy: Float, dz: Float, mode: LightingMode): IntArray {
        val baseTop = when (mode) {
            LightingMode.DAY -> floatArrayOf(0.16f, 0.22f, 0.32f)
            LightingMode.DUSK -> floatArrayOf(0.14f, 0.12f, 0.22f)
            LightingMode.NIGHT -> floatArrayOf(0.05f, 0.08f, 0.15f)
        }
        val baseHoriz = when (mode) {
            LightingMode.DAY -> floatArrayOf(0.26f, 0.34f, 0.46f)
            LightingMode.DUSK -> floatArrayOf(0.30f, 0.20f, 0.32f)
            LightingMode.NIGHT -> floatArrayOf(0.10f, 0.16f, 0.28f)
        }
        val floorCol = floatArrayOf(0.04f, 0.05f, 0.08f)

        val r: Float
        val g: Float
        val b: Float
        if (dy >= 0f) {
            val t = dy.coerceIn(0f, 1f)
            r = baseHoriz[0] + (baseTop[0] - baseHoriz[0]) * t
            g = baseHoriz[1] + (baseTop[1] - baseHoriz[1]) * t
            b = baseHoriz[2] + (baseTop[2] - baseHoriz[2]) * t
        } else {
            val t = (-dy).coerceIn(0f, 1f)
            r = baseHoriz[0] + (floorCol[0] - baseHoriz[0]) * t
            g = baseHoriz[1] + (floorCol[1] - baseHoriz[1]) * t
            b = baseHoriz[2] + (floorCol[2] - baseHoriz[2]) * t
        }

        // Sharp studio softbox ceiling strips + side rim reflection ribbons
        var boostR = 0f
        var boostG = 0f
        var boostB = 0f
        if (dy > 0.45f) {
            val stripCenter = abs(dx) < 0.22f && abs(dz) < 0.72f
            val stripSideL = dx in -0.68f..-0.48f && abs(dz) < 0.65f
            val stripSideR = dx in 0.48f..0.68f && abs(dz) < 0.65f
            if (stripCenter || stripSideL || stripSideR) {
                boostR += 0.92f
                boostG += 0.96f
                boostB += 1.0f
            }
        }
        // Warm/Cyan studio horizon accent bands for crisp car silhouette highlights
        val horizonBand = expNeg(abs(dy - 0.06f) * 16f)
        if (dx > 0.2f) {
            boostR += horizonBand * if (mode == LightingMode.DUSK) 0.75f else 0.35f
            boostG += horizonBand * if (mode == LightingMode.DUSK) 0.42f else 0.62f
            boostB += horizonBand * 0.85f
        } else {
            boostR += horizonBand * 0.65f
            boostG += horizonBand * 0.22f
            boostB += horizonBand * 0.38f
        }

        return intArrayOf(
            ((r + boostR).coerceIn(0f, 1f) * 255f).toInt(),
            ((g + boostG).coerceIn(0f, 1f) * 255f).toInt(),
            ((b + boostB).coerceIn(0f, 1f) * 255f).toInt()
        )
    }

    private fun sampleWorldEnvironment(dx: Float, dy: Float, dz: Float, mode: LightingMode): IntArray {
        val (horiz, mid, zenith, ground) = when (mode) {
            LightingMode.DAY -> arrayOf(
                floatArrayOf(0.68f, 0.84f, 0.98f),
                floatArrayOf(0.28f, 0.58f, 0.88f),
                floatArrayOf(0.10f, 0.30f, 0.62f),
                floatArrayOf(0.18f, 0.24f, 0.20f)
            )
            LightingMode.DUSK -> arrayOf(
                floatArrayOf(0.95f, 0.50f, 0.32f),
                floatArrayOf(0.42f, 0.24f, 0.44f),
                floatArrayOf(0.09f, 0.11f, 0.24f),
                floatArrayOf(0.14f, 0.12f, 0.15f)
            )
            LightingMode.NIGHT -> arrayOf(
                floatArrayOf(0.12f, 0.18f, 0.32f),
                floatArrayOf(0.05f, 0.08f, 0.16f),
                floatArrayOf(0.02f, 0.03f, 0.07f),
                floatArrayOf(0.04f, 0.05f, 0.08f)
            )
        }

        var r: Float
        var g: Float
        var b: Float
        if (dy >= 0f) {
            val t = dy.coerceIn(0f, 1f)
            if (t < 0.35f) {
                val k = t / 0.35f
                r = horiz[0] + (mid[0] - horiz[0]) * k
                g = horiz[1] + (mid[1] - horiz[1]) * k
                b = horiz[2] + (mid[2] - horiz[2]) * k
            } else {
                val k = (t - 0.35f) / 0.65f
                r = mid[0] + (zenith[0] - mid[0]) * k
                g = mid[1] + (zenith[1] - mid[1]) * k
                b = mid[2] + (zenith[2] - mid[2]) * k
            }
        } else {
            val k = (-dy * 2.5f).coerceIn(0f, 1f)
            r = horiz[0] + (ground[0] - horiz[0]) * k
            g = horiz[1] + (ground[1] - horiz[1]) * k
            b = horiz[2] + (ground[2] - horiz[2]) * k
        }

        // Sun / moon reflection specular lobe
        val sunDir = when (mode) {
            LightingMode.DAY -> floatArrayOf(0.45f, 0.80f, 0.38f)
            LightingMode.DUSK -> floatArrayOf(0.75f, 0.32f, -0.57f)
            LightingMode.NIGHT -> floatArrayOf(0.28f, 0.84f, 0.46f)
        }
        val dot = max(0f, dx * sunDir[0] + dy * sunDir[1] + dz * sunDir[2])
        val sunSpec = dot.pow(42f)
        r += sunSpec * if (mode == LightingMode.DUSK) 1.0f else 0.85f
        g += sunSpec * if (mode == LightingMode.DUSK) 0.68f else 0.85f
        b += sunSpec * if (mode == LightingMode.DUSK) 0.35f else 0.95f

        return intArrayOf(
            (r.coerceIn(0f, 1f) * 255f).toInt(),
            (g.coerceIn(0f, 1f) * 255f).toInt(),
            (b.coerceIn(0f, 1f) * 255f).toInt()
        )
    }

    private fun expNeg(x: Float): Float {
        val clamped = x.coerceIn(0f, 20f)
        return kotlin.math.exp(-clamped)
    }

    private fun studioSh(
        skyR: Float, skyG: Float, skyB: Float,
        groundR: Float, groundG: Float, groundB: Float
    ): FloatArray {
        val avgR = (skyR + groundR) * 0.5f
        val avgG = (skyG + groundG) * 0.5f
        val avgB = (skyB + groundB) * 0.5f
        val sh = FloatArray(27)
        sh[0] = avgR; sh[1] = avgG; sh[2] = avgB
        // Y directional band (index 2 => offset 6..8)
        sh[6] = (skyR - groundR) * 0.45f
        sh[7] = (skyG - groundG) * 0.45f
        sh[8] = (skyB - groundB) * 0.45f
        return sh
    }
}

/**
 * Wraps a loaded Ferrari GLB instance (`FilamentInstance` or standalone `FilamentAsset`) to provide
 * live PBR material customization (paint finish, rim finish, headlight/taillight emissive states),
 * shadow casting, and articulated steering/spinning wheels.
 */
class FerrariVehicleRig(
    private val engine: Engine,
    val rootEntity: Int,
    entities: IntArray,
    private val materialInstances: Array<MaterialInstance>,
    findEntity: (String) -> Int,
    castShadows: Boolean = true
) {
    private val wheelFl = findEntity("wheel_fl")
    private val wheelFr = findEntity("wheel_fr")
    private val wheelRl = findEntity("wheel_rl")
    private val wheelRr = findEntity("wheel_rr")

    private val wheelFlBase = FloatArray(16)
    private val wheelFrBase = FloatArray(16)
    private val wheelRlBase = FloatArray(16)
    private val wheelRrBase = FloatArray(16)

    private val workA = FloatArray(16)
    private val workB = FloatArray(16)
    private val workC = FloatArray(16)

    private var lastPaintId: String? = null
    private var lastRimId: String? = null
    private var lastBraking: Boolean? = null
    private var lastHeadlightsOn: Boolean? = null

    init {
        val rm = engine.renderableManager
        for (entity in entities) {
            if (rm.hasComponent(entity)) {
                val ri = rm.getInstance(entity)
                rm.setCastShadows(ri, castShadows)
                rm.setReceiveShadows(ri, castShadows)
            }
        }
        val tm = engine.transformManager
        cacheWheelBase(tm, wheelFl, wheelFlBase)
        cacheWheelBase(tm, wheelFr, wheelFrBase)
        cacheWheelBase(tm, wheelRl, wheelRlBase)
        cacheWheelBase(tm, wheelRr, wheelRrBase)
    }

    private fun cacheWheelBase(tm: com.google.android.filament.TransformManager, entity: Int, out: FloatArray) {
        if (entity != 0 && tm.hasComponent(entity)) {
            tm.getTransform(tm.getInstance(entity), out)
        } else {
            Matrix.setIdentityM(out, 0)
        }
    }

    fun applyAppearance(
        paint: PaintFinish,
        rim: RimStyle,
        isBraking: Boolean,
        headlightsOn: Boolean
    ) {
        if (lastPaintId == paint.id &&
            lastRimId == rim.id &&
            lastBraking == isBraking &&
            lastHeadlightsOn == headlightsOn
        ) {
            return
        }
        lastPaintId = paint.id
        lastRimId = rim.id
        lastBraking = isBraking
        lastHeadlightsOn = headlightsOn

        val bodyR = GlbBinaryBuilder.srgbToLinear(paint.primaryColor.red)
        val bodyG = GlbBinaryBuilder.srgbToLinear(paint.primaryColor.green)
        val bodyB = GlbBinaryBuilder.srgbToLinear(paint.primaryColor.blue)

        val rimR = GlbBinaryBuilder.srgbToLinear(rim.rimColor.red)
        val rimG = GlbBinaryBuilder.srgbToLinear(rim.rimColor.green)
        val rimB = GlbBinaryBuilder.srgbToLinear(rim.rimColor.blue)

        for (mi in materialInstances) {
            when (mi.name) {
                "Body_Color" -> {
                    setFloat4(mi, "baseColorFactor", bodyR, bodyG, bodyB, 1f)
                    setFloat(mi, "metallicFactor", if (paint.isMatte) 0.16f else 0.78f)
                    setFloat(mi, "roughnessFactor", if (paint.isMatte) 0.48f else 0.08f)
                }
                "metal_chrome" -> {
                    setFloat4(mi, "baseColorFactor", rimR, rimG, rimB, 1f)
                    setFloat(mi, "metallicFactor", 0.95f)
                    setFloat(mi, "roughnessFactor", if (rim.id == "carbon_aero") 0.34f else 0.12f)
                }
                "Glass_Gray" -> {
                    setFloat4(mi, "baseColorFactor", 0.05f, 0.08f, 0.13f, 0.85f)
                    setFloat(mi, "metallicFactor", 0.22f)
                    setFloat(mi, "roughnessFactor", 0.04f)
                }
                "Carbon_Fiber", "plastic_gray" -> {
                    setFloat(mi, "metallicFactor", 0.28f)
                    setFloat(mi, "roughnessFactor", 0.28f)
                }
                "metal_gray" -> {
                    setFloat(mi, "metallicFactor", 0.90f)
                    setFloat(mi, "roughnessFactor", 0.22f)
                }
                "Tires" -> {
                    setFloat(mi, "metallicFactor", 0.04f)
                    setFloat(mi, "roughnessFactor", 0.78f)
                }
                "Taillight_Glass" -> {
                    if (isBraking) {
                        setFloat3(mi, "emissiveFactor", 4.5f, 0.12f, 0.16f)
                    } else {
                        setFloat3(mi, "emissiveFactor", 1.35f, 0.05f, 0.06f)
                    }
                }
                "Projector_Glass" -> {
                    if (headlightsOn) {
                        setFloat3(mi, "emissiveFactor", 2.4f, 2.8f, 3.4f)
                    } else {
                        setFloat3(mi, "emissiveFactor", 0.55f, 0.65f, 0.80f)
                    }
                }
            }
        }
    }

    fun setWorldPose(
        x: Float,
        y: Float,
        z: Float,
        yawDeg: Float,
        leanDeg: Float,
        steerRad: Float,
        spinRad: Float
    ) {
        val tm = engine.transformManager
        if (tm.hasComponent(rootEntity)) {
            Matrix.setIdentityM(workA, 0)
            Matrix.translateM(workA, 0, x, y, z)
            // ferrari.glb nose points toward -Z; +180° aligns nose to +Z
            Matrix.rotateM(workA, 0, yawDeg + 180f, 0f, 1f, 0f)
            if (abs(leanDeg) > 0.05f) {
                Matrix.rotateM(workA, 0, leanDeg, 0f, 0f, 1f)
            }
            tm.setTransform(tm.getInstance(rootEntity), workA)
        }

        val spinDeg = (-spinRad * 180f / PI.toFloat()) % 360f
        val steerDeg = (-steerRad * 180f / PI.toFloat()).coerceIn(-34f, 34f)

        applyWheelMatrix(tm, wheelFl, wheelFlBase, steerDeg, spinDeg)
        applyWheelMatrix(tm, wheelFr, wheelFrBase, steerDeg, spinDeg)
        applyWheelMatrix(tm, wheelRl, wheelRlBase, 0f, spinDeg)
        applyWheelMatrix(tm, wheelRr, wheelRrBase, 0f, spinDeg)
    }

    private fun applyWheelMatrix(
        tm: com.google.android.filament.TransformManager,
        entity: Int,
        baseMat: FloatArray,
        steerDeg: Float,
        spinDeg: Float
    ) {
        if (entity == 0 || !tm.hasComponent(entity)) return
        val px = baseMat[12]
        val py = baseMat[13]
        val pz = baseMat[14]

        Matrix.setIdentityM(workB, 0)
        Matrix.translateM(workB, 0, px, py, pz)
        if (abs(steerDeg) > 0.05f) {
            Matrix.rotateM(workB, 0, steerDeg, 0f, 1f, 0f)
        }
        if (abs(spinDeg) > 0.05f) {
            Matrix.rotateM(workB, 0, spinDeg, 1f, 0f, 0f)
        }
        Matrix.translateM(workB, 0, -px, -py, -pz)
        Matrix.multiplyMM(workC, 0, workB, 0, baseMat, 0)
        tm.setTransform(tm.getInstance(entity), workC)
    }

    private fun setFloat(mi: MaterialInstance, name: String, value: Float) {
        if (mi.material.hasParameter(name)) {
            mi.setParameter(name, value)
        }
    }

    private fun setFloat3(mi: MaterialInstance, name: String, x: Float, y: Float, z: Float) {
        if (mi.material.hasParameter(name)) {
            mi.setParameter(name, x, y, z)
        }
    }

    private fun setFloat4(mi: MaterialInstance, name: String, x: Float, y: Float, z: Float, w: Float) {
        if (mi.material.hasParameter(name)) {
            mi.setParameter(name, x, y, z, w)
        }
    }

    companion object {
        fun fromAsset(
            engine: Engine,
            asset: FilamentAsset,
            castShadows: Boolean = true
        ): FerrariVehicleRig {
            return FerrariVehicleRig(
                engine = engine,
                rootEntity = asset.root,
                entities = asset.entities,
                materialInstances = asset.instance.materialInstances,
                findEntity = { name -> asset.getFirstEntityByName(name) },
                castShadows = castShadows
            )
        }

        fun fromInstance(
            engine: Engine,
            asset: FilamentAsset,
            instance: FilamentInstance,
            castShadows: Boolean = true
        ): FerrariVehicleRig {
            return FerrariVehicleRig(
                engine = engine,
                rootEntity = instance.root,
                entities = instance.entities,
                materialInstances = instance.materialInstances,
                findEntity = { name -> instance.entities.firstOrNull { e -> asset.getName(e) == name } ?: 0 },
                castShadows = castShadows
            )
        }
    }
}

object FilamentStageGlbFactory {

    fun buildGarageStageGlb(lightingMode: LightingMode): ByteBuffer {
        val stage = WorldMeshBuilder.buildGarageStage()
        val floorBmp = GlTextureFactory.createShowroomFloorBitmap()
        val billboardBmp = GlTextureFactory.createBillboardBitmap()

        val floorTint = when (lightingMode) {
            LightingMode.DAY -> floatArrayOf(0.95f, 0.98f, 1.0f, 1f)
            LightingMode.DUSK -> floatArrayOf(0.84f, 0.80f, 0.92f, 1f)
            LightingMode.NIGHT -> floatArrayOf(0.72f, 0.80f, 0.94f, 1f)
        }

        val mats = listOf(
            // 0: Glossy concrete showroom floor with high reflection sheen
            GlbMaterialSpec(
                name = "showroom_floor",
                baseColorFactor = floorTint,
                metallicFactor = 0.55f,
                roughnessFactor = 0.11f,
                textureBitmap = floorBmp,
                repeatTexture = true
            ),
            // 1: Brushed dark anodized turntable plinth
            GlbMaterialSpec(
                name = "turntable_metal",
                baseColorFactor = floatArrayOf(0.95f, 0.98f, 1f, 1f),
                metallicFactor = 0.78f,
                roughnessFactor = 0.20f
            ),
            // 2: Studio walls, columns & tool chest
            GlbMaterialSpec(
                name = "studio_props",
                baseColorFactor = floatArrayOf(1f, 1f, 1f, 1f),
                metallicFactor = 0.35f,
                roughnessFactor = 0.48f
            ),
            // 3: Illuminated APEX GP wall banners
            GlbMaterialSpec(
                name = "studio_billboard",
                baseColorFactor = floatArrayOf(1f, 1f, 1f, 1f),
                metallicFactor = 0.1f,
                roughnessFactor = 0.35f,
                emissiveFactor = floatArrayOf(0.55f, 0.55f, 0.55f),
                textureBitmap = billboardBmp,
                repeatTexture = false
            ),
            // 4: Glowing overhead softboxes & turntable neon perimeter ring
            GlbMaterialSpec(
                name = "studio_neon",
                baseColorFactor = floatArrayOf(1f, 1f, 1f, 1f),
                metallicFactor = 0f,
                roughnessFactor = 1f,
                emissiveFactor = floatArrayOf(1.6f, 1.6f, 1.6f),
                unlit = true
            )
        )

        val prims = listOf(
            GlbPrimitiveSpec(stage.floorMesh, materialIndex = 0, useVertexColor = false),
            GlbPrimitiveSpec(stage.turntableMesh, materialIndex = 1, useVertexColor = true),
            GlbPrimitiveSpec(stage.propsMesh, materialIndex = 2, useVertexColor = true),
            GlbPrimitiveSpec(stage.billboardMesh, materialIndex = 3, useVertexColor = false),
            GlbPrimitiveSpec(stage.neonRingMesh, materialIndex = 4, useVertexColor = true)
        )

        val buf = GlbBinaryBuilder.buildGlb(mats, prims, nodeName = "garage_stage")
        floorBmp.recycle()
        billboardBmp.recycle()
        return buf
    }

    fun buildAeroWingGlb(aeroLevel: Int, accent: Color): ByteBuffer {
        val mb = MeshBuilder(120)
        val darkCarbon = Color(0xFF11151E)
        val rearZ = -1.94f
        if (aeroLevel == 1) {
            mb.addBox(-0.52f, 0.90f, rearZ, 0.045f, 0.22f, 0.12f, darkCarbon)
            mb.addBox(0.52f, 0.90f, rearZ, 0.045f, 0.22f, 0.12f, darkCarbon)
            mb.addBox(0f, 1.02f, rearZ - 0.04f, 1.66f, 0.045f, 0.24f, darkCarbon, accent, darkCarbon)
        } else {
            mb.addBox(-0.54f, 0.98f, rearZ, 0.045f, 0.36f, 0.15f, darkCarbon)
            mb.addBox(0.54f, 0.98f, rearZ, 0.045f, 0.36f, 0.15f, darkCarbon)
            mb.addBox(0f, 1.18f, rearZ - 0.06f, 1.90f, 0.05f, 0.32f, darkCarbon, darkCarbon, accent)
            mb.addBox(-0.96f, 1.17f, rearZ - 0.06f, 0.035f, 0.24f, 0.36f, accent)
            mb.addBox(0.96f, 1.17f, rearZ - 0.06f, 0.035f, 0.24f, 0.36f, accent)
        }
        val mats = listOf(
            GlbMaterialSpec(
                name = "carbon_aero_wing",
                metallicFactor = 0.45f,
                roughnessFactor = 0.22f
            )
        )
        return GlbBinaryBuilder.buildGlb(
            mats,
            listOf(GlbPrimitiveSpec(mb.buildBuffer(), materialIndex = 0, useVertexColor = true)),
            nodeName = "aero_wing"
        )
    }

    fun buildUnderglowQuadGlb(color: Color): ByteBuffer {
        val mb = MeshBuilder(12).apply {
            addQuad(
                -1.08f, 0.035f, 2.05f,
                1.08f, 0.035f, 2.05f,
                1.08f, 0.035f, -2.05f,
                -1.08f, 0.035f, -2.05f,
                color
            )
        }
        val r = GlbBinaryBuilder.srgbToLinear(color.red)
        val g = GlbBinaryBuilder.srgbToLinear(color.green)
        val b = GlbBinaryBuilder.srgbToLinear(color.blue)
        val mats = listOf(
            GlbMaterialSpec(
                name = "underglow_emissive",
                baseColorFactor = floatArrayOf(r, g, b, 0.42f),
                emissiveFactor = floatArrayOf(r * 2.2f, g * 2.2f, b * 2.2f),
                alphaMode = "BLEND",
                doubleSided = true,
                unlit = true
            )
        )
        return GlbBinaryBuilder.buildGlb(
            mats,
            listOf(GlbPrimitiveSpec(mb.buildBuffer(), materialIndex = 0, useVertexColor = false)),
            nodeName = "underglow_strip"
        )
    }

    fun buildSuperbikeGlb(
        spec: VehicleSpec,
        paint: PaintFinish,
        rim: RimStyle,
        aeroLevel: Int,
        underglow: UnderglowOption
    ): ByteBuffer {
        val meshSet = VehicleMeshBuilder.build(spec, paint, rim, aeroLevel, underglow)
        val mats = listOf(
            GlbMaterialSpec(
                name = "bike_body",
                metallicFactor = if (paint.isMatte) 0.16f else 0.78f,
                roughnessFactor = if (paint.isMatte) 0.45f else 0.10f
            ),
            GlbMaterialSpec(
                name = "bike_glass",
                metallicFactor = 0.25f,
                roughnessFactor = 0.05f
            ),
            GlbMaterialSpec(
                name = "bike_wheels",
                metallicFactor = 0.65f,
                roughnessFactor = 0.25f
            ),
            GlbMaterialSpec(
                name = "bike_lights",
                emissiveFactor = floatArrayOf(1.8f, 1.8f, 1.8f),
                unlit = true
            )
        )
        val prims = mutableListOf(
            GlbPrimitiveSpec(meshSet.chassisMesh, 0, true),
            GlbPrimitiveSpec(meshSet.glassMesh, 1, true),
            GlbPrimitiveSpec(meshSet.headlightMesh, 3, true),
            GlbPrimitiveSpec(meshSet.brakeLightMesh, 3, true)
        )
        // Offset wheel meshes statically into bike frame for showcase
        for ((wx, wy, wz) in meshSet.frontWheelPos + meshSet.rearWheelPos) {
            prims.add(GlbPrimitiveSpec(translateMesh(meshSet.wheelMesh, wx, wy, wz), 2, true))
        }
        return GlbBinaryBuilder.buildGlb(mats, prims, nodeName = "superbike_${spec.id}")
    }

    fun buildWorldGlb(world: WorldMapData, lightingMode: LightingMode): ByteBuffer {
        val wm = WorldMeshBuilder.buildWorld(world, lightingMode)
        val asphaltBmp = GlTextureFactory.createAsphaltBitmap()
        val terrainBmp = GlTextureFactory.createTerrainBitmap()
        val facadeBmp = GlTextureFactory.createFacadeBitmap()
        val billboardBmp = GlTextureFactory.createBillboardBitmap()

        val facadeEmissive = when (lightingMode) {
            LightingMode.DAY -> floatArrayOf(0.10f, 0.10f, 0.12f)
            LightingMode.DUSK -> floatArrayOf(0.45f, 0.42f, 0.36f)
            LightingMode.NIGHT -> floatArrayOf(0.75f, 0.70f, 0.60f)
        }

        val mats = listOf(
            // 0: Mountain horizon
            GlbMaterialSpec(name = "horizon", metallicFactor = 0.0f, roughnessFactor = 0.95f),
            // 1: Terrain & coast
            GlbMaterialSpec(name = "terrain", metallicFactor = 0.05f, roughnessFactor = 0.85f, textureBitmap = terrainBmp, repeatTexture = true),
            // 2: Asphalt road (wet/glossy street sheen)
            GlbMaterialSpec(name = "asphalt", metallicFactor = 0.18f, roughnessFactor = if (lightingMode == LightingMode.NIGHT) 0.24f else 0.42f, textureBitmap = asphaltBmp, repeatTexture = true),
            // 3: Curbs, guardrails, poles, trees & grandstands
            GlbMaterialSpec(name = "curbs_props", metallicFactor = 0.15f, roughnessFactor = 0.65f),
            // 4: Illuminated skyscrapers
            GlbMaterialSpec(name = "facades", metallicFactor = 0.25f, roughnessFactor = 0.35f, emissiveFactor = facadeEmissive, textureBitmap = facadeBmp, repeatTexture = true),
            // 5: Highway overhead billboards
            GlbMaterialSpec(name = "billboards", metallicFactor = 0.10f, roughnessFactor = 0.40f, emissiveFactor = floatArrayOf(0.65f, 0.65f, 0.65f), textureBitmap = billboardBmp, repeatTexture = false),
            // 6: Neon gates, turn chevrons & streetlamp heads
            GlbMaterialSpec(name = "neon_gates", emissiveFactor = floatArrayOf(1.8f, 1.8f, 1.8f), unlit = true)
        )

        val prims = listOf(
            GlbPrimitiveSpec(wm.horizonMesh, 0, true),
            GlbPrimitiveSpec(wm.terrainMesh, 1, true),
            GlbPrimitiveSpec(wm.roadMesh, 2, true),
            GlbPrimitiveSpec(wm.curbMesh, 3, true),
            GlbPrimitiveSpec(wm.propsMesh, 3, true),
            GlbPrimitiveSpec(wm.facadeMesh, 4, true),
            GlbPrimitiveSpec(wm.billboardMesh, 5, false),
            GlbPrimitiveSpec(wm.neonGateMesh, 6, true)
        )

        val buf = GlbBinaryBuilder.buildGlb(mats, prims, nodeName = "race_world")
        asphaltBmp.recycle()
        terrainBmp.recycle()
        facadeBmp.recycle()
        billboardBmp.recycle()
        return buf
    }

    fun buildNitroFlamesGlb(): ByteBuffer {
        val mb = MeshBuilder(96)
        // Left & right twin tailpipe plasma cones aligned to Ferrari rear (+Z in local Ferrari, -Z in +Z forward space -> z = -2.05f)
        for (ex in listOf(-0.48f, 0.48f)) {
            mb.addTaperedBox(ex - 0.10f, ex + 0.10f, -1.25f, 0f, 0.20f, ex - 0.01f, ex + 0.01f, -1.25f, 0f, 0.34f, Color(0xFF00E5FF), Color(0xFF38BDF8))
            mb.addTaperedBox(ex - 0.05f, ex + 0.05f, -0.78f, 0.02f, 0.23f, ex - 0.005f, ex + 0.005f, -0.78f, 0.02f, 0.31f, Color(0xFFFFB703), Color.White)
        }
        val mats = listOf(
            GlbMaterialSpec(
                name = "nitro_plasma",
                emissiveFactor = floatArrayOf(2.8f, 2.8f, 2.8f),
                unlit = true
            )
        )
        return GlbBinaryBuilder.buildGlb(
            mats,
            listOf(GlbPrimitiveSpec(mb.buildBuffer(), 0, true)),
            nodeName = "nitro_flames"
        )
    }

    private fun translateMesh(src: GlMesh, tx: Float, ty: Float, tz: Float): GlMesh {
        val count = src.vertexCount
        val out = ByteBuffer.allocateDirect(count * 11 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val fb = src.buffer
        fb.position(0)
        val row = FloatArray(11)
        for (i in 0 until count) {
            fb.get(row, 0, 11)
            row[0] += tx
            row[1] += ty
            row[2] += tz
            out.put(row)
        }
        fb.position(0)
        out.position(0)
        return GlMesh(out, count)
    }
}
