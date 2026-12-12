package org.fossify.mesh.rns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.msgpack.core.MessagePack
import java.util.LinkedList
import java.util.Random

class RnsLinkResourceTransferTest {
    @Test
    fun transfersDataBetweenTwoLinks() {
        // 34 and 68 KB are where the second and third piece of the hashmap start, 1 MB is where a second segment does.
        for (size in listOf(1, 400, 5_000, 14_000, 34_300, 34_400, 68_600, 68_700, 70_000, 300_000, 1_048_575, 2_500_000)) {
            val data = randomData(size)
            val transfer = Transfer()
            assertArrayEquals("$size bytes", data, transfer.run(data))
            assertEquals("$size bytes: each part is sent once", transfer.partsNeeded(size), transfer.partsSent)
        }
    }

    @Test
    fun finishesWhenPacketsAreLost() {
        for (seed in 1L..20L) {
            val data = randomData(150_000)
            val transfer = Transfer(loss = 0.1, random = Random(seed))
            assertArrayEquals("seed $seed", data, transfer.run(data))
            assertTrue("seed $seed: ${transfer.partsSent} parts sent", transfer.partsSent < transfer.partsNeeded(data.size) * 1.5)
        }
        val data = randomData(2_500_000)
        assertArrayEquals("several segments", data, Transfer(loss = 0.05, random = Random(7)).run(data))
    }

    @Test
    fun finishesWhenPacketsArriveTwiceAndOutOfOrder() {
        for (seed in 1L..20L) {
            val data = randomData(150_000)
            assertArrayEquals("seed $seed", data, Transfer(duplicates = 0.2, reorder = 0.2, random = Random(seed)).run(data))
        }
    }

    @Test
    fun givesUpWhenTheOtherSideIsGone() {
        val transfer = Transfer(loss = 1.0)
        assertNull(transfer.run(randomData(5_000)))
        assertEquals("the advertisement and its retries", 5, transfer.packetsSent)
    }

    @Test
    fun ignoresImpossibleAdvertisements() {
        val (_, receiver) = connectedLinks()
        val manager = RnsLinkResourceManager { _, _, _ -> }
        for (parts in listOf(-1, 0, Int.MAX_VALUE)) {
            val packer = MessagePack.newDefaultBufferPacker()
            packer.packMapHeader(5)
            packer.packString("t").packInt(10).packString("d").packInt(10).packString("n").packInt(parts)
            for (key in listOf("h", "r")) packer.packString(key).packBinaryHeader(32).writePayload(ByteArray(32))
            manager.handleAdvertisement(packer.toByteArray(), receiver) { _, _, _ -> error("answered $parts parts") }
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

    private fun randomData(size: Int) = ByteArray(size).also { Random(size.toLong()).nextBytes(it) }

    /** Two devices and the connection between them. Time only passes when neither has anything left to send. */
    private inner class Transfer(
        private val loss: Double = 0.0,
        private val duplicates: Double = 0.0,
        private val reorder: Double = 0.0,
        private val random: Random = Random(1),
    ) {
        private val links = connectedLinks()
        private val queue = LinkedList<Triple<Boolean, Int, ByteArray>>()
        var partsSent = 0
        var packetsSent = 0

        fun partsNeeded(size: Int): Int {
            val segments = generateSequence(size) { it - SEGMENT_SIZE }.takeWhile { it > 0 }.map { minOf(it, SEGMENT_SIZE) }
            // 4 random bytes, padding to 16 bytes, and 48 bytes for the encryption.
            return segments.sumOf { (((it + 4) / 16 + 1) * 16 + 48 + PART_SIZE - 1) / PART_SIZE }
        }

        fun run(data: ByteArray): ByteArray? {
            val (sender, receiver) = links
            var result: ByteArray? = null
            val outgoing = RnsLinkResourceManager { _, _, _ -> }
            val incoming = RnsLinkResourceManager { bytes, _, _ ->
                assertNull("received twice", result)
                result = bytes
            }
            val toReceiver = { _: Int, context: Int, payload: ByteArray -> send(true, context, payload) }
            val toSender = { _: Int, context: Int, payload: ByteArray -> send(false, context, payload) }

            assertTrue(outgoing.advertise(data, sender, send = toReceiver))
            var now = System.currentTimeMillis()
            var quietChecks = 0
            while (quietChecks < 100) {
                val (forReceiver, context, payload) = queue.poll() ?: run {
                    quietChecks++
                    now += 5_000L
                    outgoing.retryStalledTransfers(now)
                    incoming.retryStalledTransfers(now)
                    null
                } ?: continue
                quietChecks = 0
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

        private fun send(toReceiver: Boolean, context: Int, payload: ByteArray) {
            packetsSent++
            if (context == RnsPacket.RESOURCE) partsSent++
            if (random.nextDouble() < loss) return
            val packet = Triple(toReceiver, context, payload)
            val position = if (random.nextDouble() < reorder) maxOf(0, queue.size - random.nextInt(8)) else queue.size
            queue.add(position, packet)
            if (random.nextDouble() < duplicates) queue.add(packet)
        }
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

    private companion object {
        const val PART_SIZE = 464
        const val SEGMENT_SIZE = 1024 * 1024 - 1
    }
}
