package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.InputMode
import com.marian1x.agesofsiege.game.SquadInfo
import com.marian1x.agesofsiege.game.UiSound

/** Build-bar card of a squad: its price while it waits at home, its soldiers and health once it is in the field. */
@Composable
internal fun SquadCard(c: GameController, s: SquadInfo, width: Dp) {
    val hud = c.hud
    val selected = hud.squadSel == s.unitId || (hud.mode as? InputMode.Post)?.unitId == s.unitId
    val affordable = s.hired || hud.gold >= s.hireCost
    Column(
        Modifier
            .width(width)
            .raised(if (selected) Face.Gold else if (s.hired) Face.Green else Face.Panel, 12.dp, 3.5.dp)
            .clickable { UiSound.click(); c.tapTroop(s.unitId) }
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(47.dp).tray(if (affordable) Color(0xFF5DBE7A) else Color(0xFF555E86), 9.dp, rim = if (affordable) Color(0xFFC4F5B8) else PanelBorderSoft),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(unitIcon(s.unitId)), contentDescription = s.name, modifier = Modifier.size(45.dp).alpha(if (affordable && (!s.hired || s.alive > 0)) 1f else 0.55f))
            if (s.hired && s.alive == 0) GameText("${s.replacementIn}s", fontFamily = GameFont, fontSize = 18.sp)
        }
        Spacer(Modifier.height(2.dp))
        if (width >= 70.dp) GameText(
            s.name, color = if (affordable || selected) Color.White else TextDim, fontSize = cardNameSize(width), lineHeight = 13.sp, fontFamily = GameFont,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (s.hired) {
            Row(Modifier.height(17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GameText("${s.alive}/${s.size}", fontFamily = GameFont, fontSize = 11.sp)
                GameBar(s.health, if (s.health > 0.5f) Face.Green else if (s.health > 0.25f) Face.Gold else Face.Red, Modifier.width(width * 0.42f), height = 8.dp)
            }
        } else CostRow(Cost(gold = s.hireCost), affordable, fontSize = 12)
    }
}

/** Side panel of the selected squad: move it for free or train it. */
@Composable
internal fun SquadPanel(c: GameController, s: SquadInfo) {
    val hud = c.hud
    val def = Content.unit(s.unitId)
    Panel(Modifier.width(206.dp), accent = Color(0xFF9CF08A), cornerRadius = 13.dp) {
        Column(Modifier.padding(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(s.name, color = GoldLight, fontFamily = GameFont, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(30.dp).raised(Face.Red, 9.dp, 2.5.dp).clickable { c.deselect() },
                    contentAlignment = Alignment.Center,
                ) {
                    VectorIcon(GameIcon.CLOSE, size = 14.dp, modifier = Modifier.padding(bottom = 2.5.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText("LVL ${s.level}/${Content.SQUAD_MAX_LEVEL}", color = TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                GameText("${s.kills} kills", color = TextDim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(4.dp))
            GameBar(s.health, if (s.health > 0.5f) Face.Green else if (s.health > 0.25f) Face.Gold else Face.Red, Modifier.fillMaxWidth(), height = 11.dp)
            GameText(
                if (s.replacementIn > 0) "${s.alive} of ${s.size} standing · next in ${s.replacementIn}s" else "${s.size} soldiers on guard",
                color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp),
            )
            val might = 1f + Content.SQUAD_LEVEL_BONUS * (s.level - 1)
            GameText("${(def.hp * might).toInt()} HP · ${(def.damage * might).toInt()} damage each", color = TextDim, fontSize = 11.sp)
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val moving = hud.mode is InputMode.Post
                Box(
                    Modifier
                        .weight(1f)
                        .raised(if (moving) Face.Gold else Face.Blue, 11.dp, 3.5.dp)
                        .clickable { UiSound.click(); c.marchSquad() }
                        .padding(top = 12.dp, bottom = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { GameText("MOVE", fontFamily = GameFont, fontSize = 14.sp) }
                val cost = s.trainCost
                if (cost != null) {
                    val ok = hud.gold >= cost
                    Column(
                        Modifier
                            .weight(1f)
                            .raised(if (ok) Face.Green else Face.Grey, 11.dp, 3.5.dp)
                            .clickable(enabled = ok) { UiSound.click(); c.trainSquad() }
                            .padding(top = 5.dp, bottom = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GameText("TRAIN", color = if (ok) Color.White else TextDim, fontFamily = GameFont, fontSize = 14.sp)
                        CostRow(Cost(gold = cost), ok, fontSize = 11)
                    }
                }
            }
        }
    }
}
