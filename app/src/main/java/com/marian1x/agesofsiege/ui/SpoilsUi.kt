package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Boon
import com.marian1x.agesofsiege.core.BoonKind
import com.marian1x.agesofsiege.core.Spoils
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.UiSound
import kotlinx.coroutines.delay

internal fun boonAccent(kind: BoonKind): Color = when (kind) {
    BoonKind.OFFENSE -> Color(0xFFFF8A5A)
    BoonKind.ECONOMY -> Gold
    BoonKind.DEFENSE -> Color(0xFF7ED8FF)
    BoonKind.COMMAND -> GloryColor
}

internal fun boonIcon(boon: Boon): GameIcon = when (boon) {
    Boon.FLETCHERS -> GameIcon.SWORDS
    Boon.BLACK_POWDER -> GameIcon.FLAME
    Boon.FROST_RUNES -> GameIcon.SNOWFLAKE
    Boon.WAR_DRUMS -> GameIcon.BOLT
    Boon.EAGLE_EYE -> GameIcon.COMPASS
    Boon.PLUNDER -> GameIcon.SKULL
    Boon.WAR_TAXES -> GameIcon.SCROLL
    Boon.TREASURY -> GameIcon.CROWN
    Boon.WAR_CHEST -> GameIcon.TROPHY
    Boon.MASONS -> GameIcon.GEAR
    Boon.BASTION -> GameIcon.SHIELD
    Boon.MENDING -> GameIcon.CASTLE
    Boon.QUICK_COMMAND -> GameIcon.WINGS
    Boon.DRILL -> GameIcon.SWORDS
}

private fun kindLabel(kind: BoonKind) = when (kind) {
    BoonKind.OFFENSE -> "OFFENSE"
    BoonKind.ECONOMY -> "ECONOMY"
    BoonKind.DEFENSE -> "DEFENSE"
    BoonKind.COMMAND -> "COMMAND"
}

/** Pick one of three boons: every few waves in Endless, once halfway through a campaign battle. The next wave waits. */
@Composable
fun SpoilsDialog(c: GameController) {
    val hud = c.hud
    val offer = hud.spoilsOffer
    if (offer.isEmpty()) return
    var picked by remember(offer) { mutableStateOf(false) }
    val scales = remember(offer) { List(offer.size) { Animatable(0f) } }
    LaunchedEffect(offer) {
        for ((i, a) in scales.withIndex()) {
            delay(if (i == 0) 120L else 90L)
            UiSound.click()
            a.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }
    }
    GameDialog("Spoils of War", width = 640) {
        GameText(
            (if (hud.wave == 1) "The Twin Crown gives you a head start. " else if (hud.totalWaves > 0) "Halfway there! The raiders left their loot behind. " else "Wave ${hud.wave - 1} repelled! ") +
                "Choose one boon for the rest of this battle. The next wave waits for you.",
            color = TextDim,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, boon) in offer.withIndex()) {
                val stacks = hud.spoils[boon] ?: 0
                SpoilsCard(
                    boon = boon,
                    stacks = stacks,
                    detail = when (boon) {
                        Boon.WAR_CHEST -> "+${Spoils.warChestGold(hud.wave)} gold now"
                        Boon.MENDING -> "Keep ${hud.keepHp}/${hud.keepMax} HP"
                        Boon.BASTION -> "Keep ${hud.keepMax} → ${hud.keepMax + 5} HP"
                        else -> null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .scale(0.85f + 0.15f * scales[i].value)
                        .alpha(scales[i].value.coerceIn(0f, 1f)),
                ) {
                    if (!picked) {
                        picked = true
                        c.chooseSpoils(boon)
                    }
                }
            }
        }
        if (hud.spoils.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            SpoilsStrip(hud.spoils, label = "Taken")
        }
    }
}

@Composable
private fun SpoilsCard(boon: Boon, stacks: Int, detail: String?, modifier: Modifier, onPick: () -> Unit) {
    val accent = boonAccent(boon.kind)
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), PanelCardBg, PanelCardBg)))
            .border(1.25.dp, accent.copy(alpha = 0.7f), shape)
            .clickable { UiSound.click(); onPick() }
            .padding(horizontal = 9.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color(0x66120F18))))
                .border(1.dp, accent.copy(alpha = 0.8f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            VectorIcon(boonIcon(boon), color = accent, size = 22.dp)
        }
        Spacer(Modifier.height(5.dp))
        GameText(kindLabel(boon.kind), color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        GameText(
            boon.title,
            color = GoldLight,
            fontFamily = GameFont,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(4.dp))
        GameText(boon.description, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
        if (detail != null) {
            Spacer(Modifier.height(3.dp))
            GameText(detail, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f).height(6.dp))
        if (boon.repeatable) {
            GameText(if (stacks > 0) "Taken ×$stacks" else "Can be taken again", color = TextDim, fontSize = 10.sp)
        } else {
            // One pip per rank: filled = owned, bright = the rank you get now.
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (k in 0 until boon.maxStacks) {
                    val color = when {
                        k < stacks -> accent
                        k == stacks -> GoldLight
                        else -> Color(0x44FFFFFF)
                    }
                    Box(Modifier.size(if (k == stacks) 9.dp else 7.dp).clip(CircleShape).background(color))
                }
                Spacer(Modifier.width(2.dp))
                GameText("Rank ${stacks + 1}/${boon.maxStacks}", color = TextDim, fontSize = 10.sp)
            }
        }
    }
}

/** Compact row of the boons taken in this battle (HUD, dialog and results). */
@Composable
internal fun SpoilsStrip(spoils: Map<Boon, Int>, modifier: Modifier = Modifier, label: String? = null) {
    if (spoils.isEmpty()) return
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (label != null) {
            GameText(label.uppercase(), color = TextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
        }
        for ((boon, n) in spoils) {
            val accent = boonAccent(boon.kind)
            Row(
                Modifier
                    .tray(PanelCardBg, 6.dp, rim = accent.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(boonIcon(boon), color = accent, size = 10.dp)
                if (n > 1) {
                    Spacer(Modifier.width(2.dp))
                    GameText("$n", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Results screen: what the run was built on. */
@Composable
internal fun SpoilsSummary(spoils: List<Pair<Boon, Int>>) {
    if (spoils.isEmpty()) return
    SectionLabel("Spoils of War")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((boon, n) in spoils) {
            val accent = boonAccent(boon.kind)
            Row(
                Modifier
                    .tray(PanelCardBg, 8.dp, rim = accent.copy(alpha = 0.6f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(boonIcon(boon), color = accent, size = 13.dp)
                Spacer(Modifier.width(4.dp))
                GameText(if (n > 1) "${boon.title} ×$n" else boon.title, color = Color.White, fontSize = 12.sp)
            }
        }
    }
}
