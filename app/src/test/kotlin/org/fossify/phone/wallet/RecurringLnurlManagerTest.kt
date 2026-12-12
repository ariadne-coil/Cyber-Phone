package org.fossify.phone.wallet

import com.sun.net.httpserver.HttpServer
import org.fossify.phone.extensions.config
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.InetAddress
import java.net.InetSocketAddress

/** Runs the real HTTP client and key code against a server on this computer. */
@RunWith(RobolectricTestRunner::class)
class RecurringLnurlManagerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val federationId = "ab".repeat(32)
    private val requests = mutableListOf<Triple<String, String, String>>()
    private var contentType = ""
    private var status = 200
    private var reply = ""
    private lateinit var server: HttpServer
    private lateinit var base: String

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        base = "http://127.0.0.1:${server.address.port}"
        server.createContext("/") { exchange ->
            requests += Triple(exchange.requestMethod, exchange.requestURI.path, exchange.requestBody.readBytes().decodeToString())
            val isRegistration = exchange.requestURI.path.endsWith("/paycodes")
            if (isRegistration) contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty()
            val body = (if (isRegistration) reply else """{"allowsNostr":true,"nostrPubkey":"$federationId"}""").toByteArray()
            exchange.sendResponseHeaders(if (isRegistration) status else 200, body.size.toLong().takeIf { it > 0 } ?: -1)
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After
    fun stopServer() = server.stop(0)

    private fun register() = RecurringLnurlManager.registerLnurlPaycodeBlocking(
        context = context,
        federation = FederationEntry(id = federationId, name = "Test", kind = "fedimint", recurringdApi = "$base/api/"),
    )

    /** The expected public keys come from OpenSSL. The last private key is the highest valid one. */
    @Test
    fun registersWithTheRightPublicKey() {
        val keys = listOf(
            "0000000000000000000000000000000000000000000000000000000000000001" to
                "0279be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798",
            "0000000000000000000000000000000000000000000000000000000000000002" to
                "02c6047f9441ed7d6d3045406e95c07cd85c778e4b8cef3ca7abac09b95c709ee5",
            "0102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f20" to
                "0284bf7562262bbd6940085748f3be6afa52ae317155181ece31b66351ccffa4b0",
            "fffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364140" to
                "0379be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798",
        )
        reply = """{"recurring_payment_code":"$base/pay"}"""
        for ((privateKey, publicKey) in keys) {
            requests.clear()
            context.config.setWalletRecurringRootPrivateKeyForFederation(federationId, privateKey)

            assertEquals(RecurringLnurlManager.RegistrationResult.Success("$base/pay", zapCapable = true), register())

            assertEquals(listOf("PUT" to "/api/lnv1/paycodes", "GET" to "/pay"), requests.map { it.first to it.second })
            assertEquals("application/json; charset=utf-8", contentType)
            val sent = JSONObject(requests.first().third)
            assertEquals(publicKey, sent.getString("payment_code_root_key"))
            assertEquals(federationId, sent.getString("federation_id"))
            assertEquals("LNURL", sent.getString("protocol"))
            assertEquals(privateKey, context.config.getWalletRecurringRootPrivateKeyForFederation(federationId))
        }
    }

    @Test
    fun reportsServerErrors() {
        status = 503
        reply = """{"error":"try later"}"""
        assertEquals(RecurringLnurlManager.RegistrationResult.Failure("try later"), register())

        status = 404
        reply = "<html>"
        assertEquals(
            RecurringLnurlManager.RegistrationResult.Failure("Recurring payment server request failed (HTTP 404)."),
            register(),
        )

        status = 200
        reply = "not json"
        assertEquals(
            RecurringLnurlManager.RegistrationResult.Failure("Recurring payment server returned an invalid response."),
            register(),
        )
    }

    @Test
    fun reportsAnUnreachableServer() {
        server.stop(0)
        val result = register()
        assertTrue(result is RecurringLnurlManager.RegistrationResult.Failure)
        assertEquals(
            RecurringLnurlManager.RegistrationResult.Failure("Could not connect to the recurring payment server."),
            result,
        )
    }
}
