package com.marian1x.agesofsiege.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.HeroStory
import com.marian1x.agesofsiege.core.SeasonFinale
import com.marian1x.agesofsiege.game.ArkLaunch
import com.marian1x.agesofsiege.game.GameController
import kotlinx.coroutines.delay

private val Silver = Color(0xFFD6E0F5)
private val Bronze = Color(0xFFF0A868)

private fun medal(rank: Int) = when (rank) { 1 -> GoldLight; 2 -> Silver; else -> Bronze }

/** Everything drawn over the launch of the Ark: film bars, captions, the countdown, and afterwards the chronicle. */
@Composable
internal fun ArkLaunchScreen(c: GameController, show: ArkLaunch) {
    val flying = show.page < 0
    BackHandler { if (flying) show.skip() }
    Box(Modifier.fillMaxSize()) {
        val bars by animateFloatAsState(if (flying) 1f else 0f, tween(700), label = "bars")
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height * 0.11f * bars * (show.time / 0.8f).coerceIn(0f, 1f)
            drawRect(Color.Black, size = Size(size.width, h))
            drawRect(Color.Black, topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
            // The scene fades in from black, so nobody sees the camera jump.
            drawRect(Color.Black, alpha = (1f - show.time / 0.7f).coerceIn(0f, 1f))
        }
        if (flying) {
            Caption(show)
            Countdown(show.count)
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.TopEnd) {
                GameText(
                    "Skip", color = TextDim, fontFamily = GameFont, fontSize = 14.sp,
                    modifier = Modifier.clickable { show.skip() }.padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        } else Chronicle(c, show)
        Canvas(Modifier.fillMaxSize()) { if (show.flash > 0f) drawRect(Color.White, alpha = show.flash) }
    }
}

@Composable
private fun Caption(show: ArkLaunch) {
    Box(Modifier.fillMaxSize().padding(bottom = 58.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedContent(show.caption, transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(450)) }, label = "caption") { line ->
            if (line != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GameText(line.first, color = GoldLight, fontFamily = GameFont, fontSize = 34.sp, style = TextStyle(shadow = TitleShadow))
                GameText(line.second, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(shadow = TitleShadow))
            }
        }
    }
}

@Composable
private fun Countdown(count: Int) {
    if (count <= 0) return
    val beat = remember(count) { Animatable(0f) }
    LaunchedEffect(count) { beat.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GameText(
            "$count", color = GoldLight, fontFamily = GameFont, fontSize = 150.sp, style = TextStyle(shadow = TitleShadow),
            modifier = Modifier.graphicsLayer {
                val k = beat.value
                scaleX = 1.7f - 0.7f * (k * 4f).coerceAtMost(1f)
                scaleY = scaleX
                alpha = if (k < 0.65f) 1f else 1f - (k - 0.65f) / 0.35f
            },
        )
    }
}

// ------------------------------------------------------------------ the chronicle

@Composable
private fun Chronicle(c: GameController, show: ArkLaunch) {
    val finale = show.finale
    // The third first, the winner last.
    val heroes = remember(finale) { finale.heroes.sortedByDescending { it.rank } }
    val last = heroes.size + 1
    fun next() {
        if (show.page >= last) c.endLaunch() else {
            show.page++
            c.audio.play(if (heroes.getOrNull(show.page - 1)?.rank == 1) "victory" else "page", 0.8f, minGapMs = 0)
        }
    }
    BackHandler { next() }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0x9905061A), Color(0x4405061A), Color(0xBB05061A))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { next() }
            .safeDrawingPadding().padding(horizontal = 26.dp, vertical = 14.dp),
    ) {
        AnimatedContent(
            show.page,
            transitionSpec = {
                (fadeIn(tween(500, delayMillis = 150)) + slideInHorizontally(tween(500, delayMillis = 100)) { it / 8 }) togetherWith
                    (fadeOut(tween(250)) + slideOutHorizontally(tween(300)) { -it / 8 })
            },
            label = "chronicle",
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    page <= 0 -> TitlePage(finale)
                    page <= heroes.size -> HeroPage(heroes[page - 1])
                    else -> LastPage(finale)
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (i in 0..last) Box(Modifier.size(if (i == show.page) 10.dp else 7.dp).background(if (i == show.page) Gold else TextDim.copy(alpha = 0.4f), CircleShape))
            }
            MenuButton(if (show.page >= last) "FINISH" else "NEXT", primary = true, icon = if (show.page >= last) GameIcon.CHECK else GameIcon.CHEVRON_RIGHT) { next() }
        }
    }
}

/** Its content appears a moment after the page itself, one part after the other. */
@Composable
private fun Reveal(index: Int, content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(350L + index * 420L)
        shown.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 18.dp.toPx() }) { content() }
}

@Composable
private fun TitlePage(f: SeasonFinale) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 40.dp)) {
        Reveal(0) { GameText("THE CHRONICLE OF", color = TextDim, fontFamily = GameFont, fontSize = 16.sp, letterSpacing = 4.sp) }
        Reveal(1) { GameText(f.world.uppercase(), color = GoldLight, fontFamily = GameFont, fontSize = 52.sp, textAlign = TextAlign.Center, style = TextStyle(shadow = TitleShadow)) }
        Reveal(2) {
            GameText(
                "${f.days} days" + (if (f.players > 2) "   \u2022   ${f.players} rulers" else "") + "   \u2022   one Ark",
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(14.dp))
        Reveal(4) {
            GameText(
                "The Ark is gone, but somebody has to write down how it came to be. These are the names that will be told by the fire.",
                color = TextDim, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroPage(h: HeroStory) {
    val color = medal(h.rank)
    Row(Modifier.fillMaxSize().padding(bottom = 50.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(228.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val pop = remember { Animatable(0f) }
            LaunchedEffect(Unit) { delay(200); pop.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
            Box(
                Modifier.size(112.dp).graphicsLayer { scaleX = 0.4f + 0.6f * pop.value; scaleY = scaleX; alpha = pop.value; rotationY = (1f - pop.value) * 180f },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent)))
                    drawCircle(Color(0xFF1B1F4A), radius = size.minDimension * 0.36f)
                    drawCircle(color, radius = size.minDimension * 0.36f, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    VectorIcon(if (h.rank == 1) GameIcon.CROWN else GameIcon.STAR, color = color, size = 26.dp)
                    GameText("${h.rank}", color = color, fontFamily = GameFont, fontSize = 28.sp, lineHeight = 30.sp)
                }
            }
            GameText(h.name, fontFamily = GameFont, fontSize = 27.sp, lineHeight = 30.sp, textAlign = TextAlign.Center, style = TextStyle(shadow = TitleShadow))
            GameText(h.title, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Reveal(2) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(5.dp), maxItemsInEachRow = 2) {
                    for (fact in h.facts) Column(
                        Modifier.width(108.dp).tray(Color(0xAA141842), 8.dp, rim = color.copy(alpha = 0.35f)).padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GameText(fact.value, color = color, fontFamily = GameFont, fontSize = 15.sp)
                        GameText(fact.label, color = TextDim, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            for ((i, p) in h.paragraphs.withIndex()) Reveal(i * 2 + 1) {
                GameText(p, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 5.dp).widthIn(max = 560.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LastPage(f: SeasonFinale) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 44.dp)) {
        Reveal(0) { GameText("AND EVERYONE WHO HELD THE WALLS", color = GoldLight, fontFamily = GameFont, fontSize = 24.sp, style = TextStyle(shadow = TitleShadow)) }
        Spacer(Modifier.height(10.dp))
        Reveal(1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), modifier = Modifier.widthIn(max = 620.dp)) {
                for (h in f.heroes.sortedBy { it.rank }) GameText(h.name, color = medal(h.rank), fontFamily = GameFont, fontSize = 18.sp)
                for (name in f.others.take(40)) GameText(name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(14.dp))
        Reveal(3) {
            GameText(
                f.farewell.ifBlank { "Thank you for playing. The fires below are still burning, and somewhere out there an empty field is waiting for a first wall." },
                color = TextDim, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp),
            )
        }
    }
}
