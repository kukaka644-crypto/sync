package com.example.engine3d

import android.content.Context
import android.opengl.Matrix
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.ui.graphics.Color
import com.example.engine.HudTelemetry
import com.example.engine.ParticleKind
import com.example.engine.PlayerInputs
import com.example.engine.RaceSimulationEngine
import com.example.model.CameraViewMode
import com.example.model.LightingMode
import com.example.model.PaintFinish
import com.example.model.RimStyle
import com.example.model.UnderglowOption
import com.example.model.VehicleCategory
import com.example.model.VehicleSpec
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Google Filament PBR + glTF/GLB Garage Showroom Renderer.
 * Renders the imported `ferrari.glb` car model on a glossy reflective studio floor with
 * procedural IBL cubemap reflections, shadow-casting key light, orbiting rim spotlight,
 * and dynamic underglow point light.
 */
class FilamentGarageController(private val context: Context) {

    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var camEntity: Int = 0
    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null

    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null

    private var stageAsset: FilamentAsset? = null
    private var carAsset: FilamentAsset? = null
    private var carRig: FerrariVehicleRig? = null
    private var carInScene: Boolean = false

    private var bikeAsset: FilamentAsset? = null
    private var wingAsset: FilamentAsset? = null
    private var underglowAsset: FilamentAsset? = null
    private var envBundle: FilamentEnvBundle? = null

    private var sunEntity: Int = 0
    private var spotRimEntity: Int = 0
    private var underglowLightEntity: Int = 0

    private var viewportW = 1
    private var viewportH = 1
    private var destroyed = false
    private var lastFrameNanos = 0L
    private var spotOrbitAngle = 0.6f

    @Volatile var garageOrbitYawDeg: Float = 38f
    @Volatile var isUserOrbitingGarage: Boolean = false

    private var currentSpec: VehicleSpec? = null
    private var currentPaint: PaintFinish? = null
    private var currentRim: RimStyle? = null
    private var currentAeroLevel: Int = 0
    private var currentUnderglow: UnderglowOption? = null
    private var currentLightingMode: LightingMode = LightingMode.DUSK
    private var dirtyVehicleVisual = false
    private var dirtyLighting = false

    private val workMat = FloatArray(16)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (destroyed) return
            Choreographer.getInstance().postFrameCallback(this)
            renderFrame(frameTimeNanos)
        }
    }

    fun attach(textureView: TextureView) {
        FilamentRuntime.ensureInitialized()

        val eng = Engine.create()
        val rend = eng.createRenderer()
        val scn = eng.createScene()
        val vw = eng.createView()
        val camEnt = EntityManager.get().create()
        val cam = eng.createCamera(camEnt)

        vw.scene = scn
        vw.camera = cam
        vw.isPostProcessingEnabled = true
        vw.antiAliasing = View.AntiAliasing.NONE

        rend.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = floatArrayOf(0.03f, 0.04f, 0.07f, 1f)
        }

        val matProvider = UbershaderProvider(eng)
        val loader = AssetLoader(eng, matProvider, EntityManager.get())
        val resLoader = ResourceLoader(eng)

        engine = eng
        renderer = rend
        scene = scn
        view = vw
        camera = cam
        camEntity = camEnt
        materialProvider = matProvider
        assetLoader = loader
        resourceLoader = resLoader

        // Load imported Ferrari GLB once
        loader.createAsset(FilamentAssetCache.getFerrariGlbBuffer(context))?.let { asset ->
            resLoader.loadResources(asset)
            asset.releaseSourceData()
            carAsset = asset
            carRig = FerrariVehicleRig.fromAsset(eng, asset)
        }

        // Create dynamic stage lights
        val em = EntityManager.get()
        sunEntity = em.create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.98f, 0.98f, 1.0f)
            .intensity(95_000f)
            .direction(-0.42f, -0.85f, -0.32f)
            .castShadows(true)
            .build(eng, sunEntity)
        scn.addEntity(sunEntity)

        spotRimEntity = em.create()
        LightManager.Builder(LightManager.Type.SPOT)
            .color(0.75f, 0.90f, 1.0f)
            .intensity(240_000f)
            .position(3.5f, 3.2f, 3.5f)
            .direction(-0.6f, -0.6f, -0.6f)
            .falloff(18f)
            .spotLightCone(0.30f, 0.78f)
            .castShadows(false)
            .build(eng, spotRimEntity)
        scn.addEntity(spotRimEntity)

        underglowLightEntity = em.create()
        LightManager.Builder(LightManager.Type.POINT)
            .color(0.22f, 0.74f, 0.97f)
            .intensity(32_000f)
            .position(0f, 0.25f, 0f)
            .falloff(5.5f)
            .build(eng, underglowLightEntity)
        scn.addEntity(underglowLightEntity)

        dirtyLighting = true
        dirtyVehicleVisual = true

        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { eng.destroySwapChain(it) }
                swapChain = eng.createSwapChain(surface)
            }

            override fun onDetachedFromSurface() {
                swapChain?.let { eng.destroySwapChain(it) }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                viewportW = width.coerceAtLeast(1)
                viewportH = height.coerceAtLeast(1)
                vw.viewport = Viewport(0, 0, viewportW, viewportH)
                val aspect = viewportW.toDouble() / viewportH.toDouble()
                val fov = if (aspect > 1.3) 44.0 else 48.0
                cam.setProjection(fov, aspect, 0.2, 160.0, Camera.Fov.VERTICAL)
            }
        }
        helper.attachTo(textureView)
        uiHelper = helper

        lastFrameNanos = System.nanoTime()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun updateState(
        spec: VehicleSpec,
        paint: PaintFinish,
        rim: RimStyle,
        aeroLevel: Int,
        underglow: UnderglowOption,
        lightingMode: LightingMode
    ) {
        if (currentLightingMode != lightingMode || stageAsset == null) {
            currentLightingMode = lightingMode
            dirtyLighting = true
        }
        currentSpec = spec
        currentPaint = paint
        currentRim = rim
        currentAeroLevel = aeroLevel
        currentUnderglow = underglow
        dirtyVehicleVisual = true
    }

    fun onResume() {
        if (!destroyed) {
            lastFrameNanos = System.nanoTime()
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun onPause() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    fun destroy() {
        destroyed = true
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        uiHelper?.detach()
        uiHelper = null

        val eng = engine ?: return
        val scn = scene
        val loader = assetLoader

        if (scn != null) {
            stageAsset?.let { scn.removeEntities(it.entities) }
            if (carInScene) carAsset?.let { scn.removeEntities(it.entities) }
            bikeAsset?.let { scn.removeEntities(it.entities) }
            wingAsset?.let { scn.removeEntities(it.entities) }
            underglowAsset?.let { scn.removeEntities(it.entities) }
            if (sunEntity != 0) scn.removeEntity(sunEntity)
            if (spotRimEntity != 0) scn.removeEntity(spotRimEntity)
            if (underglowLightEntity != 0) scn.removeEntity(underglowLightEntity)
        }

        stageAsset?.let { loader?.destroyAsset(it) }
        carAsset?.let { loader?.destroyAsset(it) }
        bikeAsset?.let { loader?.destroyAsset(it) }
        wingAsset?.let { loader?.destroyAsset(it) }
        underglowAsset?.let { loader?.destroyAsset(it) }

        val em = EntityManager.get()
        for (l in intArrayOf(sunEntity, spotRimEntity, underglowLightEntity)) {
            if (l != 0) {
                eng.destroyEntity(l)
                em.destroy(l)
            }
        }

        envBundle?.destroy(eng)
        envBundle = null

        materialProvider?.destroyMaterials()
        materialProvider?.destroy()
        loader?.destroy()
        resourceLoader?.destroy()

        swapChain?.let { eng.destroySwapChain(it) }
        view?.let { eng.destroyView(it) }
        scn?.let { eng.destroyScene(it) }
        renderer?.let { eng.destroyRenderer(it) }
        if (camEntity != 0) {
            eng.destroyCameraComponent(camEntity)
            em.destroy(camEntity)
        }
        eng.destroy()

        carInScene = false
        carRig = null
        carAsset = null
        stageAsset = null
        bikeAsset = null
        wingAsset = null
        underglowAsset = null

        engine = null
        swapChain = null
        view = null
        scene = null
        renderer = null
    }

    private fun renderFrame(frameTimeNanos: Long) {
        val eng = engine ?: return
        val rend = renderer ?: return
        val scn = scene ?: return
        val vw = view ?: return
        val cam = camera ?: return
        val sc = swapChain ?: return
        val helper = uiHelper ?: return
        if (!helper.isReadyToRender) return

        val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = frameTimeNanos

        if (dirtyLighting) {
            dirtyLighting = false
            rebuildStageLighting(eng, scn)
        }
        if (dirtyVehicleVisual) {
            dirtyVehicleVisual = false
            rebuildVehiclePresentation(eng, scn)
        }

        // Smooth camera & orbiting rim spotlight
        if (!isUserOrbitingGarage) {
            garageOrbitYawDeg = (garageOrbitYawDeg + dt * 11f) % 360f
        }
        spotOrbitAngle = (spotOrbitAngle + dt * 0.65f) % (2f * PI.toFloat())

        val lm = eng.lightManager
        if (spotRimEntity != 0 && lm.hasComponent(spotRimEntity)) {
            val li = lm.getInstance(spotRimEntity)
            val sx = cos(spotOrbitAngle) * 4.2f
            val sz = sin(spotOrbitAngle) * 4.2f
            val sy = 3.1f
            val inv = 1f / sqrt(sx * sx + (sy - 0.5f) * (sy - 0.5f) + sz * sz)
            lm.setPosition(li, sx, sy, sz)
            lm.setDirection(li, -sx * inv, -(sy - 0.5f) * inv, -sz * inv)
        }

        val yawRad = garageOrbitYawDeg * PI.toFloat() / 180f
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val camDist = if (aspect > 1.3f) 4.75f else 5.55f
        val camY = if (aspect > 1.3f) 1.44f else 1.76f
        val camX = sin(yawRad) * camDist
        val camZ = cos(yawRad) * camDist

        cam.lookAt(
            camX.toDouble(), camY.toDouble(), camZ.toDouble(),
            0.0, 0.55, 0.0,
            0.0, 1.0, 0.0
        )

        if (rend.beginFrame(sc, frameTimeNanos)) {
            rend.render(vw)
            rend.endFrame()
        }
    }

    private fun rebuildStageLighting(eng: Engine, scn: Scene) {
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return

        envBundle?.destroy(eng)
        val env = FilamentEnvironmentFactory.createStudioEnvironment(eng, currentLightingMode)
        envBundle = env
        scn.indirectLight = env.indirectLight
        scn.skybox = env.skybox

        val lm = eng.lightManager
        if (sunEntity != 0 && lm.hasComponent(sunEntity)) {
            val li = lm.getInstance(sunEntity)
            when (currentLightingMode) {
                LightingMode.DAY -> {
                    lm.setColor(li, 1.0f, 0.98f, 0.95f)
                    lm.setIntensity(li, 110_000f)
                    lm.setDirection(li, -0.40f, -0.86f, -0.30f)
                }
                LightingMode.DUSK -> {
                    lm.setColor(li, 1.0f, 0.78f, 0.62f)
                    lm.setIntensity(li, 92_000f)
                    lm.setDirection(li, -0.62f, -0.62f, 0.46f)
                }
                LightingMode.NIGHT -> {
                    lm.setColor(li, 0.78f, 0.90f, 1.0f)
                    lm.setIntensity(li, 82_000f)
                    lm.setDirection(li, -0.30f, -0.88f, -0.36f)
                }
            }
        }

        stageAsset?.let {
            scn.removeEntities(it.entities)
            loader.destroyAsset(it)
        }
        val stageBuf = FilamentStageGlbFactory.buildGarageStageGlb(currentLightingMode)
        stageAsset = loader.createAsset(stageBuf)?.also { asset ->
            resLoader.loadResources(asset)
            asset.releaseSourceData()
            val rm = eng.renderableManager
            for (e in asset.entities) {
                if (rm.hasComponent(e)) {
                    val ri = rm.getInstance(e)
                    rm.setReceiveShadows(ri, true)
                    rm.setCastShadows(ri, false)
                }
            }
            scn.addEntities(asset.entities)
        }
    }

    private fun rebuildVehiclePresentation(eng: Engine, scn: Scene) {
        val spec = currentSpec ?: return
        val paint = currentPaint ?: return
        val rim = currentRim ?: return
        val underglow = currentUnderglow ?: return
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return

        // Clean up dynamic attachments
        bikeAsset?.let {
            scn.removeEntities(it.entities)
            loader.destroyAsset(it)
            bikeAsset = null
        }
        wingAsset?.let {
            scn.removeEntities(it.entities)
            loader.destroyAsset(it)
            wingAsset = null
        }
        underglowAsset?.let {
            scn.removeEntities(it.entities)
            loader.destroyAsset(it)
            underglowAsset = null
        }

        if (spec.category == VehicleCategory.CAR) {
            val asset = carAsset
            val rig = carRig
            if (asset != null && rig != null) {
                if (!carInScene) {
                    scn.addEntities(asset.entities)
                    carInScene = true
                }
                rig.applyAppearance(paint = paint, rim = rim, isBraking = false, headlightsOn = true)
                rig.setWorldPose(
                    x = 0f,
                    y = 0.042f,
                    z = 0f,
                    yawDeg = 0f,
                    leanDeg = 0f,
                    steerRad = 0.24f,
                    spinRad = 0f
                )
            }

            if (currentAeroLevel >= 1) {
                val wingBuf = FilamentStageGlbFactory.buildAeroWingGlb(currentAeroLevel, paint.accentColor)
                wingAsset = loader.createAsset(wingBuf)?.also { wa ->
                    resLoader.loadResources(wa)
                    wa.releaseSourceData()
                    val tm = eng.transformManager
                    Matrix.setIdentityM(workMat, 0)
                    Matrix.translateM(workMat, 0, 0f, 0.042f, 0f)
                    if (tm.hasComponent(wa.root)) {
                        tm.setTransform(tm.getInstance(wa.root), workMat)
                    }
                    scn.addEntities(wa.entities)
                }
            }
        } else {
            // Bike mode: hide car asset and show PBR superbike GLB
            if (carInScene) {
                carAsset?.let { scn.removeEntities(it.entities) }
                carInScene = false
            }
            val bikeBuf = FilamentStageGlbFactory.buildSuperbikeGlb(
                spec = spec,
                paint = paint,
                rim = rim,
                aeroLevel = currentAeroLevel,
                underglow = underglow
            )
            bikeAsset = loader.createAsset(bikeBuf)?.also { ba ->
                resLoader.loadResources(ba)
                ba.releaseSourceData()
                val rm = eng.renderableManager
                for (e in ba.entities) {
                    if (rm.hasComponent(e)) {
                        val ri = rm.getInstance(e)
                        rm.setCastShadows(ri, true)
                        rm.setReceiveShadows(ri, true)
                    }
                }
                val tm = eng.transformManager
                Matrix.setIdentityM(workMat, 0)
                Matrix.translateM(workMat, 0, 0f, 0.042f, 0f)
                Matrix.rotateM(workMat, 0, -6f, 0f, 0f, 1f)
                if (tm.hasComponent(ba.root)) {
                    tm.setTransform(tm.getInstance(ba.root), workMat)
                }
                scn.addEntities(ba.entities)
            }
        }

        // Dynamic underglow strip + floor point light
        val glowColor = underglow.color
        val lm = eng.lightManager
        if (underglowLightEntity != 0 && lm.hasComponent(underglowLightEntity)) {
            val li = lm.getInstance(underglowLightEntity)
            if (glowColor != null) {
                lm.setColor(li, glowColor.red, glowColor.green, glowColor.blue)
                lm.setIntensity(li, 85_000f)
            } else {
                lm.setColor(li, 0.25f, 0.65f, 1.0f)
                lm.setIntensity(li, 18_000f)
            }
        }

        if (glowColor != null) {
            val glowBuf = FilamentStageGlbFactory.buildUnderglowQuadGlb(glowColor)
            underglowAsset = loader.createAsset(glowBuf)?.also { ua ->
                resLoader.loadResources(ua)
                ua.releaseSourceData()
                scn.addEntities(ua.entities)
            }
        }
    }
}

/**
 * Google Filament PBR + glTF/GLB Race World & Instanced Cars Renderer.
 * Uses instanced `ferrari.glb` models for player & AI rival cars, PBR track/buildings/billboards,
 * dynamic IBL skybox reflections, shadow-casting sun/moon light, and dynamic headlight spot beams.
 */
class FilamentRaceController(
    private val context: Context,
    private val onTelemetryUpdate: (HudTelemetry) -> Unit
) {
    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var camEntity: Int = 0
    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null

    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null

    private var worldAsset: FilamentAsset? = null
    private var envBundle: FilamentEnvBundle? = null
    private var instancedCarAsset: FilamentAsset? = null
    private var playerCarRig: FerrariVehicleRig? = null
    private var playerCarEntities: IntArray? = null
    private var playerCarVisibleInScene = false
    private val rivalCarRigs = mutableMapOf<Int, FerrariVehicleRig>()
    private val rivalBikeAssets = mutableMapOf<Int, FilamentAsset>()
    private var playerBikeAsset: FilamentAsset? = null
    private var playerWingAsset: FilamentAsset? = null
    private var nitroFlameAsset: FilamentAsset? = null
    private var nitroFlameVisible = false
    private var playerUnderglowAsset: FilamentAsset? = null

    private var sunEntity: Int = 0
    private var headlightSpotEntity: Int = 0

    @Volatile var raceEngine: RaceSimulationEngine? = null
    @Volatile var liveInputs: PlayerInputs = PlayerInputs()
    @Volatile var lightingMode: LightingMode = LightingMode.DUSK
    @Volatile var cameraViewMode: CameraViewMode = CameraViewMode.CHASE_FAR
    @Volatile var steeringSensitivity: Float = 1f
    @Volatile var tractionAssist: Boolean = true
    @Volatile var userCameraZoom: Float = 1f
    @Volatile var isPaused: Boolean = false

    private var builtLightingMode: LightingMode? = null
    private var vehiclesInitialized = false
    private var viewportW = 1
    private var viewportH = 1
    private var currentFov = 56.0
    private var destroyed = false
    private var lastFrameNanos = 0L

    private var smoothCamX = 0f
    private var smoothCamY = 0f
    private var smoothCamZ = 0f
    private var smoothLookX = 0f
    private var smoothLookZ = 0f
    private var camInitialized = false

    private val workMat = FloatArray(16)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (destroyed) return
            Choreographer.getInstance().postFrameCallback(this)
            renderFrame(frameTimeNanos)
        }
    }

    fun attach(textureView: TextureView) {
        FilamentRuntime.ensureInitialized()

        val eng = Engine.create()
        val rend = eng.createRenderer()
        val scn = eng.createScene()
        val vw = eng.createView()
        val camEnt = EntityManager.get().create()
        val cam = eng.createCamera(camEnt)

        vw.scene = scn
        vw.camera = cam
        vw.isPostProcessingEnabled = true
        vw.antiAliasing = View.AntiAliasing.NONE

        rend.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            clearColor = floatArrayOf(0.03f, 0.04f, 0.07f, 1f)
        }

        val matProvider = UbershaderProvider(eng)
        val loader = AssetLoader(eng, matProvider, EntityManager.get())
        val resLoader = ResourceLoader(eng)

        engine = eng
        renderer = rend
        scene = scn
        view = vw
        camera = cam
        camEntity = camEnt
        materialProvider = matProvider
        assetLoader = loader
        resourceLoader = resLoader

        val em = EntityManager.get()
        sunEntity = em.create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1f, 0.9f, 0.8f)
            .intensity(105_000f)
            .direction(-0.4f, -0.8f, -0.3f)
            .castShadows(false)
            .build(eng, sunEntity)
        scn.addEntity(sunEntity)

        headlightSpotEntity = em.create()
        LightManager.Builder(LightManager.Type.SPOT)
            .color(0.85f, 0.94f, 1.0f)
            .intensity(240_000f)
            .position(0f, 0.7f, 0f)
            .direction(0f, -0.18f, 1f)
            .falloff(38f)
            .spotLightCone(0.24f, 0.62f)
            .castShadows(false)
            .build(eng, headlightSpotEntity)
        scn.addEntity(headlightSpotEntity)

        // Pre-load dual nitro flame GLB
        loader.createAsset(FilamentStageGlbFactory.buildNitroFlamesGlb())?.let { fa ->
            resLoader.loadResources(fa)
            fa.releaseSourceData()
            nitroFlameAsset = fa
        }

        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { eng.destroySwapChain(it) }
                swapChain = eng.createSwapChain(surface)
            }

            override fun onDetachedFromSurface() {
                swapChain?.let { eng.destroySwapChain(it) }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                viewportW = width.coerceAtLeast(1)
                viewportH = height.coerceAtLeast(1)
                vw.viewport = Viewport(0, 0, viewportW, viewportH)
                val aspect = viewportW.toDouble() / viewportH.toDouble()
                cam.setProjection(currentFov, aspect, 0.35, 480.0, Camera.Fov.VERTICAL)
            }
        }
        helper.attachTo(textureView)
        uiHelper = helper

        lastFrameNanos = System.nanoTime()
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun onResume() {
        if (!destroyed) {
            lastFrameNanos = System.nanoTime()
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun onPause() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    fun destroy() {
        destroyed = true
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        uiHelper?.detach()
        uiHelper = null

        val eng = engine ?: return
        val scn = scene
        val loader = assetLoader

        if (scn != null) {
            worldAsset?.let { scn.removeEntities(it.entities) }
            instancedCarAsset?.let { scn.removeEntities(it.entities) }
            playerBikeAsset?.let { scn.removeEntities(it.entities) }
            playerWingAsset?.let { scn.removeEntities(it.entities) }
            playerUnderglowAsset?.let { scn.removeEntities(it.entities) }
            if (nitroFlameVisible) nitroFlameAsset?.let { scn.removeEntities(it.entities) }
            rivalBikeAssets.values.forEach { scn.removeEntities(it.entities) }
            if (sunEntity != 0) scn.removeEntity(sunEntity)
            if (headlightSpotEntity != 0) scn.removeEntity(headlightSpotEntity)
        }

        worldAsset?.let { loader?.destroyAsset(it) }
        instancedCarAsset?.let { loader?.destroyAsset(it) }
        playerBikeAsset?.let { loader?.destroyAsset(it) }
        playerWingAsset?.let { loader?.destroyAsset(it) }
        playerUnderglowAsset?.let { loader?.destroyAsset(it) }
        nitroFlameAsset?.let { loader?.destroyAsset(it) }
        rivalBikeAssets.values.forEach { loader?.destroyAsset(it) }

        val em = EntityManager.get()
        for (l in intArrayOf(sunEntity, headlightSpotEntity)) {
            if (l != 0) {
                eng.destroyEntity(l)
                em.destroy(l)
            }
        }

        envBundle?.destroy(eng)
        envBundle = null

        materialProvider?.destroyMaterials()
        materialProvider?.destroy()
        loader?.destroy()
        resourceLoader?.destroy()

        swapChain?.let { eng.destroySwapChain(it) }
        view?.let { eng.destroyView(it) }
        scn?.let { eng.destroyScene(it) }
        renderer?.let { eng.destroyRenderer(it) }
        if (camEntity != 0) {
            eng.destroyCameraComponent(camEntity)
            em.destroy(camEntity)
        }
        eng.destroy()

        vehiclesInitialized = false
        builtLightingMode = null
        playerCarRig = null
        playerCarEntities = null
        playerCarVisibleInScene = false
        nitroFlameVisible = false
        rivalCarRigs.clear()
        rivalBikeAssets.clear()
        worldAsset = null
        instancedCarAsset = null

        engine = null
        swapChain = null
        view = null
        scene = null
        renderer = null
    }

    private fun renderFrame(frameTimeNanos: Long) {
        val eng = engine ?: return
        val rend = renderer ?: return
        val scn = scene ?: return
        val vw = view ?: return
        val cam = camera ?: return
        val sc = swapChain ?: return
        val helper = uiHelper ?: return
        val sim = raceEngine ?: return
        if (!helper.isReadyToRender) return

        val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = frameTimeNanos

        if (!isPaused) {
            sim.step(dt, liveInputs, steeringSensitivity, tractionAssist, userCameraZoom)
            onTelemetryUpdate(sim.telemetry)
        }

        val light = lightingMode
        if (builtLightingMode != light || worldAsset == null) {
            builtLightingMode = light
            rebuildWorld(eng, scn, sim, light)
        }

        if (!vehiclesInitialized) {
            vehiclesInitialized = true
            initVehicles(eng, scn, sim, light != LightingMode.DAY)
        }

        val px = sim.playerX * WORLD_TO_3D
        val pz = sim.playerY * WORLD_TO_3D
        val playerYawRad = (PI / 2.0).toFloat() - sim.headingRad
        val playerYawDeg = playerYawRad * 180f / PI.toFloat()
        val fwdX = cos(sim.headingRad)
        val fwdZ = sin(sim.headingRad)

        // Dynamic speed FOV + smooth chase camera
        val speedNorm = (sim.telemetry.speedKmh / 330f).coerceIn(0f, 1.25f)
        val baseFov = when (cameraViewMode) {
            CameraViewMode.CHASE_FAR -> 56.0
            CameraViewMode.CHASE_CLOSE -> 60.0
            CameraViewMode.HOOD -> 68.0
        }
        val targetFov = (baseFov + speedNorm * 13.0 + if (sim.isNitroActive) 7.5 else 0.0).coerceIn(52.0, 84.0)
        if (abs(targetFov - currentFov) > 0.35) {
            currentFov += (targetFov - currentFov) * (7.5 * dt).coerceAtMost(1.0)
            val aspect = viewportW.toDouble() / viewportH.toDouble()
            cam.setProjection(currentFov, aspect, 0.35, 480.0, Camera.Fov.VERTICAL)
        }

        val zoomFactor = userCameraZoom.coerceIn(0.75f, 1.35f)
        val (camDist, camHeight, lookAhead) = when (cameraViewMode) {
            CameraViewMode.CHASE_FAR -> Triple(
                (6.2f + speedNorm * 1.15f) / zoomFactor,
                (2.15f + speedNorm * 0.28f) / zoomFactor,
                9.5f
            )
            CameraViewMode.CHASE_CLOSE -> Triple(
                (4.55f + speedNorm * 0.68f) / zoomFactor,
                (1.60f + speedNorm * 0.16f) / zoomFactor,
                8.5f
            )
            CameraViewMode.HOOD -> Triple(-0.45f, 1.35f, 18.0f)
        }

        val desiredCamX = px - fwdX * camDist
        val desiredCamZ = pz - fwdZ * camDist
        val desiredLookX = px + fwdX * lookAhead
        val desiredLookZ = pz + fwdZ * lookAhead

        if (!camInitialized || cameraViewMode == CameraViewMode.HOOD) {
            smoothCamX = desiredCamX
            smoothCamY = camHeight
            smoothCamZ = desiredCamZ
            smoothLookX = desiredLookX
            smoothLookZ = desiredLookZ
            camInitialized = true
        } else {
            val lerp = (10.5f * dt).coerceAtMost(1f)
            smoothCamX += (desiredCamX - smoothCamX) * lerp
            smoothCamY += (camHeight - smoothCamY) * lerp
            smoothCamZ += (desiredCamZ - smoothCamZ) * lerp
            smoothLookX += (desiredLookX - smoothLookX) * lerp
            smoothLookZ += (desiredLookZ - smoothLookZ) * lerp
        }

        val rollRad = (-sim.leanAngleDeg * 0.16f).coerceIn(-6f, 6f) * (PI.toFloat() / 180f)
        val upX = sin(rollRad)
        val upY = cos(rollRad)
        val lookY = if (cameraViewMode == CameraViewMode.HOOD) 1.08 else 0.85

        cam.lookAt(
            smoothCamX.toDouble(), smoothCamY.toDouble(), smoothCamZ.toDouble(),
            smoothLookX.toDouble(), lookY, smoothLookZ.toDouble(),
            upX.toDouble(), upY.toDouble(), 0.0
        )

        // Update Player Headlight Spot Beam
        val lm = eng.lightManager
        if (headlightSpotEntity != 0 && lm.hasComponent(headlightSpotEntity)) {
            val li = lm.getInstance(headlightSpotEntity)
            lm.setPosition(li, px + fwdX * 1.9f, 0.72f, pz + fwdZ * 1.9f)
            lm.setDirection(li, fwdX, -0.18f, fwdZ)
            lm.setIntensity(li, if (light == LightingMode.DAY) 0f else 280_000f)
        }

        val showBeams = light != LightingMode.DAY

        // Update AI Rivals
        val tm = eng.transformManager
        for (ai in sim.rivals) {
            val ax = ai.x * WORLD_TO_3D
            val az = ai.y * WORLD_TO_3D
            val aiYawDeg = ((PI / 2.0).toFloat() - ai.headingRad) * 180f / PI.toFloat()
            val carRig = rivalCarRigs[ai.id]
            if (carRig != null) {
                carRig.applyAppearance(ai.paint, ai.rim, isBraking = false, headlightsOn = showBeams)
                carRig.setWorldPose(
                    x = ax,
                    y = 0.04f,
                    z = az,
                    yawDeg = aiYawDeg,
                    leanDeg = -ai.leanDeg,
                    steerRad = 0f,
                    spinRad = sim.wheelSpinRad
                )
            } else {
                rivalBikeAssets[ai.id]?.let { ba ->
                    if (tm.hasComponent(ba.root)) {
                        Matrix.setIdentityM(workMat, 0)
                        Matrix.translateM(workMat, 0, ax, 0.04f, az)
                        Matrix.rotateM(workMat, 0, aiYawDeg, 0f, 1f, 0f)
                        Matrix.rotateM(workMat, 0, -ai.leanDeg, 0f, 0f, 1f)
                        tm.setTransform(tm.getInstance(ba.root), workMat)
                    }
                }
            }
        }

        // Update Player Vehicle (Ferrari GLB or Superbike GLB)
        val hidePlayer = cameraViewMode == CameraViewMode.HOOD
        playerCarRig?.let { rig ->
            val pEntities = playerCarEntities
            if (hidePlayer && playerCarVisibleInScene && pEntities != null) {
                scn.removeEntities(pEntities)
                playerCarVisibleInScene = false
            } else if (!hidePlayer && !playerCarVisibleInScene && pEntities != null) {
                scn.addEntities(pEntities)
                playerCarVisibleInScene = true
            }
            if (!hidePlayer) {
                rig.applyAppearance(sim.playerPaint, sim.playerRim, sim.isBraking, showBeams)
                rig.setWorldPose(
                    x = px,
                    y = 0.04f,
                    z = pz,
                    yawDeg = playerYawDeg,
                    leanDeg = -sim.leanAngleDeg,
                    steerRad = -sim.steerVisualRad,
                    spinRad = sim.wheelSpinRad
                )
            }
        }

        playerBikeAsset?.let { ba ->
            if (tm.hasComponent(ba.root)) {
                Matrix.setIdentityM(workMat, 0)
                if (hidePlayer) {
                    Matrix.scaleM(workMat, 0, 0f, 0f, 0f)
                } else {
                    Matrix.translateM(workMat, 0, px, 0.04f, pz)
                    Matrix.rotateM(workMat, 0, playerYawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(workMat, 0, -sim.leanAngleDeg, 0f, 0f, 1f)
                }
                tm.setTransform(tm.getInstance(ba.root), workMat)
            }
        }

        playerWingAsset?.let { wa ->
            if (tm.hasComponent(wa.root)) {
                Matrix.setIdentityM(workMat, 0)
                if (hidePlayer) {
                    Matrix.scaleM(workMat, 0, 0f, 0f, 0f)
                } else {
                    Matrix.translateM(workMat, 0, px, 0.04f, pz)
                    Matrix.rotateM(workMat, 0, playerYawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(workMat, 0, -sim.leanAngleDeg, 0f, 0f, 1f)
                }
                tm.setTransform(tm.getInstance(wa.root), workMat)
            }
        }

        playerUnderglowAsset?.let { ua ->
            if (tm.hasComponent(ua.root)) {
                Matrix.setIdentityM(workMat, 0)
                if (hidePlayer) {
                    Matrix.scaleM(workMat, 0, 0f, 0f, 0f)
                } else {
                    Matrix.translateM(workMat, 0, px, 0.04f, pz)
                    Matrix.rotateM(workMat, 0, playerYawDeg, 0f, 1f, 0f)
                }
                tm.setTransform(tm.getInstance(ua.root), workMat)
            }
        }

        // Update Dual Nitro Afterburner Flames
        nitroFlameAsset?.let { fa ->
            val showFlames = sim.isNitroActive && !hidePlayer
            if (showFlames && !nitroFlameVisible) {
                scn.addEntities(fa.entities)
                nitroFlameVisible = true
            } else if (!showFlames && nitroFlameVisible) {
                scn.removeEntities(fa.entities)
                nitroFlameVisible = false
            }
            if (showFlames && tm.hasComponent(fa.root)) {
                Matrix.setIdentityM(workMat, 0)
                Matrix.translateM(workMat, 0, px, 0.04f, pz)
                Matrix.rotateM(workMat, 0, playerYawDeg, 0f, 1f, 0f)
                Matrix.rotateM(workMat, 0, -sim.leanAngleDeg, 0f, 0f, 1f)
                Matrix.translateM(workMat, 0, 0f, 0f, -2.04f)
                Matrix.scaleM(workMat, 0, 1.05f, 1.05f, 0.9f + sim.flamePulse * 0.85f)
                tm.setTransform(tm.getInstance(fa.root), workMat)
            }
        }

        if (rend.beginFrame(sc, frameTimeNanos)) {
            rend.render(vw)
            rend.endFrame()
        }
    }

    private fun rebuildWorld(
        eng: Engine,
        scn: Scene,
        sim: RaceSimulationEngine,
        light: LightingMode
    ) {
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return

        envBundle?.destroy(eng)
        val env = FilamentEnvironmentFactory.createWorldEnvironment(eng, light)
        envBundle = env
        scn.indirectLight = env.indirectLight
        scn.skybox = env.skybox

        val lm = eng.lightManager
        if (sunEntity != 0 && lm.hasComponent(sunEntity)) {
            val li = lm.getInstance(sunEntity)
            when (light) {
                LightingMode.DAY -> {
                    lm.setColor(li, 1.0f, 0.98f, 0.94f)
                    lm.setIntensity(li, 115_000f)
                    lm.setDirection(li, -0.42f, -0.85f, -0.35f)
                }
                LightingMode.DUSK -> {
                    lm.setColor(li, 1.0f, 0.66f, 0.42f)
                    lm.setIntensity(li, 95_000f)
                    lm.setDirection(li, -0.72f, -0.40f, 0.56f)
                }
                LightingMode.NIGHT -> {
                    lm.setColor(li, 0.68f, 0.82f, 1.0f)
                    lm.setIntensity(li, 55_000f)
                    lm.setDirection(li, -0.25f, -0.85f, -0.35f)
                }
            }
        }

        worldAsset?.let {
            scn.removeEntities(it.entities)
            loader.destroyAsset(it)
        }
        val worldBuf = FilamentStageGlbFactory.buildWorldGlb(sim.world, light)
        worldAsset = loader.createAsset(worldBuf)?.also { wa ->
            resLoader.loadResources(wa)
            wa.releaseSourceData()
            val rm = eng.renderableManager
            for (e in wa.entities) {
                if (rm.hasComponent(e)) {
                    val ri = rm.getInstance(e)
                    rm.setReceiveShadows(ri, true)
                    rm.setCastShadows(ri, false)
                }
            }
            scn.addEntities(wa.entities)
        }
    }

    private fun initVehicles(
        eng: Engine,
        scn: Scene,
        sim: RaceSimulationEngine,
        headlightsOn: Boolean
    ) {
        val loader = assetLoader ?: return
        val resLoader = resourceLoader ?: return

        val carRivals = sim.rivals.filter { it.spec.category == VehicleCategory.CAR }
        val playerIsCar = sim.playerSpec.category == VehicleCategory.CAR
        val totalCarInstances = (if (playerIsCar) 1 else 0) + carRivals.size

        if (totalCarInstances > 0) {
            val instances = arrayOfNulls<FilamentInstance>(totalCarInstances)
            val asset = loader.createInstancedAsset(FilamentAssetCache.getFerrariGlbBuffer(context), instances)
            if (asset != null) {
                resLoader.loadResources(asset)
                asset.releaseSourceData()
                instancedCarAsset = asset

                var cursor = 0
                if (playerIsCar) {
                    val inst = instances[cursor++]
                    if (inst != null) {
                        val rig = FerrariVehicleRig.fromInstance(eng, asset, inst, castShadows = false)
                        rig.applyAppearance(sim.playerPaint, sim.playerRim, isBraking = false, headlightsOn = headlightsOn)
                        scn.addEntities(inst.entities)
                        playerCarRig = rig
                        playerCarEntities = inst.entities
                        playerCarVisibleInScene = true
                    }
                }
                for (ai in carRivals) {
                    val inst = instances[cursor++]
                    if (inst != null) {
                        val rig = FerrariVehicleRig.fromInstance(eng, asset, inst, castShadows = false)
                        rig.applyAppearance(ai.paint, ai.rim, isBraking = false, headlightsOn = headlightsOn)
                        scn.addEntities(inst.entities)
                        rivalCarRigs[ai.id] = rig
                    }
                }
            }
        }

        if (playerIsCar && sim.playerAeroLevel >= 1) {
            val wingBuf = FilamentStageGlbFactory.buildAeroWingGlb(sim.playerAeroLevel, sim.playerPaint.accentColor)
            playerWingAsset = loader.createAsset(wingBuf)?.also { wa ->
                resLoader.loadResources(wa)
                wa.releaseSourceData()
                scn.addEntities(wa.entities)
            }
        }

        sim.playerUnderglow.color?.let { c ->
            val glowBuf = FilamentStageGlbFactory.buildUnderglowQuadGlb(c)
            playerUnderglowAsset = loader.createAsset(glowBuf)?.also { ua ->
                resLoader.loadResources(ua)
                ua.releaseSourceData()
                scn.addEntities(ua.entities)
            }
        }

        if (!playerIsCar) {
            val bikeBuf = FilamentStageGlbFactory.buildSuperbikeGlb(
                spec = sim.playerSpec,
                paint = sim.playerPaint,
                rim = sim.playerRim,
                aeroLevel = sim.playerAeroLevel,
                underglow = sim.playerUnderglow
            )
            playerBikeAsset = loader.createAsset(bikeBuf)?.also { ba ->
                resLoader.loadResources(ba)
                ba.releaseSourceData()
                scn.addEntities(ba.entities)
            }
        }

        for (ai in sim.rivals.filter { it.spec.category == VehicleCategory.BIKE }) {
            val bikeBuf = FilamentStageGlbFactory.buildSuperbikeGlb(
                spec = ai.spec,
                paint = ai.paint,
                rim = ai.rim,
                aeroLevel = 1,
                underglow = com.example.model.VehicleCatalog.underglows.first()
            )
            loader.createAsset(bikeBuf)?.let { ba ->
                resLoader.loadResources(ba)
                ba.releaseSourceData()
                scn.addEntities(ba.entities)
                rivalBikeAssets[ai.id] = ba
            }
        }
    }
}
