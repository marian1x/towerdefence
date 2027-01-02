package com.marian1x.agesofsiege.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.utils.KTX1Loader
import com.google.android.filament.utils.Utils
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** GPU mesh uploaded to Filament. */
class Mesh(val vb: VertexBuffer, val ib: IndexBuffer, val indexCount: Int, val box: Box)

/**
 * Thin wrapper over Filament: engine, view, lights, post-processing, materials and mesh upload.
 * All calls happen on the main thread.
 */
class Renderer3D(private val context: Context) {
    val engine: Engine
    val renderer: Renderer
    val scene: Scene
    /** Second scene for the zoomed-out 3D realm (same sky, its own sun). */
    val realmScene: Scene
    /** One speck of every material, see [nextSample]. */
    private val sampleScene: Scene
    private val samples = ArrayList<Int>()
    var showingRealm = false
        private set
    val view: View
    val camera: Camera
    private val cameraEntity: Int
    val surfaceView = SurfaceView(context)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null

    lateinit var litMaterial: Material
    lateinit var metalMaterial: Material
    lateinit var crystalMaterial: Material
    lateinit var glowMaterial: Material
    lateinit var ghostMaterial: Material
    lateinit var waterMaterial: Material
    /** White ceramic whose [MeshBuilder.neon] colors shine by themselves (the Cyberpunk age). */
    lateinit var neonMaterial: Material
    /** Vertex-colored grass, reeds and flowers that sway in the wind. */
    lateinit var foliageMaterial: Material
    /** Banners: the cloth ripples more the farther it is from the pole (local +X). */
    lateinit var clothMaterial: Material
    /** Ground decals (contact shadows, scorch marks): color from the tint, opacity = tint alpha x vertex red. */
    lateinit var decalMaterial: Material
    /** Soft clouds of smoke, dust and fire. */
    lateinit var vaporMaterial: Material
    /** How bright the day is, for everything that is not lit by the sun itself: 1 at noon, less at night. */
    val daylight: Float
        get() {
            val e = 16f / currentLook.exposure
            return ((0.72f * currentLook.sunIntensity / 88_000f + 0.28f * currentLook.ibl / 25_000f) * e * e).coerceIn(0.3f, 1.05f)
        }
    /** Shared instance for static scenery (white tint, no flash). */
    val defaultLit: MaterialInstance

    /** Materials whose programs the graphics chip has not seen yet. (Before init, which fills it.) */
    private val unprepared = ArrayList<Material>()
    /** Filament ends the app if a material goes while an instance of it is alive, so all of them are kept in mind. */
    private val materials = ArrayList<Material>()
    private val instances = ArrayList<MaterialInstance>()

    private val sunEntity: Int
    private val realmSunEntity: Int
    private val anchorPointLight: Int
    private val pointLights = IntArray(MAX_POINT_LIGHTS)
    private val entities = HashSet<Int>()
    private val meshes = ArrayList<Mesh>()
    private val tmpMat = FloatArray(16)

    companion object {
        private const val ALL_EFFECTS = 3
        const val MAX_POINT_LIGHTS = 4
        private const val BIAS = 1f / 32767f
        private val BIASED = sqrt(1f - BIAS * BIAS)
        /** Screen colours as the light sees them, 0..255. */
        private val LINEAR = IntArray(256) { (MeshBuilder.srgbToLinear(it) * 255f + 0.5f).toInt() }
        private val REALM_SUN = floatArrayOf(0.5f, -0.9f, -0.45f)
    }

    var width = 1
        private set
    var height = 1
        private set

    // Camera rig (orbit around a target on the ground).
    var camTargetX = 13f
    var camTargetZ = 8f
    /** Height the camera looks at (0 = the ground; only the Ark launch looks up). */
    var camTargetY = 0f
    var camDistance = 26f
    var camPitchDeg = 56f
    var camYawDeg = 0f
    /** Camera shake offset in world units (applied to eye and target). */
    var shake = 0f
    val fovDeg = 32.0
    private val markerLayer: MarkerLayer

    init {
        Filament.init()
        Gltfio.init()
        Utils.init()
        engine = Engine.Builder().backend(Engine.Backend.OPENGL).build()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        realmScene = engine.createScene()
        sampleScene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)
        view.scene = scene
        view.camera = camera

        loadMaterials()
        markerLayer = MarkerLayer(this)
        defaultLit = litInstance(0xFFFFFF)

        setupPostProcessing()

        // Image-based lighting + sky generated with Filament's cmgen from a CC0 Poly Haven HDRI.
        try {
            scene.indirectLight = KTX1Loader.createIndirectLight(engine, readAsset(context, "envs/sky_ibl.ktx"))
                .indirectLight?.apply { intensity = 18_000f }
            scene.skybox = KTX1Loader.createSkybox(engine, readAsset(context, "envs/sky_skybox.ktx")).skybox
        } catch (t: Throwable) {
            scene.skybox = Skybox.Builder().color(0.36f, 0.58f, 0.86f, 1f).build(engine)
            scene.indirectLight = IndirectLight.Builder()
                .irradiance(1, floatArrayOf(0.85f, 0.9f, 1.0f))
                .intensity(32_000f)
                .build(engine)
        }
        realmScene.skybox = scene.skybox
        realmScene.indirectLight = scene.indirectLight

        // Warm sun that turns with the camera ([turnLight]), so nothing has a dark side. It casts no shadows, which
        // would wander over the ground with it: soft contact shade is painted under everything instead.
        sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.92f, 0.80f)
            .intensity(120_000f)
            .direction(0.45f, -1f, -0.55f)
            .sunAngularRadius(1.6f)
            .castShadows(false)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)

        // Always-in-frustum imperceptible anchor point light (0.01 lm vs 120,000 lux sun) so Filament's
        // FView::prepareLighting never toggles VARIANT_DYNAMIC_LIGHTING off/on mid-battle (which otherwise
        // triggers a 2-3s synchronous GLSL shader compile stall on the first Volley/explosion flash).
        anchorPointLight = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.POINT)
            .color(1f, 1f, 1f)
            .intensity(0.01f)
            .falloff(1.5f)
            .position(camTargetX, 1.0f, camTargetZ)
            .castShadows(false)
            .build(engine, anchorPointLight)
        scene.addEntity(anchorPointLight)

        // Pooled dynamic point lights kept permanently in the scene (parked below ground when unused).
        for (i in 0 until MAX_POINT_LIGHTS) {
            val e = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.POINT)
                .color(1f, 0.65f, 0.25f)
                .intensity(0f)
                .falloff(0.05f)
                .position(0f, -100f, 0f)
                .castShadows(false)
                .build(engine, e)
            scene.addEntity(e)
            pointLights[i] = e
        }

        // Pre-warm all custom materials (especially ghostMaterial & crystalMaterial) on Frame 1 under the island
        // so first-time transparent rings / Volley / shockwaves never stall the GPU mid-battle.
        prewarmMaterials()

        realmSunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.93f, 0.82f)
            .intensity(115_000f)
            .direction(0.5f, -0.9f, -0.45f)
            .sunAngularRadius(1.9f)
            .castShadows(false)
            .build(engine, realmSunEntity)
        realmScene.addEntity(realmSunEntity)

        camera.setExposure(16f, 1f / 125f, 100f)

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                displayHelper.attach(renderer, surfaceView.display)
            }

            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(w: Int, h: Int) {
                width = w
                height = h
                view.viewport = Viewport(0, 0, w, h)
                updateCamera()
            }
        }
        uiHelper.attachTo(surfaceView)
    }

    private fun loadMaterials() {
        litMaterial = compile(Shaders.LIT)
        metalMaterial = compile(Shaders.METAL)
        crystalMaterial = compile(Shaders.CRYSTAL)
        glowMaterial = compile(Shaders.GLOW)
        ghostMaterial = compile(Shaders.GHOST)
        waterMaterial = compile(Shaders.WATER)
        neonMaterial = compile(Shaders.NEON)
        foliageMaterial = compile(Shaders.FOLIAGE)
        decalMaterial = compile(Shaders.DECAL)
        vaporMaterial = compile(Shaders.VAPOR)
        clothMaterial = compile(Shaders.CLOTH)
    }

    private fun prewarmMaterials() {
        val tri = MeshBuilder().apply {
            tri(0f, 0f, 0f, 0.05f, 0f, 0f, 0f, 0f, 0.05f, Palette.WHITE)
        }
        val m = upload(tri)
        for (mat in arrayOf(litMaterial, metalMaterial, crystalMaterial, glowMaterial, ghostMaterial, neonMaterial, foliageMaterial, clothMaterial, decalMaterial)) {
            val mi = litInstance(Palette.WHITE, mat, alpha = if (mat === ghostMaterial) 0.01f else 1f)
            if (mat === foliageMaterial) mi.setParameter("wind", 1f)
            val e = createRenderable(m, mi, shadows = false)
            setTransform(e, camTargetX, -2.5f, camTargetZ, scale = 0.02f)
            scene.addEntity(e)
            samples += e
        }
        sampleScene.skybox = scene.skybox
        sampleScene.indirectLight = scene.indirectLight
        sampleScene.addEntity(sunEntity)
        sampleScene.addEntity(anchorPointLight)
    }

    private val pointLightActive = BooleanArray(MAX_POINT_LIGHTS)

    fun setPointLight(slot: Int, x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, intensity: Float, falloff: Float = 4.5f) {
        if (slot !in pointLights.indices) return
        val e = pointLights[slot]
        val lm = engine.lightManager
        val li = lm.getInstance(e)
        lm.setPosition(li, x, y, z)
        lm.setColor(li, r, g, b)
        lm.setIntensity(li, intensity)
        lm.setFalloff(li, falloff)
        pointLightActive[slot] = true
    }

    fun clearPointLight(slot: Int) {
        if (slot !in pointLights.indices) return
        if (pointLightActive[slot]) {
            val lm = engine.lightManager
            val li = lm.getInstance(pointLights[slot])
            lm.setIntensity(li, 0f)
            lm.setFalloff(li, 0.05f)
            lm.setPosition(li, 0f, -100f, 0f)
            pointLightActive[slot] = false
        }
    }

    fun clearPointLights(fromSlot: Int = 0) {
        for (i in fromSlot.coerceAtLeast(0) until pointLights.size) clearPointLight(i)
    }

    internal fun compile(shader: Shader): Material {
        val pkg = compiled(shader)
        return Material.Builder().payload(pkg, pkg.remaining()).build(engine).also {
            materials += it
            unprepared += it
        }
    }

    /** An instance that lives as long as the renderer. */
    internal fun instance(material: Material): MaterialInstance = material.createInstance().also { instances += it }

    private fun compiled(shader: Shader): ByteBuffer {
        try {
            return readAsset(context, "shaders/${shader.file}")
        } catch (_: IOException) {
            // Changed since tools/shaders.py ran last.
        }
        val kept = File(context.cacheDir, "shaders/${shader.file}")
        runCatching { kept.readBytes() }.getOrNull()?.let { return direct(it) }
        Log.w("AgesOfSiege", "Shader ${shader.file} is not in the app, compiling it")
        val pkg = shader.compile()
        runCatching {
            val bytes = ByteArray(pkg.remaining()).also { pkg.duplicate().get(it) }
            kept.parentFile?.mkdirs()
            val part = File(kept.path + ".part")
            part.writeBytes(bytes)
            part.renameTo(kept)
        }
        return pkg
    }

    /** Programs on their way to the graphics chip. */
    class Preparation internal constructor(private var left: Int) {
        private val since = SystemClock.uptimeMillis()
        internal fun finished() { left-- }
        /** (Nothing waits forever: what is missing then is prepared while drawing, as it would be without all this.) */
        val done: Boolean get() = left <= 0 || SystemClock.uptimeMillis() - since > 8_000
    }

    /**
     * Has the programs of all new materials and of [more] prepared in the background. A picture that needs a program
     * which isn't ready waits for it, and whoever talks to the graphics driver in the meantime (closing the app, for
     * example) waits too.
     */
    internal fun prepare(more: Collection<Material> = emptyList(), urgent: Boolean = false): Preparation {
        val all = unprepared + more
        unprepared.clear()
        val p = Preparation(all.size)
        val main = Handler(Looper.getMainLooper())
        val bits = Material.UserVariantFilterBit.DIRECTIONAL_LIGHTING or Material.UserVariantFilterBit.DYNAMIC_LIGHTING or
            Material.UserVariantFilterBit.SKINNING or Material.UserVariantFilterBit.FOG
        for (m in all) m.compile(if (urgent) Material.CompilerPriorityQueue.CRITICAL else Material.CompilerPriorityQueue.HIGH, bits, main) { p.finished() }
        engine.flush()
        return p
    }

    private var firstShaders: Preparation? = null

    /** Everything for the first picture has been created; it is drawn as soon as the programs are ready. */
    fun begin(models: Collection<Material>) {
        firstShaders = prepare(models, urgent = true)
        nextSample()
    }

    private fun setupPostProcessing() {
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
            enabled = true
            radius = 0.5f
            intensity = 1.1f
            power = 1.2f
        }
        view.bloomOptions = view.bloomOptions.apply {
            enabled = true
            strength = 0.05f
            levels = 6
            threshold = true
        }
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = true
            sampleCount = 2
        }
        // Avoid redundant MSAA + FXAA double anti-aliasing on High quality; Low quality switches to FXAA-only.
        view.antiAliasing = View.AntiAliasing.NONE
        view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
            enabled = true
            homogeneousScaling = true
            minScale = 0.72f
            maxScale = 1.0f
            quality = View.QualityLevel.MEDIUM
        }
        // At a reduced resolution the glow would otherwise pick up what lies beside the picture: colored lights at its edges.
        view.guardBandOptions = view.guardBandOptions.apply { enabled = true }
        view.vignetteOptions = view.vignetteOptions.apply {
            enabled = true
            midPoint = 0.78f
            feather = 0.8f
            roundness = 0.4f
        }
        val look = Look.DEFAULT
        applyFog(look)
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.PBRNeutral())
            .saturation(look.saturation)
            .contrast(look.contrast)
            .vibrance(look.vibrance)
            .whiteBalance(look.temperature, look.tint)
            .build(engine)
    }

    /** Lighting mood of a battlefield (levels); [Look.DEFAULT] for the realm base and menus. */
    class Look(
        val sun: FloatArray, val sunIntensity: Float, val sunDir: FloatArray, val ibl: Float,
        val saturation: Float, val contrast: Float, val temperature: Float, val tint: Float,
        val fog: FloatArray?, val fogDensity: Float = 0f, val bloom: Float = 0.05f, val exposure: Float = 16f,
        /** Boosts muted colors more than saturated ones (keeps skin and gold from clipping). */
        val vibrance: Float = 1.02f,
    ) {
        companion object {
            val DEFAULT = Look(floatArrayOf(1f, 0.94f, 0.84f), 88_000f, floatArrayOf(0.5f, -1f, -0.42f), 25_000f, 1.0f, 1.03f, 0.02f, 0f, null)
        }
    }

    private var currentLook = Look.DEFAULT

    fun applyLook(look: Look) {
        if (look === currentLook) return
        currentLook = look
        val lm = engine.lightManager
        val sun = lm.getInstance(sunEntity)
        lm.setColor(sun, look.sun[0], look.sun[1], look.sun[2])
        lm.setIntensity(sun, look.sunIntensity)
        turnLight()
        scene.indirectLight?.intensity = look.ibl
        camera.setExposure(look.exposure, 1f / 125f, 100f)
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.PBRNeutral())
            .saturation(look.saturation)
            .contrast(look.contrast)
            .vibrance(look.vibrance)
            .whiteBalance(look.temperature, look.tint)
            .build(engine)
        view.bloomOptions = view.bloomOptions.apply { strength = look.bloom }
        applyFog(look)
    }

    private val skyTurn = FloatArray(9)

    /** Turns sun and sky light with the camera: every side of a building looks the same when it faces the player. */
    private fun turnLight() {
        val yaw = Math.toRadians(camYawDeg.toDouble()).toFloat()
        val c = cos(yaw); val s = sin(yaw)
        val lm = engine.lightManager
        val d = if (showingRealm) REALM_SUN else currentLook.sunDir
        lm.setDirection(lm.getInstance(if (showingRealm) realmSunEntity else sunEntity), d[0] * c + d[2] * s, d[1], d[2] * c - d[0] * s)
        // Column-major rotation around Y; both scenes share the sky light.
        val m = skyTurn
        m[0] = c; m[1] = 0f; m[2] = -s
        m[3] = 0f; m[4] = 1f; m[5] = 0f
        m[6] = s; m[7] = 0f; m[8] = c
        scene.indirectLight?.setRotation(m)
    }

    /**
     * Fog stays on, far too thin to see in clear weather: Filament compiles separate shaders with and without it, so
     * switching it (a density of exactly 0 also counts as off) would stall the first foggy battle.
     */
    private fun applyFog(look: Look) {
        view.fogOptions = view.fogOptions.apply {
            enabled = true
            look.fog?.let { color = it }
            density = if (look.fog != null) look.fogDensity else 0.00001f
            distance = 8f
            heightFalloff = 0.6f
            maximumOpacity = 0.55f
            height = 0f
        }
    }

    // ------------------------------------------------------------------ the way into space (Ark launch)

    private var earthSky: Skybox? = null
    private val spaceSky by lazy { Skybox.Builder().color(0.46f, 0.2f, 0.44f, 1f).build(engine) }

    /** Swaps the sky for a plain one that [space] can darken. Meant to be hidden by a cut. */
    fun beginSpace() {
        if (earthSky != null) return
        earthSky = scene.skybox
        scene.skybox = spaceSky
        space(0f)
    }

    /** 0 = dusk, 1 = open space. */
    fun space(k: Float) {
        spaceSky.setColor(0.46f + (0.012f - 0.46f) * k, 0.2f + (0.014f - 0.2f) * k, 0.44f + (0.05f - 0.44f) * k, 1f)
        view.fogOptions = view.fogOptions.apply { maximumOpacity = 0.55f * (1f - k).coerceIn(0f, 1f) }
    }

    fun endSpace() {
        scene.skybox = earthSky ?: return
        earthSky = null
        applyFog(currentLook)
    }

    private var high = true

    /**
     * The first pictures are drawn behind the start screen: one material after the other, then the world, then one
     * effect more every time. A driver finishes a program when it is used for the first time, and with everything in one
     * picture it is busy for seconds, for which a phone that is locked at that moment has to wait.
     */
    private var effects = 0
    private var picturesWithThese = 0

    private fun nextSample(): Boolean {
        if (samples.isEmpty()) return false
        if (sampleScene.hasEntity(samples.first())) sampleScene.remove(samples.removeAt(0))
        samples.firstOrNull()?.let { sampleScene.addEntity(it) }
        view.scene = if (samples.isNotEmpty()) sampleScene else if (showingRealm) realmScene else scene
        return true
    }

    private fun nextEffect() {
        if (nextSample() || ++picturesWithThese < 2) return
        picturesWithThese = 0
        if (effects < ALL_EFFECTS) {
            effects++
            setQuality(high)
        } else ready = true
    }

    /** High = ambient occlusion, bloom and MSAA 4x (no redundant FXAA); Low = FXAA + lower dynamic resolution. */
    fun setQuality(high: Boolean) {
        this.high = high
        view.isPostProcessingEnabled = effects >= 1
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = high && effects >= 2 }
        view.bloomOptions = view.bloomOptions.apply { enabled = high && effects >= 3 }
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = high
            sampleCount = if (high) 4 else 1
        }
        view.antiAliasing = if (high) View.AntiAliasing.NONE else View.AntiAliasing.FXAA
        view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
            enabled = true
            homogeneousScaling = true
            minScale = if (high) 0.72f else 0.62f
            maxScale = if (high) 1.0f else 0.85f
            quality = if (high) View.QualityLevel.MEDIUM else View.QualityLevel.LOW
        }
    }

    fun litInstance(color: Int, material: Material = litMaterial, alpha: Float = 1f): MaterialInstance {
        val mi = instance(material)
        setTint(mi, color, alpha)
        mi.setParameter("flash", 0f)
        return mi
    }

    fun setTint(mi: MaterialInstance, color: Int, alpha: Float = 1f) {
        mi.setParameter(
            "tint",
            MeshBuilder.srgbToLinear(color shr 16 and 0xff),
            MeshBuilder.srgbToLinear(color shr 8 and 0xff),
            MeshBuilder.srgbToLinear(color and 0xff),
            alpha,
        )
    }

    /** Uploads a mesh. Interleaved: position (float3), tangent frame (float4), color (ubyte4). [index] = corners shared between triangles. */
    fun upload(b: MeshBuilder, index: IntArray? = null): Mesh {
        val n = b.vertexCount
        val stride = 32
        // (One plain array filled here and copied in one go: a call into Filament for every vertex took half the time of
        // a scene change.)
        val words = IntArray(n * 8)
        val q = FloatArray(4)
        var at = 0
        for (i in 0 until n) {
            words[at++] = b.positions[i * 3].toRawBits()
            words[at++] = b.positions[i * 3 + 1].toRawBits()
            words[at++] = b.positions[i * 3 + 2].toRawBits()
            tangentFrame(b.normals[i * 3], b.normals[i * 3 + 1], b.normals[i * 3 + 2], q)
            for (k in 0..3) words[at++] = q[k].toRawBits()
            val c = b.colors[i]
            words[at++] = LINEAR[c shr 16 and 0xff] or (LINEAR[c shr 8 and 0xff] shl 8) or (LINEAR[c and 0xff] shl 16) or ((MeshBuilder.paint(c).toInt() and 0xff) shl 24)
        }
        val data = ByteBuffer.allocateDirect(n * stride).order(ByteOrder.nativeOrder())
        data.asIntBuffer().put(words)
        val vb = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(n)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, stride)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.FLOAT4, 12, stride)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 0, VertexBuffer.AttributeType.UBYTE4, 28, stride)
            .normalized(VertexBuffer.VertexAttribute.COLOR)
            .build(engine)
        vb.setBufferAt(engine, 0, data)

        val count = index?.size ?: n
        val indices = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
        indices.asIntBuffer().put(index ?: IntArray(n) { it })
        val ib = IndexBuffer.Builder()
            .indexCount(count)
            .bufferType(IndexBuffer.Builder.IndexType.UINT)
            .build(engine)
        ib.setBuffer(engine, indices)

        val cx = (b.minB[0] + b.maxB[0]) / 2; val cy = (b.minB[1] + b.maxB[1]) / 2; val cz = (b.minB[2] + b.maxB[2]) / 2
        val hx = (b.maxB[0] - b.minB[0]) / 2 + 0.01f; val hy = (b.maxB[1] - b.minB[1]) / 2 + 0.01f; val hz = (b.maxB[2] - b.minB[2]) / 2 + 0.01f
        return Mesh(vb, ib, count, Box(cx, cy, cz, hx, hy, hz)).also { meshes += it }
    }

    /** The same as MathUtils.packTangentFrame with any tangent at right angles to the normal ([nx], [ny], [nz]). */
    private fun tangentFrame(nx: Float, ny: Float, nz: Float, q: FloatArray) {
        var tx: Float; var ty: Float; var tz: Float
        if (abs(nx) < 0.9f) { tx = 0f; ty = nz; tz = -ny } else { tx = -nz; ty = 0f; tz = nx }
        val tl = sqrt(tx * tx + ty * ty + tz * tz)
        tx /= tl; ty /= tl; tz /= tl
        val bx = ny * tz - nz * ty; val by = nz * tx - nx * tz; val bz = nx * ty - ny * tx
        var x: Float; var y: Float; var z: Float; var w: Float
        val trace = tx + by + nz
        if (trace > 0f) {
            val s = sqrt(trace + 1f) * 2f
            w = s / 4f; x = (bz - ny) / s; y = (nx - tz) / s; z = (ty - bx) / s
        } else if (tx > by && tx > nz) {
            val s = sqrt(1f + tx - by - nz) * 2f
            w = (bz - ny) / s; x = s / 4f; y = (bx + ty) / s; z = (nx + tz) / s
        } else if (by > nz) {
            val s = sqrt(1f + by - tx - nz) * 2f
            w = (nx - tz) / s; x = (bx + ty) / s; y = s / 4f; z = (ny + bz) / s
        } else {
            val s = sqrt(1f + nz - tx - by) * 2f
            w = (ty - bx) / s; x = (nx + tz) / s; y = (ny + bz) / s; z = s / 4f
        }
        val l = sqrt(x * x + y * y + z * z + w * w) * (if (w < 0f) -1f else 1f)
        x /= l; y /= l; z /= l; w /= l
        // The sign of w tells which way the frame is turned, so it must not vanish.
        if (w < BIAS) {
            w = BIAS
            x *= BIASED; y *= BIASED; z *= BIASED
        }
        q[0] = -x; q[1] = -y; q[2] = -z; q[3] = -w
    }

    /** Creates a renderable entity (not yet added to the scene). */
    fun createRenderable(mesh: Mesh, mi: MaterialInstance, shadows: Boolean = true): Int {
        val e = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(mesh.box)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vb, mesh.ib, 0, mesh.indexCount)
            .material(0, mi)
            .castShadows(shadows)
            .receiveShadows(true)
            .culling(true)
            .build(engine, e)
        engine.transformManager.create(e)
        entities += e
        return e
    }

    /** Coarse draw order among transparent renderables: 0 draws first (under everything), 7 last. */
    fun setPriority(e: Int, priority: Int) {
        val rm = engine.renderableManager
        if (rm.hasComponent(e)) rm.setPriority(rm.getInstance(e), priority.coerceIn(0, 7))
    }

    fun setTransform(e: Int, x: Float, y: Float, z: Float, yaw: Float = 0f, scale: Float = 1f, pitch: Float = 0f, sy: Float = scale) {
        val tm = engine.transformManager
        val inst = tm.getInstance(e)
        val c = cos(yaw); val s = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        // R = Ry(yaw) * Rx(pitch), column-major, scaled.
        val m = tmpMat
        m[0] = c * scale; m[1] = 0f; m[2] = -s * scale; m[3] = 0f
        m[4] = s * sp * sy; m[5] = cp * sy; m[6] = c * sp * sy; m[7] = 0f
        m[8] = s * cp * scale; m[9] = -sp * scale; m[10] = c * cp * scale; m[11] = 0f
        m[12] = x; m[13] = y; m[14] = z; m[15] = 1f
        tm.setTransform(inst, m)
    }

    /** A square that faces the camera, pulled [toward] it so that the ground doesn't cut it. */
    fun setBillboard(e: Int, x: Float, y: Float, z: Float, size: Float, toward: Float) {
        val b = if (basisValid) basisBuf else basis()
        val f = b[1]; val r = b[2]; val u = b[3]
        val m = tmpMat
        m[0] = r[0] * size; m[1] = r[1] * size; m[2] = r[2] * size; m[3] = 0f
        m[4] = u[0] * size; m[5] = u[1] * size; m[6] = u[2] * size; m[7] = 0f
        m[8] = -f[0] * size; m[9] = -f[1] * size; m[10] = -f[2] * size; m[11] = 0f
        m[12] = x - f[0] * toward; m[13] = y - f[1] * toward; m[14] = z - f[2] * toward; m[15] = 1f
        engine.transformManager.let { it.setTransform(it.getInstance(e), m) }
    }

    /** Turns [e] around the axis that looks at the south (the sails of a windmill). */
    fun setRoll(e: Int, x: Float, y: Float, z: Float, roll: Float, scale: Float = 1f) {
        val tm = engine.transformManager
        val c = cos(roll) * scale; val s = sin(roll) * scale
        val m = tmpMat
        m[0] = c; m[1] = s; m[2] = 0f; m[3] = 0f
        m[4] = -s; m[5] = c; m[6] = 0f; m[7] = 0f
        m[8] = 0f; m[9] = 0f; m[10] = scale; m[11] = 0f
        m[12] = x; m[13] = y; m[14] = z; m[15] = 1f
        tm.setTransform(tm.getInstance(e), m)
    }

    private fun readAsset(context: Context, path: String): ByteBuffer {
        return direct(context.assets.open(path).use { it.readBytes() })
    }

    private fun direct(bytes: ByteArray): ByteBuffer {
        return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
    }

    /** Switches what the camera looks at: the base diorama or the 3D realm. */
    fun showRealm(realm: Boolean) {
        showingRealm = realm
        view.scene = if (realm) realmScene else scene
    }

    /** Frees a mesh that is no longer used by any renderable (e.g. rebuilt fog). */
    fun destroyMesh(m: Mesh) {
        if (meshes.remove(m)) {
            engine.destroyVertexBuffer(m.vb)
            engine.destroyIndexBuffer(m.ib)
        }
    }

    fun destroyEntity(e: Int) {
        scene.remove(e)
        realmScene.remove(e)
        engine.destroyEntity(e)
        EntityManager.get().destroy(e)
        entities -= e
    }

    // ------------------------------------------------------------ camera

    // Pre-allocated camera scratch buffers (eliminates per-frame GC churn in WorldOverlay & panning).
    private val eyeBuf = FloatArray(3)
    private val fwdBuf = FloatArray(3)
    private val rightBuf = FloatArray(3)
    private val upBuf = FloatArray(3)
    private val basisBuf = arrayOf(eyeBuf, fwdBuf, rightBuf, upBuf)
    private val rayBuf = FloatArray(6)
    private var basisValid = false
    internal val tanHalfFov = tan(Math.toRadians(fovDeg / 2)).toFloat()

    fun eye(): FloatArray {
        val pitch = Math.toRadians(camPitchDeg.toDouble()).toFloat()
        val yaw = Math.toRadians(camYawDeg.toDouble()).toFloat()
        val horiz = camDistance * cos(pitch)
        eyeBuf[0] = camTargetX + horiz * sin(yaw)
        eyeBuf[1] = camTargetY + camDistance * sin(pitch)
        eyeBuf[2] = camTargetZ + horiz * cos(yaw)
        return eyeBuf
    }

    fun updateCamera() {
        basisValid = false
        val e = eye()
        val s = shake.toDouble()
        camera.lookAt(
            e[0] + s, e[1].toDouble(), e[2].toDouble(),
            camTargetX + s, camTargetY.toDouble(), camTargetZ.toDouble(),
            0.0, 1.0, 0.0,
        )
        val aspect = width.toDouble() / height.coerceAtLeast(1)
        camera.setProjection(fovDeg, aspect, 1.0, 320.0, Camera.Fov.VERTICAL)
        turnLight()
        if (!showingRealm) {
            val lm = engine.lightManager
            lm.setPosition(lm.getInstance(anchorPointLight), camTargetX, 1.0f, camTargetZ)
        }
    }

    private fun basis(): Array<FloatArray> {
        val e = eye()
        var fx = camTargetX - e[0]; var fy = camTargetY - e[1]; var fz = camTargetZ - e[2]
        val fl = sqrt(fx * fx + fy * fy + fz * fz); fx /= fl; fy /= fl; fz /= fl
        fwdBuf[0] = fx; fwdBuf[1] = fy; fwdBuf[2] = fz
        // right = forward x up(0,1,0)
        var rx = -fz; var rz = fx
        val rl = sqrt(rx * rx + rz * rz); rx /= rl; rz /= rl
        rightBuf[0] = rx; rightBuf[1] = 0f; rightBuf[2] = rz
        // up = right x forward
        upBuf[0] = -rz * fy
        upBuf[1] = rz * fx - rx * fz
        upBuf[2] = rx * fy
        basisValid = true
        return basisBuf
    }

    /** Screen pixel -> world ray: [ox, oy, oz, dx, dy, dz] (reuses internal buffer). */
    fun screenRay(sx: Float, sy: Float): FloatArray {
        val b = basis()
        val e = b[0]; val f = b[1]; val r = b[2]; val u = b[3]
        val tanHalf = tanHalfFov
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        val nx = 2f * sx / width - 1f
        val ny = 1f - 2f * sy / height
        rayBuf[0] = e[0] + shake; rayBuf[1] = e[1]; rayBuf[2] = e[2]
        rayBuf[3] = f[0] + r[0] * nx * tanHalf * aspect + u[0] * ny * tanHalf
        rayBuf[4] = f[1] + r[1] * nx * tanHalf * aspect + u[1] * ny * tanHalf
        rayBuf[5] = f[2] + r[2] * nx * tanHalf * aspect + u[2] * ny * tanHalf
        return rayBuf
    }

    /** Screen pixel -> point on the ground plane (y = planeY). Writes into [out]. */
    fun screenToGround(sx: Float, sy: Float, planeY: Float = 0f, out: FloatArray = FloatArray(3)): FloatArray? {
        val ray = screenRay(sx, sy)
        val dy = ray[4]
        if (abs(dy) < 1e-5f) return null
        val t = (planeY - ray[1]) / dy
        if (t < 0) return null
        out[0] = ray[0] + ray[3] * t
        out[1] = planeY
        out[2] = ray[2] + ray[5] * t
        return out
    }

    /** World point -> screen pixel; false if behind the camera. */
    fun worldToScreen(x: Float, y: Float, z: Float, out: FloatArray): Boolean =
        project(if (basisValid) basisBuf else basis(), shake, x, y, z, out)

    /**
     * The same for texts of the user interface. They reach the screen a little earlier than the 3D picture of the same
     * moment, so they follow the picture drawn before; this keeps them in place while the camera moves.
     */
    fun worldToPicture(x: Float, y: Float, z: Float, out: FloatArray): Boolean =
        if (framesDrawn < 2) worldToScreen(x, y, z, out) else project(shownView.basis, shownView.shake, x, y, z, out)

    private class DrawnView {
        val basis = Array(4) { FloatArray(3) }
        var shake = 0f
    }

    private var shownView = DrawnView()
    private var latestView = DrawnView()

    private fun rememberView() {
        val v = shownView
        shownView = latestView
        latestView = v
        val b = if (basisValid) basisBuf else basis()
        for (i in b.indices) b[i].copyInto(v.basis[i])
        v.shake = shake
    }

    private fun project(b: Array<FloatArray>, shake: Float, x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val e = b[0]; val f = b[1]; val r = b[2]; val u = b[3]
        val vx = x - (e[0] + shake); val vy = y - e[1]; val vz = z - e[2]
        val depth = vx * f[0] + vy * f[1] + vz * f[2]
        if (depth <= 0.1f) return false
        val tanHalf = tanHalfFov
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        val px = (vx * r[0] + vy * r[1] + vz * r[2]) / (depth * tanHalf * aspect)
        val py = (vx * u[0] + vy * u[1] + vz * u[2]) / (depth * tanHalf)
        out[0] = (px + 1f) / 2f * width
        out[1] = (1f - py) / 2f * height
        return true
    }

    // ------------------------------------------------------------ frame

    /** Frames sent to the screen so far. Filament leaves frames out while it is still busy with earlier ones. */
    var framesDrawn = 0
        private set
    /** A few frames have gone to the screen: the first ones wait for their shaders. */
    var ready by mutableStateOf(false)
        private set

    /** Draws the flat markers over the battlefield, once for every picture. */
    var drawMarkers: ((MarkerLayer) -> Unit)? = null

    fun render(frameTimeNanos: Long) {
        basisValid = false
        updateCamera()
        val sc = swapChain ?: return
        if (!uiHelper.isReadyToRender) return
        if (firstShaders?.done == false) {
            // Empty pictures behind the start screen keep the driver going.
            if (renderer.beginFrame(sc, frameTimeNanos)) renderer.endFrame()
            return
        }
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            val draw = drawMarkers.takeIf { !showingRealm }
            markerLayer.begin()
            draw?.invoke(markerLayer)
            markerLayer.end()
            rememberView()
            renderer.render(view)
            renderer.endFrame()
            framesDrawn++
            if (!ready) nextEffect()
        }
    }

    fun destroy() {
        uiHelper.detach()
        markerLayer.destroy()
        for (e in entities.toList()) destroyEntity(e)
        for (m in meshes) {
            engine.destroyVertexBuffer(m.vb)
            engine.destroyIndexBuffer(m.ib)
        }
        for (mi in instances) engine.destroyMaterialInstance(mi)
        for (m in materials) engine.destroyMaterial(m)
        engine.destroyEntity(sunEntity)
        EntityManager.get().destroy(sunEntity)
        engine.destroyEntity(anchorPointLight)
        EntityManager.get().destroy(anchorPointLight)
        for (pl in pointLights) {
            engine.destroyEntity(pl)
            EntityManager.get().destroy(pl)
        }
        engine.destroyEntity(realmSunEntity)
        EntityManager.get().destroy(realmSunEntity)
        engine.destroyScene(realmScene)
        engine.destroyScene(sampleScene)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}
