package com.remotesigner.broadcast

import androidx.annotation.VisibleForTesting
import com.remotesigner.ui.mempoolApiBase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
 * status. Returns a typed result instead of throwing; the only exception it
 * propagates is coroutine [CancellationException] — the in-flight HTTP call is
 * cancelled along with the coroutine, so leaving the Result screen doesn't leave
 * a poll request running to its timeout.
 *
 * - `GET {apiBase}/tx/{txid}/status` → `{ confirmed, block_height, block_hash }`
 * - `GET {apiBase}/blocks/tip/height` → current tip height (plain integer)
 */
class ConfirmationChecker @VisibleForTesting internal constructor(
    private val client: OkHttpClient,
    private val apiBase: (String) -> String,
) {
    constructor(client: OkHttpClient) : this(client, ::mempoolApiBase)

    /** Current [ConfirmationStatus] for [txid] on [network]. */
    suspend fun check(txid: String, network: String): ConfirmationStatus {
        return try {
            val base = apiBase(network)
            val status = fetchStatus(base, txid) ?: return ConfirmationStatus.Unavailable
            if (!status.confirmed) return ConfirmationStatus.InMempool
            // A confirmed tx with no usable block height is a bad response, not a
            // reason to fetch the tip — bail straight to Unavailable.
            if (status.blockHeight == null) return ConfirmationStatus.Unavailable
            confirmationStatusOf(true, status.blockHeight, fetchTipHeight(base))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ConfirmationStatus.Unavailable
        }
    }

    private data class TxStatus(val confirmed: Boolean, val blockHeight: Int?)

    private suspend fun fetchStatus(base: String, txid: String): TxStatus? {
        client.await(Request.Builder().url("$base/tx/$txid/status").get().build()).use { response ->
            if (response.code != 200) return null
            val body = response.body?.string()?.trim().orEmpty()
            if (body.isEmpty()) return null
            val json = JSONObject(body)
            val confirmed = json.optBoolean("confirmed", false)
            // Strict: a present-but-null or non-integer block_height is a malformed
            // response, not height 0. `getInt` throws on a non-integer (caught and
            // mapped to Unavailable) instead of fabricating a huge confirmation count.
            val blockHeight = if (json.isNull("block_height")) null else json.getInt("block_height")
            return TxStatus(confirmed, blockHeight)
        }
    }

    private suspend fun fetchTipHeight(base: String): Int? {
        client.await(Request.Builder().url("$base/blocks/tip/height").get().build()).use { response ->
            if (response.code != 200) return null
            return response.body?.string()?.trim()?.toIntOrNull()
        }
    }

    /**
     * Suspending [OkHttpClient] call that cancels the underlying [Call] when the
     * coroutine is cancelled, so a poll left in flight doesn't outlive the screen.
     */
    private suspend fun OkHttpClient.await(request: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onResponse(call: Call, response: Response) = cont.resume(response)

                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isCancelled) cont.resumeWithException(e)
                }
            })
        }
}
