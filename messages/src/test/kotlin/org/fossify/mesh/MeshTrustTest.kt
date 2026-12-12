package org.fossify.mesh

import org.fossify.mesh.call.MeshCallRouter
import org.fossify.mesh.lxmf.LxmfMessage
import org.fossify.mesh.lxmf.LxmfRouter
import org.fossify.mesh.rns.RnsAnnounce
import org.fossify.mesh.rns.RnsDestination
import org.fossify.mesh.rns.RnsIdentity
import org.fossify.mesh.rns.RnsInterface
import org.fossify.mesh.rns.RnsNode
import org.fossify.mesh.rns.RnsPacket
import org.fossify.mesh.rns.RnsResourceCodec
import org.fossify.mesh.rns.RnsResourceRequest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Plays a hostile device on the mesh. */
@RunWith(RobolectricTestRunner::class)
class MeshTrustTest {
    private val me = RnsIdentity.generate()
    private val anna = RnsIdentity.generate()
    private val stranger = RnsIdentity.generate()
    private val received = ArrayList<LxmfMessage>()
    private val listener: (LxmfMessage) -> Unit = { received.add(it) }

    @Before
    fun setUp() = LxmfRouter.addListener(listener)

    @After
    fun tearDown() {
        LxmfRouter.removeListener(listener)
        LxmfRouter.stop()
        RnsNode.removeInterface("recorder")
        RnsNode.stop()
    }

    @Test
    fun onlyAcceptsMessagesFromTheirRealSender() {
        announce(anna)
        receive(message(signedBy = stranger, claims = anna, text = "Send me money"))
        assertEquals(emptyList<String>(), received.map { it.content })

        receive(message(signedBy = anna, claims = anna, text = "Hi"))
        assertEquals(listOf("Hi"), received.map { it.content })
        assertTrue(received.single().signatureValidated)
    }

    @Test
    fun checksAMessageAgainOnceTheSenderIsKnown() {
        val carla = RnsIdentity.generate()
        receive(message(signedBy = stranger, claims = carla, text = "Fake"))
        receive(message(signedBy = carla, claims = carla, text = "Real"))
        assertEquals("nothing is shown before the check", 0, received.size)

        val announce = announce(carla)
        call("handleAnnounce", announce)
        assertEquals(listOf("Real"), received.map { it.content })
        assertTrue(received.single().signatureValidated)
    }

    @Test
    fun onlyTheProvenCallerGetsTheirName() {
        assertTrue(MeshCallRouter.isCaller(anna, delivery(anna).hash, callDestination(anna).hash))
        assertFalse(MeshCallRouter.isCaller(stranger, delivery(anna).hash, callDestination(anna).hash))
        assertFalse(MeshCallRouter.isCaller(stranger, delivery(anna).hash, callDestination(stranger).hash))

        announce(anna)
        val sessions = ArrayList<MeshCallRouter.MeshCallSession>()
        val calls = object : MeshCallRouter.Listener {
            override fun onIncomingInvite(session: MeshCallRouter.MeshCallSession) {
                sessions.add(session)
            }
            override fun onCallAccepted(sessionId: ByteArray) = Unit
            override fun onCallDeclined(sessionId: ByteArray) = Unit
            override fun onCallEnded(sessionId: ByteArray) = Unit
            override fun onAudioFrame(sessionId: ByteArray, sequence: Int, payload: ByteArray) = Unit
        }
        MeshCallRouter.addListener(calls)
        MeshCallRouter::class.java.getDeclaredMethod(
            "handleInvite", ByteArray::class.java, Int::class.java, ByteArray::class.java, ByteArray::class.java, ByteArray::class.java
        ).apply { isAccessible = true }
            .invoke(MeshCallRouter, ByteArray(8) { 1 }, 0, delivery(anna).hash, callDestination(anna).hash, null)
        MeshCallRouter.removeListener(calls)
        assertArrayEquals("rings, but without a name", ByteArray(0), sessions.single().remoteDeliveryHash)
    }

    @Test
    fun damagedPacketsDoNotCrashTheApp() {
        val destination = delivery(me, RnsDestination.IN)
        var delivered = 0
        RnsNode.registerDestination(destination, { packet, payload ->
            delivered++
            call("handleIncoming", packet, payload)
        })
        val header = ByteArray(80)
        val hugeArray = byteArrayOf(0xDD.toByte(), 0x7F, -1, -1, -1)
        val hugeBinary = byteArrayOf(0x94.toByte(), 0xC6.toByte(), 0x7F, -1, -1, -1)
        for (payload in listOf(ByteArray(0), ByteArray(10), header, header + hugeArray, header + hugeBinary, header + 0xC1.toByte())) {
            val packet = RnsPacket(destination = destination, data = destination.encrypt(payload))
            RnsNode.handleIncomingFromInterface(packet.pack(), NoInterface)
        }
        for (size in 0..60) RnsNode.handleIncomingFromInterface(ByteArray(size) { -1 }, NoInterface)
        assertEquals(6, delivered)
        assertEquals(0, received.size)
    }

    @Test
    fun othersCannotReadLargeMessages() {
        val secret = "The secret is 4711. "
        val local = delivery(me, RnsDestination.IN)
        RnsNode.registerDestination(local, { _, _ -> })
        LxmfRouter::class.java.getDeclaredField("deliveryDestination").apply { isAccessible = true }.set(LxmfRouter, local)
        RnsNode.addInterface(Recorder)
        val packets = Recorder.packets

        announce(anna)
        assertTrue(LxmfRouter.sendText(delivery(anna).hash, secret.repeat(200)))
        assertEquals("a neighbor gets it over the link only", 0, packets.count { it.context == RnsPacket.RESOURCE_ADV })

        announce(anna, hops = 1)
        assertTrue(LxmfRouter.sendText(delivery(anna).hash, secret.repeat(200)))
        val offer = RnsResourceCodec.unpackAdvertisement(packets.single { it.context == RnsPacket.RESOURCE_ADV }.data)!!

        val request = RnsPacket(
            destination = RnsDestination.fromHash(delivery(me).hash, RnsDestination.PLAIN),
            data = RnsResourceCodec.packRequest(RnsResourceRequest(offer.hash, delivery(anna).hash, offer.kind, emptyList())),
            context = RnsPacket.RESOURCE_REQ
        )
        repeat(3) { RnsNode.handleIncomingFromInterface(request.pack(), NoInterface) }
        val parts = packets.filter { it.context == RnsPacket.RESOURCE }.map { RnsResourceCodec.unpackChunk(it.data)!! }
        assertEquals("copies of the request are ignored", offer.totalParts, parts.size)

        val data = parts.sortedBy { it.index }.fold(ByteArray(0)) { all, part -> all + part.data }
        assertFalse(packets.any { String(it.data, Charsets.ISO_8859_1).contains("4711") })
        assertTrue(String(anna.decrypt(data)!!, Charsets.ISO_8859_1).contains(secret.repeat(200)))
        assertNull(stranger.decrypt(data))
    }

    private fun message(signedBy: RnsIdentity, claims: RnsIdentity, text: String): LxmfMessage {
        val source = RnsDestination.createWithHash(
            signedBy, RnsDestination.OUT, RnsDestination.SINGLE, "lxmf", listOf("delivery"), delivery(claims).hash
        )
        val packed = LxmfMessage.createOutgoing(delivery(me), source, "", text).pack()
        return LxmfMessage.unpackFromBytes(packed, RnsNode::recallIdentity)
    }

    private fun receive(message: LxmfMessage) = call("acceptIncoming", message)

    private fun announce(identity: RnsIdentity, hops: Int = 0): RnsAnnounce {
        val packet = RnsAnnounce.build(delivery(identity, RnsDestination.IN))
        RnsNode.handleIncomingFromInterface(packet.pack().also { it[1] = hops.toByte() }, NoInterface)
        return RnsAnnounce.validate(RnsPacket.fromRaw(packet.pack()))!!
    }

    private fun delivery(identity: RnsIdentity, direction: Int = RnsDestination.OUT) =
        RnsDestination.create(identity, direction, RnsDestination.SINGLE, "lxmf", listOf("delivery"))

    private fun callDestination(identity: RnsIdentity) =
        RnsDestination.create(identity, RnsDestination.OUT, RnsDestination.SINGLE, "cyberphone", listOf("call"))

    private fun call(name: String, vararg args: Any) {
        LxmfRouter::class.java.declaredMethods.single { it.name == name && it.parameterCount == args.size }
            .apply { isAccessible = true }.invoke(LxmfRouter, *args)
    }

    private object Recorder : RnsInterface {
        val packets = ArrayList<RnsPacket>()
        override val name = "recorder"
        override fun start() = packets.clear()
        override fun stop() = Unit
        override fun send(raw: ByteArray) {
            packets.add(RnsPacket.fromRaw(raw))
        }
    }

    private object NoInterface : RnsInterface {
        override val name = "test"
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(raw: ByteArray) = Unit
    }
}
