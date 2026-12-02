package com.marian1x.agesofsiege.server

import com.marian1x.agesofsiege.core.Cost
import com.marian1x.agesofsiege.core.GameHello
import com.marian1x.agesofsiege.core.GameWelcome
import com.marian1x.agesofsiege.core.NetCodec
import com.marian1x.agesofsiege.core.NetMsg
import com.marian1x.agesofsiege.core.SeasonCity
import com.marian1x.agesofsiege.core.SeasonRead
import com.marian1x.agesofsiege.core.SeasonUpgrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class SeasonStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val owner = "a".repeat(64)

    @Test
    fun restartCompletesUpgradeAtItsDueTimeAndRetryNeverDebitsTwice() {
        val path = folder.root.toPath()
        val store = SeasonStore(path, "test")
        val request = SeasonUpgrade("test", 1, "upgrade-1")
        val first = store.upgrade(owner, 10_000, request)
        assertNull(first.error)
        assertEquals(120_000L, first.upgradeRemainingMs)
        assertEquals(Cost(35, 25, 25), first.resources)

        val reopened = SeasonStore(path, "test")
        assertEquals(first, reopened.upgrade(owner, 10_000, request))
        val other = reopened.upgrade(owner, 20_000, request.copy(requestId = "upgrade-2"))
        assertNotNull(other.error)
        assertEquals(110_000L, other.upgradeRemainingMs)

        val done = reopened.read(owner, 190_000)
        assertEquals(2, done.level)
        assertEquals(Cost(115, 85, 65), done.resources)
        val duplicate = reopened.upgrade(owner, 190_000, request)
        assertNull(duplicate.error)
        assertEquals(done.resources, duplicate.resources)
        assertEquals(0L, duplicate.upgradeRemainingMs)
    }

    @Test
    fun citiesAndSeasonRequestsAreIsolatedAndStorageIsCapped() {
        val store = SeasonStore(folder.root.toPath(), "test")
        assertNotNull(store.upgrade(owner, 10_000, SeasonUpgrade("old-season", 1, "same")).error)
        assertNotNull(store.upgrade(owner, 10_000, SeasonUpgrade("test", 2, "stale")).error)
        val nextOwner = "b".repeat(64)
        assertEquals(Cost(140, 100, 85), store.read(nextOwner, 10_000).resources)
        assertEquals(Cost(450, 450, 450), store.read(owner, 31L * 24 * 60 * 60 * 1_000).resources)
        assertEquals(Cost(140, 100, 85), store.read(nextOwner, 10_000).resources)
    }

    @Test
    fun authenticatedGameConnectionCanOpenAndUpgradeItsWorkshop() {
        val hub = Hub(PlayerStore(null), season = SeasonService(SeasonStore(folder.root.toPath(), "alpha")))
        val responses = LinkedBlockingQueue<NetMsg>()
        val client = object : Client {
            override fun send(msg: NetMsg) {
                responses.add(NetCodec.decode(NetCodec.encode(msg)))
            }

            override fun close(reason: String) = Unit
        }
        hub.connected(client)
        hub.message(client, GameHello("Tester", "stable-token-for-season-test"))
        assertTrue((responses.poll(3, TimeUnit.SECONDS) as GameWelcome).seasonAlpha)
        responses.poll(3, TimeUnit.SECONDS) // party status on welcome
        hub.message(client, NetCodec.decode(NetCodec.encode(SeasonRead)))
        val city = responses.poll(3, TimeUnit.SECONDS) as SeasonCity
        assertEquals(1, city.level)
        hub.message(client, SeasonUpgrade(city.seasonId, city.level, "workshop-upgrade"))
        val upgraded = responses.poll(3, TimeUnit.SECONDS) as SeasonCity
        assertNull(upgraded.error)
        assertTrue(upgraded.upgradeRemainingMs > 0L)
    }
}
