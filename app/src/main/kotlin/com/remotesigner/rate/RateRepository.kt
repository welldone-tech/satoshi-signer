package com.remotesigner.rate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Fetches the current BTC→USD exchange rate from mempool.space and caches the
 * last good value. The rate is **display-only** — it drives the approximate
 * fiat sub-lines and never blocks signing.
 *
 * Reuses the OkHttp client built in `SignerViewModelFactory` (the same one used
 * for broadcasting), matching `TransactionBroadcaster`'s synchronous-call style.
 */
class RateRepository(
    private val client: OkHttpClient,
    private val baseUrl: String = "https://mempool.space",
) {
    private val _rateUsd = MutableStateFlow<Double?>(null)

    /** USD per 1 BTC; null until the first successful fetch. */
    val rateUsd: StateFlow<Double?> = _rateUsd.asStateFlow()

    /**
     * Fetches the latest rate off the main thread. Updates [rateUsd] **only on
     * success**, so a transient network failure keeps the last good value
     * rather than blanking an already-shown fiat line.
     */
    suspend fun refresh() {
        val rate = withContext(Dispatchers.IO) { fetchUsdRate() }
        if (rate != null) _rateUsd.value = rate
    }

    private fun fetchUsdRate(): Double? =
        try {
            val request = Request.Builder()
                .url("$baseUrl/api/v1/prices")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                parseMempoolUsdRate(response.body?.string() ?: return null)
            }
        } catch (_: IOException) {
            null
        }
}

// mempool.space /api/v1/prices returns a flat object like
// {"time":1703…, "USD":96453, "EUR":…, …}. Parsed by hand (not org.json) so it
// stays unit-testable on the JVM: the project sets
// `unitTests.isReturnDefaultValues = true`, under which android.jar's org.json
// stub returns defaults and cannot actually parse. Returns null when USD is
// absent, non-numeric, or non-positive.
private val USD_RATE = Regex("\"USD\"\\s*:\\s*(\\d+(?:\\.\\d+)?)")

fun parseMempoolUsdRate(body: String): Double? {
    val value = USD_RATE.find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
    return if (value > 0.0) value else null
}
