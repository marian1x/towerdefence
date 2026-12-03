package com.marian1x.agesofsiege.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marian1x.agesofsiege.core.ArmorySkin
import com.marian1x.agesofsiege.core.ArmorySlot
import com.marian1x.agesofsiege.core.ArmoryUpgrade
import com.marian1x.agesofsiege.core.StoryChapter
import com.marian1x.agesofsiege.game.GameController

@Composable
internal fun ArmoryDialog(c: GameController) {
    c.hud.profileVersion
    val profile = c.profile
    var slot by remember { mutableStateOf(ArmorySlot.TOWERS) }
    val shape = RoundedCornerShape(10.dp)
    GameDialog("Royal Armory", width = 515, onClose = c::closeArmory) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(PanelCardBg).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VectorIcon(GameIcon.CROWN, color = GoldLight, size = 21.dp)
            Text("${profile.crownCoins} Crown Coins", fontFamily = GameFont, color = GoldLight, fontSize = 19.sp, lineHeight = 22.sp)
        }
        Text("Win campaign battles and improve your stars to earn Crown Coins.", color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (choice in ArmorySlot.entries) {
                MenuButton(choice.label, Modifier.weight(1f), primary = choice == slot) { slot = choice }
            }
        }
        val upgrade = ArmoryUpgrade.entries.first { it.slot == slot }
        val rank = profile.armoryRank(upgrade)
        val price = upgrade.nextCost(rank)
        SectionLabel("Offline Evolution upgrade")
        ArmoryRow(upgrade.label, "${upgrade.benefit}  ·  Rank $rank/3", Gold) {
            if (price == null) Text("MAX", fontFamily = GameFont, color = Success, fontSize = 11.sp)
            else MenuButton("$price", icon = GameIcon.CROWN, enabled = profile.crownCoins >= price) { c.buyArmoryUpgrade(upgrade) }
        }
        SectionLabel("Skins")
        val equipped = profile.skin(slot)
        ArmoryRow("Original", "Classic faction colors", Color(0xFFA8B5C4)) {
            if (equipped == null) Text("EQUIPPED", fontFamily = GameFont, color = Success, fontSize = 11.sp)
            else MenuButton("EQUIP") { c.equipArmorySkin(slot, null) }
        }
        for (skin in ArmorySkin.entries.filter { it.slot == slot }) {
            Spacer(Modifier.height(5.dp))
            val owned = skin.name in profile.ownedSkins
            ArmoryRow(skin.label, if (owned) "Owned" else "Unlocks and equips this skin", Color(0xFF000000L or skin.color.toLong())) {
                when {
                    skin == equipped -> Text("EQUIPPED", fontFamily = GameFont, color = Success, fontSize = 11.sp)
                    owned -> MenuButton("EQUIP") { c.equipArmorySkin(slot, skin) }
                    else -> MenuButton("${skin.cost}", icon = GameIcon.CROWN, enabled = profile.crownCoins >= skin.cost) {
                        c.equipArmorySkin(slot, skin)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArmoryRow(title: String, description: String, accent: Color, action: @Composable () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(PanelCardBg).border(1.dp, accent.copy(alpha = 0.35f), shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(13.dp).clip(CircleShape).background(accent))
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = GameFont, fontSize = 15.sp, lineHeight = 18.sp, color = Color.White)
            Text(description, fontSize = 11.sp, lineHeight = 14.sp, color = TextDim)
        }
        action()
    }
}

@Composable
internal fun StoryCard(story: StoryChapter, final: Boolean) {
    val shape = RoundedCornerShape(11.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF47372E), PanelCardBg)))
            .border(1.dp, Gold.copy(alpha = 0.5f), shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(if (final) "EPILOGUE" else "AFTER THE BATTLE", color = Gold, fontSize = 10.sp, fontFamily = GameFont)
        Text(story.title, color = GoldLight, fontSize = 19.sp, fontFamily = GameFont)
        Text(story.report, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp)
        Text(story.lead, color = GoldLight, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
