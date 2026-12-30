package com.marian1x.agesofsiege.core

/*
 * Secret battles: two hidden levels per chapter that open with campaign stars. Each one brings its own army and its own
 * rule, so it plays like a puzzle, and its first win gives a relic that can't be earned anywhere else.
 */

/** A treasure from a secret battle. One relic can be taken along to a campaign battle. */
enum class Relic(val title: String, val description: String, val effect: String) {
    HORN("Veterans' Horn", "Old soldiers answer its call: your squads hit harder and hold longer.", "Squads +20% health and damage"),
    HAMMER("Mason's Hammer", "Every stone fits at the first try. Tower upgrades cost less.", "Upgrades 12% cheaper"),
    WINTER("Heart of Winter", "Its cold goes to the bone. Chilled and frozen raiders are easier to break.", "+15% damage to chilled raiders"),
    LANTERN("Night Lantern", "Your crews see further, by day and by night.", "Every tower +0.3 range"),
    FEATHER("Storm Feather", "Orders arrive before they are spoken. Skills are ready sooner.", "Skills recharge 18% faster"),
    CROWN("Twin Crown", "Spoils before the first blow: choose one boon before the battle begins.", "Start with a boon of your choice"),
}

/** What makes a secret battle different: the army it lends to the player and the rule it is fought under. */
class Trial(
    /** Two or three words for the banner. */
    val rule: String,
    val description: String,
    /** Campaign stars that open it. */
    val starGate: Int,
    val weapons: List<String> = emptyList(),
    val skills: List<Ability> = emptyList(),
    val troops: List<String> = emptyList(),
    val walls: Boolean = false,
    /** Most towers that may stand at the same time (0 = as many as you can pay for). */
    val maxTowers: Int = 0,
    val modifiers: Set<BattleModifier> = emptySet(),
) {
    val cards: List<Card> get() = (weapons + skills.map { it.name } + troops).mapNotNull { Cards.get(it) }

    companion object {
        val modes = listOf(LevelMode.NORMAL, LevelMode.HEROIC, LevelMode.IRON)
    }
}

object Secrets {
    private fun r(vararg pts: Int): List<Pair<Int, Int>> = pts.toList().chunked(2).map { it[0] to it[1] }
    private fun roster(vararg e: Pair<String, Pair<Int, Float>>) = e.map { RosterEntry(it.first, it.second.first, it.second.second) }

    private fun secret(
        id: String, chapter: Int, number: Int, name: String, intro: String, trial: Trial, theme: LevelTheme, roads: Boolean, spec: MapSpec,
        waves: Int, gold: Int, hp: Float, threat: Float, growth: Float, leaks: Int, tip: String, foes: List<RosterEntry>,
        boss: String? = null, bossCount: Int = 1, keepHp: Int = 20,
    ) = LevelDef(
        id, chapter, number, name, intro, roads, spec, waves, foes, boss, gold, keepHp,
        towers = if (trial.walls) trial.weapons + "wall" else trial.weapons, abilities = trial.skills, twoStarLeaks = leaks,
        hpScale = hp, baseThreat = threat, threatGrowth = growth, theme = theme, tip = tip, trial = trial, bossCount = bossCount,
    )

    val all: List<LevelDef> = listOf(
        secret(
            "S1", 1, 7, "The Old Guard",
            "No engineers, no towers. Four squads of veterans and an old promise to hold this road.",
            Trial(
                "Troops only", "No towers here. Hire your squads, post them on the road and train them.", starGate = 10,
                skills = listOf(Ability.REINFORCE, Ability.RALLY), troops = listOf("swordsman", "bowman", "pikeman", "knight"),
                modifiers = setOf(BattleModifier.STORM),
            ),
            LevelTheme.MEADOW, roads = true,
            spec = MapSpec(routes = listOf(r(0, 4, 7, 4, 7, 9, 14, 9, 14, 7, 20, 7), r(10, 15, 10, 9, 14, 9, 14, 7, 20, 7)), trees = 22, boulders = 8),
            waves = 10, gold = 380, hp = 2.4f, threat = 13f, growth = 10.5f, leaks = 5,
            tip = "Post swordsmen in front and bowmen a step behind them. Everybody meets where the roads join.",
            foes = roster("raider" to (1 to 1f), "outrider" to (3 to 0.4f), "brute" to (5 to 0.35f)),
        ),
        secret(
            "S2", 1, 8, "The Hedge Maze",
            "An overgrown garden, a cartload of stone and nothing but archers. Make the raiders walk.",
            Trial(
                "Archers and walls", "Only Archer Towers and Stone Walls. The longer the way, the more arrows fly.", starGate = 15,
                weapons = listOf("archer"), skills = listOf(Ability.VOLLEY), walls = true,
            ),
            LevelTheme.AUTUMN, roads = false,
            spec = MapSpec(
                routes = listOf(r(0, 4), r(0, 11)),
                rocks = listOf(intArrayOf(6, 0, 6, 4), intArrayOf(6, 11, 6, 15), intArrayOf(15, 5, 15, 10)), trees = 14, boulders = 2,
            ),
            waves = 10, gold = 380, hp = 0.9f, threat = 7f, growth = 2.6f, leaks = 5,
            tip = "Leave one gap in every wall and put the next gap at the other end.",
            foes = roster("raider" to (1 to 1f), "outrider" to (2 to 0.45f)),
        ),
        secret(
            "S3", 2, 7, "Fire and Ice",
            "Deep in the pass two old towers still stand: one always burns, the other never thaws.",
            Trial(
                "Shatter only", "Only Frost Spires and Flame Braziers. Fire breaks frozen raiders for 160% damage.", starGate = 22,
                weapons = listOf("frost", "brazier"), skills = listOf(Ability.NOVA, Ability.TAR),
            ),
            LevelTheme.FROST, roads = true,
            spec = MapSpec(routes = listOf(r(0, 12, 5, 12, 5, 4, 12, 4, 12, 11, 18, 11, 18, 8, 20, 8)), trees = 18, boulders = 7),
            waves = 12, gold = 420, hp = 1.6f, threat = 12f, growth = 4.8f, leaks = 6,
            tip = "Chill them first: a Frost Spire just ahead of two Braziers makes every flame count.",
            foes = roster("raider" to (1 to 1f), "brute" to (2 to 0.4f), "shaman" to (4 to 0.25f), "outrider" to (5 to 0.3f)),
        ),
        secret(
            "S4", 2, 8, "Six Candles",
            "The night watch has oil for six lights. Six towers, not one more.",
            Trial(
                "Six towers", "At most six towers may stand at the same time. Upgrade them, move them, choose well.", starGate = 29,
                weapons = listOf("archer", "ballista", "repeater", "frost", "brazier", "catapult", "storm", "bombard"),
                skills = listOf(Ability.VOLLEY, Ability.METEOR), maxTowers = 6,
            ),
            LevelTheme.NIGHT, roads = true,
            spec = MapSpec(routes = listOf(r(0, 3, 9, 3, 9, 7, 20, 7), r(0, 13, 9, 13, 9, 7, 20, 7)), trees = 16),
            waves = 12, gold = 700, hp = 1.55f, threat = 11f, growth = 4.8f, leaks = 6,
            tip = "Every coin after the sixth tower goes into upgrades and specializations.",
            foes = roster("raider" to (1 to 1f), "outrider" to (2 to 0.35f), "brute" to (3 to 0.4f), "shieldbearer" to (5 to 0.3f), "shaman" to (7 to 0.2f)),
        ),
        secret(
            "S5", 3, 7, "Black Wings",
            "No footsteps tonight. The whole warband comes through the smoke, on wings.",
            Trial(
                "All of them fly", "Every raider flies straight at the Keep, over walls, roads and traps.", starGate = 37,
                weapons = listOf("archer", "repeater", "frost", "storm", "banner"), skills = listOf(Ability.VOLLEY, Ability.NOVA),
            ),
            LevelTheme.EMBER, roads = false,
            spec = MapSpec(keepX = 12, keepY = 7, routes = listOf(r(0, 3), r(25, 12), r(25, 3), r(0, 12)), trees = 18, boulders = 8),
            waves = 12, gold = 700, hp = 0.5f, threat = 7f, growth = 2.5f, leaks = 6,
            tip = "They come from four corners, but they all end at the Keep. Build the ring close.",
            foes = roster("harpy" to (1 to 1f)),
        ),
        secret(
            "S6", 3, 8, "Two Kings",
            "The Marauder King had a brother. Both of them are at the gates, and the Keep is already cracked.",
            Trial(
                "No limits", "Every weapon, skill and troop of the realm is yours. The Keep has only 10 health.", starGate = 46,
                weapons = listOf("archer", "ballista", "catapult", "frost", "repeater", "banner", "brazier", "spikes", "storm", "bombard", "dragon"),
                skills = listOf(Ability.VOLLEY, Ability.TAR, Ability.NOVA, Ability.REINFORCE, Ability.METEOR, Ability.RALLY),
                troops = listOf("swordsman", "bowman", "pikeman", "knight"), walls = true,
            ),
            LevelTheme.EMBER, roads = false,
            spec = MapSpec(
                keepX = 12, keepY = 7, routes = listOf(r(0, 3), r(25, 12), r(0, 12), r(25, 3)),
                rocks = listOf(intArrayOf(6, 7, 7, 8), intArrayOf(18, 7, 19, 8)), trees = 14, boulders = 6,
            ),
            waves = 14, gold = 900, hp = 1.1f, threat = 9f, growth = 3.6f, leaks = 3,
            tip = "The Kings arrive together in the last wave. Keep your skills and your Dragon ready for them.",
            foes = roster(
                "raider" to (1 to 1f), "outrider" to (2 to 0.3f), "brute" to (2 to 0.35f), "harpy" to (3 to 0.3f), "shieldbearer" to (4 to 0.3f),
                "shaman" to (5 to 0.2f), "ram" to (7 to 0.25f),
            ),
            boss = "warlord", bossCount = 2, keepHp = 10,
        ),
    )

    /** Which relic waits behind each secret battle. */
    val relics: Map<String, Relic> = linkedMapOf(
        "S1" to Relic.HORN, "S2" to Relic.HAMMER, "S3" to Relic.WINTER, "S4" to Relic.LANTERN, "S5" to Relic.FEATHER, "S6" to Relic.CROWN,
    )
}
