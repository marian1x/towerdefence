package com.marian1x.agesofsiege.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.PartyPhase
import com.marian1x.agesofsiege.core.RealmFormat
import com.marian1x.agesofsiege.game.CoopInfo
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.PartySession
import com.marian1x.agesofsiege.net.GameServerAccess
import kotlinx.coroutines.delay

@Composable
private fun SeasonWorkshop(session: PartySession, onBack: () -> Unit) {
    LaunchedEffect(session, session.online) {
        if (session.online) {
            while (true) {
                session.refreshSeason()
                delay(5_000)
            }
        }
    }
    SectionLabel("Season workshop")
    val city = session.seasonCity
    if (city != null) {
        GameText("${city.seasonId} · Workshop level ${city.level}", color = GoldLight, fontSize = 17.sp, fontFamily = GameFont)
        GameText("Warehouse · up to ${city.storageCap} of each resource", color = TextDim, fontSize = 12.sp)
        CostRow(city.resources, true, fontSize = 14)
        GameText("Per minute", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        CostRow(city.perMinute, true, fontSize = 12)
        val cost = city.upgradeCost
        if (city.upgradeRemainingMs > 0) {
            val remaining = (city.upgradeRemainingMs + 999) / 1000
            GameText("Upgrade completes in ${remaining / 60}m ${remaining % 60}s", color = GoldLight, fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 6.dp))
        } else if (cost != null) {
            val affordable = city.resources.gold >= cost.gold && city.resources.wood >= cost.wood && city.resources.stone >= cost.stone
            SectionLabel("Upgrade · ${city.upgradeDurationMs / 60_000} min")
            CostRow(cost, affordable, fontSize = 12)
            Spacer(Modifier.height(6.dp))
            MenuButton(
                if (session.seasonUpgradePending) "SCHEDULING…" else "UPGRADE WORKSHOP",
                Modifier.fillMaxWidth(),
                primary = true,
                enabled = session.online && affordable && !session.seasonUpgradePending,
            ) { session.upgradeSeasonWorkshop() }
        } else {
            GameText("Maximum workshop level", color = GoldLight, fontSize = 14.sp)
        }
    } else if (session.seasonIssue == null) {
        GameText("Loading your city…", color = TextDim, fontSize = 13.sp)
    }
    session.seasonIssue?.let { GameText(it, color = Danger, fontSize = 13.sp) }
    Spacer(Modifier.height(6.dp))
    MenuButton("BACK TO PARTIES", Modifier.fillMaxWidth(), icon = GameIcon.BACK, onClick = onBack)
}

private fun playerColor(slot: Int) = Color(0xFF000000 or CoopInfo.COLORS[slot.coerceIn(0, 3)].toLong())

/** Co-op battles on the game server: make or join a party of up to 4, pick a battlefield, start. */
@Composable
internal fun PartyPanel(c: GameController) {
    val context = LocalContext.current
    if (!GameServerAccess.available(context)) {
        GameText(
            "Party battles run on your game server. Open FRIENDS LOBBY once and add the server's lobby code, then come back here.",
            color = Color.White, fontSize = 14.sp,
        )
        return
    }
    val session = remember { c.openParty() }
    val party = session.party
    if (!session.online) {
        GameText(session.status, color = if (session.state == PartySession.State.OFFLINE) Color(0xFFFFB070) else TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
    }
    var showSeason by remember { mutableStateOf(false) }
    if (party == null) {
        if (showSeason && session.seasonAlpha) {
            SeasonWorkshop(session) { showSeason = false }
            return
        }
        if (session.online && session.seasonAlpha) {
            MenuButton("ONLINE EVOLUTION · ALPHA", Modifier.fillMaxWidth(), icon = GameIcon.CROWN) { showSeason = true }
        }
        var levelId by remember { mutableStateOf(c.profile.currentLevel().id) }
        var code by remember { mutableStateOf("") }
        var mode by remember { mutableStateOf(0) }
        val format = RealmFormat.entries.getOrNull(mode - 1)
        SectionLabel("New party")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            ChipRow(listOf("Campaign Co-op", "Realm FFA", "Realm 2v2"), mode) { mode = it }
        }
        if (format == null) {
            LevelChips(levelId) { levelId = it }
            GameText(Levels.get(levelId)?.let { "${it.id} · ${it.name}" }.orEmpty(), color = Color.White, fontSize = 13.sp)
        } else {
            val detail = when {
                session.online && !session.realmSupported -> "Update the game server to host Realm matches."
                format == RealmFormat.TEAMS -> "Four players in two teams. Send supplies and reinforcements to your ally."
                else -> "Two to four players. Every other capital is an opponent."
            }
            GameText(detail, color = TextDim, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        MenuButton("CREATE PARTY", Modifier.fillMaxWidth(), primary = true, enabled = session.online && (format == null || session.realmSupported)) {
            session.create(levelId, format)
        }
        SectionLabel("Or join a friend's party")
        TextFieldRow(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(4) }, "Party code (4 letters)")
        Spacer(Modifier.height(8.dp))
        MenuButton("JOIN", Modifier.fillMaxWidth(), enabled = code.length == 4) { session.join(code) }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        GameText("PARTY ${party.code}", fontFamily = GameFont, fontSize = 26.sp, color = Gold, modifier = Modifier.weight(1f))
        MenuButton("COPY") {
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Party code", party.code))
            c.partyMessage("Party code copied", false)
        }
        Spacer(Modifier.width(6.dp))
        MenuButton("SHARE") {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Join my Ages of Siege party: ${party.code} (Play with a friend → Party)")
            context.startActivity(Intent.createChooser(send, "Invite friends").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    val format = party.realmFormat
    SectionLabel(format?.let { "Realm ${it.label} · ${party.members.size}/${it.maximum}" } ?: "Players ${party.members.size}/4")
    for (m in party.members.sortedBy { it.slot }) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(playerColor(m.slot)))
            Spacer(Modifier.width(8.dp))
            GameText(m.name + if (m.slot == party.yourSlot) " (you)" else "", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (format == RealmFormat.TEAMS) GameText("TEAM ${format.team(m.slot) + 1}  ", color = TextDim, fontSize = 11.sp)
            if (m.slot == party.hostSlot) GameText("HOST", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (m.connected) Color(0xFF7CFC9A) else Color(0xFFFFB070)))
        }
    }
    if (format == null) {
        SectionLabel("Battlefield")
        val level = Levels.get(party.levelId)
        if (session.isHost && party.phase == PartyPhase.LOBBY) LevelChips(party.levelId) { session.setLevel(it) }
        GameText(level?.let { "${it.id} · ${it.name} – ${it.waveCount} waves" } ?: party.levelId, color = Color.White, fontSize = 13.sp)
    } else if (party.members.size < format.minimum) {
        GameText("Needs ${format.minimum} players to start.", color = TextDim, fontSize = 13.sp)
    }
    Spacer(Modifier.height(12.dp))
    when {
        party.phase == PartyPhase.BATTLE -> GameText("The battle is running – it opens automatically.", color = TextDim, fontSize = 13.sp)
        !session.isHost -> GameText("Waiting for the host to start…", color = TextDim, fontSize = 13.sp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MenuButton("LEAVE PARTY", Modifier.weight(1f)) { session.leaveParty() }
        if (session.isHost && party.phase == PartyPhase.LOBBY) {
            val ready = party.members.size >= (format?.minimum ?: 1) && party.members.all { it.connected }
            val label = when {
                format != null -> "START MATCH"
                party.members.size == 1 -> "START SOLO"
                else -> "START BATTLE"
            }
            MenuButton(label, Modifier.weight(1f), primary = true, enabled = ready && session.online) { session.start() }
        }
    }
}

@Composable
private fun LevelChips(selected: String, onSelect: (String) -> Unit) {
    val levels = Levels.all
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        ChipRow(levels.map { it.id }, levels.indexOfFirst { it.id == selected }.coerceAtLeast(0)) { onSelect(levels[it].id) }
    }
}

/** In battle: the team, with each player's colour and connection. */
@Composable
internal fun TeamPanel(c: GameController, modifier: Modifier = Modifier) {
    val co = c.hud.coop ?: return
    val party = c.party?.party
    Panel(modifier) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            GameText("CO-OP", color = Gold, fontFamily = GameFont, fontSize = 13.sp)
            for ((slot, name) in co.names.withIndex()) {
                val connected = party?.members?.firstOrNull { it.slot == slot }?.connected ?: true
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(playerColor(slot)))
                    Spacer(Modifier.width(6.dp))
                    GameText(name + if (slot == co.slot) " (you)" else "", color = if (connected) Color.White else TextDim, fontSize = 12.sp)
                    if (!connected) GameText("  away", color = Color(0xFFFFB070), fontSize = 11.sp)
                }
            }
        }
    }
}

/** Co-op: no turns arriving (a friend is away or the connection hiccups). */
@Composable
internal fun CoopWaiting(c: GameController) {
    val co = c.hud.coop ?: return
    if (!c.hud.coopWaiting) return
    val session = c.party
    val away = session?.party?.members?.filter { !it.connected }?.map { it.name }.orEmpty()
    val text = when {
        session == null || !session.online -> "Reconnecting to the game server…"
        away.isNotEmpty() -> "Waiting for ${away.joinToString()}…"
        else -> "Waiting for the server…"
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 140.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.clip(RoundedCornerShape(14.dp)).background(PanelBg).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameText(text, fontFamily = GameFont, fontSize = 20.sp, color = Gold)
            GameText(
                if (co.names.size <= 2) "The battle is paused until everyone is back." else "Hold on – the battle resumes by itself.",
                color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            GameText(
                "LEAVE BATTLE", color = Color.White, fontFamily = GameFont, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF8E3030))
                    .clickable { c.leaveBattle() }.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}
