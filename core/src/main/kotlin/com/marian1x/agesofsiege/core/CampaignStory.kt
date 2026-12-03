package com.marian1x.agesofsiege.core

data class StoryChapter(val title: String, val report: String, val lead: String)

object CampaignStory {
    const val PROLOGUE = "A bell rings at Border Watch. What should have been an ordinary grain convoy is late, and the smoke above the road is moving against the wind."

    private val chapters = mapOf(
        "1-1" to StoryChapter("The missing convoy",
            "At dawn, a miller slips through the gate with a torn wagon manifest. The raiders ignored the grain and took every road map they could find.",
            "Follow the wheel tracks down Old Mill Road before they reach the farms."),
        "1-2" to StoryChapter("Stones in the sacks",
            "You find the mill wagons loaded with slingstones. The miller recognizes the initials on the sacks. They belong to the reeve of Hilltop Fields.",
            "Get to Hilltop before the raiders can fire the first harvest."),
        "1-3" to StoryChapter("Two crossings",
            "The reeve survives. From the hill she counts two columns moving along opposite riverbanks. Both carry the same red pennant.",
            "Hold both fords at Riverford and keep the evacuation road open."),
        "1-4" to StoryChapter("The empty bridge",
            "The last refugee wagon makes it across. A rider falls in the shallows, and his dispatch names the column you defeated as a diversion.",
            "The larger force is already marching on the Shield Wall."),
        "1-5" to StoryChapter("A price for the valley",
            "The Shield Wall stands. A captured quartermaster says the Warlord promised winter grain from behind the northern pass. He needs the whole valley to pay that debt.",
            "Break his raid before he can gather the scattered bands."),
        "1-6" to StoryChapter("Tracks into the snow",
            "The Warlord's banner comes down over Greenvale. In the baggage train, you find a ledger marked with a frost-blue seal and a list of unpaid shipments.",
            "Carry the ledger to Snowbound Gate and find who paid for the siege."),
        "2-1" to StoryChapter("The runners on the lake",
            "The gate warden recognizes the seal. She saw sledges bearing it cross the lake at night, outside the toll road.",
            "Cut off the sledges across Frozen Lake before the cargo disappears."),
        "2-2" to StoryChapter("Glass under the ice",
            "The sledges carry blue glass bells packed in hay. One rings without being touched, and a chain of answering notes comes down from the ridge.",
            "Follow the answering bells to the Shaman's Circle."),
        "2-3" to StoryChapter("A warning, not a prayer",
            "You silence the circle. An apprentice shows you how the bells signal attacks through a blizzard. The next signal is already on its way.",
            "Keep the lanterns burning through the Night Siege so relief can find you."),
        "2-4" to StoryChapter("A borrowed spring",
            "The lanterns last until morning. A scout brings word that the besiegers are digging under a hanging snowfield to bury the pass.",
            "Reach Avalanche Ridge before the road is lost for the season."),
        "2-5" to StoryChapter("What the snow preserved",
            "In the collapsed trench you find orders tied inside a waxed tube. The Ice Warlord is holding the southern grain ships until he gets his bells back.",
            "Take the Ice Warlord's stronghold and free the ships."),
        "2-6" to StoryChapter("Smoke south of the pass",
            "The last bell breaks and the pass opens. The freed pilots report empty docks below and families fleeing inland from a red-lit marsh.",
            "Take Bog Road into the Ashen Marches. Someone is burning the harvest ahead of you."),
        "3-1" to StoryChapter("The levee road",
            "A ferryman leads the refugees across as your towers hold the levee. He says the raiders are cutting the ditch gates to trap the farms between fire and water.",
            "Reach the Burning Farms while there is still a harvest to save."),
        "3-2" to StoryChapter("Shadows over the barns",
            "You save the seed barn. Above it, raiders on gliders mark the roofs with lamps for a larger attack on the supply road.",
            "Hold the high ground at Sky Raid and keep the wagons moving."),
        "3-3" to StoryChapter("The signal ledger",
            "A downed glider carries a map with four colored doors. An Ashford mason recognizes the marks as access gates into the city.",
            "Defend the Four Gates before the King's columns meet."),
        "3-4" to StoryChapter("The city bell",
            "At the fourth gate, the mason rings Ashford's old warning bell. It answers from inside the city, where the defenders are still holding.",
            "Open the supply route before the Siege of Ashford closes it for good."),
        "3-5" to StoryChapter("The King's last levy",
            "The siege breaks and the grain wagons roll in. Captured orders show where the Marauder King is gathering the survivors for one final march.",
            "Stand between the King and the three roads you fought to reopen."),
        "3-6" to StoryChapter("Three roads open",
            "The King's banners fall. Greenvale's grain travels north, the mountain bells ring for traders, and the Ashford gates stay open after dark for the first time in years.",
            "The three roads are open again. The watch stays lit, this time to welcome travelers."),
    )

    fun after(levelId: String): StoryChapter? = chapters[levelId]

    fun before(levelId: String): String? {
        val index = Levels.all.indexOfFirst { it.id == levelId }
        return if (index == 0) PROLOGUE else Levels.all.getOrNull(index - 1)?.let { after(it.id)?.lead }
    }
}
