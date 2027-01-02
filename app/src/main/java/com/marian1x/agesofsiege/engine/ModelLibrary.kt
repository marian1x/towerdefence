package com.marian1x.agesofsiege.engine

import android.content.Context
import com.google.android.filament.EntityManager
import com.google.android.filament.Material
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One placed copy of a glTF model (built by tools/blender/build_assets.py). */
class Model internal constructor(
    val name: String,
    val instance: FilamentInstance,
    private val animIndex: Map<String, Int>,
    /** The pool this copy came from: another one for the enemy's colours. */
    internal val pool: String = name,
) {
    val root: Int get() = instance.root
    val animator: Animator get() = instance.animator
    internal var inScene = false
    internal var scene: Scene? = null

    fun hasAnimation(anim: String) = anim in animIndex

    fun duration(anim: String): Float = animIndex[anim]?.let { animator.getAnimationDuration(it) } ?: 0f

    /** Poses the model at [time] seconds into [anim]. */
    fun animate(anim: String, time: Float, loop: Boolean = true) {
        val i = animIndex[anim] ?: return
        val d = animator.getAnimationDuration(i)
        val t = if (loop && d > 0f) time % d else min(time, d)
        animator.applyAnimation(i, t)
        animator.updateBoneMatrices()
    }
}

/**
 * Loads GLB models from assets/models and hands out pooled instances.
 * Instances of the same model share vertex buffers and textures (glTF instancing).
 */
class ModelLibrary(private val r: Renderer3D, private val context: Context) {
    private val materials = UbershaderProvider(r.engine)
    private val assetLoader = AssetLoader(r.engine, materials, EntityManager.get())
    private val resourceLoader = ResourceLoader(r.engine)
    private val sources = HashMap<String, ByteBuffer>()
    private val free = HashMap<String, ArrayDeque<Model>>()
    private val assets = ArrayList<FilamentAsset>()
    private val boundsByName = HashMap<String, FloatArray>()
    /** Everything of the last age shares one material whose lights shine (see "Neon" in tools/blender/kit.py). */
    private val neon by lazy { r.litInstance(0xFFFFFF, r.neonMaterial) }

    private val meta: JsonObject = context.assets.open("models/models.json").use {
        Json.parseToJsonElement(it.readBytes().decodeToString()).jsonObject
    }

    /** Height where a tower's weapon / crew stands (from the asset pipeline). */
    fun headY(name: String): Float =
        meta[name]?.jsonObject?.get("headY")?.jsonPrimitive?.floatOrNull ?: 0f

    private fun source(pool: String): ByteBuffer = sources.getOrPut(pool) {
        val bytes = context.assets.open("models/${plain(pool)}.glb").use { it.readBytes() }
        if (pool.startsWith(FOE)) recolor(bytes, ::crimson)
        paints[pool.substringBefore('/', "")]?.let { p -> recolor(bytes) { c -> p.paint(c) } }
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
    }

    /** Other colours for a whole building: its stone, its roofs and its ornaments (sRGB). */
    class Paint(val key: String, wall: Int, roof: Int, trim: Int) {
        private val wall = linear(wall)
        private val roof = linear(roof)
        private val trim = linear(trim)

        private fun linear(rgb: Int) = FloatArray(3) { ((rgb shr (16 - 8 * it) and 255) / 255f).pow(2.2f) }

        /** Changes the linear colour [c] (0..65535) and keeps its shade. */
        fun paint(c: IntArray) {
            val (r, g, b) = c
            val high = max(r, max(g, b))
            val low = min(r, min(g, b))
            val (target, middle) = when {
                b >= 1300 && b >= g * 2 && r <= g -> roof to 26_000f // cloth and roofs
                r > 15_000 && b < r / 5 && g > r / 3 -> trim to 48_000f // brass
                high > 1500 && low * 5 > high * 2 -> wall to 34_000f // stone, plaster, mortar
                else -> return
            }
            val light = (high / middle).coerceIn(0.12f, 1.5f)
            for (i in 0..2) c[i] = (target[i] * light * 65535f).toInt().coerceIn(0, 65535)
        }
    }

    private val paints = HashMap<String, Paint>()

    /** The model behind a pool: painted ones are called "paint/model". */
    private fun plain(pool: String) = pool.removePrefix(FOE).substringAfter('/')

    /** The blue cloth and roofs of a model turn crimson; stone, wood, gold and skin stay. */
    private fun crimson(c: IntArray) {
        val (r, g, b) = c
        // Strong blues only: grey stone is bluish too, but pale.
        if (b < 1300 || b < g * 2 || r > g) return
        c[0] = (b * 0.92f).toInt()
        c[1] = (r * 0.9f).toInt()
        c[2] = (g * 0.45f).toInt()
    }

    /** Runs [change] over the colour of every vertex. Colours are linear, 0..65535. */
    private fun recolor(glb: ByteArray, change: (IntArray) -> Unit) {
        val buf = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        val jsonSize = buf.getInt(12)
        val json = Json.parseToJsonElement(String(glb, 20, jsonSize, Charsets.UTF_8)).jsonObject
        val data = 20 + jsonSize + 8
        fun JsonObject.int(key: String) = get(key)?.jsonPrimitive?.intOrNull
        val accessors = json["accessors"]?.jsonArray ?: return
        val views = json["bufferViews"]?.jsonArray ?: return
        val colors = json["meshes"]?.jsonArray.orEmpty().flatMap { it.jsonObject["primitives"]?.jsonArray.orEmpty() }
            .mapNotNull { it.jsonObject["attributes"]?.jsonObject?.int("COLOR_0") }.toSet()
        val rgb = IntArray(3)
        for (i in colors) {
            val a = accessors[i].jsonObject
            if (a.int("componentType") != 5123) continue
            val view = views[a.int("bufferView") ?: continue].jsonObject
            val stride = view.int("byteStride") ?: if (a["type"]?.jsonPrimitive?.content == "VEC4") 8 else 6
            val start = data + (view.int("byteOffset") ?: 0) + (a.int("byteOffset") ?: 0)
            for (k in 0 until (a.int("count") ?: 0)) {
                val at = start + k * stride
                for (n in 0..2) rgb[n] = buf.getShort(at + 2 * n).toInt() and 0xFFFF
                change(rgb)
                for (n in 0..2) buf.putShort(at + 2 * n, rgb[n].toShort())
            }
        }
    }

    private fun grow(pool: String, count: Int) {
        val name = plain(pool)
        val instances = arrayOfNulls<FilamentInstance>(count)
        val buffer = source(pool)
        buffer.rewind()
        val asset = assetLoader.createInstancedAsset(buffer, instances)
            ?: error("Could not load model $name")
        resourceLoader.loadResources(asset)
        assets += asset
        if (name !in boundsByName) {
            val b = asset.boundingBox
            val c = b.center
            val h = b.halfExtent
            boundsByName[name] = floatArrayOf(c[0] - h[0], c[1] - h[1], c[2] - h[2], c[0] + h[0], c[1] + h[1], c[2] + h[2])
        }
        val rm = r.engine.renderableManager
        val queue = free.getOrPut(pool) { ArrayDeque() }
        for (inst in instances) {
            inst ?: continue
            if (inst === instances[0]) for (mi in inst.materialInstances) mi.material.let { shaderByAddress.putIfAbsent(it.nativeObject, it) }
            for (e in inst.entities) {
                if (rm.hasComponent(e)) {
                    val ri = rm.getInstance(e)
                    rm.setCastShadows(ri, true)
                    rm.setReceiveShadows(ri, true)
                    for (p in 0 until rm.getPrimitiveCount(ri)) {
                        if (rm.getMaterialInstanceAt(ri, p).name.startsWith("Neon")) rm.setMaterialInstanceAt(ri, p, neon)
                    }
                }
            }
            val anims = HashMap<String, Int>()
            val animator = inst.animator
            for (i in 0 until animator.animationCount) anims[animator.getAnimationName(i)] = i
            queue.addLast(Model(name, inst, anims, pool))
        }
    }

    /** Local-space bounds of a loaded model: minX, minY, minZ, maxX, maxY, maxZ (null until first loaded). */
    fun bounds(name: String): FloatArray? = boundsByName[name]

    /** Takes a model from the pool (creating a new batch if needed) and adds it to [scene]; [foe] = in the enemy's crimson, [paint] = in these colours. */
    fun acquire(name: String, batch: Int = 8, scene: Scene = r.scene, foe: Boolean = false, paint: Paint? = null): Model {
        paint?.let { paints[it.key] = it }
        val pool = if (paint != null) "${paint.key}/$name" else if (foe) FOE + name else name
        val queue = free.getOrPut(pool) { ArrayDeque() }
        if (queue.isEmpty()) grow(pool, batch)
        val m = queue.removeLast()
        scene.addEntities(m.instance.entities)
        m.scene = scene
        m.inScene = true
        return m
    }

    /** Tints a glTF model instance's materials (e.g. snowy Frostpeak ground or autumn trees). */
    fun setTint(m: Model, r: Float, g: Float, b: Float) {
        for (mi in m.instance.materialInstances) {
            // The cartoon outline shell (tools/blender/common.py add_outline) keeps its ink color.
            if (mi.name.startsWith("Outline")) continue
            if (mi.material.hasParameter("baseColorFactor")) {
                mi.setParameter("baseColorFactor", r, g, b, 1f)
            }
        }
    }

    /** Returns a model to the pool and removes it from its scene. */
    fun release(m: Model) {
        setTint(m, 1f, 1f, 1f)
        if (m.inScene) m.scene?.removeEntities(m.instance.entities)
        m.inScene = false
        m.scene = null
        free.getOrPut(m.pool) { ArrayDeque() }.addLast(m)
    }

    /** Pre-loads models so the first wave doesn't stutter. */
    fun warmUp(vararg names: Pair<String, Int>) {
        for ((name, count) in names) {
            if ((free[name]?.size ?: 0) < count) grow(name, count)
        }
    }

    private val shaderByAddress = LinkedHashMap<Long, Material>()

    /** The materials of all models loaded so far. (UbershaderProvider.getMaterials crashes in Filament 1.81.) */
    val shaders: Collection<Material> get() = shaderByAddress.values

    fun destroy() {
        for (a in assets) assetLoader.destroyAsset(a)
        assets.clear()
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
    }

    private companion object {
        const val FOE = "foe:"
    }
}
