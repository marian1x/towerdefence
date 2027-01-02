package com.marian1x.agesofsiege.game

import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.ArmorySlot
import com.marian1x.agesofsiege.core.BossKind
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.PlayerProfile
import com.marian1x.agesofsiege.core.RivalMarch
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.Expedition
import com.marian1x.agesofsiege.core.KeepSkin
import com.marian1x.agesofsiege.core.MapCity
import com.marian1x.agesofsiege.core.MapMarch
import com.marian1x.agesofsiege.core.MapView
import com.marian1x.agesofsiege.core.PoiKind
import com.marian1x.agesofsiege.core.Province
import com.marian1x.agesofsiege.core.World
import com.marian1x.agesofsiege.engine.KeepArt
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Model
import com.marian1x.agesofsiege.engine.ModelLibrary
import com.marian1x.agesofsiege.engine.Models
import com.marian1x.agesofsiege.engine.RealmGround
import com.marian1x.agesofsiege.engine.RealmMist
import com.marian1x.agesofsiege.engine.Renderer3D
import com.marian1x.agesofsiege.engine.V3
import com.marian1x.agesofsiege.engine.model
import com.marian1x.agesofsiege.engine.size
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The zoomed-out 3D realm: the land of [RealmLand] with its [RealmScenery] and [RealmLife], fog-of-war clouds,
 * landmarks for points of interest, the rulers' cities and borders, and marching armies. Lives in [Renderer3D.realmScene].
 */
class RealmView internal constructor(
    private val r3d: Renderer3D,
    private val models: ModelLibrary,
    private val eraVisuals: EraVisuals,
    private val profile: PlayerProfile,
    /** The painted strokes of the ground, see [com.marian1x.agesofsiege.engine.PaintedGround.detail]. */
    private val strokes: () -> com.google.android.filament.Texture,
) {
    companion object {
        /** World units per realm cell. */
        const val CELL = 2f
        const val WATER_Y = RealmGround.WATER_Y
        const val MIN_DIST = 9f
        const val MAX_DIST = 80f

        fun cellCenter(i: Int) = i * CELL + CELL / 2
        val widthUnits get() = World.W * CELL
        val heightUnits get() = World.H * CELL

        private fun hash(a: Int, b: Int) = RealmLand.hash(a, b)

        /** The rulers of an offline realm, in the order of the campaign. */
        val LORD_COLORS = intArrayOf(0xFF8A7A, 0xFFC04D, 0xC79BFF, 0x6FD6FF, 0xFF9BD2)
        const val MINE = 0xFFC93C
        const val FRIEND = 0x62DC74
        /** Lands of other rulers online; neighbours rarely share one. */
        private val BANNERS = intArrayOf(0xE8503C, 0x4C86F0, 0xB25CE8, 0xF08A2C, 0x2CC4C4, 0xE85CA8, 0x8C6AF0, 0xC8D0DC, 0x9A6A48, 0x3C5CB8)
    }

    private var builtSeed: Long? = null
    /** The land on the map; there is none before [build]. */
    private lateinit var land: RealmLand
    private lateinit var scenery: RealmScenery
    private val ground by lazy { RealmGround(r3d, strokes()) }
    private val life = lazy { RealmLife(r3d) }
    private var age = Era.MEDIEVAL

    private val owned = ArrayList<Pair<Int, Mesh>>() // static entities + meshes, freed on rebuild
    private val mist = lazy { RealmMist(r3d, CELL) }

    private var pathEntity = 0
    private var pathMesh: Mesh? = null
    private var pathKey = ""
    private val pathMi = r3d.litInstance(0xFFFFFF, r3d.glowMaterial)

    private val poiModels = HashMap<Int, Model>()
    private val colonyModels = HashMap<Int, Model>()
    private val colonyRings = HashMap<Int, Int>()
    private var homeSkin: ArmorySkin? = null
    private var homeLevel = 0
    private val colonyRingMesh by lazy { r3d.upload(MeshBuilder().apply { Models.ringMesh(this) }) }
    private val capitalModels = HashMap<Int, Model>()
    private var homeModel: Model? = null
    private var allyModel: Model? = null

    private class Army(val era: Era, val models: List<Model>) {
        var skinOf: String? = null
        var t = Random.nextFloat() * 2f
    }
    private val armies = HashMap<Int, Army>()

    private val selMi = r3d.litInstance(0xFFFFFF, r3d.ghostMaterial, 0.75f)
    private val selEntity = r3d.createRenderable(r3d.upload(MeshBuilder().apply { Models.ringMesh(this) }), selMi, shadows = false)
    private var selShown = false
    private var time = 0f

    /** Height of the ground at a world position. */
    fun heightAt(wx: Float, wz: Float): Float = if (this::land.isInitialized) land.heightAt(wx, wz) else 0f

    /** World position -> realm cell, or null outside the map. */
    fun cellAt(wx: Float, wz: Float): Pair<Int, Int>? {
        val x = floor(wx / CELL).toInt()
        val y = floor(wz / CELL).toInt()
        return if (x in 0 until World.W && y in 0 until World.H) x to y else null
    }

    // ------------------------------------------------------------------ building

    /** All of a land that can be worked out away from the main thread. */
    private class Plan(world: World, cities: List<Int>) {
        val land = RealmLand(world, cities)
        val scenery = RealmScenery(land)
        val things = scenery.build(cities)
        val pixels = land.paint()
        val surface = land.mesh()
    }

    private val drafts = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "realm").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    private var draft: Pair<Long, java.util.concurrent.Future<Plan>>? = null

    private var shaders: Renderer3D.Preparation? = null

    /** Creates the painted land and the mist long before anybody opens the map. */
    fun warmUp() {
        if (shaders != null) return
        ground
        mist.value
        shaders = r3d.prepare()
    }

    /** Begins to draw the map of [world] if nobody has, and shows it as soon as it is finished. Returns whether it is there. */
    private fun ready(world: World, homes: () -> List<Pair<Int, Int>>, show: Boolean = true): Boolean {
        if (builtSeed == world.seed) return true
        val now = draft?.takeIf { it.first == world.seed } ?: run {
            val cities = homes().map { (x, y) -> world.idx(x, y) }
            (world.seed to drafts.submit<Plan> { Plan(world, cities) }).also { draft = it }
        }
        if (!show) return false
        warmUp()
        if (!now.second.isDone || shaders?.done != true) return false
        draft = null
        build(world.seed, now.second.get())
        return true
    }

    private fun homes(camp: Campaign) = camp.mp?.takeIf { it.setup.realmFormat != null }?.players?.map { it.home }
        ?: (listOfNotNull(camp.world.home, camp.world.allyHome, camp.world.rivalHome) + camp.lords.drop(1).map { it.homeX to it.homeY })

    /** The player may rise over this realm soon: draw its map in the meantime. */
    fun prepare(camp: Campaign) { ready(camp.world, { homes(camp) }, show = false) }

    private fun build(seed: Long, plan: Plan) {
        clear()
        builtSeed = seed
        land = plan.land
        scenery = plan.scenery
        addStatic(r3d.upload(plan.things), r3d.litInstance(0xFFFFFF))
        land.show(ground, plan.pixels)
        addStatic(r3d.upload(plan.surface.first, plan.surface.second), ground.land)
        addStatic(r3d.upload(sea()), ground.sea, y = WATER_Y)
        life.value.settle(land, scenery.mills, age)
    }

    private fun addStatic(mesh: Mesh, mi: com.google.android.filament.MaterialInstance, y: Float = 0f) {
        val e = r3d.createRenderable(mesh, mi, shadows = false)
        r3d.setTransform(e, 0f, y, 0f)
        r3d.realmScene.addEntity(e)
        owned += e to mesh
    }

    private fun sea(): MeshBuilder = MeshBuilder().apply {
        val out = 75f
        val up = V3(0f, 1f, 0f)
        val a = V3(-out, 0f, -out)
        val b = V3(widthUnits + out, 0f, -out)
        val c = V3(widthUnits + out, 0f, heightUnits + out)
        val d = V3(-out, 0f, heightUnits + out)
        triN(a, b, c, up, up, up, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
        triN(a, c, d, up, up, up, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF)
    }

    private fun clear() {
        for ((e, m) in owned) {
            r3d.destroyEntity(e)
            r3d.destroyMesh(m)
        }
        owned.clear()
        if (pathEntity != 0) { r3d.destroyEntity(pathEntity); pathEntity = 0 }
        pathMesh?.let { r3d.destroyMesh(it) }; pathMesh = null
        pathKey = ""
        for (m in poiModels.values) models.release(m)
        poiModels.clear()
        for (m in colonyModels.values) models.release(m)
        colonyModels.clear()
        for (e in colonyRings.values) r3d.destroyEntity(e)
        colonyRings.clear()
        for (m in capitalModels.values) models.release(m)
        capitalModels.clear()
        homeModel?.let { models.release(it) }; homeModel = null
        allyModel?.let { models.release(it) }; allyModel = null
        for (a in armies.values) releaseArmy(a)
        armies.clear()
        sites.values.forEach(::releaseSite)
        sites.clear()
        for (a in marchers.values) releaseArmy(a)
        marchers.clear()
        towns.values.forEach(::releaseTown)
        towns.clear()
        claimKey = 0
        marchPlaces.clear()
        ways.clear()
    }

    // ------------------------------------------------------------------ the towns and the lands of the rulers

    private class Town(val look: String, val entity: Int, val mesh: Mesh)
    private val towns = HashMap<Int, Town>()
    private val settled = HashSet<Int>()
    private val townMi by lazy { r3d.litInstance(0xFFFFFF, r3d.neonMaterial) }

    /** The houses around the Keep [model] that stands on [cell], drawn [scale] times its size. */
    private fun town(cell: Int, era: Era, level: Int, model: String, scale: Float) {
        val look = "$era-$level-$model"
        val old = towns[cell]
        if (old?.look == look) return
        if (old != null) releaseTown(old)
        val box = models.bounds(model)
        val core = if (box == null) 1f else max(box[3], box[5]) * scale
        val b = scenery.town(cell, era, level, core)
        if (b.vertexCount == 0) { towns.remove(cell); return }
        val mesh = r3d.upload(b)
        val e = r3d.createRenderable(mesh, townMi, shadows = false)
        r3d.setTransform(e, 0f, 0f, 0f)
        r3d.realmScene.addEntity(e)
        towns[cell] = Town(look, e, mesh)
    }

    private fun releaseTown(t: Town) {
        r3d.destroyEntity(t.entity)
        r3d.destroyMesh(t.mesh)
    }

    private var claimKey = 0

    private fun claim(list: List<RealmGround.Claim>) {
        var key = 17
        for (c in list) key = key * 31 + c.x.toBits() + 7 * c.z.toBits() + 13 * c.r.toBits() + c.color
        if (key == claimKey) return
        claimKey = key
        ground.setClaims(list, land::bend)
    }

    // ------------------------------------------------------------------ per frame

    /** Returns false while the map is still being drawn. */
    fun update(camp: Campaign, dt: Float, selected: Pair<Int, Int>?): Boolean {
        if (!ready(camp.world, { homes(camp) })) return false
        time += dt
        val world = camp.world
        age = camp.evolution.era
        mist.value.update(world, dt)
        life.value.update(dt, age, scenery.mills)
        updateLandmarks(camp)
        updateClaims(camp)
        updateArmies(camp, dt)
        updatePaths(camp)
        showSelection(selected, world)
        return true
    }

    /** Every ruler's land: it grows with the Keep and reaches out around satellite cities and bases. */
    private fun updateClaims(camp: Campaign) {
        val world = camp.world
        val out = ArrayList<RealmGround.Claim>()
        fun add(x: Int, y: Int, r: Float, color: Int) { out += RealmGround.Claim(cellCenter(x), cellCenter(y), r, color) }
        add(world.home.first, world.home.second, 3.3f + 0.28f * camp.evolution.keepLevel, MINE)
        world.allyHome?.let { (x, y) -> add(x, y, 3.6f, FRIEND) }
        for (c in camp.evolution.colonies) add(c.x, c.y, 2.3f + 0.2f * c.level, c.focus.accentRgb)
        val view = camp.mp
        if (view != null && view.setup.realmFormat != null) {
            for (p in view.players) if (p.slot != view.mySlot) add(p.homeX, p.homeY, 3.6f, if (view.isOpponent(p.slot)) BANNERS[p.slot % BANNERS.size] else FRIEND)
        } else camp.lords.forEachIndexed { i, lord ->
            val color = if (lord.vassal) FRIEND else LORD_COLORS[i % LORD_COLORS.size]
            if (lord.contact || world.isExplored(lord.homeX, lord.homeY)) add(lord.homeX, lord.homeY, 3.6f + 0.4f * lord.era.index, color)
            for (p in world.pois) if (world.isExplored(p.x, p.y)) lord.frontier.bases[p.id]?.let { add(p.x, p.y, 2f + 0.2f * it, color) }
        }
        claim(out)
    }

    private fun showSelection(sel: Pair<Int, Int>?, world: World) {
        if (sel != null) {
            val cx = cellCenter(sel.first)
            val cz = cellCenter(sel.second)
            val pulse = 1f + 0.06f * sin(time * 5f)
            val height = if (world.isExplored(sel.first, sel.second)) heightAt(cx, cz) else RealmMist.HEIGHT
            r3d.setTransform(selEntity, cx, height + 0.08f, cz, scale = CELL * 0.62f * pulse)
        }
        val show = sel != null
        if (show && !selShown) r3d.realmScene.addEntity(selEntity)
        if (!show && selShown) r3d.realmScene.remove(selEntity)
        selShown = show
    }

    // ------------------------------------------------------------------ the map of an online world

    /** A city, a camp or a ruin that stands on the map. */
    private class Site(val look: String, val model: Model)
    private val sites = HashMap<String, Site>()
    private val marchers = HashMap<String, Army>()
    private val marchPlaces = HashMap<String, FloatArray>()
    private val ways = HashMap<Pair<Int, Int>, List<Int>>()
    private var claimedFor: MapView? = null

    /** The ruler's own land is golden, that of allies green; an alliance has one colour for all its members. */
    private fun claimLands(land: Province, map: MapView) {
        if (claimedFor === map && claimKey != 0) return
        claimedFor = map
        claim(map.cities.mapNotNull { c ->
            val cell = land.plots.getOrNull(c.plot) ?: return@mapNotNull null
            RealmGround.Claim(cellCenter(cell % World.W), cellCenter(cell / World.W), 2.9f + 0.22f * c.keep, landColor(c))
        })
    }

    /** The colour of a ruler's borders and name online. */
    fun landColor(c: MapCity): Int = if (c.me) MINE else if (c.ally) FRIEND else BANNERS[(if (c.tag.isNotEmpty()) c.tag else c.ref).hashCode().mod(BANNERS.size)]

    private fun releaseSite(site: Site) {
        models.release(site.model)
    }

    /** One province of an online world as the server told it in [map], at server time [now]. */
    fun updateOnline(land: Province, map: MapView, now: Long, dt: Float, selected: Pair<Int, Int>?): Boolean {
        val world = land.world
        if (!ready(world, { (land.plots + land.westGate + land.eastGate).map { it % World.W to it / World.W } })) return false
        time += dt
        mist.value.update(world, dt)
        map.cities.firstOrNull { it.me }?.let { age = it.era }
        life.value.update(dt, age, scenery.mills)
        claimLands(land, map)
        val alive = HashSet<String>()
        for (c in map.cities) {
            val cell = land.plots.getOrNull(c.plot) ?: continue
            alive += c.ref
            site(c.ref, "${c.keep}-${c.era}-${c.skin}-${c.me}-$cell", cell) { city(c) }
            town(cell, c.era, c.keep, eraVisuals.keepModel(c.era, c.keep), keepSize(c))
        }
        for (w in map.wilds) {
            if (w.backMs > now) continue
            alive += w.ref
            site(w.ref, "${w.kind}", w.cell) { models.acquire(landmarkModel(w.kind).first, 4, r3d.realmScene) to landmarkModel(w.kind).second }
        }
        map.boss?.takeIf { it.backMs <= now }?.let { b ->
            alive += b.ref
            site(b.ref, "${b.kind}", b.cell) { models.acquire(b.kind.model, 1, r3d.realmScene) to b.kind.size * 1.15f }
            val fights = b.guests.any { it.fighting }
            sites[b.ref]?.model?.animate(if (fights && b.kind != BossKind.DRAGON) "attack-melee-right" else "idle", time * (if (fights) 0.8f else 0.6f))
        }
        sites.entries.removeAll { (ref, site) -> (ref !in alive).also { if (it) releaseSite(site) } }
        val kept = map.cities.mapNotNull { land.plots.getOrNull(it.plot) }.toHashSet()
        towns.entries.removeAll { (cell, t) -> (cell !in kept).also { if (it) releaseTown(t) } }
        updateMarches(land, map, now, dt)
        showSelection(selected, world)
        return true
    }

    private fun city(c: MapCity): Pair<Model, Float> {
        val model = models.acquire(eraVisuals.keepModel(c.era, c.keep), 2, r3d.realmScene, foe = !c.me && c.skin == null, paint = c.skin?.let { KeepSkin.of(it) }?.let(KeepArt::paint))
        return model to keepSize(c)
    }

    private fun keepSize(c: MapCity) = (if (c.me) 0.95f else 0.85f) + 0.045f * (c.keep - 1).coerceAtMost(12)

    private inline fun site(ref: String, look: String, cell: Int, make: () -> Pair<Model, Float>) {
        val old = sites[ref]
        if (old?.look == look) return
        if (old != null) releaseSite(old)
        val (model, scale) = make()
        val x = cellCenter(cell % World.W)
        val z = cellCenter(cell / World.W)
        val yaw = if (model.name.startsWith("keep")) 0f else if (model.name.startsWith("beast")) 0.5f else hash(cell, 7) * 6.28f
        r3d.setTransform(model.root, x, heightAt(x, z), z, yaw = yaw, scale = scale)
        sites[ref] = Site(look, model)
    }

    /** Cells an army walks in this province, in the order it walks them now. */
    private fun way(land: Province, m: MapMarch): List<Int> =
        ways.getOrPut(if (m.returning) m.to to m.from else m.from to m.to) { land.way(m.from, m.to).let { if (m.returning) it.reversed() else it } }

    private fun updateMarches(land: Province, map: MapView, now: Long, dt: Float) {
        marchPlaces.clear()
        val dots = ArrayList<Triple<List<Int>, Float, Int>>()
        var gathered = 0
        for (m in map.marches) {
            val place = m.place(now) ?: continue
            val route = way(land, m)
            val last = route.lastIndex.toFloat()
            // Before the walls an army stands at the foot of the hill, not inside the Keep.
            val waits = !m.returning && now >= m.arriveMs
            val progress = ((if (m.returning) 1f - place else place) * last).coerceAtMost(if (m.b >= 1f && !m.returning) (last - 0.55f).coerceAtLeast(0f) else last)
                // Allies who meet before a lair stand in a row, out of the reach of the beast.
                .let { if (waits && m.to == map.boss?.cell && map.boss?.backMs == 0L) it.coerceAtMost((last - 0.95f - 0.55f * gathered++).coerceAtLeast(0f)) else it }
            val army = marchers.of(m.id, m.era, null) {
                m.kinds.ifEmpty { listOf("swordsman") }.map { models.acquire(eraVisuals.troopModel(it, m.era), 4, r3d.realmScene, foe = !m.me) }
            }
            positionArmy(army, route, progress, dt, hidden = false, pose = if (m.besieging) "attack-melee-right" else if (waits) "idle" else null, size = 1.25f)
            val p = pathPoint(route, progress)
            marchPlaces[m.id] = floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.25f, p[1])
            val color = when {
                m.hostile -> 0xFF6A55
                m.returning && m.me -> 0x7CFC9A
                m.me -> 0xFFC94D
                else -> 0xC9D2E4
            }
            if (!waits) dots += Triple(route, progress, color)
        }
        marchers.entries.removeAll { (id, army) -> (id !in marchPlaces).also { if (it) releaseArmy(army) } }
        val key = "online|" + dots.joinToString("|") { "${it.first.first()}-${it.first.last()}-${(it.second * 2).toInt()}-${it.third}" }
        if (key == pathKey) return
        pathKey = key
        val b = MeshBuilder()
        for ((route, from, color) in dots) {
            var p = from + 0.3f
            while (p < route.lastIndex) {
                val pt = pathPoint(route, p)
                b.push { translate(pt[0], heightAt(pt[0], pt[1]) + 0.06f, pt[1]); disc(0.11f, 0f, 8, color) }
                p += 0.28f
            }
        }
        showPaths(b)
    }

    /** Where an army is on the map right now (for labels), or null if it isn't here. */
    fun marchAnchor(id: String): FloatArray? = marchPlaces[id]

    internal fun destroy() {
        if (mist.isInitialized()) mist.value.destroy()
        if (life.isInitialized()) life.value.destroy()
    }

    private fun landmarkModel(kind: PoiKind) = when (kind) {
        PoiKind.CACHE -> "realm_cache" to 2.4f
        PoiKind.CAMP -> "realm_camp" to 2.6f
        PoiKind.RUINS -> "realm_ruins" to 2.2f
        PoiKind.RIVAL_CAPITAL -> "realm_rival_castle" to 1.05f
    }

    private fun updateLandmarks(camp: Campaign) {
        val world = camp.world
        val era = camp.evolution.era
        val skin = profile.skin(ArmorySlot.KEEP)
        val level = camp.evolution.keepLevel
        val look = eraVisuals.keepModel(era, level)
        homeModel?.takeIf { it.name != look }?.let { models.release(it); homeModel = null }
        val existing = homeModel
        val home = existing ?: models.acquire(look, 1, r3d.realmScene).also { homeModel = it }
        if (existing == null || homeSkin != skin || homeLevel != level) {
            val x = cellCenter(world.home.first)
            val z = cellCenter(world.home.second)
            val scale = 1.05f + 0.07f * (level - 1)
            eraVisuals.dress(home, skin)
            r3d.setTransform(home.root, x, heightAt(x, z), z, scale = scale)
            homeSkin = skin
            homeLevel = level
        }
        settled.clear()
        world.idx(world.home.first, world.home.second).let { settled += it; town(it, era, level, look, 1.05f + 0.07f * (level - 1)) }
        val ally = world.allyHome
        if (ally != null && allyModel == null) {
            allyModel = models.acquire("keep", 1, r3d.realmScene).also {
                val cx = cellCenter(ally.first)
                val cz = cellCenter(ally.second)
                r3d.setTransform(it.root, cx, heightAt(cx, cz), cz, yaw = 0.4f, scale = 0.95f)
            }
        }
        val view = camp.mp
        if (view != null && view.setup.realmFormat != null) {
            for (p in view.players) {
                if (p.slot == view.mySlot || p.slot in capitalModels) continue
                val enemy = view.isOpponent(p.slot)
                capitalModels[p.slot] = models.acquire(if (enemy) "realm_rival_castle" else "keep", if (enemy) 4 else 1, r3d.realmScene).also {
                    val cx = cellCenter(p.homeX)
                    val cz = cellCenter(p.homeY)
                    r3d.setTransform(it.root, cx, heightAt(cx, cz), cz, scale = 1.05f)
                }
            }
        }
        for (p in world.pois) {
            val holder = camp.lordOf(p.id)
            val enemy = holder != null
            val lord = camp.lordAt(p.id)
            val visible = (world.isExplored(p.x, p.y) || (p.kind == PoiKind.RIVAL_CAPITAL && lord?.contact == true)) &&
                (enemy || !(p.cleared && (p.kind == PoiKind.CACHE || p.kind == PoiKind.CAMP)))
            // A lord of a later age rules from a Keep of that age, with a town around it.
            val ruler = holder ?: lord?.takeIf { p.kind == PoiKind.RIVAL_CAPITAL }
            val rank = if (p.kind == PoiKind.RIVAL_CAPITAL) 5 + 2 * (ruler?.era?.index ?: 0) else holder?.frontier?.bases?.get(p.id) ?: 0
            val modern = ruler != null && ruler.era != Era.MEDIEVAL
            val name = if (modern) eraVisuals.keepModel(ruler!!.era, rank) else if (enemy) "realm_rival_castle" else landmarkModel(p.kind).first
            val previous = poiModels[p.id]
            if (previous != null && (!visible || previous.name != name)) {
                models.release(previous)
                poiModels.remove(p.id)
            }
            if (!visible) continue
            val created = p.id !in poiModels
            val model = poiModels.getOrPut(p.id) { models.acquire(name, 4, r3d.realmScene, foe = modern) }
            val hostileCapital = p.kind == PoiKind.RIVAL_CAPITAL && view == null
            if (created || enemy || hostileCapital) {
                val cx = cellCenter(p.x)
                val cz = cellCenter(p.y)
                val yaw = if (modern) 0f else if (p.kind == PoiKind.RIVAL_CAPITAL) Math.PI.toFloat() * 0.5f else hash(p.id, 7) * 6.28f
                val scale = when {
                    modern -> if (p.kind == PoiKind.RIVAL_CAPITAL) 1.25f else 0.62f + 0.06f * rank
                    holder != null -> 0.65f + 0.11f * (holder.frontier.bases[p.id] ?: 0)
                    hostileCapital -> 1.05f + 0.10f * (lord?.era?.index ?: 0)
                    else -> landmarkModel(p.kind).second
                }
                r3d.setTransform(model.root, cx, heightAt(cx, cz), cz, yaw = yaw, scale = scale)
                if (ruler != null) {
                    val cell = world.idx(p.x, p.y)
                    settled += cell
                    town(cell, ruler.era, rank, name, scale)
                }
            }
        }
        for (col in camp.evolution.colonies) {
            val cell = world.idx(col.x, col.y)
            settled += cell
            town(cell, era, col.level, eraVisuals.keepModel(era, 1), 0.62f + 0.06f * col.level)
        }
        towns.entries.removeAll { (cell, t) -> (cell !in settled).also { if (it) releaseTown(t) } }
        // Render player-founded Satellite Cities / Colonies with focus-colored base rings.
        val aliveCols = HashSet<Int>()
        for (col in camp.evolution.colonies) {
            aliveCols += col.id
            val cx = cellCenter(col.x)
            val cz = cellCenter(col.y)
            val y = heightAt(cx, cz)
            val scale = 0.62f + 0.06f * col.level
            val style = eraVisuals.keepModel(era, 1)
            colonyModels[col.id]?.takeIf { it.name != style }?.let { models.release(it); colonyModels.remove(col.id) }
            val m = colonyModels.getOrPut(col.id) { models.acquire(style, 2, r3d.realmScene) }
            val yaw = hash(col.id, 13) * 6.28f
            r3d.setTransform(m.root, cx, y, cz, yaw = yaw, scale = scale)
            val ring = colonyRings.getOrPut(col.id) {
                val mi = r3d.litInstance(col.focus.accentRgb, r3d.glowMaterial)
                r3d.createRenderable(colonyRingMesh, mi, shadows = false).also { r3d.realmScene.addEntity(it) }
            }
            r3d.setTransform(ring, cx, y + 0.06f, cz, scale = 0.72f + 0.04f * col.level)
        }
        val cIt = colonyModels.entries.iterator()
        while (cIt.hasNext()) {
            val (id, m) = cIt.next()
            if (id !in aliveCols) {
                models.release(m)
                cIt.remove()
                colonyRings.remove(id)?.let { r3d.destroyEntity(it) }
            }
        }
    }

    /** Point along an expedition's path in world units. */
    private fun pathPoint(e: Expedition, progress: Float): FloatArray = pathPoint(e.path, progress)

    private fun pathPoint(route: List<Int>, progress: Float): FloatArray = land.along(route, progress)

    private fun releaseArmy(army: Army) {
        army.models.forEach(models::release)
    }

    private fun updateArmies(camp: Campaign, dt: Float) {
        val alive = HashSet<Int>()
        for (e in camp.expeditions) {
            alive += e.id
            val enemy = camp.mp?.isOpponent(e.owner) == true
            val era = if (enemy) Era.MEDIEVAL else camp.evolution.era
            val army = armies.of(e.id, era, if (enemy) null else profile.skin(ArmorySlot.TROOPS)) {
                e.troops.take(3).map { it.defId }.ifEmpty { listOf("swordsman") }
                    .map { models.acquire(if (enemy) "rival" else eraVisuals.troopModel(it, era), 4, r3d.realmScene) }
            }
            val hereCell = e.path[e.progress.toInt().coerceIn(0, e.path.lastIndex)]
            val hidden = enemy && !camp.world.isExplored(hereCell % World.W, hereCell / World.W)
            positionArmy(army, e.path, e.progress, dt, hidden)
        }
        if (camp.mp == null) {
            camp.lords.forEachIndexed { i, lord ->
                updateRivalMarch(camp, lord.era, lord.frontier.expedition, -1 - 2 * i, 1, dt, alive)
                updateRivalMarch(camp, lord.era, lord.frontier.raid, -2 - 2 * i, 3, dt, alive)
            }
        }
        val it = armies.entries.iterator()
        while (it.hasNext()) {
            val (id, a) = it.next()
            if (id !in alive) {
                releaseArmy(a)
                it.remove()
            }
        }
    }

    /** The army [id] of this [era], made when it is first seen and again when its ruler enters a new age. */
    private fun <K> HashMap<K, Army>.of(id: K, era: Era, skin: ArmorySkin?, make: () -> List<Model>): Army {
        this[id]?.takeIf { it.era != era }?.let {
            releaseArmy(it)
            remove(id)
        }
        val army = getOrPut(id) { Army(era, make()) }
        val look = skin?.name.orEmpty()
        if (army.skinOf != look) {
            army.skinOf = look
            army.models.forEach { eraVisuals.dress(it, skin) }
        }
        return army
    }

    private fun updateRivalMarch(camp: Campaign, era: Era, march: RivalMarch?, id: Int, soldiers: Int, dt: Float, alive: MutableSet<Int>) {
        if (march == null || !camp.world.isExplored(march.cell % World.W, march.cell / World.W)) return
        alive += id
        val army = armies.of(id, era, null) {
            List(soldiers) {
                if (era == Era.MEDIEVAL) models.acquire("rival", 4, r3d.realmScene)
                else models.acquire(eraVisuals.troopModel(if (it == 2) "bowman" else "swordsman", era), 4, r3d.realmScene, foe = true)
            }
        }
        positionArmy(army, march.route, march.progress, dt, false)
    }

    private fun positionArmy(army: Army, route: List<Int>, progress: Float, dt: Float, hidden: Boolean, pose: String? = null, size: Float = 0.85f) {
        army.t += dt
        val here = pathPoint(route, progress)
        val ahead = pathPoint(route, min(route.lastIndex.toFloat(), progress + 0.3f))
        var dx = ahead[0] - here[0]
        var dz = ahead[1] - here[1]
        val len = sqrt(dx * dx + dz * dz)
        val moving = len > 1e-3f
        if (moving) { dx /= len; dz /= len } else { dx = 0f; dz = 1f }
        val yaw = atan2(dx, dz)
        army.models.forEachIndexed { k, m ->
            if (hidden) {
                r3d.setTransform(m.root, here[0], -20f, here[1], scale = 0f)
                return@forEachIndexed
            }
            // Small column: leader in front, two followers behind and to the sides.
            val back = if (k == 0) 0f else 0.53f * size
            val side = when (k) { 1 -> -0.35f; 2 -> 0.35f; else -> 0f } * size
            val x = here[0] - dx * back + dz * side
            val z = here[1] - dz * back - dx * side
            val height = heightAt(x, z)
            r3d.setTransform(m.root, x, height, z, yaw = yaw, scale = size)
            m.animate(pose ?: if (moving) "walk" else "idle", army.t + k * 0.21f)
        }
    }

    /** Dotted route from each army to its destination. */
    private fun updatePaths(camp: Campaign) {
        val key = camp.expeditions.joinToString("|") { "${it.id}:${it.returning}:${(it.progress * 2).toInt()}" }
        if (key == pathKey) return
        pathKey = key
        val b = MeshBuilder()
        val view = camp.mp
        for (e in camp.expeditions) {
            val mine = view == null || e.owner == view.mySlot
            val color = when {
                !mine && view?.mode == com.marian1x.agesofsiege.core.MatchMode.VERSUS -> continue
                !mine -> 0x7FB8FF
                e.returning -> 0x7CFC9A
                else -> 0xFFC94D
            }
            var p = e.progress
            val end = e.path.size - 1f
            while (p < end) {
                val pt = pathPoint(e, p)
                b.push { translate(pt[0], heightAt(pt[0], pt[1]) + 0.06f, pt[1]); disc(0.11f, 0f, 8, color) }
                p += 0.28f
            }
            val last = pathPoint(e, end)
            b.push { translate(last[0], heightAt(last[0], last[1]) + 0.07f, last[1]); ring(0.55f, 0.68f, 0f, 24, color) }
        }
        showPaths(b)
    }

    private fun showPaths(b: MeshBuilder) {
        if (pathEntity != 0) r3d.destroyEntity(pathEntity)
        pathMesh?.let { r3d.destroyMesh(it) }
        pathEntity = 0
        pathMesh = null
        if (b.vertexCount == 0) return
        val mesh = r3d.upload(b)
        pathMesh = mesh
        pathEntity = r3d.createRenderable(mesh, pathMi, shadows = false)
        r3d.setTransform(pathEntity, 0f, 0f, 0f)
        r3d.realmScene.addEntity(pathEntity)
    }

    /** World position (x, y, z) of a cell's landmark, for screen labels. */
    fun labelAnchor(x: Int, y: Int, lift: Float): FloatArray {
        val cx = cellCenter(x)
        val cz = cellCenter(y)
        return floatArrayOf(cx, heightAt(cx, cz) + lift, cz)
    }

    fun rivalMarchAnchor(march: RivalMarch): FloatArray {
        val p = pathPoint(march.route, march.progress)
        return floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.2f, p[1])
    }

    /** Current world position of an army (for labels). */
    fun armyAnchor(e: Expedition): FloatArray {
        val p = pathPoint(e, e.progress)
        return floatArrayOf(p[0], heightAt(p[0], p[1]) + 1.2f, p[1])
    }
}
