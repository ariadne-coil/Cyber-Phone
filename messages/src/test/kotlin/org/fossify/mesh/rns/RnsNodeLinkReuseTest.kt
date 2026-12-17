package org.fossify.mesh.rns

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RnsNodeLinkReuseTest {
    private val anna = RnsIdentity.generate()
    private val annasPhone = callDestination(anna, RnsDestination.IN)
    private val me = callDestination(RnsIdentity.generate(), RnsDestination.IN)
    private val sent = ArrayList<RnsPacket>()

    private val network = object : RnsInterface {
        override val name = "link-reuse"
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(raw: ByteArray) {
            sent.add(RnsPacket.fromRaw(raw))
        }
    }

    @After
    fun tearDown() {
        RnsNode.removeInterface(network.name)
        RnsNode.unregisterDestination(me.hash)
        links().clear()
    }

    @Test
    fun answersAPhoneThatHasRestarted() {
        RnsNode.registerDestination(me, { _, _ -> })
        RnsNode.addInterface(network)

        connect()
        Thread.sleep(20)
        val afterRestart = connect()
        sent.clear()
        assertTrue(RnsNode.sendPacketViaLink(me, callDestination(anna, RnsDestination.OUT), byteArrayOf(1)))
        assertArrayEquals("Anna only knows the new link", afterRestart.linkId, sent.single().destination!!.hash)

        links().values.forEach { link ->
            RnsLink::class.java.getDeclaredField("lastInboundActivityMs").apply { isAccessible = true }
                .setLong(link, System.currentTimeMillis() - 11_000)
        }
        sent.clear()
        assertTrue(RnsNode.sendPacketViaLink(me, callDestination(anna, RnsDestination.OUT), byteArrayOf(1)))
        assertEquals("she may have restarted again", RnsPacket.LINKREQUEST, sent.single().packetType)
    }

    /** Anna's side of a new link. */
    private fun connect(): RnsLink {
        val link = RnsLink.createOutgoing(annasPhone, me)!!
        receive(link.buildLinkRequestPacket())
        val rtt = link.validateProof(sent.last { it.context == RnsPacket.LRPROOF })!!
        sendOn(link, RnsPacket.DATA, RnsPacket.LRRTT, RnsLink.packRttPayload(rtt))
        assertTrue(link.identify(anna, ::sendOn))
        return link
    }

    private fun sendOn(link: RnsLink, packetType: Int, context: Int, payload: ByteArray): ByteArray? {
        val data = link.encryptForPacket(packetType, context, payload) ?: return null
        val packet = RnsPacket(RnsDestination.fromHash(link.linkId, RnsDestination.LINK), data, packetType, context)
        receive(packet)
        return packet.pack()
    }

    private fun receive(packet: RnsPacket) = RnsNode.handleIncomingFromInterface(packet.pack(), network)

    private fun callDestination(identity: RnsIdentity, direction: Int) =
        RnsDestination.create(identity, direction, RnsDestination.SINGLE, "cyberphone", listOf("call"))

    @Suppress("UNCHECKED_CAST")
    private fun links() = RnsNode::class.java.getDeclaredField("activeLinksById").apply { isAccessible = true }
        .get(RnsNode) as MutableMap<String, RnsLink>
}
