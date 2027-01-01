package com.marian1x.agesofsiege.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.R
import com.marian1x.agesofsiege.core.Ability
import com.marian1x.agesofsiege.core.Card
import com.marian1x.agesofsiege.core.CardKind
import com.marian1x.agesofsiege.core.Cards
import com.marian1x.agesofsiege.core.Content
import com.marian1x.agesofsiege.core.Era
import com.marian1x.agesofsiege.core.LevelDef
import com.marian1x.agesofsiege.core.PlayerProfile
import com.marian1x.agesofsiege.game.GameController
import com.marian1x.agesofsiege.game.UiSound
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ icons shared by the HUD, the map and the cards

/** Icons rendered from the real 3D models by tools/blender/render_previews.py. */
internal fun buildIconRes(id: String): Int = when (id) {
    "archer" -> R.drawable.ic_build_archer
    "ballista" -> R.drawable.ic_build_ballista
    "catapult" -> R.drawable.ic_build_catapult
    "frost" -> R.drawable.ic_build_frost
    "brazier" -> R.drawable.ic_build_brazier
    "repeater" -> R.drawable.ic_build_repeater
    "banner" -> R.drawable.ic_build_banner
    "spikes" -> R.drawable.ic_build_spikes
    "storm" -> R.drawable.ic_build_storm
    "bombard" -> R.drawable.ic_build_bombard
    "dragon" -> R.drawable.ic_build_dragon
    "wall" -> R.drawable.ic_build_wall
    "house" -> R.drawable.ic_build_house
    "barracks" -> R.drawable.ic_build_barracks
    "lumber" -> R.drawable.ic_build_lumber
    else -> R.drawable.ic_build_quarry
}

private val ageIcons = HashMap<String, ImageBitmap>()

/** Picture of a building or soldier as it looks in [era] (assets/icons, rendered by tools/blender/render_previews.py). */
@Composable
private fun agePainter(key: String, era: Era, medieval: Int): Painter {
    if (era == Era.MEDIEVAL) return painterResource(medieval)
    val name = "${key}_${era.name.lowercase()}"
    val context = LocalContext.current
    val icon = remember(name) {
        ageIcons.getOrPut(name) { context.assets.open("icons/$name.png").use { BitmapFactory.decodeStream(it) }.asImageBitmap() }
    }
    return remember(icon) { BitmapPainter(icon, filterQuality = FilterQuality.Medium) }
}

@Composable
internal fun buildPainter(id: String, era: Era): Painter = agePainter(id, era, buildIconRes(id))

/** Pikemen and militia carry the arms of the time; only the Middle Ages know pikes. */
@Composable
internal fun unitPainter(id: String, era: Era): Painter =
    agePainter(if (id == "bowman" || id == "knight") "unit_$id" else "unit_swordsman", era, unitIcon(id))

internal fun abilityIconRes(a: Ability): Int = when (a) {
    Ability.VOLLEY -> R.drawable.ic_ability_volley
    Ability.REINFORCE -> R.drawable.ic_ability_militia
    Ability.TAR -> R.drawable.ic_ability_tar
    Ability.NOVA -> R.drawable.ic_ability_nova
    Ability.METEOR -> R.drawable.ic_ability_meteor
    Ability.RALLY -> R.drawable.ic_ability_rally
}

internal fun cardIconRes(card: Card): Int = when (card.kind) {
    CardKind.WEAPON -> buildIconRes(card.id)
    CardKind.SKILL -> abilityIconRes(Ability.valueOf(card.id))
    CardKind.TROOP -> unitIcon(card.id)
    CardKind.RELIC -> relicIconRes(com.marian1x.agesofsiege.core.Relic.valueOf(card.id))
}

internal val Card.legendary get() = id == "dragon"

internal fun cardFace(card: Card): Face = when {
    card.legendary || card.kind == CardKind.RELIC -> Face.Gold
    card.kind == CardKind.WEAPON -> Face.Blue
    card.kind == CardKind.SKILL -> Face.Purple
    else -> Face.Green
}

internal fun cardGlow(card: Card): Color = when {
    card.legendary -> Gold
    card.kind == CardKind.RELIC -> SecretColor
    card.kind == CardKind.WEAPON -> Color(0xFF7ED8FF)
    card.kind == CardKind.SKILL -> GloryColor
    else -> Color(0xFF9CF08A)
}

internal fun cardLabel(card: Card): String = if (card.legendary) "LEGENDARY ${card.kind.label.uppercase()}" else card.kind.label.uppercase()

internal fun skyOf(card: Card): Color = when {
    card.legendary -> Color(0xFFB4553A)
    card.kind == CardKind.RELIC -> Color(0xFF6B4FA8)
    card.kind == CardKind.WEAPON -> Color(0xFF58B7F2)
    card.kind == CardKind.SKILL -> Color(0xFF6A4CC2)
    else -> Color(0xFF5DBE7A)
}

/** The one or two numbers a player compares cards by. */
internal fun cardStats(card: Card): String = when (card.kind) {
    CardKind.WEAPON -> {
        val d = Content.tower(card.id)
        when {
            d.isSupport -> "+${(d.auraDamage * 100).toInt()}% damage · +${(d.auraRate * 100).toInt()}% speed nearby"
            d.trap -> "${d.damage.toInt()} damage · on the road"
            else -> "${d.damage.toInt()} damage · range ${"%.1f".format(d.range)}"
        }
    }
    CardKind.SKILL -> "Every ${Ability.valueOf(card.id).cooldown.toInt()} seconds"
    CardKind.TROOP -> Content.unit(card.id).let { "${it.squadSize} soldiers · ${it.hp.toInt()} HP · ${it.damage.toInt()} damage" }
    CardKind.RELIC -> card.relic!!.effect
}

// ------------------------------------------------------------------ one card

/** A collectible card: glossy frame in the colour of its kind, the model in a sunlit window, name and what it does. */
@Composable
internal fun GearCard(card: Card, modifier: Modifier = Modifier, width: Dp = 176.dp, detailed: Boolean = true) {
    val big = width >= 150.dp
    Column(
        modifier
            .width(width)
            .raised(cardFace(card), if (big) 18.dp else 13.dp, if (big) 6.dp else 4.dp)
            .padding(start = if (big) 9.dp else 5.dp, end = if (big) 9.dp else 5.dp, top = if (big) 9.dp else 5.dp, bottom = if (big) 15.dp else 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(width * 0.62f).tray(skyOf(card), if (big) 13.dp else 9.dp, rim = Color(0x99FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    Brush.radialGradient(listOf(Color(0x99FFFFFF), Color.Transparent), radius = size.minDimension * 0.62f),
                    size.minDimension * 0.62f,
                )
            }
            Image(painterResource(cardIconRes(card)), contentDescription = null, modifier = Modifier.size(width * 0.58f))
        }
        Spacer(Modifier.height(if (big) 7.dp else 4.dp))
        GameText(
            card.name, fontFamily = GameFont, fontSize = if (big) 20.sp else 12.sp, lineHeight = if (big) 23.sp else 14.sp,
            textAlign = TextAlign.Center, maxLines = 2,
        )
        if (detailed) {
            Spacer(Modifier.height(3.dp))
            Column(
                Modifier.fillMaxWidth().tray(Color(0xCC1B2050), 9.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GameText(card.description, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(3.dp))
                GameText(cardStats(card), color = GoldLight, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

// ------------------------------------------------------------------ reward line (map, briefing)

/** "First win: Frost Nova" with its icon; ticked off once the card is in the collection. */
@Composable
internal fun RewardRow(level: LevelDef, profile: PlayerProfile, modifier: Modifier = Modifier) {
    val card = Cards.rewardFor(level.id) ?: return
    val owned = profile.owns(card)
    Row(
        modifier
            .fillMaxWidth()
            .tray(PanelCardBg, 10.dp, rim = cardGlow(card).copy(alpha = if (owned) 0.35f else 0.9f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).tray(skyOf(card), 9.dp, rim = Color(0x88FFFFFF)), contentAlignment = Alignment.Center) {
            Image(painterResource(cardIconRes(card)), contentDescription = null, modifier = Modifier.size(36.dp).alpha(if (owned) 0.75f else 1f))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            GameText(
                if (owned) "IN YOUR COLLECTION" else "FIRST WIN UNLOCKS A ${card.kind.label.uppercase()}",
                color = if (owned) TextDim else cardGlow(card), fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
            )
            GameText(card.name, color = if (owned) TextDim else Color.White, fontFamily = GameFont, fontSize = 15.sp, lineHeight = 17.sp)
        }
        if (owned) VectorIcon(GameIcon.CHECK, color = Success, size = 18.dp)
    }
}

// ------------------------------------------------------------------ the reveal

/** Newly won cards. One, two or three are turned over one at a time; a whole stack is dealt out at once. */
@Composable
fun CardReveal(c: GameController) {
    val cards = c.hud.newCards
    if (cards.isEmpty()) return
    if (cards.size > 3) CardStack(c, cards) else CardTurner(c, cards)
}

@Composable
private fun Rays(color: Color, strength: Float, modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "rays").animateFloat(
        0f, 360f, infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "turn",
    )
    Canvas(modifier.fillMaxSize()) {
        val o = center
        val r = size.maxDimension * 0.62f
        rotate(turn, o) {
            for (i in 0 until 12) {
                val a = i / 12f * 2f * PI.toFloat()
                val w = 0.13f
                val p = Path().apply {
                    moveTo(o.x, o.y)
                    lineTo(o.x + cos(a - w) * r, o.y + sin(a - w) * r)
                    lineTo(o.x + cos(a + w) * r, o.y + sin(a + w) * r)
                    close()
                }
                drawPath(p, Brush.radialGradient(listOf(color.copy(alpha = 0.42f * strength), Color.Transparent), o, r))
            }
        }
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.5f * strength), Color.Transparent), o, r * 0.42f), r * 0.42f, o)
    }
}

@Composable
private fun CardTurner(c: GameController, cards: List<Card>) {
    var index by remember(cards) { mutableIntStateOf(0) }
    val card = cards[index.coerceAtMost(cards.size - 1)]
    val flip = remember(cards, index) { Animatable(0f) }
    val punch = remember(cards, index) { Animatable(0.3f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(cards, index) {
        snapshotFlow { c.hud.curtain }.first { it == null }
        delay(if (index == 0) 250 else 60)
        // The fanfare swells for a second and lands on the open card.
        c.audio.play("reveal", 0.95f, minGapMs = 0)
        delay(400)
        c.audio.play("whoosh", 0.4f, rate = 1.1f, minGapMs = 0)
        launch { punch.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
        flip.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        c.audio.haptic(45, 200)
        punch.snapTo(1.12f)
        punch.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
    }
    val open = flip.value > 0.5f
    fun next() {
        if (flip.value < 1f) {
            scope.launch { flip.snapTo(1f) }
            return
        }
        UiSound.click()
        if (index < cards.size - 1) index++ else c.collectCards()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE60B0D24))
            .clickable(remember { MutableInteractionSource() }, indication = null) { next() },
        contentAlignment = Alignment.Center,
    ) {
        Rays(cardGlow(card), ((flip.value - 0.4f) / 0.6f).coerceIn(0f, 1f))
        Row(
            Modifier.safeDrawingPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Box(
                Modifier.graphicsLayer {
                    rotationY = (1f - flip.value) * 180f
                    cameraDistance = 14f * density
                    scaleX = punch.value
                    scaleY = punch.value
                },
            ) {
                if (open) GearCard(card, width = 188.dp)
                else Box(Modifier.width(188.dp).height(250.dp).raised(Face.Panel, 18.dp, 6.dp), contentAlignment = Alignment.Center) {
                    VectorIcon(GameIcon.SWORDS, color = GoldLight, size = 70.dp)
                }
            }
            Column(Modifier.width(230.dp).alpha(((flip.value - 0.6f) / 0.4f).coerceIn(0f, 1f))) {
                GameText("NEW ${cardLabel(card)}", color = cardGlow(card), fontFamily = GameFont, fontSize = 17.sp)
                GameText(
                    card.name.uppercase(), color = GoldLight, fontFamily = GameFont, fontSize = 32.sp, lineHeight = 36.sp,
                    style = TextStyle(shadow = TitleShadow),
                )
                GameText(
                    when (card.kind) {
                        CardKind.WEAPON -> "Take it to any campaign battle, old levels too."
                        CardKind.SKILL -> "Look for it at the bottom right in your next battle."
                        CardKind.TROOP -> "Hire them from the build bar and post them on the road."
                        CardKind.RELIC -> "One relic can go along to every campaign battle. Choose it under ARMY."
                    },
                    color = Color.White, fontSize = 13.sp, lineHeight = 17.sp,
                )
                Spacer(Modifier.height(14.dp))
                MenuButton(
                    if (index < cards.size - 1) "NEXT CARD (${index + 1}/${cards.size})" else "COLLECT",
                    primary = true, icon = GameIcon.CHECK,
                ) { next() }
            }
        }
    }
}

@Composable
private fun CardStack(c: GameController, cards: List<Card>) {
    val scales = remember(cards) { List(cards.size) { Animatable(0f) } }
    LaunchedEffect(cards) {
        snapshotFlow { c.hud.curtain }.first { it == null }
        delay(250)
        for ((i, a) in scales.withIndex()) {
            launch { a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
            c.audio.play("page", 0.5f, rate = 0.9f + 0.03f * i, minGapMs = 0)
            delay(85)
        }
        c.audio.play("achievement", 0.9f, minGapMs = 0)
        c.audio.haptic(45, 200)
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xE60B0D24)).clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Rays(Gold, 0.7f)
        Column(
            Modifier.safeDrawingPadding().padding(10.dp).widthIn(max = 720.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameText(
                "YOUR ARMY GROWS", color = GoldLight, fontFamily = GameFont, fontSize = 28.sp, style = TextStyle(shadow = TitleShadow),
            )
            GameText("The battles you already won have earned you ${cards.size} cards.", color = Color.White, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((i, card) in cards.withIndex()) {
                    GearCard(
                        card, width = 92.dp, detailed = false,
                        modifier = Modifier.scale(scales[i].value.coerceAtLeast(0.01f)).alpha(scales[i].value.coerceIn(0f, 1f)),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            MenuButton("COLLECT ALL", primary = true, icon = GameIcon.CHECK) { c.collectCards() }
        }
    }
}
