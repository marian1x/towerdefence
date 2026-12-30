package com.marian1x.agesofsiege.core

/**
 * A plain greedy player: builds where towers cover the most path, upgrades, casts what it owns. With its own cards it also
 * covers the way flyers take and, when asked to [play] with a maze, puts up walls on open fields.
 */
internal object TestBot {
    private val fixedPlan = listOf("archer", "ballista", "archer", "frost", "catapult", "repeater", "brazier", "banner", "ballista")
    private val cardPlan = listOf(
        "archer", "ballista", "frost", "storm", "repeater", "spikes", "bombard", "dragon", "brazier", "catapult", "banner", "ballista",
    )

    fun play(l: LevelDef, mode: LevelMode = LevelMode.NORMAL, loadout: Loadout? = null, seed: Long = 11): BaseGame =
        play(BattleSetup(l, mode, loadout = loadout), seed)

    /** Wall tiles in building order: screens with one gap each, at alternating ends, or a ring around a Keep in the middle. */
    private fun maze(g: BaseGame): List<Pair<Int, Int>> {
        val kx = g.keep.x
        if (kx >= 18) return listOf(17, 14, 11, 8).flatMapIndexed { k, x ->
            val gap = if (k % 2 == 0) 0..1 else 14..15
            (0..15).filter { it !in gap }.map { x to it }.let { if (k % 2 == 0) it.reversed() else it }
        }
        val ky = g.keep.y
        val out = ArrayList<Pair<Int, Int>>()
        for ((k, r) in listOf(3, 5).withIndex()) {
            val gap = if (k == 0) kx to ky - r else kx to ky + 1 + r
            for (y in ky - r..ky + 1 + r) for (x in kx - r..kx + 1 + r) {
                val edge = x == kx - r || x == kx + 1 + r || y == ky - r || y == ky + 1 + r
                if (edge && !(y == gap.second && (x == gap.first || x == gap.first + 1))) out += x to y
            }
        }
        return out
    }

    fun play(setup: BattleSetup, seed: Long = 11, maze: Boolean = false): BaseGame {
        val g = BaseGame(seed, setup)
        val walls = if (maze && "wall" in g.availableTowers()) ArrayDeque(maze(g)) else ArrayDeque()
        val plan = plan(g)
        var next = 0
        var timer = 0f
        while (g.outcome == null && g.time < 3600f) {
            g.step()
            g.drainEvents()
            timer += BaseGame.DT
            if (timer < 0.5f) continue
            timer = 0f
            if (g.boonOffer.isNotEmpty()) g.execute(Command.ChooseBoon(g.boonOffer.first()))
            cast(g)
            if (hireOrTrain(g)) continue
            if (plan.isEmpty()) continue
            if (walls.isNotEmpty() && g.structures.values.count { it.kind == StructureKind.TOWER } >= 3) {
                val (x, y) = walls.first()
                if (!g.res.canAfford(g.costOf("wall"))) continue
                walls.removeFirst()
                if (g.canPlace("wall", x, y) == null) g.execute(Command.Place("wall", x, y))
                timer = 0.45f
                continue
            }
            val towersBuilt = g.structures.values.count { it.kind == StructureKind.TOWER }
            val upgradable = g.structures.values.filter { it.kind == StructureKind.TOWER && g.upgradeCost(it) != null }
                .minByOrNull { g.upgradeCost(it)!!.gold }
            val enough = if (g.maxTowers > 0) minOf(g.maxTowers, 5 + g.wave / 2) else 5 + g.wave / 2
            if (towersBuilt >= enough && (upgradable != null || towersBuilt >= g.maxTowers && g.maxTowers > 0)) {
                if (upgradable == null) continue
                if (g.res.canAfford(g.upgradeCost(upgradable)!!)) g.execute(Command.Upgrade(upgradable.id))
                continue
            }
            val id = plan[next % plan.size]
            val def = Content.tower(id)
            if (def.maxCount > 0 && g.structures.values.count { it.defId == id } >= def.maxCount) {
                next++
                continue
            }
            if (!g.res.canAfford(g.costOf(id))) continue
            val spot = bestSpot(g, def) ?: continue
            if (g.execute(Command.Place(id, spot.first, spot.second)) is CommandResult.Ok) next++
        }
        return g
    }

    private fun plan(g: BaseGame): List<String> {
        val towers = g.availableTowers().filter { it != "wall" }
        return (if (g.setup?.loadout == null) fixedPlan else cardPlan).filter { it in towers }
    }

    /** Uses abilities on the raider closest to the Keep. */
    private fun cast(g: BaseGame) {
        val lead = g.enemies.minByOrNull { (it.x - g.keep.cx) * (it.x - g.keep.cx) + (it.y - g.keep.cy) * (it.y - g.keep.cy) } ?: return
        for (a in listOf(Ability.VOLLEY, Ability.NOVA, Ability.METEOR, Ability.RALLY, Ability.REINFORCE)) {
            if (a == Ability.REINFORCE && lead.def.flying) continue
            if (g.setup?.loadout == null && a != Ability.VOLLEY) continue
            if (g.abilityAllowed(a) && g.cooldown(a) <= 0f) g.execute(Command.CastAbility(a, lead.x, lead.y))
        }
    }

    private fun hireOrTrain(g: BaseGame): Boolean {
        for (id in g.availableTroops()) {
            val s = g.squadOf(id)
            if (s == null) {
                if ((g.structures.size < 4 && plan(g).isNotEmpty()) || g.res.gold < Content.unit(id).squadCost) continue
                val road = route(g).map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }
                    .filter { (x, y) -> dist(x + 0.5f, y + 0.5f, g.keep.cx, g.keep.cy) in 3f..6f && !g.isBlocked(x, y) }
                val (x, y) = road.firstOrNull() ?: continue
                g.execute(Command.HireSquad(id, x + 0.5f, y + 0.5f))
                return true
            }
            val cost = g.trainCost(s) ?: continue
            if (g.wave > 2 + 3 * s.level && g.res.gold > cost * 1.5f) {
                g.execute(Command.TrainSquad(s.id))
                return true
            }
        }
        return false
    }

    /** The route raiders actually walk: follow the flow field down from every gate. */
    fun route(g: BaseGame): Set<Int> {
        val route = LinkedHashSet<Int>()
        for ((gx, gy) in g.gates) {
            var cx = gx
            var cy = gy
            repeat(200) {
                route += g.idx(cx, cy)
                var bx = cx
                var by = cy
                var bd = g.flow.dist[g.idx(cx, cy)]
                for (k in 0 until 4) {
                    val nx = cx + FlowField.DX[k]
                    val ny = cy + FlowField.DY[k]
                    if (!g.inBounds(nx, ny)) continue
                    val nd = g.flow.dist[g.idx(nx, ny)]
                    if (nd < bd) { bd = nd; bx = nx; by = ny }
                }
                if (bx == cx && by == cy) return@repeat
                cx = bx
                cy = by
            }
        }
        return route
    }

    private fun bestSpot(g: BaseGame, def: TowerDef): Pair<Int, Int>? {
        val route = route(g)
        if (def.trap) {
            return route.map { it % BaseGame.WIDTH to it / BaseGame.WIDTH }
                .filter { (x, y) -> g.canPlace(def.id, x, y) == null && dist(x + 0.5f, y + 0.5f, g.keep.cx, g.keep.cy) in 2.5f..9f }
                .minByOrNull { (x, y) -> dist(x + 0.5f, y + 0.5f, g.keep.cx, g.keep.cy) }
        }
        // Flyers ignore the path: with the player's own cards some towers cover their straight way in.
        val flight = HashSet<Int>()
        if (def.hitsAir && g.setup?.loadout != null && g.level!!.enemyIds.any { Content.enemy(it).flying }) {
            for ((gx, gy) in g.gates) for (i in 0..40) {
                val t = i / 40f
                flight += g.idx((gx + (g.keep.x - gx) * t).toInt(), (gy + (g.keep.y - gy) * t).toInt())
            }
        }
        val onlyFlyers = g.level?.roster?.all { Content.enemy(it.enemyId).flying } == true
        var best: Pair<Int, Int>? = null
        var bestScore = -1f
        for (y in 0 until BaseGame.HEIGHT) for (x in 0 until BaseGame.WIDTH) {
            if (g.tiles[g.idx(x, y)] != Tile.GRASS || g.structureAt(x, y) != null || g.idx(x, y) in route) continue
            var score = 0f
            val r = def.range.toInt() + 1
            for (yy in y - r..y + r) for (xx in x - r..x + r) {
                if (!g.inBounds(xx, yy)) continue
                val i = g.idx(xx, yy)
                val walked = i in route && !onlyFlyers
                val flown = i in flight
                if (!walked && !flown) continue
                if (dist(x + 0.5f, y + 0.5f, xx + 0.5f, yy + 0.5f) > def.range) continue
                if (walked) score += 1f + 100f / (g.flow.dist[i] + 100f)
                if (flown) score += 0.6f + 6f / (2f + dist(xx.toFloat(), yy.toFloat(), g.keep.cx, g.keep.cy))
            }
            if (score > bestScore && g.canPlace(def.id, x, y) == null) {
                bestScore = score
                best = x to y
            }
        }
        return best
    }
}
