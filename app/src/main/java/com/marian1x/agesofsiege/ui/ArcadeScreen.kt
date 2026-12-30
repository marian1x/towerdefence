package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.ArcadeMode
import com.marian1x.agesofsiege.game.ArcadeStage
import com.marian1x.agesofsiege.game.GameController
import kotlin.math.ceil

private val ArcadeMode.title: String get() = when (this) {
    ArcadeMode.ARTILLERY -> "Artillery Barrage"
    ArcadeMode.GOLD -> "Gold Rush"
    ArcadeMode.RAMPAGE -> "Turbo Rampage"
}

private val ArcadeMode.icon: GameIcon get() = when (this) {
    ArcadeMode.ARTILLERY -> GameIcon.FLAME
    ArcadeMode.GOLD -> GameIcon.TROPHY
    ArcadeMode.RAMPAGE -> GameIcon.SHIELD
}

private val ArcadeMode.accent: Color get() = when (this) {
    ArcadeMode.ARTILLERY -> Color(0xFFFFAA76)
    ArcadeMode.GOLD -> GoldLight
    ArcadeMode.RAMPAGE -> Color(0xFF80EAD6)
}

private val ArcadeMode.hint: String get() = when (this) {
    ArcadeMode.ARTILLERY -> "Tap near red barrels to set off chain blasts."
    ArcadeMode.GOLD -> "Tap or sweep across chests to build a streak."
    ArcadeMode.RAMPAGE -> "Slide to steer. Hit glowing cores for a boost."
}

@Composable
internal fun ArcadeScreen(c: GameController) {
    val stage = c.arcade
    val round = stage.run
    if (round == null) {
        c.hud.profileVersion
        GameDialog("Arcade", width = 460, onClose = c::backFromArcade) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                for (mode in ArcadeMode.entries) {
                    MenuButton(mode.title, Modifier.fillMaxWidth(), icon = mode.icon, badge = "${mode.seconds}s") {
                        c.startArcade(mode)
                    }
                    val best = c.profile.arcadeBest[mode.recordKey]
                    val previousBest = c.profile.arcadeBest[mode.name]
                    val record = when {
                        best != null -> "  Best $best."
                        previousBest != null -> "  Previous rules best $previousBest."
                        else -> ""
                    }
                    GameText(mode.hint + record, color = TextDim, fontSize = 12.sp)
                }
                GameText(
                    "Earn one War Council Glory on your first scored finish each day.",
                    color = GoldLight, fontSize = 11.sp,
                )
            }
        }
        return
    }

    val mode = round.mode
    val result = stage.result
    val paused = stage.paused
    BackHandler(enabled = result == null, onBack = stage::togglePause)
    Box(Modifier.fillMaxSize()) {
        if (!paused && result == null) {
            Box(Modifier.fillMaxSize().pointerInput(round) {
                if (mode == ArcadeMode.ARTILLERY) {
                    detectTapGestures(onTap = { stage.input(it.x, it.y) })
                } else {
                    val spacing = 26.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var last = down.position
                        stage.input(last.x, last.y)
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val position = change.position
                            if (position == last) continue
                            if (mode == ArcadeMode.GOLD) {
                                val delta = position - last
                                val samples = ceil(delta.getDistance() / spacing).toInt().coerceIn(1, 24)
                                for (i in 1..samples) {
                                    val point = last + delta * (i.toFloat() / samples)
                                    stage.input(point.x, point.y)
                                }
                            } else {
                                stage.input(position.x, position.y)
                            }
                            last = position
                            change.consume()
                        }
                    }
                }
            })
        }
        ScorePopups(stage)
        ArcadeHud(stage, mode, Modifier.align(Alignment.TopCenter))
        val feedback = when {
            mode == ArcadeMode.GOLD && stage.combo > 1 -> "${stage.combo}-chest streak"
            mode == ArcadeMode.ARTILLERY && stage.combo > 1 -> "${stage.combo}-target blast"
            mode == ArcadeMode.RAMPAGE && stage.boosting -> "BOOST"
            mode.seconds - stage.seconds < 8 -> mode.hint
            else -> null
        }
        if (feedback != null && result == null) {
            GameText(
                feedback, color = mode.accent, fontSize = 14.sp, style = TextStyle(shadow = TitleShadow),
                modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(11.dp),
            )
        }
        if (paused) {
            GameDialog("Paused", width = 360, onClose = stage::togglePause) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    GameText(mode.hint, color = TextDim, fontSize = 13.sp)
                    MenuButton("RESUME", Modifier.fillMaxWidth(), icon = GameIcon.PLAY) { stage.togglePause() }
                    MenuButton("RESTART", Modifier.fillMaxWidth()) { c.startArcade(mode) }
                    MenuButton("CHOOSE GAME", Modifier.fillMaxWidth(), icon = GameIcon.BACK) { c.backFromArcade() }
                }
            }
        }
        if (result != null) {
            GameDialog(if (result.newBest) "New personal best" else mode.title, width = 390, onClose = c::backFromArcade) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    GameText("${result.score} points", color = mode.accent, fontFamily = GameFont, fontSize = 24.sp)
                    GameText("Personal best ${result.best}", color = TextDim, fontSize = 14.sp)
                    val summary = when (mode) {
                        ArcadeMode.ARTILLERY -> "Biggest blast · ${result.chain} targets"
                        ArcadeMode.GOLD -> "Longest streak · ${result.chain} chests"
                        ArcadeMode.RAMPAGE -> "Boost cores collected · ${result.boosts}"
                    }
                    if (result.score > 0) GameText(summary, color = TextDim, fontSize = 14.sp)
                    if (result.glory > 0) GameText("+${result.glory} War Council Glory", color = GloryColor, fontSize = 14.sp)
                    MenuButton("PLAY AGAIN", Modifier.fillMaxWidth(), icon = GameIcon.PLAY) { c.startArcade(mode) }
                    MenuButton("CHOOSE GAME", Modifier.fillMaxWidth(), icon = GameIcon.BACK) { c.backFromArcade() }
                }
            }
        }
    }
}

@Composable
private fun ArcadeHud(stage: ArcadeStage, mode: ArcadeMode, modifier: Modifier) {
    Box(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xEF151220), Color.Transparent)))
            .safeDrawingPadding().padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        if (stage.result == null) {
            Box(Modifier.align(Alignment.CenterStart)) {
                RoundButton(icon = GameIcon.PAUSE, onClick = stage::togglePause, actionLabel = "Pause arcade")
            }
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            GameText(
                if (stage.fever) "FEVER · 2×" else mode.title,
                color = mode.accent, fontFamily = GameFont, fontSize = 17.sp,
            )
            Canvas(Modifier.width(110.dp).height(5.dp)) {
                val radius = CornerRadius(size.height / 2f)
                drawRoundRect(Color(0x99362C3F), cornerRadius = radius)
                val width = size.width * stage.charge
                if (width > 0f) drawRoundRect(mode.accent, size = Size(width, size.height), cornerRadius = radius)
            }
        }
        Column(Modifier.align(Alignment.CenterEnd), horizontalAlignment = Alignment.End) {
            GameText("${stage.score}", fontFamily = GameFont, color = Color.White, fontSize = 18.sp,
                style = TextStyle(shadow = TitleShadow))
            GameText("${stage.seconds}s", fontFamily = GameFont, color = mode.accent, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ScorePopups(stage: ArcadeStage) {
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(4f, 0f, 2f, 0xC6111420.toInt())
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        if (stage.drawFrame == 0) return@Canvas
        val canvas = drawContext.canvas.nativeCanvas
        paint.textSize = 15.sp.toPx()
        stage.forEachScorePopup { text, sx, sy, alpha, color ->
            paint.color = 0xFF000000.toInt() or color
            paint.alpha = (alpha * 255).toInt()
            canvas.drawText(text, sx, sy, paint)
        }
    }
}
