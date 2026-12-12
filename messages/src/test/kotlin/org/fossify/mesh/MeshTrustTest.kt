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
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun message(signedBy: RnsIdentity, claims: RnsIdentity, text: String): LxmfMessage {
        val source = RnsDestination.createWithHash(
            signedBy, RnsDestination.OUT, RnsDestination.SINGLE, "lxmf", listOf("delivery"), delivery(claims).hash
        )
        val packed = LxmfMessage.createOutgoing(delivery(me), source, "", text).pack()
        return LxmfMessage.unpackFromBytes(packed, RnsNode::recallIdentity)
    }

    private fun receive(message: LxmfMessage) = call("acceptIncoming", message)

    private fun announce(identity: RnsIdentity): RnsAnnounce {
        val packet = RnsAnnounce.build(delivery(identity, RnsDestination.IN))
        RnsNode.handleIncomingFromInterface(packet.pack(), NoInterface)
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

    private object NoInterface : RnsInterface {
        override val name = "test"
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(raw: ByteArray) = Unit
    }
}
