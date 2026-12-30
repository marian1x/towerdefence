package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Commander
import com.marian1x.agesofsiege.core.CommanderGain
import com.marian1x.agesofsiege.core.Mastery
import com.marian1x.agesofsiege.core.MasteryGain
import com.marian1x.agesofsiege.core.PlayerProfile
import com.marian1x.agesofsiege.core.RecordOutcome
import com.marian1x.agesofsiege.game.GameController
import kotlinx.coroutines.delay

/** Small level medal on a card: purple once the first special effect is learned, gold at the top level. */
@Composable
internal fun LevelBadge(level: Int, modifier: Modifier = Modifier) {
    val face = when {
        level >= Mastery.MAX_LEVEL -> Face.Gold
        level >= Mastery.FIRST_PERK -> Face.Purple
        else -> Face.Panel
    }
    Box(
        modifier.raised(face, 7.dp, 1.5.dp).padding(start = 5.dp, end = 5.dp, top = 1.dp, bottom = 2.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        GameText(if (level >= Mastery.MAX_LEVEL) "MAX" else "$level", fontFamily = GameFont, fontSize = 10.sp, lineHeight = 12.sp)
    }
}

/** The commander's rank with the way to the next one (main menu). */
@Composable
internal fun CommanderPlate(profile: PlayerProfile, modifier: Modifier = Modifier) {
    val rank = profile.commanderRank
    Row(
        modifier.tray(Color(0xB8171B45), 12.dp, rim = PanelBorder).padding(start = 7.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankMedal(rank)
        Spacer(Modifier.width(8.dp))
        Column {
            GameText(Commander.title(rank), fontFamily = GameFont, fontSize = 13.sp, lineHeight = 15.sp)
            Spacer(Modifier.height(2.dp))
            GameBar(Commander.progress(profile.commanderXp), Face.Gold, Modifier.width(84.dp), height = 8.dp)
        }
    }
}

@Composable
private fun RankMedal(rank: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(34.dp).raised(Face.Gold, 17.dp, 2.5.dp).padding(bottom = 2.5.dp), contentAlignment = Alignment.Center) {
        GameText("$rank", fontFamily = GameFont, fontSize = 15.sp, lineHeight = 17.sp)
    }
}

/** Results screen: how the commander and the army grew in this battle, win or lose. */
@Composable
internal fun GrowthSummary(c: GameController, r: RecordOutcome) {
    val commander = r.commander?.takeIf { it.points > 0 }
    if (commander == null && r.mastery.isEmpty()) return
    val grow = remember(r) { Animatable(0f) }
    val pop = remember(r) { Animatable(0f) }
    LaunchedEffect(r) {
        delay(900)
        grow.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        if (commander?.rankedUp == true || r.mastery.any { it.leveledUp }) {
            c.audio.play("rank_up", 0.8f, minGapMs = 0)
            c.audio.haptic(30, 130)
        }
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    SectionLabel("Experience")
    if (commander != null) CommanderRow(commander, grow.value, pop.value)
    if (r.mastery.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (g in r.mastery.take(11)) GainCard(g, grow.value, pop.value)
        }
        for (g in r.mastery.filter { it.leveledUp }) {
            val (five, ten) = Mastery.perksOf(g.card.id) ?: continue
            val learned = listOfNotNull(
                five.takeIf { g.levelBefore < Mastery.FIRST_PERK && g.levelAfter >= Mastery.FIRST_PERK },
                ten.takeIf { g.levelBefore < Mastery.MAX_LEVEL && g.levelAfter >= Mastery.MAX_LEVEL },
            )
            for (p in learned) {
                Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    VectorIcon(GameIcon.STAR, color = Gold, size = 15.dp)
                    Spacer(Modifier.width(6.dp))
                    GameText("${g.card.name} learned ${p.name}: ${p.benefit}", color = GoldLight, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CommanderRow(g: CommanderGain, grow: Float, pop: Float) {
    val xp = (g.xpBefore + g.points * grow).toInt()
    val rank = Commander.rank(xp)
    Row(
        Modifier.fillMaxWidth().tray(PanelCardBg, 11.dp, rim = if (g.rankedUp) Gold else PanelBorderSoft).padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankMedal(rank, Modifier.scale(if (g.rankedUp) 0.85f + 0.3f * pop.coerceAtMost(1.2f) - 0.15f * pop else 1f))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText("Commander · ${Commander.title(rank)}", fontFamily = GameFont, fontSize = 14.sp, modifier = Modifier.weight(1f))
                GameText("+${g.points} XP", color = GoldLight, fontFamily = GameFont, fontSize = 14.sp)
            }
            Spacer(Modifier.height(3.dp))
            GameBar(Commander.progress(xp), Face.Gold, Modifier.fillMaxWidth(), height = 11.dp)
            if (g.rankedUp && pop > 0.1f) {
                Spacer(Modifier.height(3.dp))
                val glory = g.rankAfter / Commander.GLORY_EVERY - g.rankBefore / Commander.GLORY_EVERY
                GameText(
                    "Rank up! You now start with ${((g.rankAfter - 1) * Commander.GOLD_PER_RANK * 100).toInt()}% more gold" + if (glory > 0) " · +$glory Glory" else "",
                    color = Success, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun GainCard(g: MasteryGain, grow: Float, pop: Float) {
    val xp = (g.xpBefore + g.points * grow).toInt()
    val level = Mastery.level(xp)
    Column(
        Modifier.width(66.dp).tray(PanelCardBg, 9.dp, rim = if (g.leveledUp) Gold else PanelBorderSoft).padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(painterResource(cardIconRes(g.card)), contentDescription = g.card.name, modifier = Modifier.size(38.dp))
            LevelBadge(level, Modifier.align(Alignment.TopEnd).scale(if (g.leveledUp) 1f + 0.25f * pop else 1f))
        }
        GameText(
            g.card.name, color = Color.White, fontFamily = GameFont, fontSize = 8.5.sp, lineHeight = 11.sp,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        GameBar(Mastery.progress(xp), if (g.leveledUp) Face.Gold else Face.Green, Modifier.fillMaxWidth(), height = 7.dp)
    }
}
