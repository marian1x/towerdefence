package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.AllianceCard
import com.marian1x.agesofsiege.core.AllianceMember
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.AllianceRank
import com.marian1x.agesofsiege.core.AllianceRules
import com.marian1x.agesofsiege.core.AllianceView
import com.marian1x.agesofsiege.core.ChatName
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.game.CityPlay
import com.marian1x.agesofsiege.game.CityTalk
import com.marian1x.agesofsiege.game.Complaint
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.UiSound

private val Alarm = Color(0xFFFF8A7A)
private val Warm = Color(0xFFFFB070)
private val SkyBlue = Color(0xFF7ED8FF)

@Composable
internal fun AllianceButton(c: GameController, play: CityPlay) {
    val n = play.talk.calls
    NavButton(play.talk.tag.ifEmpty { "ALLIANCE" } + if (n > 0) " ($n)" else "", icon = GameIcon.USERS, highlight = n > 0) { c.openAlliance() }
}

/** The own alliance with its members, and all others of this world. */
@Composable
internal fun AllianceDialog(c: GameController) {
    val play = c.city ?: return
    val city = play.city ?: return
    val talk = play.talk
    val v = talk.view
    val mine = v?.mine
    var tab by remember(mine?.id) { mutableIntStateOf(0) }
    val tabs = if (v == null || v.size == 0) emptyList() else if (mine == null) listOf("Join one", "Found one") else
        listOfNotNull("Members", if (v.asking.isEmpty()) null else "Requests · ${v.asking.size}", "Other alliances", if (v.rank == AllianceRank.LEADER) "Settings" else null)
    val page = tabs.getOrNull(tab.coerceAtMost(tabs.size - 1)).orEmpty()
    GameDialog(
        if (mine == null) "Alliances" else "${mine.name} [${mine.tag}]", width = 640, onClose = { c.hud.overlay = Overlay.NONE },
        head = if (tabs.isEmpty()) null else ({
            ChipRow(tabs, tabs.indexOf(page)) { tab = it }
            Spacer(Modifier.height(7.dp))
        }),
        footer = if (v == null || mine == null || page != "Members") null else ({ MembersFooter(c, talk, mine) }),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 190.dp)) {
            when {
                v == null -> GameText("Asking the server…", color = TextDim, fontSize = 13.sp)
                v.size == 0 -> GameText("There are no alliances in this world.", color = TextDim, fontSize = 13.sp)
                page == "Members" -> Members(c, talk, v, mine!!)
                page == "Found one" -> Founding(talk, city)
                page == "Settings" -> Settings(talk, mine!!)
                page.startsWith("Requests") -> for (a in v.asking) key(a.ref) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp).padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            GameText(a.name, fontFamily = GameFont, fontSize = 15.sp, maxLines = 1)
                            GameText("Keep ${a.keep} · strength ${a.strength}", color = TextDim, fontSize = 11.sp)
                        }
                        SmallButton("WELCOME", Face.Green, !talk.busy) { talk.order(AllianceOrder.Answer(a.ref, true)) }
                        Spacer(Modifier.width(7.dp))
                        SmallButton("NO", Face.Red, !talk.busy) { talk.order(AllianceOrder.Answer(a.ref, false)) }
                    }
                }
                else -> Others(talk, v, mine == null)
            }
        }
    }
}

@Composable
private fun Members(c: GameController, talk: CityTalk, v: AllianceView, mine: AllianceCard) {
    if (mine.motto.isNotBlank()) GameText("\u201C${mine.motto}\u201D", color = GoldLight, fontSize = 13.sp, lineHeight = 17.sp)
    GameText(
        "${v.members.size} of ${v.size} rulers · strength ${mine.strength}. Allies don't attack each other, and everybody hears when one of you is attacked.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
    )
    if (v.rank >= AllianceRank.OFFICER && v.members.size < v.size) GameText("To invite a ruler, tap their city on the map.", color = SkyBlue, fontSize = 12.sp)
    Spacer(Modifier.height(4.dp))
    var open by remember { mutableStateOf<String?>(null) }
    for (m in v.members) key(m.ref) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp, rim = if (m.besieger != null) Alarm else if (m.me) Gold else PanelBorderSoft)
                .clickable(enabled = !m.me) { UiSound.click(); open = if (open == m.ref) null else m.ref }.padding(horizontal = 11.dp, vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VectorIcon(if (m.rank == AllianceRank.LEADER) GameIcon.CROWN else if (m.rank == AllianceRank.OFFICER) GameIcon.STAR else GameIcon.SHIELD, color = if (m.rank == AllianceRank.MEMBER) TextDim else GoldLight, size = 18.dp)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GameText(if (m.me) "You" else m.name, fontFamily = GameFont, fontSize = 15.sp, maxLines = 1)
                        if (m.ai) AiTag()
                        if (m.online && !m.me) GameText("online", color = Success, fontSize = 11.sp)
                    }
                    GameText("${m.rank.label} · Keep ${m.keep} · strength ${m.strength}", color = TextDim, fontSize = 11.sp)
                    if (m.besieger != null) GameText("${m.besieger} storms this city!", color = Alarm, fontSize = 12.sp)
                }
                if (!m.me) VectorIcon(GameIcon.CHEVRON_RIGHT, color = TextDim, size = 13.dp)
            }
            if (open == m.ref) MemberActions(c, talk, v, m) { open = null }
        }
    }
}

/** Orders that can't be taken back need a second tap. */
@Composable
private fun SureButton(text: String, sure: String, enabled: Boolean, onClick: () -> Unit) {
    var asked by remember { mutableStateOf(false) }
    SmallButton(if (asked) sure else text, if (asked) Face.Red else Face.Blue, enabled) { if (asked) { asked = false; onClick() } else asked = true }
}

@Composable
private fun MemberActions(c: GameController, talk: CityTalk, v: AllianceView, m: AllianceMember, done: () -> Unit) {
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!m.ai && c.city?.city?.rules?.chat == true) SmallButton("MESSAGE") { c.openChat(ChatRoom.PRIVATE, ChatName(m.ref, m.name)) }
        if (v.rank == AllianceRank.LEADER && !m.ai) {
            if (m.rank == AllianceRank.MEMBER) SmallButton("MAKE OFFICER", enabled = !talk.busy) { done(); talk.order(AllianceOrder.Rank(m.ref, AllianceRank.OFFICER)) }
            else SmallButton("MAKE MEMBER", enabled = !talk.busy) { done(); talk.order(AllianceOrder.Rank(m.ref, AllianceRank.MEMBER)) }
            SureButton("MAKE LEADER", "GIVE UP THE LEAD?", !talk.busy) { done(); talk.order(AllianceOrder.Rank(m.ref, AllianceRank.LEADER)) }
        }
        if (v.rank > m.rank) SureButton("SEND AWAY", "REALLY SEND AWAY?", !talk.busy) { done(); talk.order(AllianceOrder.Expel(m.ref)) }
    }
}

@Composable
private fun MembersFooter(c: GameController, talk: CityTalk, mine: AllianceCard) {
    var leaving by remember(mine.id) { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (c.city?.city?.rules?.chat == true) MenuButton("CHAT", Modifier.weight(1f), primary = true, icon = GameIcon.CHAT) { c.openChat(ChatRoom.ALLIANCE) }
        MenuButton(if (leaving) "REALLY LEAVE?" else "LEAVE", Modifier.weight(1f), danger = leaving, enabled = !talk.busy) { if (leaving) talk.order(AllianceOrder.Leave) else leaving = true }
    }
}

/** All alliances of this world; without an own one they can be joined. */
@Composable
private fun Others(talk: CityTalk, v: AllianceView, free: Boolean) {
    if (free) GameText(
        "Allies don't attack each other, have a chat of their own and hear at once when one of them is attacked.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(bottom = 4.dp),
    )
    if (v.others.isEmpty()) GameText(if (free) "There is no alliance yet. Found the first one!" else "There is no other alliance.", color = GoldLight, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
    for (a in v.others) key(a.id) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp, rim = if (a.invited) Gold else PanelBorderSoft).padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    GameText(a.name, fontFamily = GameFont, fontSize = 16.sp, maxLines = 1)
                    GameText("[${a.tag}]", color = SkyBlue, fontSize = 13.sp)
                }
                GameText("${a.members} of ${v.size} rulers · strength ${a.strength}" + if (a.leader.isNotEmpty()) " · led by ${a.leader}" else "", color = TextDim, fontSize = 11.sp, maxLines = 1)
                if (a.motto.isNotBlank()) GameText("\u201C${a.motto}\u201D", color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 2)
                if (a.invited) GameText("You are invited!", color = GoldLight, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(28.dp).clickable { UiSound.click(); talk.complaint = Complaint(0, a.id, a.name, "${a.name} [${a.tag}] ${a.motto}".trim()) },
                contentAlignment = Alignment.Center,
            ) { GameText("⚑", color = TextDim, fontSize = 15.sp) }
            Spacer(Modifier.width(4.dp))
            if (free) when {
                a.invited -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("JOIN", Face.Green, !talk.busy) { talk.order(AllianceOrder.Join(a.id)) }
                    SmallButton("NO", Face.Red, !talk.busy) { talk.order(AllianceOrder.Forget(a.id)) }
                }
                a.asked -> SmallButton("TAKE BACK", enabled = !talk.busy) { talk.order(AllianceOrder.Forget(a.id)) }
                a.members >= v.size -> GameText("full", color = TextDim, fontSize = 12.sp)
                else -> SmallButton(if (a.open) "JOIN" else "ASK TO JOIN", if (a.open) Face.Green else Face.Blue, !talk.busy) { talk.order(AllianceOrder.Join(a.id)) }
            }
        }
    }
}

@Composable
private fun Founding(talk: CityTalk, city: CityState) {
    var name by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    var motto by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineField(name, { name = it.take(AllianceRules.MAX_NAME) }, "Name, e.g. Iron Wolves", Modifier.weight(1f), KeyboardCapitalization.Words)
        LineField(tag, { tag = it.take(AllianceRules.MAX_TAG).uppercase() }, "Short, e.g. WOLF", Modifier.width(150.dp), KeyboardCapitalization.Characters)
    }
    Spacer(Modifier.height(7.dp))
    LineField(motto, { motto = it.take(AllianceRules.MAX_MOTTO) }, "Motto (if you like)", Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    ToggleRow("Everybody may join without asking", open) { open = it }
    val why = when {
        city.keepLevel < AllianceRules.KEEP -> "You need Keep level ${AllianceRules.KEEP} to found an alliance."
        city.coins < AllianceRules.COINS -> "You need ${AllianceRules.COINS} coins. You have ${city.coins}; victories bring more."
        name.isNotBlank() && AllianceRules.nameError(name) != null -> AllianceRules.nameError(name)
        tag.isNotBlank() && AllianceRules.tagError(tag) != null -> AllianceRules.tagError(tag)
        else -> null
    }
    GameText(why ?: "Costs ${AllianceRules.COINS} coins. The short name stands before the names of all members.", color = if (why != null) Warm else TextDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 5.dp))
    MenuButton("FOUND FOR ${AllianceRules.COINS} COINS", Modifier.fillMaxWidth(), primary = true, enabled = why == null && name.isNotBlank() && tag.isNotBlank() && !talk.busy) {
        talk.order(AllianceOrder.Found(name, tag, motto, open))
    }
}

@Composable
private fun Settings(talk: CityTalk, mine: AllianceCard) {
    var motto by rememberSaveable(mine.motto) { mutableStateOf(mine.motto) }
    var open by rememberSaveable(mine.open) { mutableStateOf(mine.open) }
    GameText("Motto", color = TextDim, fontSize = 12.sp)
    Spacer(Modifier.height(3.dp))
    LineField(motto, { motto = it.take(AllianceRules.MAX_MOTTO) }, "What do you stand for?", Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    ToggleRow("Everybody may join without asking", open) { open = it }
    Spacer(Modifier.height(8.dp))
    MenuButton("SAVE", Modifier.fillMaxWidth(), primary = true, enabled = !talk.busy && (motto.trim() != mine.motto || open != mine.open)) { talk.order(AllianceOrder.Change(motto, open)) }
}
