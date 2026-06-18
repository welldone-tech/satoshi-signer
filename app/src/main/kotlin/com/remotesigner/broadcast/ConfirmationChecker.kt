package com.remotesigner.broadcast

import androidx.annotation.VisibleForTesting
import com.remotesigner.ui.mempoolApiBase
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Confirmation count at or above which the Result screen stops counting and
 * shows "6+". Six is the conventional "deeply confirmed" threshold for Bitcoin.
 */
const val CONFIRMATION_CAP: Int = 6

/**
 * Live network status of a broadcast transaction, polled from the esplora /
 * mempool.space REST API and surfaced on the Result screen.
 */
sealed interface ConfirmationStatus {
    /** Accepted by the network, sitting in the mempool, not yet mined. */
    data object InMempool : ConfirmationStatus

    /** Mined. [count] is the confirmation count, coerced to `[1, CONFIRMATION_CAP]`. */
    data class Confirmed(val count: Int) : ConfirmationStatus

    /** Status could not be determined — unreachable API, unknown tx, bad response. */
    data object Unavailable : ConfirmationStatus
}

/**
 * Maps a raw esplora tx-status into a [ConfirmationStatus]. Pure — no HTTP and no
 * Android — so the status mapping (the acceptance criteria) is unit-testable on
 * its own:
 *
 * - not confirmed                       → [ConfirmationStatus.InMempool]
 * - confirmed, both heights known       → [ConfirmationStatus.Confirmed] (capped at [cap])
 * - confirmed, a height is missing      → [ConfirmationStatus.Unavailable]
 * - confirmed, tip below block (reorg)  → [ConfirmationStatus.InMempool]
 */
@VisibleForTesting
fun confirmationStatusOf(
    confirmed: Boolean,
    blockHeight: Int?,
    tipHeight: Int?,
    cap: Int = CONFIRMATION_CAP,
): ConfirmationStatus {
    if (!confirmed) return ConfirmationStatus.InMempool
    if (blockHeight == null || tipHeight == null) return ConfirmationStatus.Unavailable
    val confirmations = tipHeight - blockHeight + 1
    // A tip behind the mined block only happens mid-reorg / mid-sync; treat the
    // tx as not-yet-confirmed rather than reporting a nonsensical count.
    if (confirmations < 1) return ConfirmationStatus.InMempool
    return ConfirmationStatus.Confirmed(confirmations.coerceAtMost(cap))
}

/**
 * Polls the esplora / mempool.space REST API for a broadcast txid's network
 * status. Mirrors [TransactionBroadcaster]: a blocking call meant to run on
 * `Dispatchers.IO`, returning a typed result instead of throwing.
 *
 * - `GET {apiBase}/tx/{txid}/status` → `{ confirmed, block_height, block_hash }`
 * - `GET {apiBase}/blocks/tip/height` → current tip height (plain integer)
 */
class ConfirmationChecker @VisibleForTesting internal constructor(
    private val client: OkHttpClient,
    private val apiBase: (String) -> String,
) {
    constructor(client: OkHttpClient) : this(client, ::mempoolApiBase)

    /** Current [ConfirmationStatus] for [txid] on [network]. Never throws. */
    fun check(txid: String, network: String): ConfirmationStatus {
        return try {
            val base = apiBase(network)
            val status = fetchStatus(base, txid) ?: return ConfirmationStatus.Unavailable
            // Skip the extra tip request while the tx is still in the mempool.
            if (!status.confirmed) return ConfirmationStatus.InMempool
            confirmationStatusOf(true, status.blockHeight, fetchTipHeight(base))
        } catch (_: Exception) {
            ConfirmationStatus.Unavailable
        }
    }

    private data class TxStatus(val confirmed: Boolean, val blockHeight: Int?)

    private fun fetchStatus(base: String, txid: String): TxStatus? {
        val request = Request.Builder().url("$base/tx/$txid/status").get().build()
        client.newCall(request).execute().use { response ->
            if (response.code != 200) return null
            val body = response.body?.string()?.trim().orEmpty()
            if (body.isEmpty()) return null
            val json = JSONObject(body)
            val confirmed = json.optBoolean("confirmed", false)
            val blockHeight = if (json.has("block_height")) json.optInt("block_height") else null
            return TxStatus(confirmed, blockHeight)
        }
    }

    private fun fetchTipHeight(base: String): Int? {
        val request = Request.Builder().url("$base/blocks/tip/height").get().build()
        client.newCall(request).execute().use { response ->
            if (response.code != 200) return null
            return response.body?.string()?.trim()?.toIntOrNull()
        }
    }
}
