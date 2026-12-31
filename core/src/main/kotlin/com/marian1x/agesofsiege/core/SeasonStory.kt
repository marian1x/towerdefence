package com.marian1x.agesofsiege.core

import kotlinx.serialization.Serializable

/** What is remembered about one ruler when a season ends. Zero or null means "not known". */
data class HeroRecord(
    val name: String,
    val raidsWon: Int = 0,
    val raidsLost: Int = 0,
    val bestStreak: Int = 0,
    val kills: Int = 0,
    val keepLevel: Int = 1,
    /** Day of the season the ruler arrived on (1 = the first day) and the days they came back. */
    val joinedDay: Int = 1,
    val daysActive: Int = 0,
    val built: Int = 0,
    val upgraded: Int = 0,
    val soldiersTrained: Int = 0,
    val soldiersLost: Int = 0,
    val wallsLost: Int = 0,
    val goldLooted: Int = 0,
    /** How much of the Keep was left after the closest raid that was still won, in percent. */
    val closestCall: Int? = null,
    /** Name of the tower with the most kills. */
    val champion: String? = null,
    val championKills: Int = 0,
    /** The last age, or the stage of the Ark. */
    val reached: String? = null,
)

@Serializable
data class StoryFact(val label: String, val value: String)

/** One page of the finale. */
@Serializable
data class HeroStory(
    val rank: Int,
    val name: String,
    val title: String,
    val paragraphs: List<String>,
    val facts: List<StoryFact> = emptyList(),
)

/** Everything a phone needs to show the end of a season. */
@Serializable
data class SeasonFinale(
    val world: String,
    val days: Int,
    val players: Int,
    /** The winner first. */
    val heroes: List<HeroStory>,
    /** Names of the rulers who followed the first three. */
    val others: List<String> = emptyList(),
    /** Words of the server's keeper, shown on the last page. */
    val farewell: String = "",
)

/** Writes the chronicle of a season from what its best rulers really did. The same records always give the same story. */
object SeasonStory {
    fun heroes(world: String, days: Int, records: List<HeroRecord>): List<HeroStory> =
        records.take(3).mapIndexed { i, r -> hero(world, days, i + 1, r, records.getOrNull(if (i == 0) 1 else i - 1)) }

    private fun hero(world: String, days: Int, rank: Int, r: HeroRecord, other: HeroRecord?): HeroStory {
        val rng = Rng(("$world/${r.name}/$rank").fold(7L) { h, c -> h * 31 + c.code } or 1L).also { it.nextLong() }
        fun pick(vararg s: String) = s[rng.nextInt(s.size)]
        val n = r.name
        val nature = nature(r, days)

        val arrival = if (r.joinedDay > 3) pick(
            "$n came to $world on day ${r.joinedDay}, when others already slept behind walls of stone. Nobody wrote the name down. It seemed too late to matter.",
            "By the time $n lit a first fire in $world it was day ${r.joinedDay}, and the best land had long been taken. $n built on what was left.",
        ) else pick(
            "On the first morning of $world there was a wooden Keep, an empty field and $n, who had already started to dig.",
            "Before the gates of $world were fully open, $n had marked out a wall in the dust with the heel of a boot.",
            "$n arrived with the first carts, two builders and a plan drawn on the back of a grain bill.",
        )

        val character = when (nature) {
            Nature.UNBROKEN -> pick(
                "Then the raids began, and they never found a way in. ${count(r.raidsWon, "raid")} broke against those walls, ${r.bestStreak} of them in a row. Raiders started to tell each other to take the longer road.",
                "${count(r.raidsWon, "raid")} came. ${count(r.raidsWon, "raid")} went home with fewer friends. After the ${ordinal(r.bestStreak)} victory in a row the watchmen of $n stopped ringing the bell and simply pointed.",
            )
            Nature.PHOENIX -> pick(
                "Nobody lost more often. ${count(r.raidsLost, "time")} the raiders carried off what they could, and ${count(r.raidsLost, "time")} $n swept the yard, counted what was left and started again. People came to watch the rebuilding. Some of them stayed.",
                "The chronicle lists ${r.raidsLost} lost raids beside that name. It also lists ${r.raidsWon} won ones, nearly all of them later. $n learned the hard way and never paid for the same lesson twice.",
            )
            Nature.BUILDER -> pick(
                "Others sharpened swords. $n laid stone: ${r.built} buildings, ${r.upgraded} improvements, and builders who learned to sleep standing up. Visitors got lost in streets that had not been there a week before.",
                "It was said that $n could not pass an empty field without seeing a tower on it. ${r.built} buildings later there were no empty fields.",
            )
            Nature.MARSHAL -> pick(
                "${count(r.soldiersTrained, "soldier")} learned to march in that yard, and $n knew more of their names than any ruler had to. ${r.soldiersLost} did not come home. Their names stand on the inner wall, at eye level.",
                "$n trusted people more than stone. ${count(r.soldiersTrained, "soldier")} took the oath, and when the horn sounded they went out through the gate instead of hiding behind it.",
            )
            Nature.STEADY -> if (r.daysActive < 2) "The chronicle says little about $n, and that is meant as praise. No scandal, no panic, no burned roofs. Only a light in the Keep that never went out." else pick(
                "There was no great secret. $n simply came back. On ${r.daysActive} of $days days there was a light in the Keep, a repaired wall, one more level on a tower. Bright stars rose and burned out around it.",
                "Storms, feasts and harvests passed, and on ${r.daysActive} different days $n walked the same round along the walls. In the end that round decided more than any battle.",
            )
        }

        val hour = when {
            r.closestCall != null && r.closestCall <= 35 -> pick(
                "The worst night left ${r.closestCall} percent of the Keep standing. $n was seen on the stairs, handing out water, saying that a wall is only finished when it has been hit once.",
                "Once it was nearly over. The gate was gone, the roof was burning, ${r.closestCall} percent of the Keep still held, and somebody laughed. It was $n, pointing at the raiders' backs.",
            )
            r.wallsLost >= 10 -> "The raiders pulled down ${r.wallsLost} pieces of wall over the season. Every one of them was standing again before the week was out."
            r.raidsLost > 0 && nature != Nature.PHOENIX -> "It was not always easy. ${count(r.raidsLost, "raid")} went the other way, and after each of them $n sat alone in the hall for a while and then asked for paper and a pen."
            else -> pick(
                "When neighbours asked for the secret, $n showed them the kitchen, where the watch rota hung. Everyone's name was on it. The ruler's stood first.",
                "They say $n never raised a voice in all that time. The towers were loud enough.",
            )
        }

        val champion = r.champion?.takeIf { r.championKills > 0 }?.let {
            pick(
                "One tower did more than the others: an old $it with ${number(r.championKills)} raiders to its name. Children touch it for luck.",
                "Ask in the taverns and they will tell you about the $it on the wall. ${number(r.championKills)} raiders fell to it alone.",
            )
        }

        val end = when (rank) {
            1 -> if (other == null) "On day $days $n climbed the gantry of the Orbital Ark, looked back once over $world, and gave the order." else pick(
                "On day $days $n climbed the gantry of the Orbital Ark. ${other.name} stood below among the crowd and was the first to raise a hand. $n waved back, and gave the order to light the engines.",
                "And so it was $n who stood at the top of the Orbital Ark on day $days, with all of $world below, ${other.name}'s banners included. There was no speech. Only one word, and then fire.",
            )
            2 -> "${other?.name ?: "Another"} reached the Ark first. The distance was small enough that both will argue about it for years. $n watched the light climb, smiled, and asked the builders how soon they could start again."
            else -> "$n had the third name on the hull, scratched there by hand on the last evening. ${other?.name ?: "Somebody"} saw it happen, held the lamp, and said nothing."
        }

        return HeroStory(rank, n, title(nature, rank), listOfNotNull(arrival, character, champion ?: hour.takeIf { rank != 1 }, hour.takeIf { rank == 1 }, end), facts(r))
    }

    /** The end of a single-player realm: the player, the rival lord and the tower that did the most. */
    fun solo(world: String, days: Int, you: HeroRecord, rival: Rival): List<HeroStory> {
        val me = hero(world, days, 1, you, HeroRecord(rival.name))
        val lord = HeroStory(
            2, rival.name, if (rival.vassal) "The Rival who knelt" else "The Rival across the hills",
            listOf(
                "Every ruler needs somebody to measure walls against. For ${you.name} that was ${rival.name}, whose fires could be seen from the eastern tower on clear nights.",
                when {
                    rival.vassal -> "The capital was stormed three times, and on the third morning ${rival.name} came out alone, without a helmet, and offered a sword with the handle first. ${you.name} gave it back. They have shared the harvest since."
                    rival.defeats > 0 -> "The capital was stormed ${count(rival.defeats, "time")} and never gave in. ${rival.name} had the broken gate hung in the great hall, as a reminder and, some say, as a compliment."
                    else -> "They never settled it. Scouts were sent, letters were burned, armies were counted twice. Neither of them ever found the moment that felt right."
                },
                if (rival.arkLaunched) "${rival.name} had left first. The other Ark was already a small light among the others when yours rose after it, and for a while the two flew side by side. Nobody has ever agreed on who waved." else "When the Ark rose, ${rival.name} was standing on a hill with the whole court, wearing the good coat. The court cheered. ${rival.name} only said that next time it would be closer.",
            ),
            listOfNotNull(
                StoryFact("Army", number(rival.army.toInt())), StoryFact("Defense", number(rival.defense.toInt())),
                StoryFact("Capital stormed", "${rival.defeats}\u00d7").takeIf { rival.defeats > 0 },
            ),
        )
        val tower = you.champion?.takeIf { you.championKills > 0 }?.let {
            HeroStory(
                3, "The Old $it", "The tower that never slept",
                listOf(
                    "It has no crown and never asked for one. It was put up in a hurry by people who had other things to do, on a spot that happened to be free.",
                    "${number(you.championKills)} raiders fell to it. Its crew changed many times, the machine inside was replaced in every age, and still everyone calls it by the first name it had.",
                    "It could not go with the Ark. On the last evening ${you.name} went up there alone, stayed until the lamps were lit, and left the door open.",
                ),
                listOf(StoryFact("Raiders stopped", number(you.championKills))),
            )
        }
        return listOfNotNull(me, lord, tower)
    }

    private enum class Nature { UNBROKEN, PHOENIX, BUILDER, MARSHAL, STEADY }

    /** What stands out most, measured against what is usual for the length of the season. */
    private fun nature(r: HeroRecord, days: Int): Nature {
        val d = days.coerceAtLeast(1).toFloat()
        val scores = mapOf(
            Nature.UNBROKEN to if (r.bestStreak >= 5) r.bestStreak / (r.raidsLost + 1f) / 6f else 0f,
            Nature.PHOENIX to if (r.raidsLost >= 3 && r.raidsWon > 0) r.raidsLost.toFloat() / (r.raidsWon + r.raidsLost) * 3f else 0f,
            Nature.BUILDER to if (r.built > 0) (r.built + r.upgraded * 1.5f) / 50f else 0f,
            Nature.MARSHAL to if (r.soldiersTrained >= 5) r.soldiersTrained / 25f else 0f,
            Nature.STEADY to if (r.daysActive >= 2) r.daysActive / d + minOf(d, 30f) / 60f else 0f,
        )
        val best = scores.maxBy { it.value }
        return when {
            best.value > 0f -> best.key
            r.raidsWon > 0 && r.bestStreak > 0 -> Nature.UNBROKEN
            r.built > 0 -> Nature.BUILDER
            else -> Nature.STEADY
        }
    }

    private fun title(nature: Nature, rank: Int): String = when (nature) {
        Nature.UNBROKEN -> "the Unbroken"
        Nature.PHOENIX -> "who rose from the ashes"
        Nature.BUILDER -> "the Master Builder"
        Nature.MARSHAL -> "the Marshal of the Gate"
        Nature.STEADY -> "the Patient"
    }.let { if (rank == 1) "$it, First of the Season" else it }

    private fun facts(r: HeroRecord): List<StoryFact> = buildList {
        fun add(label: String, value: Int) { if (value > 0) add(StoryFact(label, number(value))) }
        r.reached?.let { add(StoryFact("Reached", it)) }
        add("Raids won", r.raidsWon)
        add("Best streak", r.bestStreak)
        add("Raiders stopped", r.kills)
        add("Keep level", r.keepLevel)
        add("Built", r.built)
        add("Soldiers trained", r.soldiersTrained)
        add("Days on the walls", r.daysActive)
    }.take(6)

    private fun count(n: Int, what: String) = if (n == 1) "one $what" else "${number(n)} ${what}s"

    private fun number(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()

    private fun ordinal(n: Int): String = number(n) + when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }
}
