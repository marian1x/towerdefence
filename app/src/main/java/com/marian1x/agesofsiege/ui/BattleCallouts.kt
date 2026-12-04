package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.WeeklyGauntlet
import com.marian1x.agesofsiege.game.Callout
import com.marian1x.agesofsiege.game.GameController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Multi-kill and Treasure Wagon shouts: slam in, wobble, then drift up and fade. */
@Composable
internal fun CalloutBanner(c: GameController, modifier: Modifier = Modifier) {
    val callout = c.hud.callout ?: return
    CalloutText(callout, modifier) { if (c.hud.callout?.id == callout.id) c.hud.callout = null }
}

@Composable
private fun CalloutText(callout: Callout, modifier: Modifier, onDone: () -> Unit) {
    val scale = remember(callout.id) { Animatable(2.1f + 0.15f * callout.level) }
    val alpha = remember(callout.id) { Animatable(0f) }
    val rise = remember(callout.id) { Animatable(0f) }
    val tilt = remember(callout.id) { Animatable(if (callout.id % 2 == 0L) -9f else 9f) }
    LaunchedEffect(callout.id) {
        launch { alpha.animateTo(1f, tween(90)) }
        launch { tilt.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)) }
        scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
        delay(650L + 90L * callout.level)
        launch { rise.animateTo(-36f, tween(420, easing = FastOutSlowInEasing)) }
        alpha.animateTo(0f, tween(420))
        onDone()
    }
    val color = Color(callout.color)
    Column(
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
            translationY = rise.value * density
            rotationZ = tilt.value
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            callout.title,
            color = color,
            fontFamily = GameFont,
            fontSize = (30 + 3 * callout.level).sp,
            style = TextStyle(shadow = TitleShadow),
            textAlign = TextAlign.Center,
        )
        if (callout.subtitle.isNotBlank()) {
            Text(
                callout.subtitle,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(shadow = LabelShadow),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
}

/** Weekly Gauntlet section of the challenges dialog. */
@Composable
internal fun WeeklyGauntletCard(c: GameController) {
    c.hud.profileVersion
    val day = c.today()
    val week = WeeklyGauntlet.week(day)
    val setup = remember(week) { WeeklyGauntlet.forWeek(week) }
    val best = c.profile.weekly[week]
    var left by remember { mutableIntStateOf(0) }
    LaunchedEffect(week) {
        while (true) {
            val endMs = (WeeklyGauntlet.firstDay(week + 1)) * 86_400_000L
            left = ((endMs - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)
            delay(30_000)
        }
    }
    val accent = Color(0xFFFF9B5A)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Color(0x40FF7A3A), Color(0x14000000))))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(GameIcon.FLAME, color = accent, size = 18.dp)
            Spacer(Modifier.width(6.dp))
            Text("WEEKLY GAUNTLET", color = accent, fontFamily = GameFont, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            Text("ends in ${left / 86_400}d ${(left % 86_400) / 3600}h", color = TextDim, fontSize = 11.sp)
        }
        Text(
            "${setup.level.id} · ${setup.level.name} · endless waves. Same raiders, wagons and Spoils of War for everyone this week.",
            color = Color.White, fontSize = 12.sp,
        )
        for (m in setup.modifiers) {
            Row(Modifier.padding(top = 2.dp)) {
                Text(m.label, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
                Text(m.description, color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (best != null) "Your best: $best" else "Not played this week",
                color = if (best != null) GoldLight else TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f),
            )
            MenuButton("RANKING", icon = GameIcon.TROPHY) { c.openLeaderboard(WeeklyGauntlet.boardId(week), "Weekly Gauntlet") }
            MenuButton(if (best != null) "AGAIN" else "PLAY", primary = true, icon = GameIcon.PLAY) { c.startWeekly() }
        }
    }
}
