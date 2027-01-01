package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay

@Composable
fun EvolutionDialog(c: GameController) {
    val hud = c.hud
    hud.evolutionVersion
    val camp = c.campaign
    val evo = camp.evolution
    val currentEra = evo.era
    val nextEra = currentEra.next()
    val eraAccent = Color(0xFF000000L or currentEra.accentRgb.toLong())

    GameDialog(
        title = "The Keep · Galaxy ${GameController.roman(evo.galaxy)}",
        width = 560,
        onClose = { hud.overlay = Overlay.NONE },
    ) {
        // Mode & offline pause assurance strip.
        Row(
            Modifier
                .fillMaxWidth()
                .tray(PanelCardBg, 10.dp, rim = eraAccent.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                GameText(currentEra.label.uppercase(), color = eraAccent, fontFamily = GameFont, fontSize = 18.sp)
                GameText(currentEra.tagline, color = TextDim, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (camp.mp == null) GameText("OFFLINE · PAUSES WHEN CLOSED", color = Success, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                GameText(
                    "Outposts: ${evo.outposts} · Prestige +${(evo.galaxy - 1) * 10}%",
                    color = GoldLight,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (c.canOpenKeep) {
            val keepCost = camp.keepUpgradeCost()
            SectionLabel("Keep Level ${evo.keepLevel}/${EvolutionContent.MAX_KEEP_LEVEL}")
            GameText("HP ${hud.keepHp}/${hud.keepMax} · Keep production ${100 + (evo.keepLevel - 1) * 20}%", color = GoldLight, fontSize = 13.sp)
            if (keepCost != null) {
                val affordable = camp.base.res.canAfford(keepCost)
                GameText("Next level adds 5 HP and 20% of base Keep production.", color = TextDim, fontSize = 12.sp)
                Row(
                    Modifier.fillMaxWidth().padding(top = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MenuButton("UPGRADE KEEP", enabled = affordable, icon = GameIcon.CASTLE, onClick = c::upgradeKeep)
                    CostRow(keepCost, affordable)
                }
            }
            Spacer(Modifier.height(5.dp))
            MenuButton("ROYAL ARMORY", icon = GameIcon.CROWN, onClick = c::openArmory)
        }
        SectionLabel("Civilization")

        // 5-Era Timeline strip.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (era in Era.entries) {
                val reached = era.ordinal <= currentEra.ordinal
                val active = era == currentEra
                val col = Color(0xFF000000L or era.accentRgb.toLong())
                Column(
                    Modifier
                        .weight(1f)
                        .tray(if (active) col.copy(alpha = 0.24f) else if (reached) PanelCardBg else Color(0x55121018), 8.dp, rim = if (active) col else if (reached) col.copy(alpha = 0.45f) else PanelBorderSoft)
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GameText(
                        era.shortLabel,
                        color = if (active) col else if (reached) Color.White else TextDim,
                        fontFamily = GameFont,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                    GameText(
                        "${(era.towerDmgMult * 100).toInt()}%",
                        color = if (reached) GoldLight else TextDim,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Current Era empire multipliers.
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EraStatPill("TOWER DMG", "${(evo.totalTowerDmgMult * camp.armory.towerDamage * 100).toInt()}%", eraAccent, Modifier.weight(1f))
            EraStatPill("RANGE", "${(currentEra.towerRangeMult * 100).toInt()}%", eraAccent, Modifier.weight(1f))
            EraStatPill("ARMY", "${(currentEra.troopPowerMult * evo.colonyTroopPowerMult * camp.armory.troopPower * 100).toInt()}%", eraAccent, Modifier.weight(1f))
            EraStatPill("INCOME", "${(evo.totalIncomeMult * 100).toInt()}%", GoldLight, Modifier.weight(1f))
        }

        if (nextEra != null) {
            val (canAdv, reason) = camp.canAdvanceEra()
            val nextAccent = Color(0xFF000000L or nextEra.accentRgb.toLong())
            val built = camp.builtStructureCount()
            SectionLabel("Next Era")
            Column(
                Modifier
                    .fillMaxWidth()
                    .tray(PanelCardBg, 12.dp, rim = if (canAdv) nextAccent else PanelBorderSoft)
                    .padding(11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        GameText(nextEra.label, color = nextAccent, fontFamily = GameFont, fontSize = 17.sp)
                        GameText(nextEra.tagline, color = TextDim, fontSize = 11.sp)
                        if (camp.worksPerGoal > 1) GameText(
                            "Great work ${evo.works + 1}/${camp.worksPerGoal}: ${camp.workName(nextEra)}",
                            color = GoldLight, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        GameText(
                            "Wave ${camp.base.wave}/${camp.eraWave(nextEra)} · Structures $built/${nextEra.minStructures}",
                            color = if (camp.base.wave >= camp.eraWave(nextEra) && built >= nextEra.minStructures) Success else Color(0xFFFFC59A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        camp.eraCost()?.let { CostRow(it, camp.base.res.canAfford(it), fontSize = 11) }
                    }
                    Spacer(Modifier.width(10.dp))
                    MenuButton(
                        text = if (evo.works + 1 < camp.worksPerGoal) "BUILD" else "EVOLVE",
                        primary = canAdv,
                        enabled = canAdv,
                        icon = GameIcon.CROWN,
                    ) { c.advanceEra() }
                }
                if (!canAdv && reason != null) {
                    Spacer(Modifier.height(4.dp))
                    GameText(reason, color = Color(0xFFFFB070), fontSize = 10.sp)
                }
            }
        }

        // Satellite Cities / Multi-City Empire overview.
        val cityCap = EvolutionContent.maxColoniesFor(currentEra)
        SectionLabel("Satellite Cities (${evo.colonies.size}/$cityCap)")
        if (evo.colonies.isEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .tray(PanelCardBg, 10.dp, rim = PanelBorderSoft)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameText(
                    "Open the Realm map and tap any explored land or cleared ruins to found a Resource, Military, or Research city!",
                    color = TextDim,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                MenuButton("OPEN REALM", icon = GameIcon.COMPASS) { c.openRealm() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (col in evo.colonies) {
                    val colAccent = Color(0xFF000000L or col.focus.accentRgb.toLong())
                    val upCost = camp.colonyUpgradeCost(col.level)
                    val (canUp, _) = camp.canUpgradeColony(col.id)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .tray(PanelCardBg, 10.dp, rim = colAccent.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            GameText("${col.name} · Lv.${col.level}/${EvolutionContent.MAX_COLONY_LEVEL}", color = Color.White, fontFamily = GameFont, fontSize = 13.sp)
                            GameText("${col.focus.label} · ${col.focus.summary}", color = colAccent, fontSize = 10.sp)
                            if (upCost != null) CostRow(upCost, camp.base.res.canAfford(upCost), fontSize = 9)
                        }
                        Spacer(Modifier.width(6.dp))
                        if (upCost != null) {
                            MenuButton("LV.${col.level + 1}", primary = canUp, enabled = canUp) { c.upgradeColony(col.id) }
                            Spacer(Modifier.width(4.dp))
                        }
                        MenuButton("REALM") {
                            hud.realmSel = col.x to col.y
                            c.openRealm()
                            c.focusRealmCell(col.x, col.y)
                        }
                    }
                }
            }
        }

        // The Orbital Ark Megastructure (Season / Galaxy Endgame).
        SectionLabel("The Orbital Ark · Intergalactic Endgame")
        val arkStages = EvolutionContent.ARK_STAGES
        val nextStage = EvolutionContent.nextArkStage(evo.arkStage)
        val arkFrac = (evo.arkStage.toFloat() / arkStages.size).coerceIn(0f, 1f)
        val arkColor = Color(0xFFD946EF)

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF231836), Color(0xFF161124))
                    )
                )
                .border(1.2.dp, if (evo.arkLaunched) GoldLight else arkColor.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.CROWN, color = if (evo.arkLaunched) GoldLight else arkColor, size = 18.dp)
                Spacer(Modifier.width(7.dp))
                GameText(
                    if (evo.arkLaunched) "ORBITAL ARK LAUNCHED!" else "ORBITAL ARK · STAGE ${evo.arkStage}/${arkStages.size}",
                    color = if (evo.arkLaunched) GoldLight else Color(0xFFF0ABFC),
                    fontFamily = GameFont,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                GameText("${(arkFrac * 100).toInt()}%", color = GoldLight, fontFamily = GameFont, fontSize = 14.sp)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .tray(Color(0x8808070B), 4.dp, rim = PanelBorderSoft),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(arkFrac)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF38BDF8), arkColor, GoldLight))),
                )
            }
            // The lord who is closest to the stars.
            val rival = camp.lords.filter { camp.mp == null && it.contact && !it.vassal && it.frontier.ark > 0 }.maxByOrNull { it.frontier.ark }
            if (rival != null) {
                Spacer(Modifier.height(5.dp))
                GameText(
                    if (rival.arkLaunched) "${rival.name} left the galaxy before you." else "${rival.name}: stage ${rival.frontier.ark}/${arkStages.size}. Storm the capital to throw them back.",
                    color = Color(0xFFFFA18F), fontSize = 11.sp, lineHeight = 14.sp,
                )
            }
            Spacer(Modifier.height(8.dp))

            if (evo.arkLaunched) {
                GameText(
                    "Your Orbital Ark has pierced the cosmos and reached the frontier of Galaxy ${GameController.roman(evo.galaxy + 1)}! Embark on a new seasonal galaxy with a permanent +10% Prestige Income bonus, or keep ruling here.",
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                MenuButton(
                    text = "EMBARK TO GALAXY ${GameController.roman(evo.galaxy + 1)} (+10% INCOME)",
                    modifier = Modifier.fillMaxWidth(),
                    primary = true,
                    icon = GameIcon.PLAY,
                ) { c.embarkNextGalaxy() }
                Spacer(Modifier.height(6.dp))
                MenuButton("WATCH THE LAUNCH AGAIN", Modifier.fillMaxWidth(), icon = GameIcon.STAR) { c.replayLaunch() }
            } else if (nextStage != null) {
                val (canBuild, arkReason) = camp.canBuildArkStage()
                GameText(
                    "Stage ${nextStage.stage}: ${nextStage.name}" + if (camp.worksPerGoal > 1) " · part ${evo.works + 1}/${camp.worksPerGoal}" else "",
                    color = Color.White,
                    fontFamily = GameFont,
                    fontSize = 14.sp,
                )
                GameText(nextStage.description, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        camp.arkCost()?.let { CostRow(it, camp.base.res.canAfford(it), fontSize = 11) }
                        if (!canBuild && arkReason != null) {
                            Spacer(Modifier.height(3.dp))
                            GameText(arkReason, color = Color(0xFFFFB070), fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    MenuButton(
                        text = if (evo.works + 1 < camp.worksPerGoal) "BUILD PART ${evo.works + 1}" else if (nextStage.stage == arkStages.size) "LAUNCH ARK" else "BUILD STAGE ${nextStage.stage}",
                        primary = canBuild,
                        enabled = canBuild,
                    ) { c.buildArkStage() }
                }
            }
        }
    }
}

@Composable
private fun EraStatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .tray(PanelCardBg, 8.dp, rim = PanelBorderSoft)
            .padding(vertical = 5.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GameText(label, color = TextDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        GameText(value, color = color, fontFamily = GameFont, fontSize = 13.sp)
    }
}
