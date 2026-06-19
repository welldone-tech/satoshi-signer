package com.remotesigner.broadcast

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConfirmationCheckerTest {

    // ===== Pure status mapping (the acceptance criteria) =====

    @Test
    fun `unconfirmed maps to InMempool`() {
        assertEquals(
            ConfirmationStatus.InMempool,
            confirmationStatusOf(confirmed = false, blockHeight = null, tipHeight = null),
        )
    }

    @Test
    fun `unconfirmed stays InMempool even with heights present`() {
        assertEquals(
            ConfirmationStatus.InMempool,
            confirmationStatusOf(confirmed = false, blockHeight = 100, tipHeight = 200),
        )
    }

    @Test
    fun `just-mined block is one confirmation`() {
        assertEquals(
            ConfirmationStatus.Confirmed(1),
            confirmationStatusOf(confirmed = true, blockHeight = 800_000, tipHeight = 800_000),
        )
    }

    @Test
    fun `height delta yields N confirmations`() {
        assertEquals(
            ConfirmationStatus.Confirmed(3),
            confirmationStatusOf(confirmed = true, blockHeight = 800_000, tipHeight = 800_002),
        )
    }

    @Test
    fun `confirmations are capped at the cap`() {
        assertEquals(
            ConfirmationStatus.Confirmed(CONFIRMATION_CAP),
            confirmationStatusOf(confirmed = true, blockHeight = 800_000, tipHeight = 800_050),
        )
    }

    @Test
    fun `exactly cap confirmations is not over-counted`() {
        // tip - height + 1 == 6
        assertEquals(
            ConfirmationStatus.Confirmed(CONFIRMATION_CAP),
            confirmationStatusOf(confirmed = true, blockHeight = 800_000, tipHeight = 800_005),
        )
    }

    @Test
    fun `confirmed but missing block height is Unavailable`() {
        assertEquals(
            ConfirmationStatus.Unavailable,
            confirmationStatusOf(confirmed = true, blockHeight = null, tipHeight = 800_000),
        )
    }

    @Test
    fun `confirmed but missing tip height is Unavailable`() {
        assertEquals(
            ConfirmationStatus.Unavailable,
            confirmationStatusOf(confirmed = true, blockHeight = 800_000, tipHeight = null),
        )
    }

    @Test
    fun `tip behind mined block (reorg) falls back to InMempool`() {
        assertEquals(
            ConfirmationStatus.InMempool,
            confirmationStatusOf(confirmed = true, blockHeight = 800_010, tipHeight = 800_000),
        )
    }

    // ===== HTTP fetch + parse via MockWebServer =====

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun checker(): ConfirmationChecker {
        // The path that mempoolApiBase would return; the network arg is ignored
        // by this stub so any valid value reaches the same MockWebServer.
        val base = server.url("/api").toString().trimEnd('/')
        return ConfirmationChecker(client = OkHttpClient(), apiBase = { base })
    }

    private fun ConfirmationChecker.checkNow(txid: String, network: String): ConfirmationStatus =
        runBlocking { check(txid, network) }

    @Test
    fun `mempool tx returns InMempool without a tip request`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"confirmed":false}"""))
        val result = checker().checkNow("txid", "main")
        assertEquals(ConfirmationStatus.InMempool, result)
        // Only the status endpoint is hit — no tip lookup while unconfirmed.
        assertEquals(1, server.requestCount)
        assertEquals("/api/tx/txid/status", server.takeRequest().path)
    }

    @Test
    fun `confirmed tx computes confirmations from the tip`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"confirmed":true,"block_height":800000,"block_hash":"abc"}"""),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("800002"))
        val result = checker().checkNow("txid", "main")
        assertEquals(ConfirmationStatus.Confirmed(3), result)
        assertEquals(2, server.requestCount)
        assertEquals("/api/tx/txid/status", server.takeRequest().path)
        assertEquals("/api/blocks/tip/height", server.takeRequest().path)
    }

    @Test
    fun `confirmed tx caps confirmations at the cap`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"confirmed":true,"block_height":800000}"""),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("800100"))
        val result = checker().checkNow("txid", "main")
        assertEquals(ConfirmationStatus.Confirmed(CONFIRMATION_CAP), result)
    }

    @Test
    fun `non-200 status response is Unavailable`() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("Transaction not found"))
        assertEquals(ConfirmationStatus.Unavailable, checker().checkNow("txid", "main"))
    }

    @Test
    fun `malformed status body is Unavailable`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertEquals(ConfirmationStatus.Unavailable, checker().checkNow("txid", "main"))
    }

    @Test
    fun `confirmed with null block_height is Unavailable, not a fake count`() {
        // Regression: optInt would coerce a JSON-null height to 0 and report 6+.
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"confirmed":true,"block_height":null}"""),
        )
        val result = checker().checkNow("txid", "main")
        assertEquals(ConfirmationStatus.Unavailable, result)
        // No tip lookup is attempted once the height is known-bad.
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `confirmed with non-integer block_height is Unavailable`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"confirmed":true,"block_height":"oops"}"""),
        )
        assertEquals(ConfirmationStatus.Unavailable, checker().checkNow("txid", "main"))
    }

    @Test
    fun `confirmed but unreadable tip height is Unavailable`() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"confirmed":true,"block_height":800000}"""),
        )
        server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
        assertEquals(ConfirmationStatus.Unavailable, checker().checkNow("txid", "main"))
    }

    @Test
    fun `unreachable server is Unavailable, not a crash`() {
        // Port 1 has nothing listening — the connection is refused.
        val deadChecker = ConfirmationChecker(
            client = OkHttpClient(),
            apiBase = { "http://127.0.0.1:1/api" },
        )
        assertEquals(ConfirmationStatus.Unavailable, deadChecker.checkNow("txid", "main"))
    }

    @Test
    fun `status request targets the txid status path`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"confirmed":false}"""))
        checker().checkNow("deadbeef", "main")
        assertTrue(server.takeRequest().path!!.endsWith("/tx/deadbeef/status"))
    }
}
