package com.remotesigner.viewmodel

/**
 * Single source of truth for the [AppState.Result.broadcastStatus] strings
 * the ViewModel writes and the UI inspects. Keeping producer and consumer
 * on the same constants prevents drift — a unicode tweak in one site can
 * no longer silently re-enable a primary CTA mid-flight.
 */
object BroadcastStatus {
    const val IN_FLIGHT: String = "Broadcasting..."
    const val SUCCESS: String = "Broadcast successful"
    const val FAILED_PREFIX: String = "Broadcast failed"

    fun isInFlight(status: String?): Boolean = status == IN_FLIGHT
    fun isFailure(status: String?): Boolean =
        status != null && status.startsWith(FAILED_PREFIX)
}
