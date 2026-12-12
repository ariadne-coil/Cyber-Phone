package org.fossify.mesh.rns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class RecentPacketsTest {
    private val random = Random(1)
    private fun packet() = ByteArray(200).also { random.nextBytes(it) }

    @Test
    fun recognizesCopiesForAWhile() {
        val recent = RecentPackets(keepForMs = 5_000)
        val packet = packet()
        assertTrue(recent.add(packet, now = 0))
        assertFalse(recent.add(packet.copyOf(), now = 5_000))
        assertTrue("may be sent again later", recent.add(packet, now = 5_001))
        assertTrue(recent.add(packet.copyOf().also { it[199]++ }, now = 5_001))
    }

    @Test
    fun ignoresTheHopCount() {
        val recent = RecentPackets()
        val packet = packet()
        assertTrue(recent.add(packet, now = 0))
        assertFalse(recent.add(packet.copyOf().also { it[1]++ }, now = 1))
    }

    @Test
    fun staysSmall() {
        val recent = RecentPackets(limit = 100)
        val packets = List(1_000) { packet() }
        assertEquals(1_000, packets.count { recent.add(it, now = 0) })
        assertFalse("the newest are remembered", recent.add(packets.last(), now = 0))
        assertTrue("the oldest are not", recent.add(packets.first(), now = 0))
    }
}
