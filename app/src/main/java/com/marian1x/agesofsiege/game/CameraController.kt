package com.marian1x.agesofsiege.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.BaseGame
import com.marian1x.agesofsiege.engine.Renderer3D
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class CamRig(var x: Float, var z: Float, var dist: Float, var yaw: Float)

/**
 * Owns the base and Realm camera rigs, pinch zoom, pan momentum, rotation easing,
 * battle intro flight, and Era-advance celebration framing.
 */
internal class CameraController(private val r3d: Renderer3D) {
    val baseRig = CamRig(14f, 8.6f, 26f, 0f)
    val realmRig = CamRig(0f, 0f, 44f, 0f)

    /** Distance the camera is easing toward (rising into the realm / dropping into the base). */
    var zoomTo: Float? = null
    private var zoomOverscroll = 0f
    /** Distance to come back to while the camera leaves a view (see [depart]). */
    private var leftDist: Float? = null

    // Camera feel: yaw chosen by the player, pan velocity for a short glide after the finger lifts.
    var gameYaw by mutableFloatStateOf(0f)
    private var panVelX = 0f
    private var panVelZ = 0f
    private var lastPanNanos = 0L

    // Reusable scratch buffers so panning produces zero heap allocations.
    private val panA = FloatArray(3)
    private val panB = FloatArray(3)

    private var introFromX = 0f
    private var introFromZ = 0f

    // Scripted realm glide (campaign map progress): wait, then ease from wherever the camera is to the goal.
    /** True while something covers the screen (scene gates): the glide waits. */
    var flyHold = false
    private var flyDelay = 0f
    private var flyTime = 0f
    private var flyDuration = 0f
    private var flyFromX = 0f
    private var flyFromZ = 0f
    private var flyToX = 0f
    private var flyToZ = 0f

    // Short celebratory zoom/orbit pulse when advancing to a new Era.
    private var eraPulse = 0f
    private var eraPulseGoalX = 0f
    private var eraPulseGoalZ = 0f

    // Main menu: the Keep stands to the right of the buttons while the camera sways slowly around it.
    private var menuTime = 0f
    private var menuShown = false
    private var menuX = 0f
    private var menuZ = 0f
    private val beforeMenu = CamRig(0f, 0f, 0f, 0f)

    private fun frameMenu(game: BaseGame, dt: Float) {
        if (!menuShown) {
            menuShown = true
            beforeMenu.x = r3d.camTargetX
            beforeMenu.z = r3d.camTargetZ
            beforeMenu.dist = zoomTo ?: r3d.camDistance
            zoomTo = null
        }
        menuTime += dt
        val yaw = 24f * sin(menuTime * 0.12f)
        val rad = Math.toRadians(yaw.toDouble()).toFloat()
        r3d.camYawDeg = (yaw + 360f) % 360f
        r3d.camPitchDeg = 33f
        r3d.camDistance = MENU_DIST
        // Aim beside the Keep (to the screen's left of it) and a little behind.
        val side = MENU_DIST * 0.3f
        menuX = game.keep.cx - cos(rad) * side - sin(rad) * 0.8f
        menuZ = game.keep.cy + sin(rad) * side - cos(rad) * 0.8f
        r3d.camTargetX = menuX
        r3d.camTargetZ = menuZ
    }

    /** Gives the base its own view back, unless something else already moved the camera. */
    private fun leaveMenu() {
        if (!menuShown) return
        menuShown = false
        if (r3d.camTargetX != menuX || r3d.camTargetZ != menuZ) return
        r3d.camTargetX = beforeMenu.x
        r3d.camTargetZ = beforeMenu.z
        r3d.camDistance = beforeMenu.dist
        applyZoomPitch()
    }

    val isRotated: Boolean get() = gameYaw in 3f..357f

    fun resetRealmRig() {
        realmRig.x = 0f
        realmRig.z = 0f
        realmRig.dist = 44f
        realmRig.yaw = 0f
    }

    fun setRealmRigForCell(cellX: Int, cellY: Int, dist: Float = 30f) {
        realmRig.x = RealmView.cellCenter(cellX)
        realmRig.z = RealmView.cellCenter(cellY)
        realmRig.dist = dist
        realmRig.yaw = 0f
    }

    /** Glides the realm camera to ([x], [z]) after [delay] seconds, over [seconds]. A pan cancels it. */
    fun flyRealmTo(x: Float, z: Float, delay: Float, seconds: Float) {
        flyDelay = delay
        flyTime = 0f
        flyDuration = seconds
        flyToX = x
        flyToZ = z
    }

    private fun stepRealmFly(dt: Float) {
        if (flyDuration <= 0f || flyHold) return
        if (flyDelay > 0f) {
            flyDelay -= dt
            if (flyDelay <= 0f) {
                flyFromX = r3d.camTargetX
                flyFromZ = r3d.camTargetZ
            }
            return
        }
        flyTime += dt
        val t = (flyTime / flyDuration).coerceIn(0f, 1f)
        val e = t * t * (3f - 2f * t)
        r3d.camTargetX = flyFromX + (flyToX - flyFromX) * e
        r3d.camTargetZ = flyFromZ + (flyToZ - flyFromZ) * e
        if (t >= 1f) flyDuration = 0f
    }

    fun startIntro(gx: Int, gy: Int) {
        introFromX = gx + 0.5f
        introFromZ = gy + 0.5f
        r3d.camTargetX = introFromX
        r3d.camTargetZ = introFromZ
        r3d.camDistance = 15f
        zoomTo = null
        gameYaw = 0f
        applyZoomPitch()
    }

    fun triggerEraCelebration(keepX: Float, keepZ: Float) {
        eraPulse = 1.8f
        eraPulseGoalX = keepX - 1.5f
        eraPulseGoalZ = keepZ
        zoomTo = 19.5f
    }

    fun introFlight(b: LevelBattle, keepX: Float, keepZ: Float, dt: Float, onFinish: () -> Unit) {
        val total = if (b.race == null) 3.4f else 2f
        b.intro -= dt
        val t = (1f - b.intro / total).coerceIn(0f, 1f)
        val e = t * t * (3f - 2f * t)
        r3d.camTargetX = introFromX + (keepX - 2.5f - introFromX) * e
        r3d.camTargetZ = introFromZ + (keepZ - introFromZ) * e
        r3d.camDistance = 14f + 10f * e
        r3d.camYawDeg = 18f * (1f - e)
        applyZoomPitch()
        if (b.intro <= 0f) {
            b.intro = 0f
            gameYaw = 0f
            onFinish()
        }
    }

    fun update(screen: Screen, battle: LevelBattle?, game: BaseGame, dt: Float) {
        if (screen == Screen.MENU) {
            frameMenu(game, dt)
            return
        }
        if (battle != null && battle.intro > 0f && screen == Screen.GAME) return
        if ((screen == Screen.CAMPAIGN || screen == Screen.WORLD) && r3d.showingRealm) stepRealmFly(dt) else flyDuration = 0f

        if (eraPulse > 0f && screen == Screen.GAME && !r3d.showingRealm) {
            eraPulse = (eraPulse - dt).coerceAtLeast(0f)
            val k = min(1f, dt * 3.5f)
            r3d.camTargetX += (eraPulseGoalX - r3d.camTargetX) * k
            r3d.camTargetZ += (eraPulseGoalZ - r3d.camTargetZ) * k
        }

        zoomTo?.let { goal ->
            r3d.camDistance += (goal - r3d.camDistance) * min(1f, dt * 4f)
            if (abs(goal - r3d.camDistance) < 0.05f) zoomTo = null
            applyZoomPitch()
        }
        var d = gameYaw - r3d.camYawDeg
        while (d > 180f) d -= 360f
        while (d < -180f) d += 360f
        r3d.camYawDeg = (r3d.camYawDeg + d * min(1f, dt * 12f) + 360f) % 360f
        glide(game, dt)
    }

    /** The camera begins its climb to the realm, or its dive toward the base, before the clouds close. */
    fun depart(up: Boolean) {
        if (up == r3d.showingRealm) return
        leftDist = zoomTo ?: r3d.camDistance
        zoomTo = if (up) MAX_ZOOM else RealmView.MIN_DIST
    }

    /** [home] is the cell of the player's own city on the realm map. */
    fun syncView(screen: Screen, home: Pair<Int, Int>?, realmSel: Pair<Int, Int>?) {
        if (screen != Screen.MENU) leaveMenu()
        val wantRealm = screen == Screen.WORLD || screen == Screen.CAMPAIGN
        if (wantRealm == r3d.showingRealm) return
        val from = if (r3d.showingRealm) realmRig else baseRig
        from.x = r3d.camTargetX
        from.z = r3d.camTargetZ
        from.dist = leftDist ?: zoomTo ?: r3d.camDistance
        leftDist = null
        from.yaw = gameYaw
        r3d.showRealm(wantRealm)
        panVelX = 0f
        panVelZ = 0f
        zoomOverscroll = 0f
        eraPulse = 0f
        val to = if (wantRealm) realmRig else baseRig
        if (wantRealm) {
            if (home != null && screen == Screen.WORLD && (to.x == 0f && to.z == 0f || realmSel == null)) {
                to.x = RealmView.cellCenter(home.first) + 4f
                to.z = RealmView.cellCenter(home.second)
            }
            r3d.camDistance = 14f
            zoomTo = to.dist.coerceIn(30f, RealmView.MAX_DIST)
        } else {
            r3d.camDistance = MAX_ZOOM
            zoomTo = to.dist.coerceIn(MIN_ZOOM, MAX_ZOOM)
        }
        r3d.camTargetX = to.x
        r3d.camTargetZ = to.z
        gameYaw = to.yaw
        r3d.camYawDeg = to.yaw
        applyZoomPitch()
    }

    fun onPan(game: BaseGame, centroidX: Float, centroidY: Float, dx: Float, dy: Float) {
        eraPulse = 0f
        flyDuration = 0f
        val a = r3d.screenToGround(centroidX, centroidY, out = panA) ?: return
        val b = r3d.screenToGround(centroidX + dx, centroidY + dy, out = panB) ?: return
        val mx = -(b[0] - a[0])
        val mz = -(b[2] - a[2])
        moveCamera(game, mx, mz)
        val now = System.nanoTime()
        val dt = ((now - lastPanNanos) / 1e9f).coerceIn(1f / 120f, 0.1f)
        panVelX = panVelX * 0.5f + (mx / dt) * 0.5f
        panVelZ = panVelZ * 0.5f + (mz / dt) * 0.5f
        lastPanNanos = now
    }

    fun onZoom(
        factor: Float,
        screen: Screen,
        home: Pair<Int, Int>?,
        onOpenBase: () -> Unit,
    ) {
        zoomTo = null
        eraPulse = 0f
        val want = r3d.camDistance / factor
        if (r3d.showingRealm) {
            r3d.camDistance = want.coerceIn(RealmView.MIN_DIST, RealmView.MAX_DIST)
            val hx = if (home == null) 99f else RealmView.cellCenter(home.first) - r3d.camTargetX
            val hz = if (home == null) 99f else RealmView.cellCenter(home.second) - r3d.camTargetZ
            val overHome = hx * hx + hz * hz < 36f && screen == Screen.WORLD
            zoomOverscroll = if (want < RealmView.MIN_DIST && overHome) zoomOverscroll + (RealmView.MIN_DIST - want) else 0f
            if (zoomOverscroll > 2.5f) onOpenBase()
        } else {
            r3d.camDistance = want.coerceIn(MIN_ZOOM, MAX_ZOOM)
        }
        applyZoomPitch()
    }

    fun onRotate(clockwiseDegrees: Float) {
        gameYaw = (gameYaw + clockwiseDegrees + 360f) % 360f
        panVelX = 0f
        panVelZ = 0f
    }

    fun resetRotation() {
        gameYaw = 0f
        panVelX = 0f
        panVelZ = 0f
    }

    fun focusRealmCell(x: Int, y: Int) {
        r3d.camTargetX = RealmView.cellCenter(x)
        r3d.camTargetZ = RealmView.cellCenter(y)
    }

    fun applyZoomPitch() {
        if (r3d.showingRealm) {
            val f = ((r3d.camDistance - RealmView.MIN_DIST) / (RealmView.MAX_DIST - RealmView.MIN_DIST)).coerceIn(0f, 1f)
            r3d.camPitchDeg = 36f + f * 26f
        } else {
            val f = ((r3d.camDistance - MIN_ZOOM) / (MAX_ZOOM - MIN_ZOOM)).coerceIn(0f, 1f)
            r3d.camPitchDeg = 30f + f * 32f
        }
    }

    private fun moveCamera(game: BaseGame, mx: Float, mz: Float) {
        val (w, h) = if (r3d.showingRealm) RealmView.widthUnits to RealmView.heightUnits else game.width.toFloat() to game.height.toFloat()
        r3d.camTargetX = (r3d.camTargetX + mx).coerceIn(0f, w)
        r3d.camTargetZ = (r3d.camTargetZ + mz).coerceIn(0f, h)
    }

    private fun glide(game: BaseGame, dt: Float) {
        if (System.nanoTime() - lastPanNanos < 60_000_000L) return
        val speed = sqrt(panVelX * panVelX + panVelZ * panVelZ)
        if (speed < 0.05f) {
            panVelX = 0f
            panVelZ = 0f
            return
        }
        moveCamera(game, panVelX * dt, panVelZ * dt)
        val decay = exp(-5f * dt)
        panVelX *= decay
        panVelZ *= decay
    }

    companion object {
        const val MIN_ZOOM = 6f
        const val MAX_ZOOM = 42f
        private const val MENU_DIST = 15f
    }
}
