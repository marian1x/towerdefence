package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.MatchRealm
import com.marian1x.agesofsiege.core.MatchSetup
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.RealmStart

/** Runs on the Hub's game loop. Reliable messages are scoped to one match and one player slot. */
internal class RealmMatch(val setup: MatchSetup, private val send: (Int, NetMsg) -> Unit) {
    private class Mailbox {
        var received = 0L
        var next = 1L
        var left = false
        val pending = LinkedHashMap<Long, NetMsg.Delivery>()
        val acknowledged get() = (pending.keys.firstOrNull() ?: next) - 1
    }

    private val realm = MatchRealm(setup)
    private val inboxes = List(setup.players.size) { Mailbox() }
    private var snapshotIn = 0f
    private val connected get() = realm.players.count { it.connected }
    private val paused get() = connected == 0 || (setup.players.size == 2 && connected < 2)

    fun attach(slot: Int) {
        realm.setConnected(slot, true)
        val box = inboxes[slot]
        send(slot, RealmStart(setup, slot, box.received, box.acknowledged))
        box.pending.values.forEach { send(slot, it) }
        send(slot, realm.snapshot())
    }

    fun detach(slot: Int) {
        realm.setConnected(slot, false)
        snapshotIn = 0f
    }

    fun leave(slot: Int) {
        realm.markLeft(slot)
        snapshotIn = 0f
        inboxes[slot].apply {
            left = true
            pending.clear()
        }
    }

    fun message(slot: Int, msg: NetMsg) {
        val box = inboxes[slot]
        when (msg) {
            is NetMsg.Status -> realm.handle(slot, msg)
            is NetMsg.Delivery -> {
                if (msg.sequence == box.received + 1) {
                    when (val action = msg.message) {
                        is NetMsg.SendArmy, is NetMsg.AssaultResult, is NetMsg.Supplies -> realm.handle(slot, action)
                        else -> Unit
                    }
                    box.received = msg.sequence
                }
                if (msg.sequence <= box.received) send(slot, NetMsg.Ack(msg.sequence))
            }
            is NetMsg.Ack -> box.pending.remove(msg.sequence)
            else -> Unit
        }
    }

    fun tick(dt: Float) {
        if (!paused) realm.step(dt)
        for ((to, message) in realm.outbox) {
            for (slot in inboxes.indices) {
                if (to != -1 && to != slot) continue
                val box = inboxes[slot]
                if (box.left) continue
                val delivery = NetMsg.Delivery(box.next++, message)
                box.pending[delivery.sequence] = delivery
                send(slot, delivery)
            }
        }
        realm.outbox.clear()
        snapshotIn -= dt
        if (snapshotIn <= 0f) {
            snapshotIn = 0.3f
            val snapshot = realm.snapshot()
            for (slot in inboxes.indices) if (!inboxes[slot].left) send(slot, snapshot)
        }
    }
}
