package com.remotesigner.ui.signing

import com.remotesigner.bridge.SigningOrchestrator

/**
 * Stages of the signing flow surfaced by the redesigned screen. Maps the
 * prototype's `passphrase | confirm | signing | done` plus a `waiting` state
 * for the period before the Trezor is plugged in. `done` is intentionally
 * absent — when signing completes the app transitions to `AppState.Result`
 * and the Signing screen unmounts.
 */
enum class SigningStage { Waiting, Passphrase, Confirm, Signing }

/**
 * Live Trezor connection state shown in the header pill.
 */
enum class TrezorConnection { Connected, Waiting, Disconnected }

/**
 * Substrings that classify progress messages emitted by the Python side of
 * the signing flow. The producers own the contract:
 *
 *  - `trezor_ui.py button_request()` — every prompt mentions "Trezor device"
 *    ("Please confirm the output on your Trezor device.", "Warning shown on
 *    Trezor device — please review and confirm.", …).
 *  - `signer.py` — "Signing transaction — please confirm on your Trezor..."
 *    (matches [DEVICE_ACTION_MARKER]) and "Inserting signatures into PSBT..."
 *    (the post-confirmation phase, matches [INSERTING_SIGNATURES_MARKER]).
 *
 * Constants can't be shared across the language boundary, so
 * `SigningStageTest` (Kotlin) and `test_trezor_ui.py` (Python) pin every
 * string the producers emit today — if a message changes, those tests are
 * the tripwire.
 */
private const val DEVICE_ACTION_MARKER = "on your Trezor"
private const val DEVICE_PROMPT_MARKER = "Trezor device"
private const val INSERTING_SIGNATURES_MARKER = "Inserting signatures"

/** True when [message] is a prompt asking the user to act on the device's own screen. */
fun isDeviceActionMessage(message: String): Boolean =
    message.contains(DEVICE_ACTION_MARKER) || message.contains(DEVICE_PROMPT_MARKER)

/**
 * The device prompt to surface verbatim in the confirm sheet, or null when
 * the standard confirm-outputs copy applies. Output/transaction confirmation
 * prompts use the standard copy; everything else (enter PIN, enter
 * passphrase on device, warnings the standard copy would misdescribe) is
 * shown as-is, stripped of the log "Python: " prefix.
 */
fun deviceActionPrompt(message: String): String? {
    if (!isDeviceActionMessage(message)) return null
    val prompt = message.removePrefix("Python: ")
    return if (prompt.contains("confirm", ignoreCase = true)) null else prompt
}

/**
 * Derive the current stage from the signals the existing data layer already
 * surfaces (`AppState.Signing.message` + `passphraseRequest`). [previousStage]
 * is the stage we returned on the previous tick — used to hold position when
 * the current message carries no stage signal of its own.
 *
 * Rules (first match wins):
 * 1. The orchestrator is asking the user to plug the Trezor in
 *    ([SigningOrchestrator.MSG_CONNECT_TREZOR]) → `Waiting`.
 * 2. An open passphrase request → `Passphrase`.
 * 3. The device is waiting for a press on its own screen
 *    ([isDeviceActionMessage]) → `Confirm`.
 * 4. Signatures are being inserted into the PSBT
 *    ([INSERTING_SIGNATURES_MARKER]) → `Signing`.
 * 5. No signal in the message: hold the previous stage — in particular a
 *    stale message right after the passphrase request clears must not skip
 *    the `Confirm` stage. With no previous stage either (initialization
 *    messages like "Opening USB connection...") default to `Waiting`:
 *    claiming "Signing…" before the device is even open would lie to the
 *    user about what the secure element is doing.
 */
fun deriveStage(
    message: String,
    hasPassphraseRequest: Boolean,
    previousStage: SigningStage?,
): SigningStage {
    if (message.startsWith(SigningOrchestrator.MSG_CONNECT_TREZOR)) return SigningStage.Waiting
    if (hasPassphraseRequest) return SigningStage.Passphrase
    if (isDeviceActionMessage(message)) return SigningStage.Confirm
    if (message.contains(INSERTING_SIGNATURES_MARKER)) return SigningStage.Signing
    return when (previousStage) {
        SigningStage.Passphrase, SigningStage.Confirm -> SigningStage.Confirm
        SigningStage.Signing -> SigningStage.Signing
        SigningStage.Waiting, null -> SigningStage.Waiting
    }
}

fun deriveTrezorConnection(stage: SigningStage): TrezorConnection = when (stage) {
    SigningStage.Waiting -> TrezorConnection.Waiting
    SigningStage.Passphrase, SigningStage.Confirm, SigningStage.Signing -> TrezorConnection.Connected
}

internal data class StageCopy(val title: String, val sub: String)

internal fun stageCopy(stage: SigningStage): StageCopy = when (stage) {
    SigningStage.Waiting -> StageCopy("Plug in your Trezor", "Connect via USB-C OTG cable.")
    SigningStage.Passphrase -> StageCopy("Enter your passphrase", "Choose where to enter it.")
    SigningStage.Confirm -> StageCopy("Confirm on device", "Check each output on the Trezor screen.")
    SigningStage.Signing -> StageCopy("Signing…", "Talking to the secure element.")
}

internal data class PillCopy(val text: String)

internal fun pillCopy(connection: TrezorConnection): PillCopy = when (connection) {
    TrezorConnection.Connected -> PillCopy("Trezor ready")
    TrezorConnection.Waiting -> PillCopy("Plug in Trezor")
    TrezorConnection.Disconnected -> PillCopy("Not connected")
}
