package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.BurnRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.SiegeEntry
import com.marian1x.agesofsiege.core.SiegeRules
import com.marian1x.agesofsiege.core.SiegeTarget
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.InputMode
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.SiegeInfo
import com.marian1x.agesofsiege.game.UiSound

private val SkyBlue = Color(0xFF7ED8FF)
private val Warm = Color(0xFFFFB070)
private val Rose = Color(0xFFFF9A8A)

/** Gates are called A, B and C, on the map and on the buttons. */
internal fun gateName(gate: Int): String = "${'A' + gate}"

/** A ruler played by the server is never passed off as a person. */
@Composable
internal fun AiTag() {
    Box(Modifier.tray(SteelBottom, 5.dp, rim = PanelBorderSoft).padding(horizontal = 5.dp, vertical = 1.dp)) {
        GameText("AI", color = SkyBlue, fontSize = 10.sp)
    }
}

// ------------------------------------------------------------------ during a siege

/** Top centre: whose Keep it is, how much of it is left to break, and the time. */
@Composable
internal fun SiegeBanner(c: GameController, siege: SiegeInfo) {
    val play = c.city ?: return
    val beast = Bosses.isBoss(play.watch?.ref ?: play.city?.siege?.ref.orEmpty())
    Panel(accent = if (siege.damage >= SiegeRules.WIN_PERCENT) Success else Gold.copy(alpha = 0.7f), cornerRadius = 11.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.CASTLE, color = GoldLight, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                if (play.watch != null) {
                    Box(Modifier.raised(Face.Red, 6.dp, 1.5.dp).padding(start = 6.dp, end = 6.dp, top = 1.dp, bottom = 3.dp)) { GameText("LIVE", fontFamily = GameFont, fontSize = 11.sp) }
                    Spacer(Modifier.width(7.dp))
                }
                GameText(play.siegeName, fontFamily = GameFont, fontSize = 17.sp, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.width(130.dp)) {
                    GameBar(siege.damage / 100f, if (siege.damage >= SiegeRules.WIN_PERCENT) Face.Green else Face.Red, Modifier.fillMaxWidth(), height = 14.dp)
                    // Half of the Keep is a victory.
                    if (!beast) Box(Modifier.offset(x = 64.dp).width(2.dp).height(14.dp).background(GoldLight))
                }
                Spacer(Modifier.width(7.dp))
                GameText(if (beast) "${siege.damage}" else "${siege.damage}%", fontFamily = GameFont, fontSize = 16.sp, color = if (siege.damage >= SiegeRules.WIN_PERCENT) Success else Color.White)
                Spacer(Modifier.width(10.dp))
                GameText("${siege.seconds / 60}:${"%02d".format(siege.seconds % 60)}", fontFamily = GameFont, fontSize = 15.sp, color = if (siege.seconds < 30) Rose else TextDim)
            }
            val watch = play.watch
            GameText(
                if (watch != null) (if (siege.started) "${watch.attacker} attacks with ${siege.fighting} soldiers in the field" else "${watch.attacker} looks for the best way in. The fight hasn't begun yet.") +
                    (if (watch.watchers > 1) " · ${watch.watchers} are watching" else "")
                else if (beast) (if (!siege.started) "This is your one blow. Every soldier who reaches the beast hurts it." else "${siege.fighting} soldiers in the field · ${siege.damage} of 100 points")
                else if (!siege.started) "Look around, choose a gate and send your soldiers. Break half of the Keep to win."
                else "${siege.fighting} soldiers in the field",
                color = TextDim, fontSize = 11.sp,
            )
        }
    }
}

/** Bottom left: the gate, how many at once, the soldiers who still wait outside, and the smoke. */
@Composable
internal fun SiegeBar(c: GameController, siege: SiegeInfo) {
    val play = c.city ?: return
    var amount by remember { mutableIntStateOf(0) }
    val count = listOf(1, 5, 100)[amount]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GameText("GATE", fontFamily = GameFont, color = GoldLight, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            ChipRow(c.game.gates.indices.map(::gateName), play.gate) { play.gate = it }
            Spacer(Modifier.width(16.dp))
            GameText("SEND", fontFamily = GameFont, color = GoldLight, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            ChipRow(listOf("1", "5", "ALL"), amount) { amount = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            for ((unit, left) in siege.left) {
                Column(
                    Modifier.width(74.dp).alpha(if (left > 0) 1f else 0.45f).raised(if (left > 0) Face.Panel else Face.Grey, 11.dp, 3.dp)
                        .clickable(enabled = left > 0 && !play.waiting) { UiSound.click(); c.marchToSiege(unit, count) }
                        .padding(start = 6.dp, end = 6.dp, top = 5.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(unitPainter(if (unit == SiegeRules.LEVY) "pikeman" else unit, c.game.era), null, Modifier.size(40.dp))
                    GameText("×$left", fontFamily = GameFont, fontSize = 16.sp, color = GoldLight)
                    GameText(soldierName(unit), fontSize = 10.sp, color = Color.White, maxLines = 1)
                }
            }
            val ready = siege.started && siege.smokeSeconds == 0
            Column(
                Modifier.width(74.dp).raised(if (c.hud.mode == InputMode.Smoke) Face.Gold else if (ready) Face.Blue else Face.Grey, 11.dp, 3.dp)
                    .clickable(enabled = ready && !play.waiting) { UiSound.click(); c.aimSmoke() }
                    .padding(start = 6.dp, end = 6.dp, top = 9.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                VectorIcon(GameIcon.WINGS, color = Color.White, size = 30.dp)
                Spacer(Modifier.height(5.dp))
                GameText(if (siege.smokeSeconds > 0) "${siege.smokeSeconds}s" else "SMOKE", fontFamily = GameFont, fontSize = 14.sp)
                GameText("blinds towers", fontSize = 9.sp, color = Color.White, maxLines = 1)
            }
            if (siege.knights && !siege.called) Column(
                Modifier.width(74.dp).raised(Face.Gold, 11.dp, 3.dp).clickable(enabled = !play.waiting) { UiSound.click(); c.callKnights() }.padding(start = 6.dp, end = 6.dp, top = 9.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                VectorIcon(GameIcon.SHIELD, color = Color.White, size = 30.dp)
                Spacer(Modifier.height(5.dp))
                GameText("KNIGHTS", fontFamily = GameFont, fontSize = 14.sp)
                GameText("${BurnRules.CHARM_COST} charges", fontSize = 9.sp, color = Color.White, maxLines = 1)
            }
        }
    }
}

/** The end of a siege that was watched. */
@Composable
internal fun WatchResultDialog(c: GameController, play: CityPlay) {
    val w = play.watch ?: return
    val b = w.battle
    val fought = b.started
    if (Bosses.isBoss(w.ref)) return GameDialog(if (fought) "The blow of ${w.attacker}" else "No fight today", width = 380, onClose = c::leaveWatch) {
        ReportLine(GameIcon.SWORDS, if (fought) "${w.attacker} took ${b.damage} points of life from the ${w.name}" else "${w.attacker} left without a fight.", GoldLight)
        Spacer(Modifier.height(12.dp))
        MenuButton("CONTINUE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = c::leaveWatch)
    }
    GameDialog(if (!fought) "No fight today" else if (b.won) "${w.attacker} wins!" else "${w.name} held out!", width = 380, onClose = c::leaveWatch) {
        if (!fought) GameText("${w.attacker} left without a fight.", color = Color.White, fontSize = 14.sp) else {
            ReportLine(GameIcon.CASTLE, "${b.damage}% of the Keep was broken", if (b.won) Warm else Success)
            val fallen = b.game.fallenInvaders.size
            ReportLine(GameIcon.SWORDS, "$fallen of ${b.marched} soldiers of ${w.attacker} fell", GoldLight)
        }
        Spacer(Modifier.height(12.dp))
        MenuButton("CONTINUE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = c::leaveWatch)
    }
}

private fun soldierName(unit: String) = if (unit == SiegeRules.LEVY) "Levy" else Content.unit(unit).name

// ------------------------------------------------------------------ before and after

/** Whom to attack, and what happened so far. */
@Composable
internal fun CitySiegesDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    var tab by remember { mutableIntStateOf(if (play.chronicle) 1 else 0) }
    GameDialog("Attack another ruler", width = 600, onClose = { c.hud.overlay = Overlay.NONE }) {
        ChipRow(listOf("Rulers", "Chronicle"), tab) { tab = it }
        Spacer(Modifier.height(8.dp))
        if (play.shieldLeft > 0) {
            Row(Modifier.fillMaxWidth().tray(PanelCardBg, 9.dp, rim = SkyBlue).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SHIELD, color = SkyBlue, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                GameText("Nobody can attack you for ${duration(play.shieldLeft)}. Your shield ends as soon as your first soldier storms another city.", color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
        if (tab == 0) Rulers(play, city) { c.sendArmy(it) } else Chronicle(play, city) { c.sendArmy(it, revenge = true) }
    }
}

@Composable
private fun Rulers(play: CityPlay, city: CityState, onAttack: (String) -> Unit) {
    val list = play.targets
    GameText(
        if (city.march != null) "Your army is on the road. It has to come home before it can march again."
        else "Your army: ${city.troops.size} soldiers and ${SiegeRules.levies(city.keepLevel)} levies. Levies are free every time; soldiers who fall are lost. While the army is away, its soldiers don't defend your city.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    Spacer(Modifier.height(4.dp))
    when {
        list == null -> GameText(if (play.online) "Your scouts are looking around…" else "Reconnecting…", color = GoldLight, fontSize = 14.sp)
        list.targets.isEmpty() -> GameText(
            if (list.shielded > 0) "Nobody can be attacked right now. ${list.shielded} rulers of your strength or stronger are behind a shield." else "There is nobody of your strength to attack right now.",
            color = GoldLight, fontSize = 14.sp, lineHeight = 18.sp,
        )
        else -> for (t in list.targets) TargetRow(play, t, list.strength) { onAttack(t.ref) }
    }
    Spacer(Modifier.height(8.dp))
    MenuButton("LOOK AGAIN", Modifier.fillMaxWidth(), enabled = list != null) { play.refreshTargets() }
}

@Composable
private fun TargetRow(play: CityPlay, t: SiegeTarget, mine: Int, onAttack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).tray(PanelCardBg, 11.dp, rim = PanelBorderSoft).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(t.name, fontFamily = GameFont, fontSize = 16.sp, maxLines = 1)
                if (t.ai) {
                    Spacer(Modifier.width(6.dp))
                    AiTag()
                }
            }
            val (word, color) = comparison(t.strength, mine)
            GameText("$word · Keep ${t.keep} · ${t.towers} towers · ${t.soldiers} soldiers", color = color, fontSize = 12.sp)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText("Loot up to", color = TextDim, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                CostRow(t.loot, true, fontSize = 12)
            }
        }
        Spacer(Modifier.width(10.dp))
        MenuButton("MARCH", primary = true, enabled = play.online && !play.waiting && !play.locked && play.city?.march == null, onClick = onAttack)
    }
}

/** How strong somebody is, seen by a ruler with the strength [mine]. */
internal fun comparison(strength: Int, mine: Int): Pair<String, Color> = when {
    strength * 100L < mine * 85L -> "Weaker than you" to Success
    strength * 100L > mine * 130L -> "Much stronger" to Rose
    strength * 100L > mine * 110L -> "Stronger than you" to Warm
    else -> "About your strength" to GoldLight
}

@Composable
private fun Chronicle(play: CityPlay, city: CityState, onRevenge: (String) -> Unit) {
    if (city.log.isEmpty()) GameText("No siege yet.", color = TextDim, fontSize = 14.sp)
    // One chance to strike back per attacker, at the latest attack.
    val offered = HashSet<String>()
    for (e in city.log.take(20)) EntryRow(play, e, e.revenge && !e.attack && SiegeRules.mayRevenge(city, e.ref, play.nowMs) && offered.add(e.ref)) { onRevenge(e.ref) }
}

@Composable
private fun EntryRow(play: CityPlay, e: SiegeEntry, revenge: Boolean, onRevenge: () -> Unit) {
    val city = play.city
    // Good news for this ruler are green, whoever attacked.
    val beast = Bosses.isBoss(e.ref)
    val good = e.won == e.attack || beast
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).tray(PanelCardBg, 10.dp, rim = if (good) Success.copy(alpha = 0.6f) else Rose.copy(alpha = 0.6f)).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(if (e.attack) GameIcon.SWORDS else GameIcon.SHIELD, color = if (good) Success else Rose, size = 18.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameText(
                    when {
                        beast && e.won -> "You helped to bring down the ${e.name}"
                        beast && !e.broken -> if (e.damage > 0) "You wounded the ${e.name}" else "The ${e.name} drove you off"
                        e.attack && e.broken -> "You left the siege of ${e.name}"
                        e.attack && e.won -> "You defeated ${e.name}"
                        e.attack -> "${e.name} held out against you"
                        e.won -> "${e.name} broke your Keep"
                        else -> "You repelled ${e.name}"
                    },
                    fontSize = 14.sp, color = Color.White, maxLines = 1,
                )
                if (e.ai && !beast) {
                    Spacer(Modifier.width(6.dp))
                    AiTag()
                }
            }
            GameText("${duration(play.nowMs - e.ms)} ago · " + outcome(e), color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
        }
        if (revenge) {
            Spacer(Modifier.width(8.dp))
            MenuButton("REVENGE", primary = true, enabled = play.online && !play.waiting && !play.locked && city?.march == null, onClick = onRevenge)
        }
    }
}

private fun outcome(e: SiegeEntry): String {
    val parts = arrayListOf(if (Bosses.isBoss(e.ref)) "a blow of ${e.damage} points" else "Keep ${e.damage}% broken")
    val l = e.loot
    if (l.total > 0) parts += (if (e.attack) "won " else "lost ") + "${l.gold} gold, ${l.wood} wood, ${l.stone} stone"
    if (e.coins > 0) parts += "+${e.coins} coins"
    if (e.soldiersLost > 0 && e.attack) parts += "${e.soldiersLost} soldiers fell"
    e.stolen?.let { parts += if (e.attack) "stole a ${ItemRules.label(it)}" else "a ${ItemRules.label(it)} was stolen" }
    for (it in e.prizes.ifEmpty { listOfNotNull(e.prize) }) parts += "won a ${ItemRules.label(it)}"
    if (e.delayMs > 0) parts += "the Ark was thrown back by ${duration(e.delayMs)}"
    return parts.joinToString(" · ")
}

/** The server has checked the siege: this is what counts. */
@Composable
internal fun SiegeReportDialog(play: CityPlay, e: SiegeEntry) {
    if (Bosses.isBoss(e.ref) && !e.broken) return GameDialog(if (e.damage > 0) "${e.name} wounded!" else "${e.name} held out", width = 480, onClose = play::dismissSiegeReport) {
        ReportLine(GameIcon.SWORDS, if (e.damage > 0) "Your blow took ${e.damage} points of its life" else "Nobody reached the beast. This blow doesn't count: you may try again.", if (e.damage >= 50) Success else Warm)
        if (e.coins > 0) ReportLine(GameIcon.CROWN, "+${e.coins} coins for your courage", GoldLight)
        if (e.soldiersLost > 0) ReportLine(GameIcon.SHIELD, if (e.soldiersLost == 1) "1 soldier fell" else "${e.soldiersLost} soldiers fell", Warm)
        GameText(
            if (e.damage == 0) "Take more soldiers with you, train them in better barracks and blind the towers with smoke. Your smiths help as well: better towers at home arm your soldiers."
            else "All blows within ${play.city?.rules?.bossMinutes ?: 15} minutes of the first one add up. If your allies finish the beast in time, your share of its hoard is sent to you. If not, its wounds close.",
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(12.dp))
        MenuButton("CONTINUE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = play::dismissSiegeReport)
    }
    GameDialog(if (e.won) "Victory over ${e.name}!" else "${e.name} held out", width = 400, onClose = play::dismissSiegeReport) {
        ReportLine(GameIcon.CASTLE, if (e.broken) "The siege was left before it was decided." else "${e.damage}% of the Keep was broken", if (e.won) Success else Warm)
        if (e.coins > 0) ReportLine(GameIcon.CROWN, "+${e.coins} coins", GoldLight)
        if (e.loot.total > 0) ReportLine(GameIcon.STAR, "Your soldiers brought home ${e.loot.gold} gold, ${e.loot.wood} wood and ${e.loot.stone} stone.", GoldLight)
        e.stolen?.let { ReportLine(GameIcon.GEM, "Your soldiers found a loose jewel: a ${ItemRules.label(it)}!", kindColor(it)) }
        for (it in e.prizes.ifEmpty { listOfNotNull(e.prize) }) ReportLine(GameIcon.GEM, (if (Jewel.of(it) != null) "Hidden in the rubble: " else "An artifact for you: ") + ItemRules.label(it) + "!", kindColor(it))
        if (e.delayMs > 0) ReportLine(GameIcon.BOLT, "Their Ark was thrown back by ${duration(e.delayMs)}", GoldLight)
        if (e.soldiersLost > 0) ReportLine(GameIcon.SWORDS, if (e.soldiersLost == 1) "1 soldier fell" else "${e.soldiersLost} soldiers fell", Warm)
        if (!e.won && !e.broken) GameText("Break at least half of a Keep to win. Smoke over the strongest towers helps. So do better towers at home: your smiths arm your soldiers just as well.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(12.dp))
        MenuButton("CONTINUE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = play::dismissSiegeReport)
    }
}

/** A great beast has fallen: what this ruler gets for the blow. */
@Composable
internal fun SpoilsOfBeastDialog(play: CityPlay, e: SiegeEntry) {
    GameDialog("The ${e.name} has fallen!", width = 430, onClose = play::dismissSpoils) {
        ReportLine(GameIcon.SWORDS, "Your blow took ${e.damage} points of its life", Success)
        ReportLine(GameIcon.STAR, "Your share of the hoard:", GoldLight)
        CostRow(e.loot, true, fontSize = 15)
        if (e.coins > 0) ReportLine(GameIcon.CROWN, "+${e.coins} coins", GoldLight)
        for (kind in e.prizes) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(kind, 38.dp)
            Spacer(Modifier.width(9.dp))
            GameText(ItemRules.label(kind), color = kindColor(kind), fontFamily = GameFont, fontSize = 16.sp)
        }
        Spacer(Modifier.height(12.dp))
        MenuButton("TAKE IT", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = play::dismissSpoils)
    }
}

/** What happened to the city while nobody was looking. */
@Composable
internal fun AssaultsDialog(c: GameController, play: CityPlay) {
    val city = play.city ?: return
    val news = play.assaults
    val broken = news.any { it.won }
    GameDialog(if (broken) "Your city was attacked!" else "Your city held out!", width = 460, onClose = play::dismissAssaults) {
        for (e in news.take(4)) EntryRow(play, e, revenge = false) {}
        if (news.size > 4) GameText("… and ${news.size - 4} more in the chronicle", color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        GameText(
            "Your buildings and soldiers are unharmed." + if (play.shieldLeft > 0) " A shield protects you for ${duration(play.shieldLeft)}." else "",
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuButton("CONTINUE", Modifier.weight(1f), primary = true, icon = GameIcon.CHECK, onClick = play::dismissAssaults)
            if (news.any { SiegeRules.mayRevenge(city, it.ref, play.nowMs) }) MenuButton("CHRONICLE", Modifier.weight(1f), icon = GameIcon.SCROLL) {
                play.dismissAssaults()
                c.openSieges(chronicle = true)
            }
        }
    }
}
