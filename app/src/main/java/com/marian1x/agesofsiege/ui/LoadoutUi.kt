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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Card
import com.marian1x.agesofsiege.core.CardKind
import com.marian1x.agesofsiege.core.Cards
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.Loadout
import com.marian1x.agesofsiege.core.Mastery
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.UiSound

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

internal fun kindTitle(kind: CardKind) = when (kind) {
    CardKind.WEAPON -> "Weapons"
    CardKind.SKILL -> "Skills"
    CardKind.TROOP -> "Troops"
    CardKind.RELIC -> "Relic"
}

/** The army that goes to battle, in one line of icons; tap to change it (briefing). */
@Composable
internal fun ArmyRow(c: GameController, level: LevelDef, modifier: Modifier = Modifier) {
    c.hud.profileVersion
    val army = c.profile.equippedCards.sortedBy { it.kind }
    val gaps = c.profile.loadout().gaps(level)
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .tray(PanelCardBg, 11.dp, rim = PanelBorder)
                .clickable { UiSound.click(); c.openLoadout() }
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (card in army) MiniCard(card)
                for (kind in CardKind.entries) {
                    val free = minOf(Loadout.limit(kind), c.profile.ownedCards.count { it.kind == kind }) - army.count { it.kind == kind }
                    repeat(free.coerceAtLeast(0)) { EmptySlot() }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.raised(Face.Gold, 10.dp, 3.dp).padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 10.dp)) {
                GameText("CHANGE", fontFamily = GameFont, fontSize = 13.sp)
            }
        }
        for (g in gaps) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SKULL, color = Danger, size = 14.dp)
                Spacer(Modifier.width(5.dp))
                GameText(g, color = Color(0xFFFFB0A0), fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
internal fun MiniCard(card: Card) {
    Box(Modifier.size(38.dp).raised(cardFace(card), 9.dp, 2.5.dp).padding(bottom = 2.5.dp), contentAlignment = Alignment.Center) {
        Image(painterResource(cardIconRes(card)), contentDescription = card.name, modifier = Modifier.size(33.dp))
    }
}

@Composable
private fun EmptySlot() {
    Box(Modifier.size(38.dp).tray(Color(0x55101430), 9.dp, rim = PanelBorderSoft), contentAlignment = Alignment.Center) {
        GameText("+", color = TextDim, fontFamily = GameFont, fontSize = 18.sp)
    }
}

/** Every card of the game: tap to take it along or leave it home. Cards still to be won show where to win them. */
@Composable
fun LoadoutDialog(c: GameController) {
    val profile = c.profile
    c.hud.profileVersion
    val army = profile.equippedCards
    var shown by remember { mutableStateOf(army.first()) }
    var refusal by remember { mutableStateOf<String?>(null) }
    GameDialog("Your army", width = 780, onClose = { c.closeLoadout() }, footer = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CardInfo(c, shown, refusal, Modifier.weight(1f))
            MenuButton("AUTO", icon = GameIcon.GEAR) {
                refusal = null
                c.autoGear()
            }
            MenuButton("DONE", primary = true, icon = GameIcon.CHECK) { c.closeLoadout() }
        }
    }) {
        for (kind in CardKind.entries) {
            val limit = Loadout.limit(kind)
            val taken = army.count { it.kind == kind }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText(kindTitle(kind).uppercase(), color = Gold, fontFamily = GameFont, fontSize = 15.sp)
                Spacer(Modifier.width(9.dp))
                for (i in 0 until limit) {
                    Box(Modifier.padding(end = 3.dp).size(10.dp).tray(if (i < taken) Success else Color(0x55101430), 3.dp, rim = if (i < taken) Color(0xFFC4F5B8) else PanelBorderSoft))
                }
                Spacer(Modifier.width(5.dp))
                GameText("$taken of $limit", color = if (taken == limit) Success else TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                for (card in Cards.all.filter { it.kind == kind }) {
                    PickCard(card, profile.masteryLevel(card.id), owned = profile.owns(card), taken = army.any { it.id == card.id }, focused = shown.id == card.id) {
                        shown = card
                        refusal = if (profile.owns(card)) c.toggleGear(card) else null
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PickCard(card: Card, level: Int, owned: Boolean, taken: Boolean, focused: Boolean, width: Dp = 84.dp, onClick: () -> Unit) {
    Box {
        Column(
            Modifier
                .width(width)
                .raised(if (taken) cardFace(card) else Face.Panel, 12.dp, 3.5.dp, rim = if (focused) Color.White else null)
                .clickable { UiSound.click(); onClick() }
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(50.dp).tray(if (taken) skyOf(card) else Color(0xFF3B4378), 9.dp, rim = if (taken) Color(0x99FFFFFF) else PanelBorderSoft),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(cardIconRes(card)), contentDescription = card.name, colorFilter = if (owned) null else grey,
                    modifier = Modifier.size(47.dp).alpha(if (!owned) 0.35f else if (taken) 1f else 0.8f),
                )
                if (!owned) VectorIcon(GameIcon.LOCK, color = Color(0xFFDDE1F0), size = 20.dp)
            }
            Spacer(Modifier.height(2.dp))
            GameText(
                if (owned) card.name else "Win ${Cards.levelFor(card)}",
                color = if (taken) Color.White else TextDim, fontFamily = GameFont, fontSize = 10.5.sp, lineHeight = 13.sp,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (owned && level > 1) LevelBadge(level, Modifier.align(Alignment.TopStart).offset(x = (-3).dp, y = (-4).dp))
        if (taken) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(21.dp).raised(Face.Green, 11.dp, 1.5.dp),
                contentAlignment = Alignment.Center,
            ) { VectorIcon(GameIcon.CHECK, size = 13.dp, modifier = Modifier.padding(bottom = 1.5.dp)) }
        }
    }
}

@Composable
private fun CardInfo(c: GameController, card: Card, refusal: String?, modifier: Modifier) {
    val owned = c.profile.owns(card)
    val xp = c.profile.masteryXp(card.id)
    val level = c.profile.masteryLevel(card.id)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText(card.name, color = GoldLight, fontFamily = GameFont, fontSize = 15.sp, lineHeight = 17.sp)
            Spacer(Modifier.width(8.dp))
            GameText(cardStats(card), color = cardGlow(card), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GameText(
            refusal ?: if (owned) card.description else "Win battle ${Cards.levelFor(card)} for the first time to earn this ${card.kind.label.lowercase()}.",
            color = if (refusal != null) Color(0xFFFFB0A0) else Color.White, fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (owned && card.kind != CardKind.RELIC) {
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText("LEVEL $level", color = Color.White, fontFamily = GameFont, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                GameBar(Mastery.progress(xp), if (level >= Mastery.MAX_LEVEL) Face.Gold else Face.Green, Modifier.width(70.dp), height = 9.dp)
                Spacer(Modifier.width(7.dp))
                val next = Mastery.nextPerk(card.id, level)
                GameText(
                    listOfNotNull(
                        if (level > 1) Mastery.bonusText(card, level) else null,
                        next?.let { (at, p) -> "Level $at: ${p.benefit}" } ?: "Fully mastered",
                    ).joinToString(" · "),
                    color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
