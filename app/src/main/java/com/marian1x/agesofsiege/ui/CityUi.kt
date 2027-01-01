package com.marian1x.agesofsiege.ui

import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.CityJob
import com.marian1x.agesofsiege.core.CityReport
import com.marian1x.agesofsiege.core.Bosses
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.EvolutionContent
import com.marian1x.agesofsiege.core.ForgeSpot
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.Notice
import com.marian1x.agesofsiege.core.NoticeKind
import com.marian1x.agesofsiege.core.StructureKind
import com.marian1x.agesofsiege.core.WorldInfo
import com.marian1x.agesofsiege.core.WorldPhase
import com.marian1x.agesofsiege.core.WorldTime
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.SelectedInfo
import com.marian1x.agesofsiege.game.UiSound

/** "2d 4h", "3h 05m", "4m 20s" or "12s". */
internal fun duration(ms: Long): String {
    val s = (ms.coerceAtLeast(0L) + 999) / 1000
    return when {
        s >= 86_400 -> "${s / 86_400}d ${s % 86_400 / 3600}h"
        s >= 3600 -> "${s / 3600}h ${"%02d".format(s % 3600 / 60)}m"
        s >= 60 -> "${s / 60}m ${"%02d".format(s % 60)}s"
        else -> "${s}s"
    }
}

private fun nameOf(city: CityState, defId: String) = EvolutionContent.structureName(city.era, defId)

private fun jobName(city: CityState, job: CityJob): String =
    if (job.isKeep) "Keep" else city.structures.firstOrNull { it.x == job.x && it.y == job.y }?.let { nameOf(city, it.defId) } ?: "Building"

/** Before the city is on screen: connecting, choosing a world, or the reason why there is nothing to show. */
@Composable
internal fun CityGateDialog(c: GameController) {
    GameDialog("Online City", width = 480, onClose = c::leaveCity) {
        GameText(
            "Choose a server. Your city there earns and builds while you are away, and every server has its own rulers and its own season.",
            color = Color.White, fontSize = 14.sp, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(10.dp))
        val play = c.city
        run {
            val problem = play?.issue
            val worlds = play?.worlds?.takeIf { play.worldId == null && play.online }
            if (problem != null || worlds == null) GameText(
                problem ?: if (play?.online == true) "Opening the city gates…" else play?.status.orEmpty(),
                color = if (problem != null) Color(0xFFFFB070) else GoldLight, fontSize = 14.sp, lineHeight = 18.sp,
            )
            if (worlds != null) {
                if (problem != null) Spacer(Modifier.height(8.dp))
                if (worlds.isEmpty()) GameText("No server is open at the moment. Please come back later.", color = GoldLight, fontSize = 14.sp)
                for (w in worlds) WorldRow(c, play, w)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuButton("BACK", Modifier.weight(1f), icon = GameIcon.BACK, onClick = c::leaveCity)
                if (worlds != null) MenuButton("REFRESH", Modifier.weight(1f)) { play.refreshWorlds() }
            }
        }
    }
}

/** One online world: what it is like, and the way in. */
@Composable
private fun WorldRow(c: GameController, play: CityPlay, w: WorldInfo) {
    val now = play.nowMs
    val ended = w.phase == WorldPhase.ENDED
    val mine = w.myKeep > 0 && !ended
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).tray(PanelCardBg, 11.dp, rim = if (mine) Gold else PanelBorderSoft).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            GameText(w.name, fontFamily = GameFont, fontSize = 17.sp, color = if (mine) GoldLight else Color.White, maxLines = 1)
            val rulers = (if (w.players == 1) "1 ruler" else "${w.players} rulers") + (if (w.ai > 0) " (${w.ai} AI)" else "")
            GameText(
                when {
                    ended -> "The season is over · $rulers"
                    w.startMs > now -> "Opens in ${duration(w.startMs - now)}"
                    else -> "Day ${WorldTime.day(w.startMs, now)} · $rulers"
                },
                color = TextDim, fontSize = 12.sp,
            )
            val note = when {
                ended -> null
                mine -> "Your Keep: level ${w.myKeep}"
                w.startMs > now -> null
                w.phase == WorldPhase.LOCKED -> "Closed for a moment"
                !w.open -> "Full at the moment"
                w.fastStart -> "Newcomers get a head start"
                else -> null
            }
            if (note != null) GameText(note, color = if (mine) GoldLight else if (w.fastStart && w.open) Success else Color(0xFFFFB070), fontSize = 12.sp)
            if (w.message.isNotBlank() && !ended) GameText(w.message, color = TextDim, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 3)
        }
        if (play.canEnter(w)) {
            Spacer(Modifier.width(10.dp))
            MenuButton(if (ended) "WATCH THE END" else if (mine) "ENTER" else "JOIN", primary = !ended) { c.visitWorld(w) }
        }
    }
}

/** A letter from the keeper of the game server. */
@Composable
internal fun LetterDialog(letter: Notice, onRead: () -> Unit) {
    BackHandler(onBack = onRead)
    val (title, icon, color) = when (letter.kind) {
        NoticeKind.NEWS -> Triple("A letter for you", GameIcon.SCROLL, GoldLight)
        NoticeKind.GIFT -> Triple("A gift for you", GameIcon.CROWN, GoldLight)
        NoticeKind.WARNING -> Triple("A warning", GameIcon.SHIELD, Color(0xFFFFB070))
        NoticeKind.PENALTY -> Triple("A penalty", GameIcon.SKULL, Color(0xFFFF9A8A))
    }
    GameDialog(title, width = 400, onClose = onRead) {
        Row(verticalAlignment = Alignment.Top) {
            VectorIcon(icon, color = color, size = 24.dp)
            Spacer(Modifier.width(10.dp))
            GameText(letter.text, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        MenuButton("OK", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = onRead)
    }
}

/** Under the resources: income, coins and what the builders are doing. */
@Composable
internal fun CityStatus(c: GameController, modifier: Modifier = Modifier) {
    val play = c.city ?: return
    val city = play.city ?: return
    if (!play.calm) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val income = CityRules.perHour(city)
        if (play.message.isNotBlank() || play.locked) Box(
            Modifier.widthIn(max = 260.dp).tray(PanelCardBg, 9.dp, rim = if (play.locked) Color(0xFFFFB070) else PanelBorderSoft).padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            GameText(
                play.message.ifBlank { "Closed for a moment: you can look, but not build." },
                color = if (play.locked) Color(0xFFFFB070) else Color.White, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 3,
            )
        }
        val store = CityRules.storage(city)
        val have = city.resources
        val full = maxOf(have.gold, have.wood, have.stone) >= store
        var more by remember { mutableStateOf(false) }
        // One line says it all; a tap tells the rest.
        Row(Modifier.clickable { UiSound.click(); more = !more }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StateChip(GameIcon.CROWN, "${city.coins}", GoldLight)
            val free = (city.rules.builders - city.jobs.size).coerceAtLeast(0)
            StateChip(GameIcon.HAMMER, "$free/${city.rules.builders}", if (free > 0) Success else TextDim)
            if (play.shieldLeft > 0) StateChip(GameIcon.SHIELD, duration(play.shieldLeft), Color(0xFF7ED8FF))
            if (full) StateChip(GameIcon.LOCK, "FULL", Color(0xFFFFB070))
            if (city.rules.charges > 0 && city.keepArchers + city.keepCannons > 0) StateChip(GameIcon.BOLT, "${city.charges}", if (city.charges > 0) GoldLight else Color(0xFFFFB070))
        }
        val spells = city.blessings.filter { it.endsMs > play.nowMs }
        if (spells.isNotEmpty()) Row(Modifier.clickable { UiSound.click(); more = !more }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (spells.size < 3) for (b in spells) StateChip(GameIcon.FLAME, duration(b.endsMs - play.nowMs), Color(0xFF000000 or b.kind.rgb.toLong()))
            else StateChip(GameIcon.FLAME, "${spells.size} blessings, ${duration(spells.minOf { it.endsMs } - play.nowMs)}", GoldLight)
        }
        if (more) Column(Modifier.widthIn(max = 250.dp).tray(PanelCardBg, 9.dp, rim = PanelBorderSoft).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GameText("Income per hour: ${income.gold} gold, ${income.wood} wood, ${income.stone} stone", color = Color.White, fontSize = 11.sp, lineHeight = 14.sp)
            GameText(if (full) "Your store is full: it holds $store of each." else "Your store holds $store of each.", color = if (full) Color(0xFFFFB070) else TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            GameText("${city.coins} coins for the market", color = GoldLight, fontSize = 11.sp)
            if (play.shieldLeft > 0) GameText("Nobody can attack you while the shield is up.", color = Color(0xFF7ED8FF), fontSize = 11.sp, lineHeight = 14.sp)
            for (b in spells) GameText("${b.kind.label}: ${b.kind.text}, ${duration(b.endsMs - play.nowMs)}", color = Color(0xFF000000 or b.kind.rgb.toLong()), fontSize = 11.sp, lineHeight = 14.sp)
            if (city.rules.charges > 0) GameText(
                if (city.charges > 0) "${city.charges} charges for the weapons of the Keep and for help in battle" else "The Keep has no charges. Burn a jewel to load it.",
                color = if (city.charges > 0) GoldLight else Color(0xFFFFB070), fontSize = 11.sp, lineHeight = 14.sp,
            )
        }
        val finds = play.finds
        if (finds.isNotEmpty()) Row(
            Modifier.tray(PanelCardBg, 9.dp, rim = kindColor(finds[0].kind)).clickable { c.lookAtFind() }.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VectorIcon(GameIcon.GEM, color = kindColor(finds[0].kind), size = 15.dp)
            Spacer(Modifier.width(5.dp))
            GameText(if (finds.size == 1) "Something glitters on the battlefield" else "${finds.size} finds on the battlefield", color = Color.White, fontSize = 11.sp)
        }
        ArmyChips(c, play)
        if (city.hasFastStart) Box(Modifier.tray(PanelCardBg, 9.dp, rim = Success).padding(horizontal = 9.dp, vertical = 4.dp)) {
            GameText("Head start: ${times(city.rules.lateSpeed)} faster until Keep level ${city.fastKeep}", color = Success, fontSize = 11.sp)
        }
        for (job in city.jobs.sortedBy { it.endsMs }) Column(Modifier.width(172.dp).tray(PanelCardBg, 9.dp, rim = PanelBorderSoft).padding(horizontal = 9.dp, vertical = 4.dp)) {
            Row {
                GameText(
                    jobName(city, job) + if (job.isSite) "" else " ${GameController.roman(job.level)}",
                    color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1,
                )
                GameText(duration(job.endsMs - play.nowMs), color = GoldLight, fontSize = 11.sp)
            }
            Spacer(Modifier.height(2.dp))
            GameBar(progress(job, play.nowMs), Face.Gold, Modifier.fillMaxWidth(), height = 7.dp)
        }
        WorkStatus(c, city, play.nowMs)
        play.launch?.let { rival ->
            Box(Modifier.width(172.dp).tray(PanelCardBg, 9.dp, rim = Color(0xFFF0ABFC)).clickable { c.openSeason(1) }.padding(horizontal = 9.dp, vertical = 4.dp)) {
                GameText("${rival.name}'s Ark leaves in ${duration(rival.launchMs - play.nowMs)}", color = Color(0xFFF0ABFC), fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2)
            }
        }
        if (!play.online) GameText("Reconnecting…", color = Color(0xFFFFB070), fontSize = 12.sp)
    }
}

@Composable
private fun StateChip(icon: GameIcon, text: String, color: Color) {
    Row(Modifier.tray(PanelCardBg, 9.dp, rim = color.copy(alpha = 0.55f)).padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        VectorIcon(icon, color = color, size = 14.dp)
        Spacer(Modifier.width(4.dp))
        GameText(text, fontFamily = GameFont, color = color, fontSize = 12.sp, maxLines = 1)
    }
}

/** 400 percent -> "4×", 250 -> "2.5×". */
private fun times(percent: Int): String = (if (percent % 100 == 0) "${percent / 100}" else "${percent / 10 / 10f}") + "×"

internal fun progress(job: CityJob, now: Long): Float =
    ((now - job.startMs).toFloat() / (job.endsMs - job.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

/** Top centre of the calm city: the next raid and the button that calls it. */
@Composable
internal fun CityBanner(c: GameController, modifier: Modifier = Modifier) {
    val play = c.city ?: return
    val city = play.city ?: return
    Panel(modifier, accent = Gold.copy(alpha = 0.7f), cornerRadius = 11.dp) {
        Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 9.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            var foes by remember { mutableStateOf(false) }
            Row(Modifier.clickable { UiSound.click(); foes = !foes }, verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                GameText("RAID ${city.wave}", fontFamily = GameFont, fontSize = 17.sp)
                Spacer(Modifier.width(9.dp))
                VectorIcon(GameIcon.CROWN, color = GoldLight, size = 13.dp)
                Spacer(Modifier.width(3.dp))
                GameText("+${CityRules.raidCoins(city)}", color = GoldLight, fontSize = 12.sp)
                Spacer(Modifier.width(9.dp))
                val ready = play.online && !play.waiting && !play.locked
                Box(
                    Modifier.raised(if (ready) Face.Green else Face.Grey, 9.dp, 2.5.dp)
                        .clickable(enabled = ready) { UiSound.click(); c.startCityRaid() }
                        .padding(start = 11.dp, end = 11.dp, top = 3.dp, bottom = 6.dp),
                ) {
                    GameText(if (play.waiting) "…" else "FIGHT", fontFamily = GameFont, fontSize = 14.sp)
                }
                // The last raid once more: nothing to lose, little to win, but every raider may carry a jewel.
                if (city.wave > 1) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.raised(if (ready) Face.Blue else Face.Grey, 9.dp, 2.5.dp)
                            .clickable(enabled = ready) { UiSound.click(); c.startCityRaid(hunt = true) }
                            .padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 6.dp),
                    ) {
                        GameText("HUNT", fontFamily = GameFont, fontSize = 13.sp)
                    }
                }
            }
            // Who comes: a tap on the raid tells it.
            if (foes) GameText(
                c.hud.preview.joinToString(" · ") { (id, n) -> "${Content.enemy(id).name} ×$n" },
                color = TextDim, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 13.sp,
            )
            EventChip(c, city, play.nowMs)
        }
    }
}

/** The raid is over on this phone; the server fights it again before anything counts. */
@Composable
internal fun CitySettling(play: CityPlay) {
    val siege = play.siege != null
    if ((play.raid == null && !siege) || !play.waiting) return
    Box(Modifier.fillMaxSize().background(Color(0x660C0D2A)), contentAlignment = Alignment.Center) {
        Panel(accent = Gold, cornerRadius = 14.dp) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                GameText(if (siege) "The siege is over" else "The raid is over", fontFamily = GameFont, fontSize = 20.sp, color = GoldLight)
                GameText(
                    if (play.online) "The server is checking the battle…" else "Waiting for the connection. Your battle is safe while the app stays open.",
                    color = TextDim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 260.dp),
                )
            }
        }
    }
}

@Composable
internal fun CityReportDialog(play: CityPlay, report: CityReport) {
    val title = when {
        report.hunt -> if (report.won) "A good hunt!" else "The hunt is over"
        report.won -> "Raid ${report.wave} repelled!"
        else -> "The Keep fell"
    }
    GameDialog(title, width = 380, onClose = play::dismissReport) {
        if (report.hunt) {
            ReportLine(GameIcon.SKULL, "${report.kills} raiders fell", GoldLight)
            if (report.coins > 0) ReportLine(GameIcon.CROWN, "+${report.coins} coins", GoldLight)
            GameText("A hunt costs you nothing, and any raider may carry a jewel.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        } else if (report.won) {
            ReportLine(GameIcon.CROWN, "+${report.coins} coins", GoldLight)
            ReportLine(GameIcon.STAR, "+${report.gold} gold taken from the raiders", GoldLight)
        } else {
            val p = report.plundered
            ReportLine(GameIcon.SKULL, "The raiders took ${p.gold} gold, ${p.wood} wood and ${p.stone} stone.", Color(0xFFFF9A8A))
            GameText("Your towers still stand. Strengthen them and try raid ${report.wave} again.", color = TextDim, fontSize = 13.sp, lineHeight = 17.sp)
        }
        for (kind in report.finds) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(kind, 22.dp)
            Spacer(Modifier.width(8.dp))
            GameText("A raider dropped a ${ItemRules.label(kind)}!", fontFamily = GameFont, color = kindColor(kind), fontSize = 16.sp)
        }
        if (report.finds.isNotEmpty()) GameText(
            "Look for the light on the battlefield and tap it to pick it up.", color = Color.White, fontSize = 12.sp, lineHeight = 16.sp,
        )
        if (report.soldiersLost > 0) ReportLine(GameIcon.SWORDS, "${report.soldiersLost} soldiers fell", Color(0xFFFFB070))
        if (report.wallsLost > 0) ReportLine(GameIcon.SHIELD, "${report.wallsLost} walls were broken", Color(0xFFFFB070))
        Spacer(Modifier.height(12.dp))
        MenuButton("CONTINUE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK, onClick = play::dismissReport)
    }
}

@Composable
internal fun ReportLine(icon: GameIcon, text: String, color: Color) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        VectorIcon(icon, color = color, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        GameText(text, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
    }
}

@Composable
internal fun CityKeepDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    val level = city.keepLevel
    GameDialog("The Keep · level $level", width = 440, onClose = { c.hud.overlay = Overlay.NONE }) {
        val cost = CityRules.keepCost(city)
        KeepRow("Store of each resource", CityRules.storage(city), CityRules.storage(city, level + 1), cost != null)
        KeepRow("Buildings and towers", CityRules.maxBuildings(level), CityRules.maxBuildings(level + 1), cost != null)
        KeepRow("Walls", CityRules.maxWalls(level), CityRules.maxWalls(level + 1), cost != null)
        KeepRow("Highest building level", CityRules.maxLevel(level), CityRules.maxLevel(level + 1), cost != null)
        Spacer(Modifier.height(10.dp))
        val job = city.keepJob
        when {
            job != null -> {
                GameText("Level ${job.level} is ready in ${duration(job.endsMs - play.nowMs)}", color = GoldLight, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                GameBar(progress(job, play.nowMs), Face.Gold, Modifier.fillMaxWidth(), height = 12.dp)
            }
            cost == null -> GameText(
                if (level >= CityRules.MAX_KEEP) "The Keep is at its highest level." else "Level $level is the limit of the ${city.era.label}. The next age allows two more.",
                color = GoldLight, fontSize = 14.sp, lineHeight = 18.sp,
            )
            else -> {
                val have = city.resources
                val enough = have.gold >= cost.gold && have.wood >= cost.wood && have.stone >= cost.stone
                val free = city.jobs.size < city.rules.builders
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CostRow(cost, enough, fontSize = 14)
                    GameText(duration(CityRules.keepMs(city)), color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                MenuButton(
                    if (free) "UPGRADE THE KEEP" else "ALL BUILDERS ARE BUSY", Modifier.fillMaxWidth(),
                    primary = true, enabled = enough && free && play.online && !play.locked, icon = GameIcon.CASTLE, onClick = c::upgradeCityKeep,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        GameText(
            "Day ${WorldTime.day(play.worldStartMs, play.nowMs)} of ${play.worldName}",
            color = TextDim, fontSize = 11.sp,
        )
    }
}

@Composable
private fun KeepRow(label: String, now: Int, next: Int, more: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        GameText(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        GameText("$now", color = GoldLight, fontSize = 13.sp)
        if (more) GameText("  →  $next", color = Success, fontSize = 13.sp)
    }
}

/** What can be done with the selected structure of a calm city. */
@Composable
internal fun CityActions(c: GameController, s: SelectedInfo) {
    val play = c.city ?: return
    val city = play.city ?: return
    if (!play.calm) return
    if (s.kind == StructureKind.KEEP) {
        Spacer(Modifier.height(7.dp))
        NavButton("MANAGE KEEP", icon = GameIcon.CASTLE, highlight = true) { c.openKeep() }
        return
    }
    val at = c.game.structures[s.id] ?: return
    val job = city.jobAt(at.x, at.y)
    Spacer(Modifier.height(7.dp))
    if (job != null) {
        GameText(
            (if (job.isSite) "Ready in " else "Level ${job.level} in ") + duration(job.endsMs - play.nowMs),
            color = GoldLight, fontSize = 12.sp,
        )
        Spacer(Modifier.height(3.dp))
        GameBar(progress(job, play.nowMs), Face.Gold, Modifier.fillMaxWidth(), height = 10.dp)
        if (job.isSite) {
            Spacer(Modifier.height(6.dp))
            NavButton("CANCEL · FULL REFUND", icon = GameIcon.CLOSE) { c.sellSelected() }
        }
        return
    }
    JewelRow(c, play, city, at.x, at.y)
    val worth = at.power + at.haste
    var sure by remember(s.id) { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val up = s.upgradeCost
        if (up != null) {
            val hud = c.hud
            val ok = hud.gold >= up.gold && hud.wood >= up.wood && hud.stone >= up.stone &&
                s.level < CityRules.maxLevel(city.keepLevel) && city.jobs.size < city.rules.builders
            ActionButton("LVL ${s.level + 1}", up, ok, Face.Green, Modifier.weight(1f)) { c.upgradeSelected() }
        }
        ActionButton(if (sure) "REALLY?" else "SELL", s.refund, true, Face.Red, Modifier.weight(1f)) {
            if (worth > 0 && !sure) sure = true else c.sellSelected()
        }
    }
    if (sure) GameText("Its jewels would be lost.", color = Color(0xFFFFB070), fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
    if (s.upgradeCost != null) {
        val blocked = s.level >= CityRules.maxLevel(city.keepLevel)
        GameText(
            if (blocked) "Needs Keep level ${s.level}" else "Takes ${duration(CityRules.buildMs(city, s.defId, s.level + 1))}",
            color = if (blocked) Color(0xFFFFB070) else TextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/** The jewels in a structure, and those of the player that would make it better, with their chance. */
@Composable
private fun JewelRow(c: GameController, play: CityPlay, city: CityState, x: Int, y: Int) {
    val s = city.structures.firstOrNull { it.x == x && it.y == y } ?: return
    val tower = Content.isTower(s.defId)
    if (s.power + s.haste > 0) {
        val parts = listOfNotNull(
            if (s.power > 0) (if (tower) "Ruby" else "Emerald") + " +${s.power}" else null,
            if (s.haste > 0) "Topaz +${s.haste}" else null,
        )
        GameText(parts.joinToString(" · "), color = GoldLight, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
    }
    val usable = Jewel.entries.filter { j -> play.jewels(j) > 0 && ItemRules.fit(j, s).error == null }
    if (usable.isEmpty()) return
    // A second tap, because the jewel may break.
    var chosen by remember(x, y) { mutableStateOf<Jewel?>(null) }
    Row(Modifier.padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (j in usable) {
            val on = chosen == j
            Row(
                Modifier.raised(if (play.forging) Face.Grey else if (on) Face.Gold else Face.Panel, 9.dp, 2.5.dp)
                    .clickable(enabled = !play.forging && play.online) {
                        UiSound.click()
                        if (on) {
                            chosen = null
                            c.useJewel(j.kind, ForgeSpot.STRUCTURE, x, y)
                        } else chosen = j
                    }
                    .padding(start = 6.dp, end = 7.dp, top = 4.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ItemIcon(j.kind, 17.dp)
                Spacer(Modifier.width(3.dp))
                GameText("×${play.jewels(j)}", fontFamily = GameFont, fontSize = 12.sp)
            }
        }
    }
    // Always two lines, so the buttons don't move away from under the finger.
    GameText(
        chosen?.let { "${it.label}: ${ItemRules.chance(it, ItemRules.fit(it, s).step)}% to hold. If it breaks, only the jewel is lost. Tap again to use it." }
            ?: "Tap a jewel to see its chance.",
        color = if (chosen == null) TextDim else Color.White, fontSize = 10.sp, lineHeight = 13.sp, minLines = 2, maxLines = 2, modifier = Modifier.padding(bottom = 5.dp),
    )
}

/** Pause menu while visiting the online city. */
@Composable
internal fun CityMenu(c: GameController, play: CityPlay) {
    val raid = play.raid
    val siege = play.siege
    GameDialog(if (raid != null) (if (raid.hunt) "Hunt" else "Raid ${raid.wave}") else if (siege != null) (if (Bosses.isBoss(play.city?.siege?.ref.orEmpty())) "The ${play.siegeName}" else "Siege of ${play.siegeName}") else play.worldName.ifBlank { "Online City" }, width = 350, onClose = { c.hud.overlay = Overlay.NONE }) {
        QuickAudioStrip(c)
        Spacer(Modifier.height(10.dp))
        MenuButton("RESUME", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.PLAY) { c.hud.overlay = Overlay.NONE }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuButton("FOES", Modifier.weight(1f), icon = GameIcon.SKULL) { c.openBestiary("raider") }
            MenuButton("SETTINGS", Modifier.weight(1f), icon = GameIcon.GEAR) { c.hud.overlay = Overlay.SETTINGS }
        }
        Spacer(Modifier.height(8.dp))
        if (raid != null) {
            GameText(if (raid.hunt) "You can end a hunt at any time. Nothing is lost." else "Giving up counts as a lost raid: the raiders take ${play.city?.rules?.plunder ?: 10}% of your store.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(6.dp))
            MenuButton(if (raid.hunt) "END THE HUNT" else "GIVE UP THE RAID", Modifier.fillMaxWidth(), danger = !raid.hunt, onClick = c::retreatFromRaid)
        } else if (play.watch != null) {
            GameText("You are only watching. You can leave at any time.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(6.dp))
            MenuButton("LEAVE", Modifier.fillMaxWidth(), icon = GameIcon.BACK, onClick = c::leaveWatch)
        } else if (siege != null) {
            GameText(
                if (siege.started) "Your soldiers come home with what they have won so far. If you close the app instead, the siege is lost."
                else "Nobody has marched yet: you can still go home as if nothing had happened.",
                color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
            )
            Spacer(Modifier.height(6.dp))
            MenuButton(if (siege.started) "END THE SIEGE" else "GO HOME", Modifier.fillMaxWidth(), danger = siege.started, onClick = c::leaveSiege)
        } else {
            GameText("Your city keeps earning and building while you are away.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(6.dp))
            MenuButton("OTHER SERVERS", Modifier.fillMaxWidth(), icon = GameIcon.COMPASS) { play.chooseAgain() }
            Spacer(Modifier.height(8.dp))
            MenuButton("LEAVE THE CITY", Modifier.fillMaxWidth(), icon = GameIcon.BACK, onClick = c::leaveCity)
        }
    }
}

/** The time left above everything the builders work on; the bars below are drawn by [BattleMarkers]. */
internal fun DrawScope.drawCityJobs(c: GameController, pos: FloatArray, text: Paint) {
    val play = c.city?.takeIf { it.calm } ?: return
    for (job in play.city?.jobs ?: return) {
        val s = if (job.isKeep) c.game.keep else c.game.structureAt(job.x, job.y) ?: continue
        if (!c.r3d.worldToPicture(s.cx, c.markerHeight(s) + 0.25f, s.cy, pos)) continue
        val label = duration(job.endsMs - play.nowMs)
        val y = pos[1] - 5.dp.toPx()
        val canvas = drawContext.canvas.nativeCanvas
        text.textSize = 11.sp.toPx()
        text.style = Paint.Style.STROKE
        text.strokeWidth = text.textSize * 0.26f
        text.color = 0xFF14142E.toInt()
        canvas.drawText(label, pos[0], y, text)
        text.style = Paint.Style.FILL
        text.color = 0xFFFFE070.toInt()
        canvas.drawText(label, pos[0], y, text)
    }
}
