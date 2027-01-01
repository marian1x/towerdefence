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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.AllianceOrder
import com.marian1x.agesofsiege.core.ChatLine
import com.marian1x.agesofsiege.core.ChatName
import com.marian1x.agesofsiege.core.ChatRoom
import com.marian1x.agesofsiege.core.ChatRules
import com.marian1x.agesofsiege.core.ChatVoice
import com.marian1x.agesofsiege.game.CityTalk
import com.marian1x.agesofsiege.game.Complaint
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.UiSound
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Pink = Color(0xFFF0ABFC)
private val Green = Color(0xFF7CFC9A)
private val Warm = Color(0xFFFFB070)
private val SkyBlue = Color(0xFF9FD8FF)

/** Opens the chat; the red number counts words for this player and for the alliance. */
@Composable
internal fun ChatButton(c: GameController, size: Dp) {
    val play = c.city ?: return
    if (play.city?.rules?.chat != true) return
    Box {
        RoundButton(icon = GameIcon.CHAT, onClick = { c.openChat() }, actionLabel = "Chat", size = size)
        val n = play.talk.unreadForMe
        if (n > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).raised(Face.Red, 8.dp, 0.dp).padding(horizontal = 5.dp, vertical = 1.dp)) {
            GameText(if (n > 99) "99+" else "$n", fontFamily = GameFont, fontSize = 10.sp)
        }
    }
}

/** What the rulers of this world say to each other. */
@Composable
internal fun ChatDialog(c: GameController) {
    val talk = c.city?.talk ?: return
    val typing = typing()
    val scroll = rememberScrollState()
    val lines = talk.shown()
    val reading = talk.agreed && (talk.room != ChatRoom.PRIVATE || talk.partner != null)
    LaunchedEffect(talk.room, talk.partner?.ref, lines.lastOrNull()?.id, typing, reading) {
        if (!reading) return@LaunchedEffect
        talk.markRead()
        // The new line has to be laid out before the end of the list is known.
        repeat(2) { withFrameNanos { } }
        scroll.scrollTo(scroll.maxValue)
    }
    val rooms = listOfNotNull(ChatRoom.WORLD, ChatRoom.ALLIANCE.takeIf { talk.tag.isNotEmpty() }, ChatRoom.PRIVATE)
    GameDialog(
        "Chat", width = 620, onClose = { c.hud.overlay = Overlay.NONE }, scroll = scroll,
        head = if (!talk.agreed) null else ({
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChipRow(rooms.map { r ->
                    val n = talk.unread(r).takeIf { r != ChatRoom.WORLD && it > 0 }?.let { " · $it" }.orEmpty()
                    when (r) { ChatRoom.WORLD -> "Everybody"; ChatRoom.ALLIANCE -> "[${talk.tag}]"; ChatRoom.PRIVATE -> "Private" } + n
                }, rooms.indexOf(talk.room)) { talk.show(rooms[it]) }
                talk.partner?.takeIf { talk.room == ChatRoom.PRIVATE }?.let {
                    Spacer(Modifier.width(12.dp))
                    GameText("with ${it.name}", color = Pink, fontSize = 14.sp, maxLines = 1)
                }
            }
            Spacer(Modifier.height(7.dp))
        }),
        footer = if (!reading) null else ({ Writing(talk) }),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = if (typing) 40.dp else 190.dp)) {
            when {
                !talk.agreed -> Promise(talk)
                !talk.known -> GameText("Asking the server…", color = TextDim, fontSize = 13.sp)
                talk.room == ChatRoom.PRIVATE && talk.partner == null -> Partners(talk)
                lines.isEmpty() -> GameText(
                    when (talk.room) {
                        ChatRoom.WORLD -> "Nobody has said anything yet. Say hello!"
                        ChatRoom.ALLIANCE -> "Only your alliance can read what is said here."
                        ChatRoom.PRIVATE -> "Only ${talk.partner?.name} can read what you write here."
                    }, color = TextDim, fontSize = 13.sp,
                )
                else -> Lines(c, talk, lines.takeLast(80))
            }
        }
    }
}

/** Before the first word: how people treat each other here. */
@Composable
private fun Promise(talk: CityTalk) {
    GameText("There are real people behind these names. Before you read and write here:", fontSize = 14.sp, lineHeight = 18.sp)
    Spacer(Modifier.height(4.dp))
    for (rule in listOf(
        "Be kind. No insults, no hate, no threats.",
        "No sexual content, no advertising, no links.",
        "Never tell anybody your real name, address, phone number or password.",
        "Tap a line to report it or to block its writer. The keeper of the server reads reports and can silence or ban players.",
    )) Row(Modifier.padding(vertical = 2.dp)) {
        VectorIcon(GameIcon.CHECK, color = Green, size = 15.dp)
        Spacer(Modifier.width(8.dp))
        GameText(rule, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp)
    }
    Spacer(Modifier.height(10.dp))
    MenuButton("I AGREE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK) { talk.agree() }
}

@Composable
private fun Partners(talk: CityTalk) {
    val all = talk.partners()
    if (all.isEmpty()) GameText(
        "No private messages yet. Tap a line in another room, or a city on the map, to write to its ruler.",
        color = TextDim, fontSize = 13.sp, lineHeight = 17.sp,
    )
    for (p in all) {
        val n = talk.unread(ChatRoom.PRIVATE, p.ref)
        val last = talk.lines.lastOrNull { it.room == ChatRoom.PRIVATE && it.with == p.ref }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 10.dp, rim = if (n > 0) Pink else PanelBorderSoft)
                .clickable { UiSound.click(); talk.show(ChatRoom.PRIVATE, p) }.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                GameText(p.name + if (n > 0) " · $n new" else "", fontFamily = GameFont, fontSize = 15.sp, color = if (n > 0) Pink else Color.White, maxLines = 1)
                if (last != null) GameText((if (last.ref == talk.me) "You: " else "") + last.text, color = TextDim, fontSize = 12.sp, maxLines = 1)
            }
            VectorIcon(GameIcon.CHEVRON_RIGHT, color = TextDim, size = 14.dp)
        }
    }
    if (talk.blocked.isNotEmpty()) {
        SectionLabel("You don't hear")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (b in talk.blocked) Row(Modifier.tray(PanelCardBg, 9.dp).padding(start = 10.dp, end = 5.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                GameText(b.name, fontSize = 12.sp, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                SmallButton("UNBLOCK") { talk.block(b.ref, false) }
            }
        }
    }
}

@Composable
private fun Lines(c: GameController, talk: CityTalk, lines: List<ChatLine>) {
    var open by remember(talk.room, talk.partner?.ref) { mutableStateOf<Long?>(null) }
    for (l in lines) key(l.id) {
        if (l.voice == ChatVoice.NEWS) GameText("${l.text} · ${clock(l.ms)}", color = Green, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 2.dp))
        else Said(l, mine = l.ref == talk.me && l.voice == ChatVoice.PLAYER, { open = if (open == l.id) null else l.id }) {
            if (open == l.id) LineActions(c, talk, l) { open = null }
        }
    }
}

@Composable
private fun Said(l: ChatLine, mine: Boolean, onTap: () -> Unit, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(enabled = l.voice == ChatVoice.PLAYER && !mine) { UiSound.click(); onTap() }.padding(vertical = 2.dp)) {
        Text(
            buildAnnotatedString {
                if (l.tag.isNotEmpty() && l.room == ChatRoom.WORLD) withStyle(SpanStyle(color = SkyBlue)) { append("[${l.tag}] ") }
                withStyle(SpanStyle(color = if (l.voice == ChatVoice.KEEPER) GoldLight else if (mine) Color(0xFFB9C4FF) else Pink, fontWeight = FontWeight.Bold)) { append(if (mine) "You" else l.name) }
                append("  ${l.text}")
                withStyle(SpanStyle(color = TextDim, fontSize = 10.sp)) { append("  ${clock(l.ms)}") }
            },
            color = if (l.voice == ChatVoice.KEEPER) GoldLight else Color.White, fontSize = 14.sp, lineHeight = 18.sp,
        )
        actions()
    }
}

@Composable
private fun LineActions(c: GameController, talk: CityTalk, l: ChatLine, done: () -> Unit) {
    FlowRow(Modifier.padding(top = 3.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (l.room != ChatRoom.PRIVATE) SmallButton("MESSAGE") { done(); talk.show(ChatRoom.PRIVATE, ChatName(l.ref, l.name)) }
        if (talk.officer && l.tag != talk.tag) SmallButton("INVITE") { done(); talk.order(AllianceOrder.Invite(l.ref)) }
        SmallButton("BLOCK") {
            done()
            talk.block(l.ref, true)
            c.talkNews("You won't hear ${l.name} any more", 0xFF9FD8FF)
        }
        SmallButton("REPORT", Face.Red) { done(); talk.complaint = Complaint(l.id, l.ref, l.name, l.text) }
    }
}

@Composable
internal fun SmallButton(text: String, face: Face = Face.Blue, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.raised(if (enabled) face else Face.Grey, 8.dp, 2.dp).clickable(enabled = enabled) { UiSound.click(); onClick() }.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
    ) { GameText(text, fontFamily = GameFont, fontSize = 12.sp, maxLines = 1) }
}

/** The line to write in, or why this player can't. */
@Composable
private fun Writing(talk: CityTalk) {
    val closed = talk.closed.takeIf { talk.room != ChatRoom.ALLIANCE || it?.startsWith("You can write as soon") != true }
    if (closed != null) return GameText(closed, color = Warm, fontSize = 13.sp, lineHeight = 17.sp)
    talk.error?.let { GameText(it, color = Warm, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LineField(
            talk.draft, { talk.draft = it.replace('\n', ' ').take(ChatRules.MAX_TEXT) },
            when (talk.room) { ChatRoom.WORLD -> "Say something to everybody"; ChatRoom.ALLIANCE -> "Say something to your alliance"; ChatRoom.PRIVATE -> "Write to ${talk.partner?.name}" },
            Modifier.weight(1f), onSend = talk::say,
        )
        Spacer(Modifier.width(8.dp))
        MenuButton("SEND", primary = true, enabled = talk.draft.isNotBlank() && !talk.sending, onClick = talk::say)
    }
}

/** A low line of text, so it fits above the keyboard of a phone held sideways. */
@Composable
internal fun LineField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    capitals: KeyboardCapitalization = KeyboardCapitalization.Sentences, onSend: (() -> Unit)? = null,
) {
    BasicTextField(
        value, onChange, modifier.tray(PanelCardBg, 10.dp, rim = PanelBorder), singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Gold),
        keyboardOptions = KeyboardOptions(capitalization = capitals, imeAction = if (onSend != null) ImeAction.Send else ImeAction.Done),
        keyboardActions = if (onSend != null) KeyboardActions(onSend = { onSend() }) else KeyboardActions.Default,
        decorationBox = { field ->
            Box(Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
                if (value.isEmpty()) GameText(hint, color = TextDim.copy(alpha = 0.7f), fontSize = 14.sp, maxLines = 1)
                field()
            }
        },
    )
}

/** Tells the keeper of the server what is wrong with a line or a name. */
@Composable
internal fun ReportDialog(talk: CityTalk, what: Complaint) {
    GameDialog("Report ${what.name}", width = 420, onClose = { talk.complaint = null }) {
        GameText("\u201C${what.text}\u201D", color = TextDim, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3)
        SectionLabel("What is wrong with it?")
        for (r in ChatRules.reasons) Box(
            Modifier.fillMaxWidth().padding(vertical = 2.5.dp).tray(PanelCardBg, 9.dp, rim = PanelBorderSoft).clickable { UiSound.click(); talk.report(what, r) }.padding(horizontal = 12.dp, vertical = 8.dp),
        ) { GameText(r, fontSize = 14.sp) }
    }
}

private fun clock(ms: Long): String {
    val now = System.currentTimeMillis()
    return SimpleDateFormat(if (now - ms < 12 * 3_600_000L) "HH:mm" else "d MMM HH:mm", Locale.UK).format(Date(ms))
}
