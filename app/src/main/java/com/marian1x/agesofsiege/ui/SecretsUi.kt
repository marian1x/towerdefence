package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Cards
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.Relic
import com.marian1x.agesofsiege.core.Secrets
import com.marian1x.agesofsiege.core.Trial
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.UiSound
import kotlin.math.roundToInt

internal val SecretColor = Color(0xFFD9A8FF)

internal fun relicIconRes(relic: Relic): Int = when (relic) {
    Relic.HORN -> R.drawable.ic_relic_horn
    Relic.HAMMER -> R.drawable.ic_relic_hammer
    Relic.WINTER -> R.drawable.ic_relic_winter
    Relic.LANTERN -> R.drawable.ic_relic_lantern
    Relic.FEATHER -> R.drawable.ic_relic_feather
    Relic.CROWN -> R.drawable.ic_relic_crown
}

/** The hidden battles on the campaign map: a question mark with the stars it asks for, later the relic it guards. */
@Composable
internal fun SecretFlags(c: GameController, pulse: Float) {
    c.hud.profileVersion
    val profile = c.profile
    val density = LocalDensity.current
    val w = with(density) { 84.dp.toPx() }
    val h = with(density) { 74.dp.toPx() }
    val tmp = remember { FloatArray(2) }
    for ((k, level) in Secrets.all.withIndex()) {
        val trial = level.trial ?: continue
        val open = profile.isUnlocked(level)
        val stars = profile.stars(level.id)
        val fresh = open && stars == 0 && c.hud.mapCelebration == null
        Column(
            Modifier
                .offset {
                    c.frame.intValue
                    val a = c.secretAnchor(k)
                    if (c.r3d.worldToPicture(a[0], a[1], a[2], tmp)) IntOffset((tmp[0] - w / 2).roundToInt(), (tmp[1] - h).roundToInt())
                    else IntOffset(-10_000, -10_000)
                }
                .width(84.dp)
                .scale(if (fresh) pulse else 1f)
                .clickable {
                    if (open) c.openBriefing(level) else {
                        UiSound.audio?.play("error", 0.5f)
                        c.toastLocked("Something is hidden here. It opens at ${trial.starGate} campaign stars.")
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(46.dp).raised(if (open) Face.Purple else Face.Grey, 23.dp, 4.dp, rim = if (fresh) Color.White else null).padding(bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                val relic = Cards.rewardFor(level.id)?.relic
                if (stars > 0 && relic != null) Image(painterResource(relicIconRes(relic)), contentDescription = level.name, modifier = Modifier.size(38.dp))
                else GameText("?", color = if (open) Color.White else Color(0xFFDDE1F0), fontFamily = GameFont, fontSize = 27.sp)
            }
            Spacer(Modifier.height(2.dp))
            when {
                stars > 0 -> Stars(stars, 15)
                open -> GameText(
                    level.name, fontFamily = GameFont, fontSize = 12.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.wrapContentWidth(unbounded = true).tray(Color(0xE0201430), 7.dp, rim = SecretColor.copy(alpha = 0.7f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
                else -> Row(
                    Modifier.tray(Color(0xC0141830), 7.dp, rim = PanelBorderSoft).padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VectorIcon(GameIcon.STAR, color = Color(0xFFFFD859), size = 12.dp)
                    Spacer(Modifier.width(3.dp))
                    GameText("${trial.starGate}", color = Color.White, fontFamily = GameFont, fontSize = 12.sp)
                }
            }
        }
    }
}

/** "A secret battle has opened": shown on the map when the stars are enough. */
@Composable
internal fun SecretBanner(level: LevelDef, progress: Float, modifier: Modifier = Modifier) {
    Panel(
        modifier.graphicsLayer {
            scaleX = 0.5f + 0.5f * progress
            scaleY = 0.5f + 0.5f * progress
            alpha = progress.coerceIn(0f, 1f)
        },
        accent = SecretColor, cornerRadius = 16.dp,
    ) {
        Column(Modifier.padding(horizontal = 26.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GameText("SECRET BATTLE FOUND", color = SecretColor, fontFamily = GameFont, fontSize = 15.sp)
            GameText(level.name.uppercase(), color = GoldLight, fontFamily = GameFont, fontSize = 30.sp)
            GameText("${level.trial?.rule} · a relic waits for the winner", color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Briefing of a secret battle: its rule and the army it lends. */
@Composable
internal fun TrialRow(trial: Trial, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().tray(PanelCardBg, 11.dp, rim = SecretColor.copy(alpha = 0.6f)).padding(horizontal = 9.dp, vertical = 7.dp)) {
        GameText(trial.rule.uppercase(), color = SecretColor, fontFamily = GameFont, fontSize = 16.sp)
        GameText(trial.description, color = Color.White, fontSize = 12.5.sp, lineHeight = 16.sp)
        for (m in trial.modifiers) GameText("${m.label}: ${m.description}", color = GoldLight, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (card in trial.cards) MiniCard(card)
            if (trial.walls) Box(Modifier.size(38.dp).raised(Face.Blue, 9.dp, 2.5.dp).padding(bottom = 2.5.dp), contentAlignment = Alignment.Center) {
                Image(painterResource(buildIconRes("wall")), contentDescription = "Stone Wall", modifier = Modifier.size(33.dp))
            }
        }
        GameText("This army is lent to you. Your mastery and rank still count.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
    }
}
