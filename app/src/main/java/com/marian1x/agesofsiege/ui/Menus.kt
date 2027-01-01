package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.BuildConfig
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Campaign
import com.marian1x.agesofsiege.core.CampaignSettings
import com.marian1x.agesofsiege.core.Difficulty
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.RealmPace
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.Overlay
import com.marian1x.agesofsiege.game.Screen
import com.marian1x.agesofsiege.game.UiSound
import com.marian1x.agesofsiege.update.AppUpdater

// ------------------------------------------------------------------ shared building blocks

@Composable
internal fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .raised(if (on) Face.Gold else Face.Panel, 10.dp, 3.dp)
                    .clickable {
                        UiSound.click()
                        onSelect(i)
                    }
                    .padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 8.dp),
            ) {
                GameText(label, fontFamily = GameFont, fontSize = 14.sp, color = Color.White)
            }
        }
    }
}

@Composable
internal fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        GameText(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Gold,
                checkedThumbColor = Color.White,
                uncheckedTrackColor = SteelBottom,
                uncheckedBorderColor = PanelBorderSoft,
            ),
        )
    }
}

/** Volume in four steps: off, low, medium, high. */
@Composable
internal fun VolumeRow(label: String, value: Float, onChange: (Float) -> Unit) {
    val steps = listOf(0f, 0.3f, 0.6f, 1f)
    val current = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - value) } ?: 2
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        GameText(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        ChipRow(listOf("Off", "Low", "Mid", "High"), current) { onChange(steps[it]) }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    GameText(
        text.uppercase(),
        color = GoldLight,
        fontFamily = GameFont,
        fontSize = 13.sp,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 5.dp),
    )
}

@Composable
private fun SettingsCard(title: String, icon: GameIcon, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .tray(PanelCardBg, 12.dp, rim = PanelBorderSoft)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(icon, color = GoldLight, size = 15.dp)
            Spacer(Modifier.width(7.dp))
            GameText(
                title.uppercase(),
                color = GoldLight,
                fontFamily = GameFont,
                fontSize = 13.sp,
                letterSpacing = 0.8.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        content()
    }
}

/** The keyboard is open. On a phone held sideways it leaves less than half of the height. */
@Composable
internal fun typing(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** Room for the bars of the system and the camera, but not for the keyboard: what lies behind a dialog stays where it is. */
@Composable
internal fun Modifier.stillPadding(): Modifier = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

/** Keeps the heading and any primary actions visible while the body scrolls. While somebody types, there is only room for the body. */
@Composable
internal fun GameDialog(
    title: String,
    width: Int = 440,
    onClose: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    /** Stays in place above the part that scrolls. */
    head: (@Composable ColumnScope.() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val slim = typing()
    val enter = remember { Animatable(0f) }
    val leaving = LocalDialogLeaving.current
    LaunchedEffect(leaving) {
        if (leaving) enter.animateTo(0f, tween(DIALOG_OUT_MS, easing = FastOutSlowInEasing))
        else enter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 520f))
    }
    val p = enter.value.coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF0C0D2A).copy(alpha = 0.66f * p))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose?.invoke() }
            .safeDrawingPadding().padding(vertical = if (slim) 3.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Panel(
            modifier = Modifier.graphicsLayer {
                scaleX = 0.9f + 0.1f * enter.value
                scaleY = scaleX
                translationY = (1f - enter.value) * 22.dp.toPx()
                alpha = p
            }
                .widthIn(max = width.dp).fillMaxWidth(0.92f)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            cornerRadius = 18.dp,
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 12.dp)) {
                if (!slim) Row(
                    Modifier.fillMaxWidth().raised(Face.Blue, 12.dp, 3.dp).padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GameText(
                        title, color = Color.White, fontFamily = GameFont, fontSize = 23.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 3.dp),
                    )
                    if (onClose != null) {
                        RoundButton(icon = GameIcon.CLOSE, onClick = onClose, actionLabel = "Close dialog", size = 34.dp, face = Face.Red)
                    }
                }
                if (!slim) {
                    Spacer(Modifier.height(9.dp))
                    head?.invoke(this)
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), content = content)
                if (footer != null) {
                    if (!slim) {
                        Spacer(Modifier.height(8.dp))
                        OrnamentalDivider()
                    }
                    Spacer(Modifier.height(if (slim) 4.dp else 8.dp))
                    footer()
                }
            }
        }
    }
}

// ------------------------------------------------------------------ screens

@Composable
fun MainMenu(c: GameController) {
    c.hud.profileVersion
    val stars = c.profile.totalStars
    val currentLevel = c.profile.currentLevel()
    val playedToday = c.profile.daily.containsKey(c.today())
    val questsReady = c.profile.quests.count { it.done && !it.claimed }
    // The buttons come in one after the other, once the cover over the scene is going.
    val shown = c.sceneReady && (c.hud.curtain == null || c.hud.curtainOpening)

    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(
                0f to Color(0xD61B1F55),
                0.4f to Color(0x9E1B1F55),
                0.66f to Color(0x121B1F55),
                1f to Color(0x001B1F55),
            )
        )
    ) {
        Row(
            Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp).entrance(shown, 2, fromTop = true),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            CommanderPlate(c.profile)
            MenuButton("ARMORY · ${c.profile.crownCoins}", icon = GameIcon.CROWN, onClick = c::openArmory)
            Row(
                Modifier.raised(Face.Purple, 12.dp, 4.dp)
                    .clickable { UiSound.click(); c.hud.overlay = Overlay.PERKS }
                    .padding(start = 11.dp, end = 12.dp, top = 9.dp, bottom = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(GameIcon.GLORY, color = Color(0xFFFFE3FF), size = 19.dp)
                GameText("${c.profile.glory}", fontFamily = GameFont, fontSize = 17.sp)
            }
            RoundButton(icon = GameIcon.SKULL, onClick = { c.openBestiary("raider") }, actionLabel = "Bestiary", size = 44.dp)
            RoundButton(icon = GameIcon.GEAR, onClick = { c.hud.overlay = Overlay.SETTINGS }, actionLabel = "Settings", size = 44.dp)
        }

        GameText(
            "v${BuildConfig.VERSION_NAME}",
            color = Color(0x91FFFFFF), fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(12.dp),
        )

        Column(
            Modifier.fillMaxHeight().safeDrawingPadding()
                .padding(start = 22.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
                .widthIn(max = 430.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            GameTitleEmblem(Modifier.entrance(shown, 0))
            Spacer(Modifier.height(12.dp))
            Box(Modifier.entrance(shown, 1)) { CampaignHeroButton(stars, Levels.all.size * 3, currentLevel) { c.enterCampaign() } }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.entrance(shown, 2), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction(
                    "Offline Evolution", R.drawable.ic_build_house, Face.Purple, Modifier.weight(1.25f),
                    subtitle = if (c.hasSave) "Continue · ${c.hud.era.shortLabel}" else "Found a realm",
                ) {
                    if (c.hasSave) c.continueGame() else c.hud.overlay = Overlay.NEW_GAME
                }
                HomeAction("Online City", R.drawable.ic_build_barracks, Face.Purple, Modifier.weight(1f), subtitle = "Grows while you're away") {
                    c.openCity()
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.entrance(shown, 3), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction("Play with Friends", R.drawable.ic_unit_knight, Face.Blue, Modifier.weight(1.25f), subtitle = "Co-op, Race & Realm") {
                    c.hud.overlay = Overlay.MULTIPLAYER
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.entrance(shown, 4), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction(
                    "Daily & Weekly", R.drawable.ic_enemy_warlord, Face.Panel, Modifier.weight(1.25f),
                    subtitle = if (playedToday) "Daily done · Gauntlet open" else "Daily · Weekly Gauntlet",
                ) { c.hud.overlay = Overlay.DAILY }
                HomeAction(
                    "Quests", R.drawable.ic_ability_volley, Face.Panel, Modifier.weight(1f),
                    subtitle = if (questsReady > 0) "$questsReady ready to claim" else "New every day",
                ) { c.hud.overlay = Overlay.QUESTS }
            }

            if (updateWaiting || AppUpdater.availableRelease != null) {
                Spacer(Modifier.height(10.dp))
                UpdateCard()
            }
        }
    }
}

/** Menu card: a colored face with a picture from the game standing on it. */
@Composable
private fun HomeAction(
    title: String,
    art: Int,
    face: Face,
    modifier: Modifier,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier.scale(if (pressed) 0.97f else 1f).raised(face, 12.dp, 4.dp, pressed)
            .clickable(interactionSource = interaction, indication = null) { UiSound.click(); onClick() }
            .heightIn(min = 54.dp).padding(start = 5.dp, end = 8.dp, top = 3.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(art), contentDescription = null, modifier = Modifier.size(44.dp), contentScale = ContentScale.Fit)
        Column {
            GameText(title, color = Color.White, fontFamily = GameFont, fontSize = 15.sp, lineHeight = 18.sp, maxLines = 1)
            if (subtitle != null) {
                GameText(subtitle, color = Color(0xFFEDF0FF), fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CampaignHeroButton(stars: Int, maxStars: Int, nextLevel: LevelDef, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier.fillMaxWidth().scale(if (pressed) 0.98f else 1f).raised(Face.Gold, 16.dp, 5.dp, pressed)
            .clickable(interactionSource = interaction, indication = null) { UiSound.click(); onClick() }
            .padding(bottom = 5.dp),
    ) {
        Image(
            painterResource(enemyPortraitRes(nextLevel.boss ?: nextLevel.enemyIds.last())),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, top = 3.dp).size(98.dp),
            contentScale = ContentScale.Fit,
        )
        Column(Modifier.fillMaxWidth().padding(start = 15.dp, end = 112.dp, top = 9.dp, bottom = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VectorIcon(GameIcon.SWORDS, color = Color.White, size = 25.dp)
                GameText("Campaign", fontFamily = GameFont, fontSize = 30.sp, lineHeight = 34.sp)
            }
            GameText(
                "${nextLevel.id} · ${nextLevel.name}", color = InkDark, fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VectorIcon(GameIcon.STAR, color = GoldLight, size = 19.dp)
                GameText("$stars/$maxStars", fontFamily = GameFont, fontSize = 14.sp)
                GameBar(stars.toFloat() / maxStars.coerceAtLeast(1), Face.Green, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun NewGamePanel(c: GameController) {
    val current = c.hud.settings
    var name by remember { mutableStateOf(current.lordName) }
    var difficulty by remember { mutableStateOf(current.difficulty) }
    var tempo by remember { mutableStateOf(current.tempo) }
    var lords by remember { mutableIntStateOf(current.lords) }
    val back = { c.hud.overlay = if (c.hud.screen == Screen.MENU) Overlay.NONE else Overlay.PAUSE }
    GameDialog("Offline Evolution vs AI", onClose = back) {
        GameText(
            "Evolve from a Medieval fortress to a Cyberpunk megacity and launch The Orbital Ark to conquer new Galaxies. 100% offline: time only runs while you play.",
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
        )
        SectionLabel("Your commander name")
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Gold, unfocusedBorderColor = PanelBorderSoft, cursorColor = Gold,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        SectionLabel("AI lords")
        ChipRow((1..Campaign.MAX_LORDS).map { "$it" }, lords - 1) { lords = it + 1 }
        GameText(
            if (lords == 1) "One rival lord on the other side of the realm."
            else "$lords lords, each with a capital and a temper of their own. They want your land, and each other's.",
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
        )
        SectionLabel("Difficulty")
        ChipRow(Difficulty.entries.map { it.label }, difficulty.ordinal) { difficulty = Difficulty.entries[it] }
        GameText(
            when (difficulty) {
                Difficulty.EASY -> "The lords think slowly, make mistakes and leave your outposts alone."
                Difficulty.NORMAL -> "The lords watch your army, raid when it is away and want your outposts."
                Difficulty.HARD -> "The lords play like good players: no mistakes, raids at the worst moment, they learn from every defeat and race you to the Ark."
            },
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
        )
        SectionLabel("Game pace")
        ChipRow(RealmPace.entries.map { it.label }, tempo.ordinal) { tempo = RealmPace.entries[it] }
        GameText(
            "To the Orbital Ark: ${tempo.estimate}" + (if (tempo.hours > 1) ", around ${tempo.hours} hours of play" else "") + ". " +
                (if (tempo.works > 1) "Every age is built in ${tempo.works} great works, and raiders grow stronger more slowly. " else "") +
                "The pace can't be changed later.",
            color = TextDim, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (c.hasSave) {
            GameText("Starting a new realm replaces your current game.", color = Color(0xFFFFB070), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("CANCEL", Modifier.weight(1f)) { back() }
            MenuButton("START", Modifier.weight(1f), primary = true, icon = GameIcon.PLAY) {
                c.newGame(CampaignSettings(name.ifBlank { "Lord of the Keep" }, difficulty, tempo = tempo, lords = lords))
            }
        }
    }
}

@Composable
internal fun QuickAudioStrip(c: GameController) {
    val prefs = c.prefs
    val sfxOn = prefs.sfxVolume > 0.01f
    val musicOn = prefs.musicVolume > 0.01f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .weight(1f)
                .tray(if (sfxOn) PanelCardBg else Color(0x662A1618), 10.dp, rim = if (sfxOn) PanelBorder else Danger.copy(alpha = 0.5f))
                .clickable {
                    prefs.sfxVolume = if (sfxOn) 0f else 0.8f
                    c.applyPrefs()
                    if (!sfxOn) UiSound.click()
                }
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameText(if (sfxOn) "SFX: ON" else "SFX: OFF", fontFamily = GameFont, fontSize = 12.sp, color = if (sfxOn) GoldLight else TextDim)
        }
        Row(
            Modifier
                .weight(1f)
                .tray(if (musicOn) PanelCardBg else Color(0x662A1618), 10.dp, rim = if (musicOn) PanelBorder else Danger.copy(alpha = 0.5f))
                .clickable {
                    UiSound.click()
                    prefs.musicVolume = if (musicOn) 0f else 0.45f
                    c.applyPrefs()
                }
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameText(if (musicOn) "MUSIC: ON" else "MUSIC: OFF", fontFamily = GameFont, fontSize = 12.sp, color = if (musicOn) GoldLight else TextDim)
        }
    }
}

@Composable
fun PauseMenu(c: GameController) {
    GameDialog(if (c.inMatch) "Match Menu" else "Paused", width = 350, onClose = { c.hud.overlay = Overlay.NONE }) {
        val battle = c.battle
        if (battle != null) {
            GameText("${battle.level.name} · ${battle.mode.label}", color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            QuickAudioStrip(c)
            Spacer(Modifier.height(10.dp))
            MenuButton("RESUME", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.PLAY) { c.hud.overlay = Overlay.NONE }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuButton("FOES", Modifier.weight(1f), icon = GameIcon.SKULL) {
                    c.openBestiary(battle.level.enemyIds.firstOrNull() ?: "raider")
                }
                MenuButton("SETTINGS", Modifier.weight(1f), icon = GameIcon.GEAR) { c.hud.overlay = Overlay.SETTINGS }
            }
            Spacer(Modifier.height(8.dp))
            if (battle.race == null && battle.coop == null) {
                MenuButton("RESTART BATTLE", Modifier.fillMaxWidth(), danger = true) { c.retryBattle() }
                Spacer(Modifier.height(8.dp))
            } else if (c.inMatch) {
                GameText("The battle keeps running while this menu is open.", color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
            }
            val leave = when {
                battle.race != null -> "LEAVE RACE"
                battle.coop != null -> "LEAVE BATTLE"
                else -> "RETREAT"
            }
            MenuButton(leave, Modifier.fillMaxWidth(), icon = GameIcon.BACK) { c.leaveBattle() }
            return@GameDialog
        }
        GameText("${c.hud.settings.lordName} · ${c.hud.settings.difficulty.label} · ${if (c.inMatch) c.hud.settings.pace.label else c.hud.settings.tempo.label} pace", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        QuickAudioStrip(c)
        Spacer(Modifier.height(10.dp))
        MenuButton("RESUME", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.PLAY) { c.hud.overlay = Overlay.NONE }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MenuButton("FOES", Modifier.weight(1f), icon = GameIcon.SKULL) { c.openBestiary("raider") }
            MenuButton("SETTINGS", Modifier.weight(1f), icon = GameIcon.GEAR) { c.hud.overlay = Overlay.SETTINGS }
        }
        Spacer(Modifier.height(8.dp))
        if (c.inMatch) {
            GameText("The match keeps running while this menu is open.", color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            MenuButton("LEAVE MATCH", Modifier.fillMaxWidth(), danger = true) { c.leaveMatch() }
        } else {
            MenuButton("START A NEW WORLD", Modifier.fillMaxWidth(), danger = true) { c.hud.overlay = Overlay.CONFIRM_RESTART }
            Spacer(Modifier.height(8.dp))
            MenuButton("MAIN MENU", Modifier.fillMaxWidth(), icon = GameIcon.BACK) { c.toMainMenu() }
        }
    }
}

@Composable
fun ConfirmRestart(c: GameController) {
    GameDialog("Restart Realm?", width = 380, onClose = { c.hud.overlay = Overlay.PAUSE }) {
        GameText("Your base, army and world progress will be lost. You can pick new settings next.", color = Color.White, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("BACK", Modifier.weight(1f)) { c.hud.overlay = Overlay.PAUSE }
            MenuButton("RESTART", Modifier.weight(1f), danger = true) { c.hud.overlay = Overlay.NEW_GAME }
        }
    }
}

@Composable
fun SettingsPanel(c: GameController) {
    val prefs = c.prefs
    val s = c.hud.settings
    val back = { c.hud.overlay = if (c.hud.screen == Screen.MENU) Overlay.NONE else Overlay.PAUSE }
    GameDialog("Settings", width = 480, onClose = back) {
        SettingsCard("Graphics", GameIcon.BOLT) {
            ChipRow(listOf("High quality", "Battery saver"), if (prefs.highQuality) 0 else 1) {
                prefs.highQuality = it == 0
                c.applyPrefs()
            }
            GameText("Battery saver turns off dynamic lights, ambient occlusion, bloom and anti-aliasing.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
        }
        SettingsCard("Audio & Haptics", GameIcon.FLAME) {
            VolumeRow("Effects", prefs.sfxVolume) { prefs.sfxVolume = it; c.applyPrefs() }
            VolumeRow("Music", prefs.musicVolume) { prefs.musicVolume = it; c.applyPrefs() }
            ToggleRow("Vibration", prefs.haptics) { prefs.haptics = it; c.applyPrefs() }
        }
        SettingsCard("Gameplay", GameIcon.SWORDS) {
            ToggleRow("Show damage numbers and coins", prefs.damageNumbers) { prefs.damageNumbers = it; c.applyPrefs() }
            ToggleRow("Camera shake", prefs.cameraShake) { prefs.cameraShake = it; c.applyPrefs() }
            if (c.profile.tutorialDone && !c.inMatch && c.city == null) {
                Spacer(Modifier.height(6.dp))
                MenuButton("REPLAY TUTORIAL (1-1)", Modifier.fillMaxWidth(), icon = GameIcon.PLAY) {
                    c.replayTutorial()
                }
            }
        }
        SettingsCard("Profile & Realm", GameIcon.CROWN) {
            GameText("Commander / Leaderboard name", color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            var name by remember { mutableStateOf(c.playerName()) }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(18); c.setPlayerName(name) }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Gold, unfocusedBorderColor = PanelBorderSoft, cursorColor = Gold,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (c.hud.screen != Screen.MENU && !c.inMatch && !c.hud.inBattle && c.city == null) {
                Spacer(Modifier.height(10.dp))
                GameText("Difficulty", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                ChipRow(Difficulty.entries.map { it.label }, s.difficulty.ordinal) { c.updateCampaignSettings(s.copy(difficulty = Difficulty.entries[it])) }
            }
            UpdateSettingsSection()
        }
        Spacer(Modifier.height(6.dp))
        GameText("Art: Kenney (CC0) · Sky: Poly Haven (CC0) · Font: Lilita One (OFL)", color = TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))
        MenuButton("DONE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK) { back() }
    }
}
