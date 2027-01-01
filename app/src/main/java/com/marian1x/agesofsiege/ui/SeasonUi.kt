package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityWork
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.EventKind
import com.marian1x.agesofsiege.core.EventRules
import com.marian1x.agesofsiege.core.ItemRules
import com.marian1x.agesofsiege.core.Jewel
import com.marian1x.agesofsiege.core.RulerLine
import com.marian1x.agesofsiege.core.SeasonRules
import com.marian1x.agesofsiege.core.WorkStep
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.UiSound

private val Warm = Color(0xFFFFB070)
private val ArkColor = Color(0xFFF0ABFC)

private fun rgb(value: Int) = Color(0xFF000000 or value.toLong())

/** The way from the first stone to the Ark, the other rulers on it, and the event of the week. */
@Composable
internal fun SeasonDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    var tab by remember { mutableIntStateOf(c.seasonTab) }
    GameDialog(if (city.era == Era.CYBERPUNK) "The Orbital Ark" else city.era.label, width = 660, onClose = { c.hud.overlay = Overlay.NONE }) {
        Column(Modifier.fillMaxWidth().heightIn(min = 340.dp)) {
            ChipRow(listOf("Great works", "The race", "Weekly event"), tab) { tab = it }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> Works(c, play, city)
                1 -> Race(play, city)
                else -> Event(play, city)
            }
        }
    }
}

// ---------------------------------------------------------------------------- great works

@Composable
private fun Works(c: GameController, play: CityPlay, city: CityState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (era in Era.entries) Milestone(era.shortLabel, rgb(era.accentRgb), reached = era <= city.era, here = era == city.era && city.ark == 0, Modifier.weight(1f))
        Milestone("Ark ${city.ark}/${SeasonRules.ARK_STAGES}", ArkColor, reached = city.ark > 0, here = city.ark > 0, Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("INCOME", "${SeasonRules.income(city)}%", Modifier.weight(1f))
        Pill("TOWERS AND SOLDIERS", "${(city.era.towerDmgMult * SeasonRules.strength(city) * 100 + 0.5f).toInt()}%", Modifier.weight(1f))
        Pill("ROOM IN THE STORE", "${SeasonRules.room(city)}%", Modifier.weight(1f))
    }
    val step = SeasonRules.next(city)
    if (step == null) {
        Spacer(Modifier.height(12.dp))
        GameText("Your Ark has left for the stars. Nobody will forget this season.", color = GoldLight, fontSize = 15.sp, lineHeight = 20.sp)
        return
    }
    SectionLabel(if (step.ark) "Building the Ark" else "On the way to the ${step.age.label}")
    val names = SeasonRules.works(if (step.ark) Era.MEDIEVAL else step.age)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        names.forEachIndexed { i, name ->
            val done = i < step.number - 1
            val now = i == step.number - 1
            Row(
                Modifier.weight(1f).height(38.dp).alpha(if (done || now) 1f else 0.6f)
                    .tray(if (done) Color(0xFF24563A) else PanelCardBg, 8.dp, rim = if (done) Success else if (now) Gold else PanelBorderSoft).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                if (done) {
                    VectorIcon(GameIcon.CHECK, color = Success, size = 11.dp)
                    Spacer(Modifier.width(4.dp))
                }
                GameText(name, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2, color = if (now) GoldLight else Color.White)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val work = city.work
    if (work != null) Running(play, step, work) else Next(c, play, city, step)
}

@Composable
private fun Milestone(name: String, color: Color, reached: Boolean, here: Boolean, modifier: Modifier) {
    Box(
        modifier.tray(if (here) color.copy(alpha = 0.28f) else PanelCardBg, 8.dp, rim = if (here) color else if (reached) color.copy(alpha = 0.5f) else PanelBorderSoft)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        GameText(name, fontFamily = GameFont, fontSize = 12.sp, maxLines = 1, color = if (here) color else if (reached) Color.White else TextDim)
    }
}

@Composable
private fun Pill(label: String, value: String, modifier: Modifier) {
    Row(modifier.tray(PanelCardBg, 8.dp).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText(label, color = TextDim, fontSize = 9.sp, maxLines = 1, modifier = Modifier.weight(1f))
        GameText(value, color = GoldLight, fontFamily = GameFont, fontSize = 13.sp)
    }
}

private fun done(work: CityWork, now: Long): Float = ((now - work.startMs).toFloat() / (work.endsMs - work.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

@Composable
private fun Running(play: CityPlay, step: WorkStep, work: CityWork) {
    Column(Modifier.fillMaxWidth().tray(PanelCardBg, 12.dp, rim = if (step.ark) ArkColor else Gold).padding(12.dp)) {
        GameText(step.name, fontFamily = GameFont, fontSize = 18.sp, color = if (step.ark) ArkColor else GoldLight)
        GameText(step.text, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(8.dp))
        GameBar(done(work, play.nowMs), Face.Gold, Modifier.fillMaxWidth(), height = 14.dp)
        Spacer(Modifier.height(5.dp))
        GameText(
            if (step.ark && step.number == step.of) "Your Ark leaves in ${duration(work.endsMs - play.nowMs)}. Hold the city until then!" else "Done in ${duration(work.endsMs - play.nowMs)}",
            color = Color.White, fontSize = 14.sp,
        )
        if (step.ark) GameText(
            "Every siege you lose throws the work back by up to ${SeasonRules.ARK_SETBACK_MS / 3_600_000} hours.", color = Warm, fontSize = 12.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun Next(c: GameController, play: CityPlay, city: CityState, step: WorkStep) {
    val refusal = SeasonRules.refusal(city, step)
    val have = city.resources
    Row(
        Modifier.fillMaxWidth().tray(PanelCardBg, 12.dp, rim = if (refusal == null) Success else PanelBorderSoft).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            GameText(step.name, fontFamily = GameFont, fontSize = 18.sp, color = if (step.ark) ArkColor else GoldLight)
            GameText(step.text, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CostRow(step.cost, have.gold >= step.cost.gold && have.wood >= step.cost.wood && have.stone >= step.cost.stone, fontSize = 13)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VectorIcon(GameIcon.CROWN, color = GoldLight, size = 14.dp)
                    Spacer(Modifier.width(4.dp))
                    GameText("${step.coins}", fontSize = 13.sp, color = if (city.coins >= step.coins) Color.White else Warm)
                }
                GameText(duration(SeasonRules.workMs(city, step)), color = TextDim, fontSize = 13.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Need("Keep level ${step.keepLevel}", city.keepLevel >= step.keepLevel, "now ${city.keepLevel}")
                Need("${step.raids} raids won", city.wave - 1 >= step.raids, "now ${city.wave - 1}")
                if (step.fuel > 0) Need("${step.fuel} jewels in the tanks", city.fuel >= step.fuel, "now ${city.fuel}")
            }
            if (step.fuel > city.fuel) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("FILL THE TANKS", Face.Gold) { c.openTreasury() }
                GameText("The Ark flies on jewels: a great one counts as ${Jewel.GREAT_RUBY.worth}, a Diamond as ${Jewel.DIAMOND.worth}.", color = TextDim, fontSize = 11.sp, lineHeight = 14.sp)
            }
            if (step.share < 100) GameText(
                "Others have gone before you: only ${step.share}% of the price and the time.", color = Success, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        MenuButton(if (step.ark && step.number == step.of) "IGNITION" else "BEGIN", primary = true, enabled = refusal == null && play.online && !play.locked) { c.beginWork() }
    }
}

@Composable
private fun Need(text: String, ok: Boolean, now: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
        VectorIcon(if (ok) GameIcon.CHECK else GameIcon.LOCK, color = if (ok) Success else Warm, size = 12.dp)
        Spacer(Modifier.width(6.dp))
        GameText(if (ok) text else "$text ($now)", color = if (ok) Color.White else Warm, fontSize = 12.sp)
    }
}

// ---------------------------------------------------------------------------- the race

@Composable
private fun Race(play: CityPlay, city: CityState) {
    val season = play.season
    GameText(
        "The first ruler whose Ark leaves wins the season" + (if (city.rules.autoEnd) ", and it ends for everybody that day." else "."),
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    Spacer(Modifier.height(6.dp))
    if (season == null) return GameText("Asking the server…", color = TextDim, fontSize = 13.sp)
    season.rulers.forEachIndexed { i, r -> RaceLine(if (r.me) season.rank else i + 1, r, play.nowMs) }
    if (season.size > season.rulers.size) GameText("${season.size} rulers live in this world.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun RaceLine(rank: Int, r: RulerLine, now: Long) {
    val color = if (r.ark > 0) ArkColor else rgb(r.era.accentRgb)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).tray(PanelCardBg, 9.dp, rim = if (r.me) Gold else PanelBorderSoft).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameText("$rank", fontFamily = GameFont, fontSize = 15.sp, color = if (rank <= 3) GoldLight else TextDim, modifier = Modifier.width(26.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            GameText(r.name, fontFamily = GameFont, fontSize = 14.sp, maxLines = 1, color = if (r.me) GoldLight else Color.White)
            if (r.ai) GameText("  AI", color = TextDim, fontSize = 10.sp)
        }
        Column(Modifier.width(190.dp)) {
            GameText(
                if (r.launchMs > 0) "Leaves in ${duration(r.launchMs - now)}!" else if (r.ark > 0) "Ark, stage ${r.ark} of ${SeasonRules.ARK_STAGES}"
                else if (r.era == Era.CYBERPUNK) r.era.label else "${r.era.label} · ${r.works}/${SeasonRules.WORKS}",
                color = if (r.launchMs > 0) Warm else color, fontSize = 11.sp, maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            val far = r.era.ordinal * SeasonRules.WORKS + r.works + r.ark
            GameBar(far.toFloat() / SeasonRules.steps, Face.Gold, Modifier.fillMaxWidth(), height = 7.dp)
        }
        Spacer(Modifier.width(12.dp))
        GameText("Keep ${r.keep}", color = TextDim, fontSize = 11.sp, modifier = Modifier.width(48.dp))
        GameText("Raid ${r.wave}", color = TextDim, fontSize = 11.sp, modifier = Modifier.width(52.dp))
    }
}

// ---------------------------------------------------------------------------- the event of the week

@Composable
private fun Event(play: CityPlay, city: CityState) {
    if (!city.rules.events || city.worldMs == 0L) return GameText("There are no events in this world.", color = TextDim, fontSize = 13.sp)
    val now = play.nowMs
    val week = EventRules.week(city.worldMs, now)
    val kind = EventRules.kind(week)
    val on = EventRules.at(city, now) != null
    val score = city.fest.takeIf { it.week == week }
    val points = score?.points ?: 0
    Row(Modifier.fillMaxWidth().tray(PanelCardBg, 12.dp, rim = rgb(kind.rgb)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        VectorIcon(icon(kind), color = rgb(kind.rgb), size = 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            GameText(kind.label, fontFamily = GameFont, fontSize = 19.sp, color = rgb(kind.rgb))
            GameText(kind.text, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            GameText(if (on) "ends in" else "begins in", color = TextDim, fontSize = 11.sp)
            GameText(
                duration((if (on) EventRules.endsMs(city.worldMs, week) else EventRules.startsMs(city.worldMs, week)) - now), fontFamily = GameFont, fontSize = 16.sp,
                color = if (on) Warm else Color.White,
            )
        }
    }
    SectionLabel(if (on) "Your points: $points" else "Prizes")
    if (on) {
        val last = EventRules.TIERS.last()
        GameBar(points.toFloat() / last, Face.Gold, Modifier.fillMaxWidth(), height = 12.dp)
        Spacer(Modifier.height(6.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EventRules.TIERS.forEachIndexed { i, need ->
            val won = score?.prizes?.getOrNull(i)
            Column(
                Modifier.weight(1f).heightIn(min = 74.dp).tray(if (won != null) Color(0xFF24563A) else PanelCardBg, 10.dp, rim = if (won != null) Success else PanelBorderSoft).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GameText("$need points", color = if (won != null) Success else TextDim, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                val skin = EventRules.skin(kind)
                when {
                    won != null && !won.startsWith("coins:") -> ItemIcon(won, 22.dp)
                    i < 2 -> VectorIcon(GameIcon.CROWN, color = GoldLight, size = 22.dp)
                    i == 2 -> VectorIcon(GameIcon.TROPHY, color = GoldLight, size = 22.dp)
                    skin != null -> ItemIcon(skin.kind, 22.dp)
                    else -> VectorIcon(GameIcon.GEM, color = ArkColor, size = 22.dp)
                }
                Spacer(Modifier.height(3.dp))
                GameText(
                    when {
                        won != null -> prizeName(won)
                        i < 2 -> "${EventRules.coins(city.era, i + 1)} coins"
                        i == 2 -> "An artifact"
                        else -> skin?.let { if (play.items.any { item -> item.kind == it.kind }) "A jewel" else it.label } ?: "A jewel"
                    },
                    fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2,
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GameText(
        "Raid won +${EventRules.RAID} · Hunt +${EventRules.HUNT} · City stormed +${EventRules.SIEGE} · Upgrade +${EventRules.UPGRADE}. Prizes come by themselves, and nothing is lost if you miss an event.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    val next = EventRules.kind(week + 1)
    GameText("Next week: ${next.label}", color = rgb(next.rgb), fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
}

/** "coins:120" -> "120 coins", "ruby" -> "Ruby". */
internal fun prizeName(prize: String): String = if (prize.startsWith("coins:")) "${prize.substringAfter(':')} coins" else ItemRules.label(prize)

private fun icon(kind: EventKind): GameIcon = when (kind) {
    EventKind.CARAVANS -> GameIcon.CROWN
    EventKind.BLOOD_MOON -> GameIcon.SKULL
    EventKind.BUILDERS -> GameIcon.CASTLE
    EventKind.JEWEL_RAIN -> GameIcon.GEM
    EventKind.WAR_GAMES -> GameIcon.SWORDS
    EventKind.GRAND_MARKET -> GameIcon.SCROLL
}

/** A line under the next raid while an event is on. */
@Composable
internal fun EventChip(c: GameController, city: CityState, now: Long) {
    val kind = EventRules.at(city, now) ?: return
    val week = EventRules.week(city.worldMs, now)
    val score = city.fest.takeIf { it.week == week }
    val next = EventRules.TIERS.getOrNull(score?.tier ?: 0)
    Row(
        Modifier.padding(top = 4.dp).tray(rgb(kind.rgb).copy(alpha = 0.2f), 8.dp, rim = rgb(kind.rgb)).clickable { UiSound.click(); c.openSeason(2) }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(icon(kind), color = rgb(kind.rgb), size = 13.dp)
        Spacer(Modifier.width(5.dp))
        GameText(kind.label, fontFamily = GameFont, fontSize = 12.sp, color = rgb(kind.rgb))
        GameText(
            "  ${duration(EventRules.endsMs(city.worldMs, week) - now)} left · " + if (next == null) "all prizes won" else "${score?.points ?: 0}/$next points",
            fontSize = 11.sp,
        )
    }
}

/** What the scholars are doing, as one more line below the builders. */
@Composable
internal fun WorkStatus(c: GameController, city: CityState, now: Long) {
    val step = SeasonRules.next(city) ?: return
    val work = city.work
    // What could begin shows on the button of the age.
    if (work == null) return
    Column(
        Modifier.width(172.dp).tray(PanelCardBg, 9.dp, rim = if (step.ark) ArkColor else Gold).clickable { UiSound.click(); c.openSeason(0) }.padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Row {
            GameText(step.name, fontSize = 11.sp, maxLines = 1, color = if (step.ark) ArkColor else Color.White, modifier = Modifier.weight(1f))
            GameText(duration(work.endsMs - now), color = GoldLight, fontSize = 11.sp)
        }
        Spacer(Modifier.height(2.dp))
        GameBar(done(work, now), Face.Gold, Modifier.fillMaxWidth(), height = 7.dp)
    }
}
