package com.remotesigner.rate

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RateRepositoryTest {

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

    private fun repo(): RateRepository =
        RateRepository(client = OkHttpClient(), baseUrl = server.url("").toString().trimEnd('/'))

    // --- parseMempoolUsdRate (the "rate mapping") ---

    @Test
    fun parse_extractsUsdAsWholeDollars() {
        val body = """{"time":1703252411,"USD":96453,"EUR":88123,"GBP":76234}"""
        assertEquals(96453.0, parseMempoolUsdRate(body)!!, 0.0)
    }

    @Test
    fun parse_extractsUsdWithDecimals() {
        assertEquals(96453.27, parseMempoolUsdRate("""{"USD":96453.27}""")!!, 0.0)
    }

    @Test
    fun parse_toleratesWhitespace() {
        assertEquals(42000.0, parseMempoolUsdRate("""{ "USD" :  42000 }""")!!, 0.0)
    }

    @Test
    fun parse_returnsNull_whenUsdMissing() {
        assertNull(parseMempoolUsdRate("""{"EUR":88123,"GBP":76234}"""))
    }

    @Test
    fun parse_returnsNull_whenNonPositive() {
        assertNull(parseMempoolUsdRate("""{"USD":0}"""))
    }

    @Test
    fun parse_returnsNull_onGarbage() {
        assertNull(parseMempoolUsdRate("not json at all"))
    }

    // --- refresh() fetch path ---

    @Test
    fun refresh_updatesRate_onSuccess() = runTest {
        server.enqueue(MockResponse().setBody("""{"time":1,"USD":96453}"""))
        val repo = repo()
        assertNull(repo.rateUsd.value)

        repo.refresh()

        assertEquals(96453.0, repo.rateUsd.value!!, 0.0)
    }

    @Test
    fun refresh_keepsLastGoodValue_onHttpError() = runTest {
        server.enqueue(MockResponse().setBody("""{"USD":96453}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        val repo = repo()

        repo.refresh()
        assertEquals(96453.0, repo.rateUsd.value!!, 0.0)

        // A later failing refresh must not blank the already-shown rate.
        repo.refresh()
        assertEquals(96453.0, repo.rateUsd.value!!, 0.0)
    }

    @Test
    fun refresh_leavesRateNull_whenFirstFetchFails() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val repo = repo()

        repo.refresh()

        assertNull(repo.rateUsd.value)
    }
}
