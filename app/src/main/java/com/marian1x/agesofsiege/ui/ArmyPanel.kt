package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay

internal fun unitIcon(id: String) = when (id) {
    "bowman" -> R.drawable.ic_unit_bowman
    "knight" -> R.drawable.ic_unit_knight
    "pikeman" -> R.drawable.ic_unit_pikeman
    else -> R.drawable.ic_unit_swordsman
}

@Composable
fun ArmyPanel(c: GameController) {
    val hud = c.hud
    val slots = (hud.armyCap - hud.armyTotal).coerceAtLeast(0)
    GameDialog("Army", width = 560, onClose = { hud.overlay = Overlay.NONE }, footer = {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                GameText("${hud.armyTotal} / ${hud.armyCap} troops total", color = GoldLight, fontFamily = GameFont, fontSize = 16.sp, lineHeight = 19.sp)
                GameText(
                    "${hud.readyTroops} at base · ${hud.away} deployed · $slots open slots",
                    color = TextDim, fontSize = 12.sp, lineHeight = 15.sp,
                )
            }
            MenuButton(if (c.city == null) "REALM" else "MAP", icon = GameIcon.COMPASS, onClick = c::openRealm)
        }
    }) {
        if (!hud.hasBarracks) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x33FFC94D)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameText("Build a Barracks to recruit troops.", color = Gold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                MenuButton("BUILD", primary = true) {
                    hud.overlay = Overlay.NONE
                    c.selectBuild("barracks")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        for (u in Content.units) {
            val atBase = hud.garrison[u.id] ?: 0
            val deployed = hud.awayRoster[u.id] ?: 0
            val affordable = hud.gold >= u.cost.gold && hud.wood >= u.cost.wood && hud.stone >= u.cost.stone
            val unitTitle = com.marian1x.agesofsiege.core.EvolutionContent.unitName(hud.era, u.id)
            val effDmg = (u.damage * hud.era.troopPowerMult).toInt()
            val effPower = (u.power * hud.era.troopPowerMult).toInt()
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(PanelCardBg).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(unitIcon(u.id)), unitTitle, Modifier.size(64.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    GameText(unitTitle, fontFamily = GameFont, fontSize = 18.sp, lineHeight = 22.sp, color = Color.White)
                    GameText(
                        "${atBase + deployed} total · $atBase at base · $deployed deployed",
                        color = Gold, fontSize = 13.sp, lineHeight = 17.sp,
                    )
                    GameText(u.description, color = TextDim, fontSize = 12.sp, lineHeight = 15.sp)
                    GameText(
                        "HP ${u.hp.toInt()} · DMG $effDmg · ${if (u.range > 1.5f) "ranged" else "melee"} · power $effPower",
                        color = Color.White, fontSize = 12.sp, lineHeight = 15.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MenuButton(
                        "RECRUIT", enabled = hud.hasBarracks && affordable && slots > 0,
                        primary = true,
                    ) { c.recruit(u.id) }
                    Spacer(Modifier.height(4.dp))
                    CostRow(u.cost, affordable, fontSize = 12)
                }
            }
        }

    }
}
