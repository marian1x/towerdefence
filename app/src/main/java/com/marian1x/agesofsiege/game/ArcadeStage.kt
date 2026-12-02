package com.marian1x.agesofsiege.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.ArcadeMode
import com.marian1x.agesofsiege.core.ArcadeRun
import com.marian1x.agesofsiege.engine.Mesh
import com.marian1x.agesofsiege.engine.MeshBuilder
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.sin

internal data class ArcadeResult(
    val score: Int,
    val chain: Int,
    val boosts: Int,
    val best: Int,
    val newBest: Boolean,
    val glory: Int,
)

/** Runs on the existing Choreographer and renders on an isolated part of the base scene. */
internal class ArcadeStage(
    private val renderer: Renderer3D,
    private val fx: Fx,
    private val audio: Audio,
    private val onFinished: (ArcadeRun) -> ArcadeResult,
) {
    companion object {
        private const val ARENA_X = 104f
        private const val ARENA_Z = 84f
        private const val PARKED_Y = -40f
        private const val POPUP_LIFE = 0.8f
        private const val DASH_SPACING = 1.65f
    }

    private class Props(
        val floor: Int,
        val targets: IntArray,
        val rares: IntArray,
        val openChests: IntArray,
        val dashes: IntArray,
        val runner: Int,
    )
    private class ScorePopup {
        var x = 0f
        var z = 0f
        var life = 0f
        var color = 0
        var text = ""
    }
    private data class Camera(val x: Float, val z: Float, val distance: Float, val yaw: Float, val pitch: Float)
    private val props = HashMap<ArcadeMode, Props>()
    private val ground = FloatArray(3)
    private val projected = FloatArray(2)
    private val popups = Array(24) { ScorePopup() }
    private var nextPopup = 0
    private var camera: Camera? = null
    private var activeProps: Props? = null
    private var accumulator = 0f
    private var shakeTime = 0f
    private var frameHits = 0
    private var boostTrailIn = 0f
    private var blastCalloutUntil = 0f
    private var canInteract = false
    private val hit: (ArcadeRun.Target, Int) -> Unit = ::burst

    var run by mutableStateOf<ArcadeRun?>(null)
        private set
    var score by mutableIntStateOf(0)
        private set
    var seconds by mutableIntStateOf(0)
        private set
    var charge by mutableFloatStateOf(0f)
        private set
    var fever by mutableStateOf(false)
        private set
    var drawFrame by mutableIntStateOf(0)
        private set
    var combo by mutableIntStateOf(0)
        private set
    var boosting by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    var result by mutableStateOf<ArcadeResult?>(null)
        private set

    fun start(mode: ArcadeMode) {
        hideProps()
        fx.clear()
        if (camera == null) {
            camera = Camera(renderer.camTargetX, renderer.camTargetZ, renderer.camDistance, renderer.camYawDeg, renderer.camPitchDeg)
        }
        val scene = props.getOrPut(mode) { createProps(mode) }
        activeProps = scene
        renderer.setTransform(scene.floor, ARENA_X, 0f, ARENA_Z)
        score = 0
        charge = 0f
        fever = false
        seconds = mode.seconds
        result = null
        accumulator = 0f
        shakeTime = 0f
        canInteract = false
        paused = false
        combo = 0
        boosting = false
        boostTrailIn = 0f
        blastCalloutUntil = 0f
        for (marker in popups) marker.life = 0f
        nextPopup = 0
        run = ArcadeRun(mode)
    }

    fun stop() {
        hideProps()
        fx.clear()
        camera?.let {
            renderer.camTargetX = it.x
            renderer.camTargetZ = it.z
            renderer.camDistance = it.distance
            renderer.camYawDeg = it.yaw
            renderer.camPitchDeg = it.pitch
        }
        camera = null
        renderer.shake = 0f
        canInteract = false
        run = null
        result = null
    }

    fun togglePause() {
        if (run != null && result == null) paused = !paused
    }

    fun finishFrame(dt: Float, shakeEnabled: Boolean) {
        val round = run ?: return
        val scene = activeProps ?: return
        val aspect = renderer.width.toFloat() / renderer.height.coerceAtLeast(1)
        renderer.camTargetX = ARENA_X
        renderer.camTargetZ = ARENA_Z - 0.1f
        renderer.camDistance = maxOf(24f, 47f / aspect)
        renderer.camYawDeg = 0f
        renderer.camPitchDeg = 67f

        if (paused && canInteract) return
        if (canInteract && !round.finished) {
            accumulator += dt
            frameHits = 0
            while (accumulator >= ArcadeRun.DT && !round.finished) {
                round.step(hit)
                accumulator -= ArcadeRun.DT
            }
            if (frameHits > 0) feedback(round, frameHits)
            updateHud(round)
        }
        for (i in round.targets.indices) {
            val target = round.targets[i]
            val active = if (target.rare) scene.rares[i] else scene.targets[i]
            val inactive = if (target.rare) scene.targets[i] else scene.rares[i]
            hide(inactive)
            if (target.active) {
                val lift = if (target.rare) 0.05f + 0.05f * sin(round.elapsed * 6f + i) else 0f
                renderer.setTransform(active, ARENA_X + target.x, lift, ARENA_Z + target.z,
                    yaw = if (round.mode == ArcadeMode.ARTILLERY && target.z > 0) 3.14f else 0f)
            } else hide(active)
            if (scene.openChests.isNotEmpty()) {
                val opened = scene.openChests[i]
                if (target.active) hide(opened)
                else renderer.setTransform(opened, ARENA_X + target.x, 0f, ARENA_Z + target.z)
            }
        }
        if (scene.runner != 0) updateTrack(scene, round, dt)
        shakeTime = (shakeTime - dt).coerceAtLeast(0f)
        renderer.shake = if (shakeEnabled) sin(shakeTime * 160f) * shakeTime * 0.55f else 0f
        fx.update(dt)
        for (marker in popups) marker.life = (marker.life - dt).coerceAtLeast(0f)
        drawFrame++
        canInteract = true
    }

    fun input(sx: Float, sy: Float) {
        val round = run ?: return
        if (!canInteract || paused || round.finished || renderer.screenToGround(sx, sy, out = ground) == null) return
        val x = ground[0] - ARENA_X
        val z = ground[2] - ARENA_Z
        if (round.mode == ArcadeMode.RAMPAGE) {
            round.steer(x)
            return
        }
        if (x !in -12.5f..12.5f || z !in -5.8f..5.5f) return
        val radius = round.blastRadius
        val hits = round.strike(x, z, hit)
        if (hits < 0) return
        if (round.mode == ArcadeMode.ARTILLERY) {
            fx.shockwave(ARENA_X + x, ARENA_Z + z, radius, 0xFFC368, life = 0.32f)
            if (hits == 0) audio.play("launch", 0.24f)
            if (hits > 1) {
                combo = hits
                blastCalloutUntil = round.elapsed + 1.1f
            }
        }
        if (hits > 0) feedback(round, hits)
        updateHud(round)
    }

    private fun updateHud(round: ArcadeRun) {
        if (round.fever && !fever) audio.play("star", 0.72f, rate = 1.28f, minGapMs = 0)
        if (round.boosting && !boosting) {
            audio.play("whoosh", 0.58f)
            audio.haptic(18, 90)
        }
        boosting = round.boosting
        fever = round.fever
        if (round.mode == ArcadeMode.GOLD) combo = round.goldStreak
        if (round.mode == ArcadeMode.ARTILLERY && round.elapsed >= blastCalloutUntil) combo = 0
        score = round.score
        seconds = round.secondsLeft
        charge = round.charge
        if (round.finished && result == null) {
            result = onFinished(round)
            audio.play("victory", 0.55f, minGapMs = 0)
        }
    }

    private fun burst(target: ArcadeRun.Target, points: Int) {
        frameHits++
        val round = run ?: return
        val mode = round.mode
        val color = if (target.rare) 0xFFEA82 else when (mode) {
            ArcadeMode.ARTILLERY -> 0xFFAB6E
            ArcadeMode.GOLD -> 0xFFD355
            ArcadeMode.RAMPAGE -> 0x68F1DE
        }
        val wx = ARENA_X + target.x
        val wz = ARENA_Z + target.z
        val marker = popups[nextPopup]
        nextPopup = (nextPopup + 1) % popups.size
        marker.x = wx
        marker.z = wz
        marker.life = POPUP_LIFE
        marker.color = color
        marker.text = "+$points"

        fx.burst(wx, 0.58f, wz, if (target.rare) 15 else 8, color, glow = true,
            speed = if (mode == ArcadeMode.GOLD) 2.1f else 3.5f,
            up = if (mode == ArcadeMode.GOLD) 4.1f else 2.5f,
            size = 0.11f, life = 0.52f, glowIntensity = 2.5f)
        if (mode == ArcadeMode.ARTILLERY && target.rare) {
            fx.shockwave(wx, wz, round.chainBlastRadius, 0xFF8761, life = 0.48f)
            fx.burst(wx, 0.2f, wz, 7, 0x56352C, speed = 1.6f, size = 0.28f, life = 0.5f, grow = true)
        }
    }

    fun forEachScorePopup(draw: (text: String, sx: Float, sy: Float, alpha: Float, color: Int) -> Unit) {
        for (marker in popups) {
            if (marker.life <= 0f) continue
            val progress = 1f - marker.life / POPUP_LIFE
            if (renderer.worldToScreen(marker.x, 1.05f + 1.55f * progress, marker.z, projected)) {
                draw(marker.text, projected[0], projected[1], (marker.life * 3f).coerceAtMost(1f), marker.color)
            }
        }
    }

    private fun updateTrack(scene: Props, round: ArcadeRun, dt: Float) {
        val offset = round.travelDistance % DASH_SPACING
        for (i in scene.dashes.indices) {
            val z = (i - 3) * DASH_SPACING + offset
            if (z > 5.85f) hide(scene.dashes[i])
            else renderer.setTransform(scene.dashes[i], ARENA_X, 0.045f, ARENA_Z + z)
        }
        val x = ARENA_X + round.playerX
        val z = ARENA_Z + round.playerZ
        val bounce = 0.055f + 0.038f * sin(round.travelDistance * 5.8f)
        renderer.setTransform(scene.runner, x, bounce, z, pitch = if (round.boosting) -0.07f else 0f)
        if (round.finished || (!round.boosting && !round.fever)) return
        boostTrailIn -= dt
        if (boostTrailIn <= 0f) {
            boostTrailIn = 0.055f
            fx.mote(x - 0.66f, 0.24f, z + 0.73f, 0x67FFC6, size = 0.18f, life = 0.28f)
            fx.mote(x + 0.66f, 0.24f, z + 0.73f, 0x67FFC6, size = 0.18f, life = 0.28f)
        }
    }

    private fun feedback(round: ArcadeRun, hits: Int) {
        when (round.mode) {
            ArcadeMode.ARTILLERY -> audio.play("boom", 0.48f, rate = (1f - hits * 0.07f).coerceAtLeast(0.7f))
            ArcadeMode.GOLD -> audio.play("star", 0.42f, rate = 0.93f + round.goldStreak.coerceAtMost(7) * 0.06f)
            ArcadeMode.RAMPAGE -> audio.play("boom", 0.31f, rate = 1.25f)
        }
        if (round.mode != ArcadeMode.GOLD) shakeTime = if (hits > 1) 0.20f else 0.11f
        if (hits > 1) audio.haptic(18, 90)
    }

    private fun hide(entity: Int) = renderer.setTransform(entity, ARENA_X, PARKED_Y, ARENA_Z, scale = 0f)

    private fun hideProps() {
        val scene = activeProps ?: return
        hide(scene.floor)
        scene.targets.forEach(::hide)
        scene.rares.forEach(::hide)
        scene.openChests.forEach(::hide)
        scene.dashes.forEach(::hide)
        if (scene.runner != 0) hide(scene.runner)
        activeProps = null
    }

    private fun createProps(mode: ArcadeMode): Props {
        val floor = mesh {
            val color = when (mode) {
                ArcadeMode.ARTILLERY -> 0x76513B
                ArcadeMode.GOLD -> 0x453A53
                ArcadeMode.RAMPAGE -> 0x263D50
            }
            cbox(27f, 13f, -1.65f, -0.02f, 0x30293C, color)
            cbox(26.65f, 12.65f, -0.10f, 0.01f, color)
            for (side in listOf(-1f, 1f)) {
                push {
                    translate(0f, 0f, side * 6.05f)
                    cbox(26.4f, 0.2f, 0.02f, 0.14f, 0xB88956)
                }
                for (i in -2..2) push {
                    translate(i * 5.4f, 0f, side * 6.19f)
                    prism(6, 0.17f, 0.15f, 0.02f, 0.58f, 0x49394A, 0xEAC279)
                }
            }
            when (mode) {
                ArcadeMode.ARTILLERY -> for (row in -1..1) push {
                    translate(0f, 0f, row * 2.8f)
                    cbox(23.6f, 1.78f, 0.011f, 0.028f, 0x624638)
                    for (side in listOf(-1f, 1f)) push {
                        translate(0f, 0f, side * 0.85f)
                        cbox(23.6f, 0.07f, 0.027f, 0.045f, 0xC19B66)
                    }
                    for (i in -5..5) push {
                        translate(i * 2f, 0f, 0f)
                        cbox(0.10f, 1.6f, 0.028f, 0.034f, 0x856350)
                    }
                }
                ArcadeMode.GOLD -> for (column in -2..2) for (row in -1..1) push {
                    translate(column * 4.1f, 0f, row * 2.75f)
                    prism(8, 1.17f, 1.10f, 0.01f, 0.09f, 0x32283C, 0x58425E)
                    ring(0.98f, 1.05f, 0.097f, 8, 0xBD916C)
                }
                ArcadeMode.RAMPAGE -> for (lane in -2..2) push {
                    translate(lane * 3.1f, 0f, 0f)
                    cbox(2.85f, 11.8f, 0.011f, 0.035f, 0x344D62)
                    for (side in listOf(-1f, 1f)) push {
                        translate(side * 1.39f, 0f, 0f)
                        cbox(0.055f, 11.8f, 0.032f, 0.042f, 0x659997)
                    }
                }
            }
        }
        val target = targetMesh(mode, false)
        val rare = targetMesh(mode, true)
        val vehicle = if (mode == ArcadeMode.RAMPAGE) entity(mesh {
            cbox(2.4f, 1.2f, 0.05f, 0.38f, 0x151E32)
            cbox(1.9f, 1.4f, 0.38f, 0.77f, 0x419A9A, 0x73DBCB)
            cbox(1.3f, 0.85f, 0.77f, 1.13f, 0x234156, 0x63D8C8)
            box(-0.15f, 0.77f, -1.23f, 0.15f, 0.99f, 0.1f, 0xB8EDEF)
        }) else 0
        val openChests = if (mode == ArcadeMode.GOLD) {
            val opened = targetMesh(mode, false, opened = true)
            IntArray(ArcadeRun.TARGET_COUNT) { entity(opened) }
        } else IntArray(0)
        val dashes = if (mode == ArcadeMode.RAMPAGE) {
            val dash = mesh {
                for (lane in -2..2) push {
                    translate(lane * 3.1f, 0f, 0f)
                    cbox(0.115f, 0.65f, 0f, 0.01f, 0x5E8B99)
                }
            }
            IntArray(7) { entity(dash) }
        } else IntArray(0)
        return Props(entity(floor), IntArray(ArcadeRun.TARGET_COUNT) { entity(target) },
            IntArray(ArcadeRun.TARGET_COUNT) { entity(rare) }, openChests, dashes, vehicle)
    }

    private fun targetMesh(mode: ArcadeMode, rare: Boolean, opened: Boolean = false): Mesh = mesh {
        val metal = if (rare) 0xFFE775 else 0xB7987A
        val body = if (rare) 0xBB6A29 else 0x775044
        when (mode) {
            ArcadeMode.ARTILLERY -> {
                prism(8, 0.55f, 0.54f, 0.03f, 0.22f, 0x3E343B)
                prism(8, 0.45f, 0.44f, 0.22f, 1.14f, if (rare) 0xB74225 else body, metal)
                if (rare) ico(0.17f, 0xFFBD63, 0, cy = 1.22f)
                prism(8, 0.47f, 0.47f, 0.29f, 0.46f, metal)
                prism(8, 0.47f, 0.47f, 0.91f, 1.05f, metal)
            }
            ArcadeMode.GOLD -> {
                cbox(1.64f, 1.34f, 0.02f, 0.24f, 0x39263C)
                cbox(1.50f, 1.22f, 0.24f, if (opened) 0.66f else 0.90f, body)
                if (opened) {
                    cbox(1.31f, 1.04f, 0.66f, 0.69f, 0x39263C)
                    push {
                        translate(0f, 0.67f, -0.58f)
                        rotateX(-1.28f)
                        box(-0.77f, 0f, 0f, 0.77f, 0.12f, 1.18f, 0x806058, metal)
                    }
                } else gable(1.55f, 1.26f, 0.90f, 0.30f, metal)
                for (side in listOf(-1f, 1f)) push {
                    translate(side * 0.50f, 0f, 0f)
                    cbox(0.13f, 1.27f, 0.20f, if (opened) 0.67f else 0.93f, metal)
                }
                box(-0.15f, 0.43f, 0.60f, 0.15f, if (opened) 0.64f else 0.87f, 0.72f, 0xFFF0A2)
            }
            ArcadeMode.RAMPAGE -> {
                prism(6, 0.68f, 0.60f, 0.02f, 0.33f, 0x263149, metal)
                if (rare) {
                    prism(6, 0.38f, 0.15f, 0.31f, 1.4f, 0x62AE83, 0xB8FFD5)
                    ico(0.26f, 0xD9FF83, 0, cy = 1.04f)
                } else {
                    ico(0.57f, 0xD17E7E, 0, cy = 0.65f)
                    cbox(0.22f, 0.22f, 0.83f, 1.23f, metal)
                }
            }
        }
    }

    private fun mesh(block: MeshBuilder.() -> Unit): Mesh = renderer.upload(MeshBuilder().apply(block))

    private fun entity(mesh: Mesh): Int = renderer.createRenderable(mesh, renderer.defaultLit, shadows = false).also {
        renderer.scene.addEntity(it)
        hide(it)
    }
}
