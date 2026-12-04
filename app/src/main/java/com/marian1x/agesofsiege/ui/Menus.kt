package com.marian1x.agesofsiege.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.BuildConfig
import com.marian1x.agesofsiege.core.CampaignSettings
import com.marian1x.agesofsiege.core.Difficulty
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.Levels
import com.marian1x.agesofsiege.core.Pace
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
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .clip(shape)
                    .background(
                        if (on) Brush.verticalGradient(listOf(GoldLight, Gold))
                        else Brush.verticalGradient(listOf(SteelTop, SteelBottom))
                    )
                    .border(1.dp, if (on) Color(0xFFFFF2C2) else PanelBorderSoft, shape)
                    .clickable {
                        UiSound.click()
                        onSelect(i)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    label,
                    fontFamily = GameFont,
                    fontSize = 14.sp,
                    color = if (on) InkDark else Color.White,
                )
            }
        }
    }
}

@Composable
internal fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = value, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Gold,
                checkedThumbColor = InkDark,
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
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        ChipRow(listOf("Off", "Low", "Mid", "High"), current) { onChange(steps[it]) }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = Gold.copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 5.dp),
    )
}

@Composable
private fun SettingsCard(title: String, icon: GameIcon, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(PanelCardBg)
            .border(1.dp, PanelBorderSoft, RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            VectorIcon(icon, color = GoldLight, size = 15.dp)
            Spacer(Modifier.width(7.dp))
            Text(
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

/** Keeps the heading and any primary actions visible while the body scrolls. */
@Composable
internal fun GameDialog(
    title: String,
    width: Int = 440,
    onClose: (() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(170, easing = FastOutSlowInEasing)) }
    val p = enter.value
    Box(
        Modifier.fillMaxSize()
            .background(Color(0xFF090D16).copy(alpha = 0.73f * p))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose?.invoke() }
            .safeDrawingPadding().padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Panel(
            modifier = Modifier.scale(0.97f + 0.03f * p).alpha(p)
                .widthIn(max = width.dp).fillMaxWidth(0.92f)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            accent = Gold.copy(alpha = 0.75f),
            cornerRadius = 16.dp,
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title, color = GoldLight, fontFamily = GameFont, fontSize = 23.sp,
                        style = TextStyle(shadow = TitleShadow), modifier = Modifier.weight(1f),
                    )
                    if (onClose != null) {
                        RoundButton(icon = GameIcon.CLOSE, onClick = onClose, actionLabel = "Close dialog", size = 34.dp)
                    }
                }
                Spacer(Modifier.height(7.dp))
                OrnamentalDivider()
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
                if (footer != null) {
                    Spacer(Modifier.height(8.dp))
                    OrnamentalDivider()
                    Spacer(Modifier.height(8.dp))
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

    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(
                0f to Color(0xF40C111A),
                0.42f to Color(0xDB0C111A),
                0.73f to Color(0x390C111A),
                1f to Color(0x100C111A),
            )
        )
    ) {
        Row(
            Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            MenuButton("ARMORY · ${c.profile.crownCoins}", icon = GameIcon.CROWN, onClick = c::openArmory)
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier.clip(shape).background(GloryBg).border(1.dp, GloryColor.copy(alpha = 0.44f), shape)
                    .clickable { UiSound.click(); c.hud.overlay = Overlay.PERKS }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VectorIcon(GameIcon.GLORY, color = GloryColor, size = 14.dp)
                Text("${c.profile.glory}", fontFamily = GameFont, fontSize = 15.sp, color = GloryColor)
            }
            RoundButton(icon = GameIcon.SKULL, onClick = { c.openBestiary("raider") }, actionLabel = "Bestiary", size = 36.dp)
            RoundButton(icon = GameIcon.GEAR, onClick = { c.hud.overlay = Overlay.SETTINGS }, actionLabel = "Settings", size = 36.dp)
        }

        Text(
            "v${BuildConfig.VERSION_NAME}",
            color = Color(0x91FFFFFF), fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(12.dp),
        )

        Column(
            Modifier.fillMaxHeight().safeDrawingPadding()
                .padding(start = 25.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)
                .widthIn(max = 400.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            GameTitleEmblem()
            Spacer(Modifier.height(15.dp))
            CampaignHeroButton(stars, Levels.all.size * 3, currentLevel) { c.enterCampaign() }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction(
                    "Offline Evolution", GameIcon.CROWN, Modifier.weight(1.25f),
                    subtitle = if (c.hasSave) "Continue · ${c.hud.era.shortLabel}" else "Found a realm",
                ) {
                    if (c.hasSave) c.continueGame() else c.hud.overlay = Overlay.NEW_GAME
                }
                HomeAction("Arcade", GameIcon.FLAME, Modifier.weight(1f), subtitle = "Three short games") {
                    c.hud.overlay = Overlay.ARCADE
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction("Play with Friends", GameIcon.USERS, Modifier.weight(1.25f), subtitle = "Co-op, Race & Realm") {
                    c.hud.overlay = Overlay.MULTIPLAYER
                }
                if (c.hasSave) {
                    HomeAction("New World", GameIcon.COMPASS, Modifier.weight(1f), subtitle = "Start a realm") {
                        c.hud.overlay = Overlay.NEW_GAME
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HomeAction(
                    "Daily & Weekly", GameIcon.CALENDAR, Modifier.weight(1.25f),
                    subtitle = if (playedToday) "Daily done · Gauntlet open" else "Daily · Weekly Gauntlet",
                ) { c.hud.overlay = Overlay.DAILY }
                HomeAction(
                    "Quests", GameIcon.SCROLL, Modifier.weight(1f),
                    subtitle = if (questsReady > 0) "$questsReady ready to claim" else null,
                ) { c.hud.overlay = Overlay.QUESTS }
            }

            if (updateWaiting || AppUpdater.availableRelease != null) {
                Spacer(Modifier.height(10.dp))
                UpdateCard()
            }
        }
    }
}

@Composable
private fun HomeAction(
    title: String,
    icon: GameIcon,
    modifier: Modifier,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Row(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF42A3443), Color(0xF018202C))))
            .border(1.dp, Color(0xFF49515A), shape)
            .clickable { UiSound.click(); onClick() }
            .heightIn(min = 45.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VectorIcon(icon, color = GoldLight, size = 16.dp)
        Column {
            Text(title, color = Color.White, fontFamily = GameFont, fontSize = 14.sp, lineHeight = 16.sp)
            if (subtitle != null) {
                Text(subtitle, color = TextDim, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CampaignHeroButton(stars: Int, maxStars: Int, nextLevel: LevelDef, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val progress = (stars.toFloat() / maxStars.coerceAtLeast(1)).coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF302D2A), Color(0xFF524037), Color(0xFF342730))))
            .border(1.dp, Gold.copy(alpha = 0.78f), shape)
            .clickable { UiSound.click(); onClick() },
    ) {
        Image(
            painterResource(enemyPortraitRes(nextLevel.boss ?: nextLevel.enemyIds.last())),
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 15.dp).size(95.dp).alpha(0.84f),
            contentScale = ContentScale.Fit,
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(0f to Color(0x71131015), 0.5f to Color(0x32131015), 1f to Color.Transparent),
            ),
        )
        Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 95.dp, top = 10.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 17.dp)
                Text("Campaign", color = GoldLight, fontFamily = GameFont, fontSize = 25.sp, lineHeight = 28.sp)
            }
            Text(
                "${nextLevel.id} · ${nextLevel.name}",
                fontSize = 12.sp, lineHeight = 15.sp, color = Color(0xFFFFE9CF),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VectorIcon(GameIcon.STAR, color = Gold, size = 12.dp)
                Text("$stars / $maxStars", color = GoldLight, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color(0x50594A44))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Gold))
                }
            }
        }
        VectorIcon(GameIcon.CHEVRON_RIGHT, color = GoldLight, size = 13.dp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
    }
}

@Composable
fun NewGamePanel(c: GameController) {
    val current = c.hud.settings
    var name by remember { mutableStateOf(current.lordName) }
    var difficulty by remember { mutableStateOf(current.difficulty) }
    var pace by remember { mutableStateOf(current.pace) }
    val back = { c.hud.overlay = if (c.hud.screen == Screen.MENU) Overlay.NONE else Overlay.PAUSE }
    GameDialog("Offline Evolution vs AI", onClose = back) {
        Text(
            "Evolve from a Medieval fortress to a Cyberpunk megacity and launch The Orbital Ark to conquer new Galaxies. 100% offline — time pauses whenever you close the app.",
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
        SectionLabel("Difficulty")
        ChipRow(Difficulty.entries.map { it.label }, difficulty.ordinal) { difficulty = Difficulty.entries[it] }
        SectionLabel("Game pace")
        ChipRow(Pace.entries.map { it.label }, pace.ordinal) { pace = Pace.entries[it] }
        Text(
            "Pace speeds up production, marches and how fast your rival grows. Time is paused while the game is closed.",
            color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (c.hasSave) {
            Text("Starting a new realm replaces your current game.", color = Color(0xFFFFB070), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuButton("CANCEL", Modifier.weight(1f)) { back() }
            MenuButton("START", Modifier.weight(1f), primary = true, icon = GameIcon.PLAY) {
                c.newGame(CampaignSettings(name.ifBlank { "Lord of the Keep" }, difficulty, pace))
            }
        }
    }
}

@Composable
private fun QuickAudioStrip(c: GameController) {
    val prefs = c.prefs
    val sfxOn = prefs.sfxVolume > 0.01f
    val musicOn = prefs.musicVolume > 0.01f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val pillShape = RoundedCornerShape(10.dp)
        Row(
            Modifier
                .weight(1f)
                .clip(pillShape)
                .background(if (sfxOn) PanelCardBg else Color(0x662A1618))
                .border(1.dp, if (sfxOn) PanelBorder else Danger.copy(alpha = 0.5f), pillShape)
                .clickable {
                    prefs.sfxVolume = if (sfxOn) 0f else 0.8f
                    c.applyPrefs()
                    if (!sfxOn) UiSound.click()
                }
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (sfxOn) "SFX: ON" else "SFX: OFF", fontFamily = GameFont, fontSize = 12.sp, color = if (sfxOn) GoldLight else TextDim)
        }
        Row(
            Modifier
                .weight(1f)
                .clip(pillShape)
                .background(if (musicOn) PanelCardBg else Color(0x662A1618))
                .border(1.dp, if (musicOn) PanelBorder else Danger.copy(alpha = 0.5f), pillShape)
                .clickable {
                    UiSound.click()
                    prefs.musicVolume = if (musicOn) 0f else 0.45f
                    c.applyPrefs()
                }
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (musicOn) "MUSIC: ON" else "MUSIC: OFF", fontFamily = GameFont, fontSize = 12.sp, color = if (musicOn) GoldLight else TextDim)
        }
    }
}

@Composable
fun PauseMenu(c: GameController) {
    GameDialog(if (c.inMatch) "Match Menu" else "Paused", width = 350, onClose = { c.hud.overlay = Overlay.NONE }) {
        val battle = c.battle
        if (battle != null) {
            Text("${battle.level.name} · ${battle.mode.label}", color = TextDim, fontSize = 13.sp)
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
                Text("The battle keeps running while this menu is open.", color = TextDim, fontSize = 12.sp)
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
        Text("${c.hud.settings.lordName} · ${c.hud.settings.difficulty.label} · ${c.hud.settings.pace.label} pace", color = TextDim, fontSize = 13.sp)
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
            Text("The match keeps running while this menu is open.", color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            MenuButton("LEAVE MATCH", Modifier.fillMaxWidth(), danger = true) { c.leaveMatch() }
        } else {
            MenuButton("RESTART", Modifier.fillMaxWidth(), danger = true) { c.hud.overlay = Overlay.CONFIRM_RESTART }
            Spacer(Modifier.height(8.dp))
            MenuButton("MAIN MENU", Modifier.fillMaxWidth(), icon = GameIcon.BACK) { c.toMainMenu() }
        }
    }
}

@Composable
fun ConfirmRestart(c: GameController) {
    GameDialog("Restart Realm?", width = 380, onClose = { c.hud.overlay = Overlay.PAUSE }) {
        Text("Your base, army and world progress will be lost. You can pick new settings next.", color = Color.White, fontSize = 15.sp)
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
            Text("Battery saver turns off dynamic lights, ambient occlusion, bloom and anti-aliasing.", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
        }
        SettingsCard("Audio & Haptics", GameIcon.FLAME) {
            VolumeRow("Effects", prefs.sfxVolume) { prefs.sfxVolume = it; c.applyPrefs() }
            VolumeRow("Music", prefs.musicVolume) { prefs.musicVolume = it; c.applyPrefs() }
            ToggleRow("Vibration", prefs.haptics) { prefs.haptics = it; c.applyPrefs() }
        }
        SettingsCard("Gameplay", GameIcon.SWORDS) {
            ToggleRow("Show damage numbers and coins", prefs.damageNumbers) { prefs.damageNumbers = it; c.applyPrefs() }
            ToggleRow("Camera shake", prefs.cameraShake) { prefs.cameraShake = it; c.applyPrefs() }
            if (c.profile.tutorialDone && !c.inMatch) {
                Spacer(Modifier.height(6.dp))
                MenuButton("REPLAY TUTORIAL (1-1)", Modifier.fillMaxWidth(), icon = GameIcon.PLAY) {
                    c.replayTutorial()
                }
            }
        }
        SettingsCard("Profile & Realm", GameIcon.CROWN) {
            Text("Commander / Leaderboard name", color = TextDim, fontSize = 12.sp)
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
            if (c.hud.screen != Screen.MENU && !c.inMatch && !c.hud.inBattle) {
                Spacer(Modifier.height(10.dp))
                Text("Game pace", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                ChipRow(Pace.entries.map { it.label }, s.pace.ordinal) { c.updateCampaignSettings(s.copy(pace = Pace.entries[it])) }
                Spacer(Modifier.height(8.dp))
                Text("Difficulty", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                ChipRow(Difficulty.entries.map { it.label }, s.difficulty.ordinal) { c.updateCampaignSettings(s.copy(difficulty = Difficulty.entries[it])) }
            }
            UpdateSettingsSection()
        }
        Spacer(Modifier.height(6.dp))
        Text("Art: Kenney (CC0) · Sky: Poly Haven (CC0) · Font: Lilita One (OFL)", color = TextDim, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))
        MenuButton("DONE", Modifier.fillMaxWidth(), primary = true, icon = GameIcon.CHECK) { back() }
    }
}
