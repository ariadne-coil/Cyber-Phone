package org.fossify.mesh

import android.app.Application
import android.content.Context
import android.content.Intent
import org.fossify.commons.helpers.PREFS_KEY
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class MeshManagerTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val config = MeshConfig.newInstance(context)

    @Before
    fun setUp() {
        // RnsNode only forgets what it heard when it was running.
        RnsNode.start(context, routing = false)
        RnsNode.stop()
        config.meshMode = MeshMode.MESH_WITH_FALLBACK.id
    }

    @After
    fun tearDown() = RnsNode.stop()

    @Test
    fun countsPhonesAndNotTheirAddresses() {
        assertEquals(0, RnsNode.getNearbyPhoneCount())

        val ben = RnsIdentity.generate()
        announce(ben, "lxmf", "delivery")
        announce(ben, "cyberphone", "call")
        assertEquals(1, RnsNode.getNearbyPhoneCount())

        announce(RnsIdentity.generate(), "lxmf", "delivery", hops = 1)
        assertEquals("a phone behind another one is not nearby", 1, RnsNode.getNearbyPhoneCount())

        announce(ben, "lxmf", "delivery", hops = 1)
        assertEquals("another phone repeated it", 1, RnsNode.getNearbyPhoneCount())

        announce(RnsIdentity.generate(), "lxmf", "delivery", context = RnsPacket.PATH_RESPONSE)
        assertEquals("another phone told its address", 1, RnsNode.getNearbyPhoneCount())

        announce(RnsIdentity.generate(), "lxmf", "delivery")
        assertEquals(2, RnsNode.getNearbyPhoneCount())
        assertFalse("repeating an announce is not a message for others", RnsNode.hasRecentRoutingActivity())
    }

    @Test
    fun introducesItselfWhenAPhoneAsks() {
        RnsNode.start(context, routing = false)
        RnsNode.removeInterface("udp") // No real network, it would bring back the own question.
        val me = destination(RnsIdentity.generate(), "lxmf", "delivery")
        RnsNode.registerDestination(me, { _, _ -> })
        RnsNode.addInterface(Recorder)

        RnsNode.askForPhones()
        val question = Recorder.packets.poll(1, TimeUnit.SECONDS)!!
        assertNull("only answers when asked", Recorder.packets.poll(2, TimeUnit.SECONDS))

        RnsNode.handleIncomingFromInterface(question, NoInterface)
        val answer = RnsPacket.fromRaw(Recorder.packets.poll(3, TimeUnit.SECONDS)!!)
        assertEquals(RnsPacket.ANNOUNCE, answer.packetType)
        assertArrayEquals(me.hash, answer.destination!!.hash)
        assertNull("answers once", Recorder.packets.poll(2, TimeUnit.SECONDS))
    }

    @Test
    fun isOnWhileAMeshModeIsSelected() {
        MeshManager.ensureRunning(context)
        assertEquals(MeshService::class.java.name, shadowOf(context).nextStartedService?.component?.className)

        config.meshMode = MeshMode.MESH_ONLY.id
        MeshManager.sync(context)
        assertEquals(MeshService::class.java.name, shadowOf(context).nextStartedService?.component?.className)
        assertNull(shadowOf(context).nextStoppedService)

        config.meshMode = MeshMode.STANDARD_ONLY.id
        MeshManager.sync(context)
        assertEquals(MeshService::class.java.name, shadowOf(context).nextStoppedService?.component?.className)
        MeshManager.ensureRunning(context)
        assertNull(shadowOf(context).nextStartedService)
    }

    @Test
    fun stopMeshInTheNotificationSelectsStandard() {
        val stop = Intent(context, MeshService::class.java).setAction(MeshService.ACTION_STOP)
        Robolectric.buildService(MeshService::class.java, stop).create().startCommand(0, 1)
        assertEquals(MeshMode.STANDARD_ONLY, config.getMeshMode())
    }

    @Test
    fun turnsTheMeshOffIfTheOldSwitchWasOff() {
        val prefs = context.getSharedPreferences(PREFS_KEY, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(MESH_ALWAYS_ON_ENABLED, true).commit()
        assertEquals(MeshMode.MESH_WITH_FALLBACK, MeshConfig.newInstance(context).getMeshMode())

        prefs.edit().putBoolean(MESH_ALWAYS_ON_ENABLED, false).commit()
        val updated = MeshConfig.newInstance(context)
        assertEquals(MeshMode.STANDARD_ONLY, updated.getMeshMode())

        updated.meshMode = MeshMode.MESH_ONLY.id
        assertEquals("only once", MeshMode.MESH_ONLY, MeshConfig.newInstance(context).getMeshMode())
    }

    private fun announce(identity: RnsIdentity, app: String, aspect: String, hops: Int = 0, context: Int = RnsPacket.NONE) {
        val packet = RnsAnnounce.build(destination(identity, app, aspect), context = context)
        val raw = packet.pack().also { it[1] = hops.toByte() }
        RnsNode.handleIncomingFromInterface(raw, NoInterface)
    }

    private fun destination(identity: RnsIdentity, app: String, aspect: String) =
        RnsDestination.create(identity, RnsDestination.IN, RnsDestination.SINGLE, app, listOf(aspect))

    private object Recorder : RnsInterface {
        val packets = LinkedBlockingQueue<ByteArray>()
        override val name = "recorder"
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(raw: ByteArray) {
            packets.add(raw)
        }
    }

    private object NoInterface : RnsInterface {
        override val name = "none"
        override fun start() = Unit
        override fun stop() = Unit
        override fun send(raw: ByteArray) = Unit
    }
}
