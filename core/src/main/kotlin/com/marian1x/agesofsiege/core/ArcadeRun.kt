package com.marian1x.agesofsiege.core

import kotlin.math.abs
import kotlin.random.Random

enum class ArcadeMode(val seconds: Int) {
    ARTILLERY(75),
    GOLD(60),
    RAMPAGE(90);

    /** Scores are comparable within a ruleset. Older scores stay in the profile. */
    val recordKey get() = "$name:v2"
}

/** A local, fixed-tick arcade round. Coordinates are relative to the center of the playfield. */
class ArcadeRun(val mode: ArcadeMode, seed: Int = 19) {
    companion object {
        const val TICKS_PER_SECOND = 30
        const val DT = 1f / TICKS_PER_SECOND
        const val WIDTH = 22f
        const val DEPTH = 9f
        const val FEVER_HITS = 16
        const val TARGET_COUNT = 15
        const val GOLD_RESPAWN_TICKS = 13
        private const val FEVER_TICKS = 5 * TICKS_PER_SECOND
        private const val GOLD_COMBO_TICKS = 72
        private const val BOOST_TICKS = 78
    }

    class Target internal constructor(initialX: Float, initialZ: Float) {
        var x = initialX
            internal set
        var z = initialZ
            internal set
        var active = true
            internal set
        var rare = false
            internal set
        internal var respawnAt = 0
    }

    private val random = Random(seed)
    private val roster = List(TARGET_COUNT) { index ->
        val x = if (mode == ArcadeMode.RAMPAGE) laneX(index % 5) else ((index % 5) - 2) * 4.1f
        val z = when (mode) {
            ArcadeMode.ARTILLERY -> ((index / 5) - 1) * 2.8f
            ArcadeMode.GOLD -> ((index / 5) - 1) * 2.75f
            ArcadeMode.RAMPAGE -> -DEPTH * 0.53f + (index / 5) * 2.8f - abs(index % 5 - 2) * 0.18f
        }
        Target(x, z).apply { rare = index % 7 == 0 }
    }
    val targets: List<Target> get() = roster

    private val detonations = ArrayDeque<Target>()
    private var ticks = 0
    private var feverUntil = 0
    private var heat = 0
    private var streak = 0
    private var comboUntil = 0
    private var boostUntil = 0
    private var desiredX = 0f
    private var nextShot = 0
    var playerX = 0f
        private set
    val playerZ = 3.2f
    var travelDistance = 0f
        private set

    var score = 0
        private set
    var bestChain = 0
        private set
    var boostCount = 0
        private set
    val secondsLeft get() = (mode.seconds * TICKS_PER_SECOND - ticks + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND
    val finished get() = ticks >= mode.seconds * TICKS_PER_SECOND
    val fever get() = ticks < feverUntil
    val charge get() = if (fever) (feverUntil - ticks).toFloat() / FEVER_TICKS else heat.toFloat() / FEVER_HITS
    val goldStreak get() = if (ticks < comboUntil) streak else 0
    val boosting get() = ticks < boostUntil
    val blastRadius get() = if (fever) 3.6f else 2.55f
    val chainBlastRadius get() = if (fever) 4.45f else 3.35f
    val elapsed get() = ticks * DT

    fun steer(x: Float) {
        if (mode == ArcadeMode.RAMPAGE && !finished) desiredX = x.coerceIn(laneX(0), laneX(4))
    }

    /** Returns -1 on cooldown, 0 on a miss, or the number of targets cleared. */
    fun strike(x: Float, z: Float, onHit: (Target, Int) -> Unit): Int {
        if (finished) return -1
        return when (mode) {
            ArcadeMode.ARTILLERY -> blast(x, z, onHit)
            ArcadeMode.GOLD -> openChest(x, z, onHit)
            ArcadeMode.RAMPAGE -> -1
        }
    }

    private fun blast(x: Float, z: Float, onHit: (Target, Int) -> Unit): Int {
        if (ticks < nextShot) return -1
        nextShot = ticks + 6
        val reachSquared = blastRadius * blastRadius
        val chainRadiusSquared = chainBlastRadius * chainBlastRadius
        var hits = 0
        for (target in roster) {
            if (target.active && distanceSquared(target, x, z) <= reachSquared) {
                detonate(target, hits, onHit)
                hits++
            }
        }
        while (detonations.isNotEmpty()) {
            val barrel = detonations.removeFirst()
            for (target in roster) {
                if (target.active && distanceSquared(target, barrel.x, barrel.z) <= chainRadiusSquared) {
                    detonate(target, hits, onHit)
                    hits++
                }
            }
        }
        bestChain = maxOf(bestChain, hits)
        charge(hits)
        return hits
    }

    private fun detonate(target: Target, previousHits: Int, onHit: (Target, Int) -> Unit) {
        if (target.rare) detonations.addLast(target)
        breakTarget(target, bonus = if (previousHits > 0) 5 else 0, onHit)
    }

    private fun openChest(x: Float, z: Float, onHit: (Target, Int) -> Unit): Int {
        val reach = if (fever) 1.9f else 1.4f
        var closest: Target? = null
        var bestDistance = reach * reach
        for (target in roster) {
            if (!target.active) continue
            val distance = distanceSquared(target, x, z)
            if (distance <= bestDistance) {
                closest = target
                bestDistance = distance
            }
        }
        val chest = closest ?: return 0
        streak = goldStreak + 1
        comboUntil = ticks + GOLD_COMBO_TICKS
        bestChain = maxOf(bestChain, streak)
        breakTarget(chest, bonus = (streak - 1).coerceAtMost(5) * 2, onHit)
        charge(1)
        return 1
    }

    fun step(onHit: (Target, Int) -> Unit) {
        if (finished) return
        ticks++
        if (mode == ArcadeMode.RAMPAGE) {
            drive(onHit)
            return
        }
        for (target in roster) {
            if (!target.active && ticks >= target.respawnAt) {
                target.active = true
                target.rare = random.nextInt(7) == 0
            }
            if (mode == ArcadeMode.ARTILLERY) {
                target.x += if (target.z > 0) -0.07f else 0.07f
                if (target.x > 10.1f) target.x -= 20.2f
                if (target.x < -10.1f) target.x += 20.2f
            }
        }
    }

    private fun drive(onHit: (Target, Int) -> Unit) {
        playerX += (desiredX - playerX) * 0.27f
        val speed = if (boosting || fever) 0.13f else 0.095f
        travelDistance += speed
        val reach = if (boosting || fever) 3.25f else 1.65f
        var hits = 0
        for (target in roster) {
            target.z += speed
            if (target.active && abs(target.x - playerX) < reach && abs(target.z - playerZ) < 0.75f) {
                if (target.rare) {
                    boostUntil = ticks + BOOST_TICKS
                    boostCount++
                }
                breakTarget(target, bonus = 0, onHit)
                hits++
            }
            if (target.z > DEPTH * 0.6f) {
                target.z -= DEPTH * 1.2f
                target.active = true
                target.rare = random.nextInt(7) == 0
            }
        }
        bestChain = maxOf(bestChain, hits)
        charge(hits)
    }

    private fun breakTarget(target: Target, bonus: Int, onHit: (Target, Int) -> Unit) {
        target.active = false
        target.respawnAt = ticks + if (mode == ArcadeMode.GOLD) GOLD_RESPAWN_TICKS else 25
        val base = if (target.rare) 25 else 10
        val points = (base + bonus) * if (fever) 2 else 1
        score += points
        onHit(target, points)
    }

    private fun charge(hits: Int) {
        if (hits == 0 || fever) return
        heat += hits
        if (heat >= FEVER_HITS) {
            feverUntil = ticks + FEVER_TICKS
            heat = 0
        }
    }

    private fun laneX(lane: Int) = (lane - 2) * 3.1f

    private fun distanceSquared(target: Target, x: Float, z: Float): Float {
        val dx = target.x - x
        val dz = target.z - z
        return dx * dx + dz * dz
    }
}
