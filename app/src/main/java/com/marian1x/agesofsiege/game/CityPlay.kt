package com.marian1x.agesofsiege.game

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marian1x.agesofsiege.core.CityBattle
import com.marian1x.agesofsiege.core.CityDo
import com.marian1x.agesofsiege.core.CityOrder
import com.marian1x.agesofsiege.core.CityRead
import com.marian1x.agesofsiege.core.CityReport
import com.marian1x.agesofsiege.core.CityRules
import com.marian1x.agesofsiege.core.CityState
import com.marian1x.agesofsiege.core.CityView
import com.marian1x.agesofsiege.core.Command
import com.marian1x.agesofsiege.core.CommandResult
import java.util.UUID

/**
 * This phone's visit to its city in the online world.
 *
 * Orders are carried out here at once with the shared rules, so taps feel instant, and sent to the server, whose
 * answer replaces whatever was guessed. Orders without an answer are sent again after a lost connection; the
 * server never carries out the same one twice.
 */
class CityPlay(private val c: GameController, private val session: PartySession) {
    /** The city as of the last [update], or null until the server has shown it. */
    var city by mutableStateOf<CityState?>(null)
        private set
    /** Why the city can't be shown, or null. */
    var issue by mutableStateOf<String?>(null)
        private set
    /** The raid being fought on this phone. */
    var raid by mutableStateOf<CityBattle?>(null)
        private set
    /** Waiting for the server to open a raid or to check how one went. */
    var waiting by mutableStateOf(false)
        private set
    /** The raid report to show. */
    var report by mutableStateOf<CityReport?>(null)
        private set
    /** Server clock, renewed a few times a second. */
    var nowMs by mutableLongStateOf(0L)
        private set
    var worldStartMs by mutableLongStateOf(0L)
        private set

    val online get() = session.online
    val status get() = session.status
    val calm get() = city != null && raid == null

    private val pending = LinkedHashMap<String, CityOrder>()
    private var clockOffset = 0L
    private var retryAt = 0L

    init {
        if (session.online) onOnline()
    }

    /** The connection is up (again): ask for the city, or repeat what was never answered. */
    fun onOnline() {
        val rules = session.cityRules
        issue = when {
            rules == 0 -> "This game server has no online world yet."
            rules > CityRules.VERSION -> "The online world was updated. Please update the app."
            rules < CityRules.VERSION -> "Your app is newer than the game server. Please try again later."
            else -> null
        }
        if (issue != null) return
        if (pending.isEmpty()) session.sendCity(CityRead) else for ((id, order) in pending) session.sendCity(CityDo(id, order))
    }

    fun onView(view: CityView) {
        val order = view.requestId?.let { pending[it] }
        val shown = view.city
        if (shown == null) {
            // The server had a problem: nothing is lost, the order waits for the next try.
            retryAt = SystemClock.elapsedRealtime() + 4_000
            if (city == null) issue = view.error
            return
        }
        issue = null
        view.requestId?.let(pending::remove)
        clockOffset = view.nowMs - SystemClock.elapsedRealtime()
        worldStartMs = view.worldStartMs
        if (order is CityOrder.StartRaid || order is CityOrder.EndRaid) waiting = false
        view.error?.let { c.cityRefused(it) }
        // Later orders are still on their way: their answer brings the newest city.
        if (pending.isNotEmpty()) return
        val first = city == null
        if (order is CityOrder.EndRaid) {
            raid = null
            if (view.error == null) report = shown.report
        }
        city = shown
        nowMs = view.nowMs
        when {
            first -> c.enterCity(shown)
            order is CityOrder.EndRaid -> c.cityRaidClosed(shown)
            raid == null -> c.showCity(shown, announce = true)
        }
        // Our own raid order, or a raid left open when the app was closed: it starts from the beginning.
        if (shown.raid != null && raid == null) {
            val battle = CityBattle(shown)
            raid = battle
            report = null
            c.cityRaidOpened(battle, resumed = order !is CityOrder.StartRaid)
        }
    }

    /** Called a few times a second: income grows and finished buildings appear without asking the server. */
    fun update() {
        val elapsed = SystemClock.elapsedRealtime()
        if (retryAt in 1..elapsed && session.online) {
            retryAt = 0L
            onOnline()
        }
        val before = city ?: return
        nowMs = elapsed + clockOffset
        if (raid != null) return
        val after = CityRules.at(before, nowMs)
        city = after
        if (after.jobs != before.jobs) c.showCity(after, announce = true)
    }

    /** An order for the calm city: checked and shown at once, confirmed by the server a moment later. */
    fun order(order: CityOrder): CommandResult {
        val now = city ?: return CommandResult.Rejected("The city isn't here yet")
        if (!session.online) return CommandResult.Rejected("No connection to the online world")
        if (raid != null || waiting) return CommandResult.Rejected("Finish the raid first")
        if (pending.size >= 40) return CommandResult.Rejected("One moment, please")
        val outcome = CityRules.order(CityRules.at(now, SystemClock.elapsedRealtime() + clockOffset), order)
        outcome.error?.let { return CommandResult.Rejected(it) }
        if (order is CityOrder.StartRaid) waiting = true else {
            city = outcome.city
            c.showCity(outcome.city, announce = true)
        }
        send(order)
        return CommandResult.Ok
    }

    fun startRaid(): CommandResult = order(CityOrder.StartRaid(newId()))

    /** Translates a tap on the shown base ([Command]) into an order for the city. */
    fun act(cmd: Command): CommandResult {
        raid?.let { return if (waiting) CommandResult.Rejected("The raid is over") else it.act(cmd) }
        fun at(structureId: Int, make: (Int, Int) -> CityOrder): CommandResult {
            val s = c.game.structures[structureId] ?: return CommandResult.Rejected("Nothing stands here")
            return order(make(s.x, s.y))
        }
        return when (cmd) {
            is Command.Place -> order(CityOrder.Build(cmd.defId, cmd.x, cmd.y))
            is Command.Upgrade -> at(cmd.structureId, CityOrder::Upgrade)
            is Command.Sell -> at(cmd.structureId, CityOrder::Sell)
            is Command.Specialize -> at(cmd.structureId) { x, y -> CityOrder.Specialize(x, y, cmd.specialization) }
            is Command.SetPriority -> at(cmd.structureId) { x, y -> CityOrder.Priority(x, y, cmd.priority) }
            is Command.Recruit -> order(CityOrder.Recruit(cmd.unitId))
            else -> CommandResult.Rejected("Not in the city")
        }
    }

    /** The raid is decided, or the player gives up: the server fights it again and tells the result. */
    fun endRaid(retreat: Boolean = false) {
        val battle = raid ?: return
        val id = city?.raid?.id ?: return
        if (waiting) return
        waiting = true
        send(CityOrder.EndRaid(id, battle.commands.toList(), retreat))
    }

    fun dismissReport() {
        report = null
    }

    private fun send(order: CityOrder) {
        val id = newId()
        pending[id] = order
        if (session.online) session.sendCity(CityDo(id, order))
    }

    private fun newId() = UUID.randomUUID().toString()
}
