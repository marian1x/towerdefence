package com.marian1x.agesofsiege.ui

import android.content.Context
import androidx.compose.runtime.saveable.listSaver
import androidx.core.content.edit
import kotlin.random.Random

/** One line for the start screen, and who is to blame for it. */
internal class StartQuote(val text: String, val by: String)

/** Something to smile about while the 3D world is being prepared. Short, so that it can be read in two seconds. */
internal object StartQuotes {
    private val all = listOf(
        StartQuote("I came, I saw, I ran back to the spawn point.", "Goblin veteran"),
        StartQuote("The crown was just lying there. On a king.", "The Goblin King"),
        StartQuote("My plan was perfect. Then there was a second tower.", "Warlord, retired"),
        StartQuote("We follow the road. Nobody knows why.", "Raider number 47"),
        StartQuote("It is not a trap. It is a surprise with spikes.", "The royal engineer"),
        StartQuote("A wall is just a very shy building.", "The royal architect"),
        StartQuote("I don't always miss, but when I do, I blame the wind.", "Keep archer"),
        StartQuote("Ten of us went in. Two of us had a good idea.", "The goblin who stayed home"),
        StartQuote("Knock, knock. Who's there? A catapult.", "Old siege joke"),
        StartQuote("My horse voted against this attack.", "A careful knight"),
        StartQuote("In case of dragon: do not be in this case.", "Safety sign at the Keep"),
        StartQuote("I asked for a raise. They gave me a higher tower.", "Keep archer"),
        StartQuote("Gold can't buy happiness, but it buys cannons.", "The treasurer"),
        StartQuote("The enemy is at the gate. Should we tell them it says pull?", "The gatekeeper"),
        StartQuote("I am not short. The tower is tall.", "Goblin scout"),
        StartQuote("Every fortress starts with one stone and a bad neighbour.", "The royal architect"),
        StartQuote("They said 'hold the line'. Nobody said which line.", "Militia, first day"),
        StartQuote("Tar pits: because carpets are expensive.", "The royal decorator"),
        StartQuote("I used to be a raider. Then I took a cannonball in the knee.", "Innkeeper"),
        StartQuote("The bridge was empty. That should have been a hint.", "Troll King's diary"),
        StartQuote("I burned a ruby for luck. Now I have neither.", "A poor duke"),
        StartQuote("Peace talks went well. We start the siege at noon.", "The ambassador"),
        StartQuote("From bows to lasers, and the coffee is still cold.", "Night watch"),
        StartQuote("We built a spaceship. The goblins want a window seat.", "Ark control"),
        StartQuote("Never fight a land war next to a flame tower.", "Ancient proverb"),
        StartQuote("My shield has seen things. Mostly from very close.", "Swordsman"),
        StartQuote("The king wants his crown back. I want a bigger one.", "The Goblin King"),
        StartQuote("Retreat is just attacking in the other direction.", "Warlord, retired"),
        StartQuote("We have a hundred reasons to win. All of them are cannons.", "The artillery"),
        StartQuote("I told them to bring ladders. They brought letters.", "A tired general"),
        StartQuote("The dragon only wanted to warm us up.", "Burnt goblin"),
        StartQuote("One does not simply walk into a maze of walls.", "Lost raider"),
        StartQuote("Good walls make good neighbours. Good cannons make quiet ones.", "The mayor"),
        StartQuote("My armour is clean. I always hide in the clean places.", "A careful knight"),
        StartQuote("Who needs a moat? We have paperwork.", "The royal clerk"),
        StartQuote("I love the smell of fresh towers in the morning.", "The royal engineer"),
    )

    /** The same line stays when the screen is built again. */
    val Saver = listSaver<StartQuote, String>({ listOf(it.text, it.by) }, { StartQuote(it[0], it[1]) })

    /** The next one: in a mixed order, and none comes again before all were shown. */
    fun next(context: Context): StartQuote {
        val prefs = context.getSharedPreferences("start", Context.MODE_PRIVATE)
        // A new installation begins anywhere.
        val n = prefs.getInt("quote", Random.nextInt(all.size))
        prefs.edit { putInt("quote", n + 1) }
        val round = n / all.size
        return all.shuffled(Random(round))[n % all.size]
    }
}
