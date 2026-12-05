package com.marian1x.agesofsiege.engine

import android.content.Context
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
import com.google.android.filament.MathUtils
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
import com.google.android.filament.filamat.MaterialBuilder
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.utils.KTX1Loader
import com.google.android.filament.utils.Utils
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
class Renderer3D(context: Context) {
    val engine: Engine
    val renderer: Renderer
    val scene: Scene
    /** Second scene for the zoomed-out 3D realm (same sky, its own sun with far-reaching shadows). */
    val realmScene: Scene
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
    /** Transparent ground detail: grass patches, dry spots, worn edges and speckles (flowers, leaves, embers). */
    lateinit var terrainMaterial: Material
    /** Vertex-colored grass, reeds and flowers that sway in the wind. */
    lateinit var foliageMaterial: Material
    /** Banners: the cloth ripples more the farther it is from the pole (local +X). */
    lateinit var clothMaterial: Material
    /** Ground decals (contact shadows, scorch marks): color from the tint, opacity = tint alpha x vertex red. */
    lateinit var decalMaterial: Material
    /** Cartoon outline shells (see [MeshBuilder.outlineInto]): unlit tint, single-sided so only the rim shows. */
    lateinit var inkMaterial: Material
    /** Shared instance for static scenery (white tint, no flash). */
    val defaultLit: MaterialInstance
    /** Shared instance for ocean & pond water (biome-updated per chapter). */
    val waterInstance: MaterialInstance

    private val sunEntity: Int
    private val realmSunEntity: Int
    private val anchorPointLight: Int
    private val pointLights = IntArray(MAX_POINT_LIGHTS)
    private val entities = HashSet<Int>()
    private val meshes = ArrayList<Mesh>()
    private val tmpMat = FloatArray(16)

    companion object {
        const val MAX_POINT_LIGHTS = 4
    }

    var width = 1
        private set
    var height = 1
        private set

    // Camera rig (orbit around a target on the ground).
    var camTargetX = 13f
    var camTargetZ = 8f
    var camDistance = 26f
    var camPitchDeg = 56f
    var camYawDeg = 0f
    /** Camera shake offset in world units (applied to eye and target). */
    var shake = 0f
    val fovDeg = 32.0

    init {
        Filament.init()
        Gltfio.init()
        Utils.init()
        MaterialBuilder.init()
        engine = Engine.Builder().backend(Engine.Backend.OPENGL).build()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        realmScene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)
        view.scene = scene
        view.camera = camera

        buildMaterials()
        buildWaterMaterial()
        buildTerrainMaterials()
        buildClothMaterial()
        buildDecalMaterial()
        MaterialBuilder.shutdown()
        defaultLit = litInstance(0xFFFFFF)
        waterInstance = waterMaterial.createInstance()
        applyWaterBiome(
            floatArrayOf(0.05f, 0.22f, 0.40f),
            floatArrayOf(0.12f, 0.48f, 0.56f),
            floatArrayOf(0.84f, 0.93f, 0.97f),
            emissive = 0f,
        )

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

        // Warm sun with clean single-cascade 2048px soft shadows (avoids cascade seam flicker on mobile GPUs).
        sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.92f, 0.80f)
            .intensity(120_000f)
            .direction(0.45f, -1f, -0.55f)
            .sunAngularRadius(1.6f)
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowCascades = 1
                stable = false
                constantBias = 0.002f
                normalBias = 0.6f
                shadowFar = 70f
            })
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
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply {
                mapSize = 2048
                shadowCascades = 2
                stable = false
                constantBias = 0.004f
                normalBias = 0.8f
                shadowFar = 140f
            })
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

    private fun buildMaterials() {
        litMaterial = compile(
            MaterialBuilder()
                .name("vertexColorLit")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.LIT)
                .doubleSided(true)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec3 c = getColor().rgb * materialParams.tint.rgb;
                        material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                        material.roughness = 0.78;
                        material.metallic = 0.0;
                        material.reflectance = 0.35;
                    }
                    """.trimIndent()
                )
        )
        metalMaterial = compile(
            MaterialBuilder()
                .name("vertexColorMetal")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.LIT)
                .doubleSided(true)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec3 c = getColor().rgb * materialParams.tint.rgb;
                        material.baseColor = vec4(mix(c, vec3(1.0, 0.95, 0.86), materialParams.flash), 1.0);
                        material.roughness = 0.28;
                        material.metallic = 0.78;
                        material.reflectance = 0.65;
                    }
                    """.trimIndent()
                )
        )
        crystalMaterial = compile(
            MaterialBuilder()
                .name("vertexColorCrystal")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.LIT)
                .doubleSided(true)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec3 c = getColor().rgb * materialParams.tint.rgb;
                        material.baseColor = vec4(mix(c, vec3(0.95, 0.99, 1.0), materialParams.flash), 1.0);
                        material.roughness = 0.14;
                        material.metallic = 0.08;
                        material.reflectance = 0.92;
                        material.emissive = vec4(c * 0.28, 0.0);
                    }
                    """.trimIndent()
                )
        )
        glowMaterial = compile(
            MaterialBuilder()
                .name("glow")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.UNLIT)
                .doubleSided(true)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        material.baseColor = vec4(getColor().rgb * materialParams.tint.rgb * (1.0 + materialParams.flash), 1.0);
                    }
                    """.trimIndent()
                )
        )
        ghostMaterial = compile(
            MaterialBuilder()
                .name("ghost")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.UNLIT)
                .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                .doubleSided(true)
                .depthWrite(false)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec4 c = vec4(getColor().rgb * materialParams.tint.rgb, materialParams.tint.a);
                        material.baseColor = vec4(c.rgb * c.a, c.a);
                    }
                    """.trimIndent()
                )
        )
        inkMaterial = compile(
            MaterialBuilder()
                .name("ink")
                // Same vertex layout as the other custom materials (a position-only material would borrow
                // Filament's default material for its depth pass, which fails to link on some GPUs).
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.UNLIT)
                .doubleSided(false)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        material.baseColor = vec4(materialParams.tint.rgb, 1.0);
                    }
                    """.trimIndent()
                )
        )
    }

    private fun buildWaterMaterial() {
        waterMaterial = compile(
            MaterialBuilder()
                .name("water")
                .variable(MaterialBuilder.Variable.CUSTOM0, "pos")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "deepColor")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "shallowColor")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "foamColor")
                .shading(MaterialBuilder.Shading.LIT)
                .materialVertex(
                    """
                    void materialVertex(inout MaterialVertexInputs material) {
                        material.pos = getPosition();
                    }
                    """.trimIndent()
                )
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        vec3 p = variable_pos.xyz;
                        float t = getUserTime().x;
                        float a = sin(p.x * 1.5 + t * 1.4) * 0.45 + sin((p.x + p.z) * 0.85 + t * 0.8) * 0.35 + sin(p.z * 2.4 - t * 1.7) * 0.2;
                        float b = cos(p.z * 1.4 - t * 1.2) * 0.45 + cos((p.x - p.z) * 1.05 - t * 0.95) * 0.35 + cos(p.x * 2.1 + t * 1.5) * 0.2;
                        material.normal = normalize(vec3(a * 0.085, b * 0.085, 1.0));
                        prepareMaterial(material);
                        // Distance outside the island box (-2.2..28.2, -2.2..18.2) creates coastal shallows & animated foam.
                        vec2 center = vec2(13.0, 8.0);
                        vec2 halfExt = vec2(15.2, 10.2);
                        vec2 q = abs(p.xz - center) - halfExt;
                        float edgeDist = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0);
                        float shallow = exp(-max(edgeDist, 0.0) * 0.22);
                        float waveFoam = smoothstep(0.55, 0.92, sin(edgeDist * 2.8 - t * 2.4 + a * 1.3));
                        float foam = clamp(exp(-max(edgeDist, 0.0) * 0.95) * 0.65 + exp(-max(edgeDist, 0.0) * 0.45) * waveFoam * 0.38, 0.0, 1.0);
                        vec3 deepCol = materialParams.deepColor.rgb;
                        vec3 shallowCol = materialParams.shallowColor.rgb;
                        vec3 foamCol = materialParams.foamColor.rgb;
                        float emStrength = materialParams.foamColor.a;
                        vec3 col = mix(deepCol, shallowCol, shallow);
                        col = mix(col, foamCol, foam * 0.72);
                        material.baseColor = vec4(col, 1.0);
                        material.roughness = mix(0.11, 0.45, foam);
                        material.metallic = 0.0;
                        material.reflectance = mix(0.85, 0.35, foam);
                        if (emStrength > 0.001) {
                            float glowMask = clamp(foam * 0.85 + shallow * 0.45 + waveFoam * 0.25, 0.0, 1.2);
                            material.emissive = vec4(foamCol * glowMask * emStrength, 0.0);
                        }
                    }
                    """.trimIndent()
                )
        )
    }

    private fun buildTerrainMaterials() {
        terrainMaterial = compile(
            MaterialBuilder()
                .name("terrainDetail")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .variable(MaterialBuilder.Variable.CUSTOM0, "pos")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "grassDark")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "grassLight")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "dry")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "wear")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "speckA")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "speckB")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "detail")
                .shading(MaterialBuilder.Shading.LIT)
                .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                .depthWrite(false)
                .materialVertex(
                    """
                    void materialVertex(inout MaterialVertexInputs material) {
                        material.pos = getPosition();
                    }
                    """.trimIndent()
                )
                .material(
                    """
                    highp float hash2(highp vec2 p) {
                        p = fract(p * vec2(0.1031, 0.1030));
                        p += dot(p, p.yx + 33.33);
                        return fract((p.x + p.y) * p.x);
                    }
                    float vnoise(highp vec2 p) {
                        highp vec2 i = floor(p);
                        vec2 f = fract(p);
                        vec2 u = f * f * (3.0 - 2.0 * f);
                        return mix(mix(hash2(i), hash2(i + vec2(1.0, 0.0)), u.x),
                                   mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), u.x), u.y);
                    }
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        highp vec2 p = variable_pos.xz;
                        vec4 d = materialParams.detail;
                        float big = vnoise(p * 0.27) * 0.62 + vnoise(p * 0.81 + 5.3) * 0.38;
                        float fine = vnoise(p * 3.3 + 1.7);
                        vec3 col = mix(materialParams.grassDark.rgb, materialParams.grassLight.rgb, smoothstep(0.22, 0.78, big));
                        float dryMask = smoothstep(0.6, 0.82, vnoise(p * 0.43 + 17.0)) * materialParams.dry.a;
                        col = mix(col, materialParams.dry.rgb, dryMask);
                        col *= 0.88 + 0.24 * fine;
                        vec4 v = getColor();
                        col = mix(col, materialParams.wear.rgb, v.r * materialParams.wear.a);
                        // Speckles: flowers, fallen leaves, pebbles or embers, one per lucky cell.
                        highp vec2 cp = p * 6.0;
                        highp vec2 cell = floor(cp);
                        float h = hash2(cell + 0.37);
                        vec2 off = vec2(hash2(cell + 3.1), hash2(cell + 7.7)) - 0.5;
                        float speck = step(h, d.x) * smoothstep(0.15, 0.07, length(fract(cp) - 0.5 - off * 0.55));
                        vec3 sc = mix(materialParams.speckA.rgb, materialParams.speckB.rgb, step(0.5, hash2(cell + 11.0)));
                        col = mix(col, sc, speck);
                        float a = clamp(d.y + 0.35 * abs(big - 0.5) * 2.0 + dryMask * 0.35 + v.r * 0.45 + speck, 0.0, 1.0) * v.g;
                        col *= materialParams.tint.rgb;
                        // Cloud shadows drifting slowly over the field: more cover, less light.
                        float t = getUserTime().x;
                        float cloud = vnoise(p * 0.1 + vec2(t * 0.032, t * 0.018)) * 0.65 + vnoise(p * 0.23 + vec2(t * 0.05, -t * 0.014)) * 0.35;
                        float s = smoothstep(0.52, 0.74, cloud) * d.w * v.g;
                        float a2 = clamp(a + s * 0.42 * (1.0 - a), 0.0, 1.0);
                        vec3 premul = col * a * (1.0 - s * 0.55);
                        material.baseColor = vec4(premul, a2);
                        material.roughness = 0.92;
                        material.metallic = 0.0;
                        material.reflectance = 0.25;
                        material.emissive = vec4(sc * speck * d.z * v.g, 0.0);
                    }
                    """.trimIndent()
                )
        )
        foliageMaterial = compile(
            MaterialBuilder()
                .name("foliage")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "wind")
                .shading(MaterialBuilder.Shading.LIT)
                .doubleSided(false)
                .materialVertex(
                    """
                    void materialVertex(inout MaterialVertexInputs material) {
                        vec3 p = getPosition().xyz;
                        float t = getUserTime().x;
                        float bend = clamp(p.y * 3.2, 0.0, 1.4);
                        bend *= bend;
                        float gust = sin(t * 0.55 + p.x * 0.21 - p.z * 0.13) * 0.5 + 0.5;
                        float w = sin(t * 1.9 + p.x * 1.1 + p.z * 0.7) * 0.65 + sin(t * 3.3 + p.x * 2.7 - p.z * 1.9) * 0.2;
                        float s = materialParams.wind * bend * (0.35 + 0.65 * gust);
                        material.worldPosition.x += (w * 0.05 + 0.03 * gust) * s;
                        material.worldPosition.z += w * 0.032 * s;
                    }
                    """.trimIndent()
                )
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec3 c = getColor().rgb * materialParams.tint.rgb;
                        material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                        material.roughness = 0.85;
                        material.metallic = 0.0;
                        material.reflectance = 0.3;
                    }
                    """.trimIndent()
                )
        )
    }

    private fun buildDecalMaterial() {
        decalMaterial = compile(
            MaterialBuilder()
                .name("decal")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.UNLIT)
                .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
                .doubleSided(true)
                .depthWrite(false)
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        float a = materialParams.tint.a * getColor().r;
                        material.baseColor = vec4(materialParams.tint.rgb * a, a);
                    }
                    """.trimIndent()
                )
        )
    }

    private fun buildClothMaterial() {
        clothMaterial = compile(
            MaterialBuilder()
                .name("cloth")
                .require(MaterialBuilder.VertexAttribute.COLOR)
                .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
                .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
                .shading(MaterialBuilder.Shading.LIT)
                .doubleSided(true)
                .materialVertex(
                    """
                    void materialVertex(inout MaterialVertexInputs material) {
                        vec3 p = getPosition().xyz;
                        float t = getUserTime().x;
                        float k = clamp(p.x / 0.62, 0.0, 1.0);
                        float phase = material.worldPosition.x * 1.3 + material.worldPosition.z * 0.7;
                        float wave = sin(t * 5.2 - p.x * 9.0 + phase) * 0.075 + sin(t * 8.1 - p.x * 15.0 + p.y * 6.0) * 0.022;
                        float lift = cos(t * 4.3 - p.x * 7.0 + phase) * 0.018;
                        vec4 off = getWorldFromModelMatrix() * vec4(-k * 0.05, lift * k, wave * k, 0.0);
                        material.worldPosition.xyz += off.xyz;
                    }
                    """.trimIndent()
                )
                .material(
                    """
                    void material(inout MaterialInputs material) {
                        prepareMaterial(material);
                        vec3 c = getColor().rgb * materialParams.tint.rgb;
                        material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                        material.roughness = 0.9;
                        material.metallic = 0.0;
                        material.reflectance = 0.3;
                    }
                    """.trimIndent()
                )
        )
    }

    fun applyWaterBiome(deep: FloatArray, shallow: FloatArray, foam: FloatArray, emissive: Float = 0f) {
        waterInstance.setParameter("deepColor", deep[0], deep[1], deep[2], 1f)
        waterInstance.setParameter("shallowColor", shallow[0], shallow[1], shallow[2], 1f)
        waterInstance.setParameter("foamColor", foam[0], foam[1], foam[2], emissive)
    }

    private fun prewarmMaterials() {
        val tri = MeshBuilder().apply {
            tri(0f, 0f, 0f, 0.05f, 0f, 0f, 0f, 0f, 0.05f, Palette.WHITE)
        }
        val m = upload(tri)
        for (mat in arrayOf(litMaterial, metalMaterial, crystalMaterial, glowMaterial, ghostMaterial, terrainMaterial, foliageMaterial, clothMaterial, decalMaterial, inkMaterial)) {
            val mi = litInstance(Palette.WHITE, mat, alpha = if (mat === ghostMaterial) 0.01f else 1f)
            if (mat === terrainMaterial) TerrainArt.applyStyle(mi, TerrainArt.style(com.marian1x.agesofsiege.core.LevelTheme.MEADOW))
            if (mat === foliageMaterial) mi.setParameter("wind", 1f)
            val e = createRenderable(m, mi, shadows = false)
            setTransform(e, camTargetX, -2.5f, camTargetZ, scale = 0.02f)
            scene.addEntity(e)
        }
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

    internal fun compile(builder: MaterialBuilder): Material {
        val pkg = builder
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.OPENGL)
            .build()
        check(pkg.isValid) { "Material compilation failed" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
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
            maxScale = 0.90f
            quality = View.QualityLevel.MEDIUM
        }
        view.vignetteOptions = view.vignetteOptions.apply {
            enabled = true
            midPoint = 0.55f
            feather = 0.6f
            roundness = 0.5f
        }
        val look = Look.DEFAULT
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.ACESLegacy())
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
        val vibrance: Float = 1.14f,
    ) {
        companion object {
            val DEFAULT = Look(floatArrayOf(1f, 0.92f, 0.8f), 120_000f, floatArrayOf(0.45f, -1f, -0.55f), 18_000f, 1.1f, 1.1f, 0.03f, 0f, null)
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
        lm.setDirection(sun, look.sunDir[0], look.sunDir[1], look.sunDir[2])
        scene.indirectLight?.intensity = look.ibl
        camera.setExposure(look.exposure, 1f / 125f, 100f)
        view.colorGrading = ColorGrading.Builder()
            .toneMapper(ToneMapper.ACESLegacy())
            .saturation(look.saturation)
            .contrast(look.contrast)
            .vibrance(look.vibrance)
            .whiteBalance(look.temperature, look.tint)
            .build(engine)
        view.bloomOptions = view.bloomOptions.apply { strength = look.bloom }
        val fog = look.fog
        view.fogOptions = view.fogOptions.apply {
            enabled = fog != null
            if (fog != null) {
                color = fog
                density = look.fogDensity
                distance = 8f
                heightFalloff = 0.6f
                maximumOpacity = 0.55f
                height = 0f
            }
        }
    }

    /** High = ambient occlusion, bloom and MSAA 2x (no redundant FXAA); Low = FXAA + lower dynamic resolution. */
    fun setQuality(high: Boolean) {
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = high }
        view.bloomOptions = view.bloomOptions.apply { enabled = high }
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = high
            sampleCount = if (high) 2 else 1
        }
        view.antiAliasing = if (high) View.AntiAliasing.NONE else View.AntiAliasing.FXAA
        view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
            enabled = true
            homogeneousScaling = true
            minScale = if (high) 0.72f else 0.62f
            maxScale = if (high) 0.90f else 0.80f
            quality = if (high) View.QualityLevel.MEDIUM else View.QualityLevel.LOW
        }
    }

    fun litInstance(color: Int, material: Material = litMaterial, alpha: Float = 1f): MaterialInstance {
        val mi = material.createInstance()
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

    /** Uploads a mesh. Interleaved: position (float3), tangent frame (float4), color (ubyte4). */
    fun upload(b: MeshBuilder): Mesh {
        val n = b.vertexCount
        val stride = 32
        val data = ByteBuffer.allocateDirect(n * stride).order(ByteOrder.nativeOrder())
        val q = FloatArray(4)
        for (i in 0 until n) {
            data.putFloat(b.positions[i * 3]); data.putFloat(b.positions[i * 3 + 1]); data.putFloat(b.positions[i * 3 + 2])
            val nx = b.normals[i * 3]; val ny = b.normals[i * 3 + 1]; val nz = b.normals[i * 3 + 2]
            // Any tangent perpendicular to the normal works for flat shading.
            var tx: Float; var ty: Float; var tz: Float
            if (abs(nx) < 0.9f) { tx = 0f; ty = nz; tz = -ny } else { tx = -nz; ty = 0f; tz = nx }
            val tl = sqrt(tx * tx + ty * ty + tz * tz)
            tx /= tl; ty /= tl; tz /= tl
            val bx = ny * tz - nz * ty; val by = nz * tx - nx * tz; val bz = nx * ty - ny * tx
            MathUtils.packTangentFrame(tx, ty, tz, bx, by, bz, nx, ny, nz, q)
            data.putFloat(q[0]); data.putFloat(q[1]); data.putFloat(q[2]); data.putFloat(q[3])
            val c = b.colors[i]
            data.put((MeshBuilder.srgbToLinear(c shr 16 and 0xff) * 255f + 0.5f).toInt().toByte())
            data.put((MeshBuilder.srgbToLinear(c shr 8 and 0xff) * 255f + 0.5f).toInt().toByte())
            data.put((MeshBuilder.srgbToLinear(c and 0xff) * 255f + 0.5f).toInt().toByte())
            data.put(255.toByte())
        }
        data.flip()
        val vb = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(n)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, stride)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 0, VertexBuffer.AttributeType.FLOAT4, 12, stride)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 0, VertexBuffer.AttributeType.UBYTE4, 28, stride)
            .normalized(VertexBuffer.VertexAttribute.COLOR)
            .build(engine)
        vb.setBufferAt(engine, 0, data)

        val indices = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until n) indices.putInt(i)
        indices.flip()
        val ib = IndexBuffer.Builder()
            .indexCount(n)
            .bufferType(IndexBuffer.Builder.IndexType.UINT)
            .build(engine)
        ib.setBuffer(engine, indices)

        val cx = (b.minB[0] + b.maxB[0]) / 2; val cy = (b.minB[1] + b.maxB[1]) / 2; val cz = (b.minB[2] + b.maxB[2]) / 2
        val hx = (b.maxB[0] - b.minB[0]) / 2 + 0.01f; val hy = (b.maxB[1] - b.minB[1]) / 2 + 0.01f; val hz = (b.maxB[2] - b.minB[2]) / 2 + 0.01f
        return Mesh(vb, ib, n, Box(cx, cy, cz, hx, hy, hz)).also { meshes += it }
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

    private fun readAsset(context: Context, path: String): ByteBuffer {
        val bytes = context.assets.open(path).use { it.readBytes() }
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
    private val tanHalfCache = tan(Math.toRadians(fovDeg / 2)).toFloat()

    fun eye(): FloatArray {
        val pitch = Math.toRadians(camPitchDeg.toDouble()).toFloat()
        val yaw = Math.toRadians(camYawDeg.toDouble()).toFloat()
        val horiz = camDistance * cos(pitch)
        eyeBuf[0] = camTargetX + horiz * sin(yaw)
        eyeBuf[1] = camDistance * sin(pitch)
        eyeBuf[2] = camTargetZ + horiz * cos(yaw)
        return eyeBuf
    }

    fun updateCamera() {
        basisValid = false
        val e = eye()
        val s = shake.toDouble()
        camera.lookAt(
            e[0] + s, e[1].toDouble(), e[2].toDouble(),
            camTargetX + s, 0.0, camTargetZ.toDouble(),
            0.0, 1.0, 0.0,
        )
        val aspect = width.toDouble() / height.coerceAtLeast(1)
        camera.setProjection(fovDeg, aspect, 1.0, 320.0, Camera.Fov.VERTICAL)
        if (!showingRealm) {
            val lm = engine.lightManager
            lm.setPosition(lm.getInstance(anchorPointLight), camTargetX, 1.0f, camTargetZ)
        }
    }

    private fun basis(): Array<FloatArray> {
        val e = eye()
        var fx = camTargetX - e[0]; var fy = -e[1]; var fz = camTargetZ - e[2]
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
        val tanHalf = tanHalfCache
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
    fun worldToScreen(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val b = if (basisValid) basisBuf else basis()
        val e = b[0]; val f = b[1]; val r = b[2]; val u = b[3]
        val vx = x - (e[0] + shake); val vy = y - e[1]; val vz = z - e[2]
        val depth = vx * f[0] + vy * f[1] + vz * f[2]
        if (depth <= 0.1f) return false
        val tanHalf = tanHalfCache
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        val px = (vx * r[0] + vy * r[1] + vz * r[2]) / (depth * tanHalf * aspect)
        val py = (vx * u[0] + vy * u[1] + vz * u[2]) / (depth * tanHalf)
        out[0] = (px + 1f) / 2f * width
        out[1] = (1f - py) / 2f * height
        return true
    }

    // ------------------------------------------------------------ frame

    fun render(frameTimeNanos: Long) {
        basisValid = false
        updateCamera()
        val sc = swapChain ?: return
        if (!uiHelper.isReadyToRender) return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    fun destroy() {
        uiHelper.detach()
        for (e in entities.toList()) destroyEntity(e)
        for (m in meshes) {
            engine.destroyVertexBuffer(m.vb)
            engine.destroyIndexBuffer(m.ib)
        }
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
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }
}
