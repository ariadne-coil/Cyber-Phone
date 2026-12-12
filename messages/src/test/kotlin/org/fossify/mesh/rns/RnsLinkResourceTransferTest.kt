package org.fossify.mesh.rns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque
import java.util.Random

class RnsLinkResourceTransferTest {
    @Test
    fun transfersDataBetweenTwoLinks() {
        for (size in listOf(1, 400, 5_000, 14_000, 40_000)) {
            val data = ByteArray(size).also { Random(size.toLong()).nextBytes(it) }
            assertArrayEquals("$size bytes", data, transfer(data))
        }
    }

    @Test
    fun requestAndResponseKeepTheirValues() {
        val (client, server) = connectedLinks()
        val remote = destination(RnsIdentity.generate())
        val sent = mapOf("n" to 42L, "b" to true, "d" to 0.5, "t" to "ü", "x" to null)
        var received: Any? = null
        remote.registerRequestHandler("/echo") { _, data, _, _, _ ->
            received = data
            listOf("ok", data)
        }

        var request = ByteArray(0)
        val raw = ByteArray(40) { it.toByte() }
        var response: Any? = null
        val receipt = client.request(
            path = "/echo",
            data = sent,
            sendPacket = { _, _, _, payload -> raw.also { request = payload } },
            onResponse = { response = it.response },
        )!!
        server.handleRequest(
            payload = request,
            destination = remote,
            requestId = receipt.requestId,
            sendPacket = { _, _, context, payload ->
                assertEquals(RnsPacket.RESPONSE, context)
                client.handleResponse(payload)
            },
        )
        assertEquals(sent, received)
        assertEquals(listOf("ok", sent), response)
    }

    /** Reticulum nodes send large messages compressed. The compressed data comes from Python's bz2. */
    @Test
    fun decompressesBzip2FromOtherImplementations() {
        val manager = RnsLinkResourceManager { _, _, _ -> }
        val method = RnsLinkResourceManager::class.java.getDeclaredMethod("decompressBzip2", ByteArray::class.java)
        method.isAccessible = true
        val compressed = RnsHex.decode(
            "425a68393141592653597908efdc0001f39380400010000a2606002000508326204d54469e93ea41aa41ca41e520ca41da90" +
            "6520ca41da41f8bb9229c28483c8477ee0"
        )
        assertEquals("Reticulum ".repeat(500), (method.invoke(manager, compressed) as ByteArray).toString(Charsets.UTF_8))
        assertNull(method.invoke(manager, compressed.copyOf(compressed.size / 2)))
        assertNull(method.invoke(manager, "not bzip2".toByteArray()))
    }

    private fun transfer(data: ByteArray): ByteArray? {
        val (sender, receiver) = connectedLinks()
        var result: ByteArray? = null
        val outgoing = RnsLinkResourceManager { _, _, _ -> }
        val incoming = RnsLinkResourceManager { bytes, _, _ -> result = bytes }
        val queue = ArrayDeque<Triple<Boolean, Int, ByteArray>>()
        val toReceiver = { _: Int, context: Int, payload: ByteArray -> queue.add(Triple(true, context, payload)); Unit }
        val toSender = { _: Int, context: Int, payload: ByteArray -> queue.add(Triple(false, context, payload)); Unit }

        assertTrue(outgoing.advertise(data, sender, send = toReceiver))
        var messages = 0
        while (queue.isNotEmpty() && result == null) {
            assertTrue("The transfer does not finish", ++messages < 20_000)
            val (forReceiver, context, payload) = queue.poll()!!
            when (context) {
                RnsPacket.RESOURCE_ADV -> incoming.handleAdvertisement(payload, receiver, toSender)
                RnsPacket.RESOURCE_REQ -> outgoing.handleRequest(payload, sender, toReceiver)
                RnsPacket.RESOURCE -> incoming.handlePart(payload, receiver, toSender)
                RnsPacket.RESOURCE_HMU -> incoming.handleHmu(payload, receiver, toSender)
                RnsPacket.RESOURCE_PRF -> outgoing.handleProof(payload, sender, toReceiver)
                else -> error("Unexpected context $context, for receiver: $forReceiver")
            }
        }
        return result
    }

    private fun connectedLinks(): Pair<RnsLink, RnsLink> {
        val client = destination(RnsIdentity.generate())
        val server = destination(RnsIdentity.generate())
        val outgoing = RnsLink.createOutgoing(client, server)!!
        val request = outgoing.buildLinkRequestPacket()
        val incoming = RnsLink.fromIncomingRequest(server, request, request.raw ?: request.pack())!!
        val rtt = outgoing.validateProof(incoming.buildProofPacket()!!)!!
        assertTrue(incoming.handleRttPayload(RnsLink.packRttPayload(rtt)))
        return outgoing to incoming
    }

    private fun destination(identity: RnsIdentity) =
        RnsDestination.create(identity, RnsDestination.IN, RnsDestination.SINGLE, "cyberphone", listOf("call"))
}
