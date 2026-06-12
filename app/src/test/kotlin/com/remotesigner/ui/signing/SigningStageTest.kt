package com.remotesigner.ui.signing

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the message contract between the signing producers and [deriveStage].
 * The string literals below are exact copies of what the producers emit
 * today — `SignerViewModel`, `SigningOrchestrator` (Kotlin) and `signer.py`,
 * `trezor_ui.py` (Python, surfaced with a "Python: " prefix). If one of
 * those strings changes, the matching test here must change with it.
 */
class SigningStageTest {

    @Test
    fun connectTrezorMessage_returnsWaiting() {
        assertEquals(
            SigningStage.Waiting,
            deriveStage("Connect Trezor via USB-C cable", hasPassphraseRequest = false, previousStage = null),
        )
    }

    @Test
    fun passphraseRequestSet_returnsPassphrase() {
        assertEquals(
            SigningStage.Passphrase,
            deriveStage("Python: Reading device fingerprint...", hasPassphraseRequest = true, previousStage = SigningStage.Waiting),
        )
    }

    @Test
    fun initializationMessages_withoutContext_returnWaiting() {
        // Never claim "Signing…" while the USB stack is still coming up —
        // these are every pre-passphrase message the producers emit today.
        val initMessages = listOf(
            "Connecting to Trezor...", // SignerViewModel initial (file-picker path)
            "Signing...", // SignerViewModel initial (inbox path)
            "Opening USB connection...",
            "Claiming interface & finding endpoints...",
            "USB bridge opened OK",
            "Starting Python signing (network=test)...",
            "Python: Parsing PSBT...",
            "Python: Connecting to Trezor...",
            "Python: Reading device fingerprint...",
            "Python: Checking derivation paths...",
            "Python: Preparing transaction...",
        )
        for (message in initMessages) {
            assertEquals(
                "expected Waiting for: $message",
                SigningStage.Waiting,
                deriveStage(message, hasPassphraseRequest = false, previousStage = null),
            )
            assertEquals(
                "expected Waiting for: $message",
                SigningStage.Waiting,
                deriveStage(message, hasPassphraseRequest = false, previousStage = SigningStage.Waiting),
            )
        }
    }

    @Test
    fun deviceActionPrompts_returnConfirm() {
        // trezor_ui.py button_request() + signer.py sign confirmation — every
        // prompt that needs a press on the device's own screen.
        val devicePrompts = listOf(
            "Python: Please confirm the output on your Trezor device.",
            "Python: Please confirm the transaction on your Trezor device.",
            "Python: Please enter passphrase on your Trezor device.",
            "Python: Please enter PIN on your Trezor device.",
            "Python: Please confirm the action on your Trezor device.",
            "Python: Warning shown on Trezor device — please review and confirm.",
            "Python: Operation successful — please dismiss on your Trezor device.",
            "Python: Signing transaction — please confirm on your Trezor...",
        )
        for (message in devicePrompts) {
            assertEquals(
                "expected Confirm for: $message",
                SigningStage.Confirm,
                deriveStage(message, hasPassphraseRequest = false, previousStage = SigningStage.Passphrase),
            )
        }
    }

    @Test
    fun staleMessageAfterPassphraseCleared_doesNotSkipConfirm() {
        // Regression (codex review): the moment the passphrase request
        // clears, the last progress message is stale ("Reading device
        // fingerprint...", or even the initial "Signing..."). The stage must
        // move to Confirm, not jump straight to Signing.
        assertEquals(
            SigningStage.Confirm,
            deriveStage("Signing...", hasPassphraseRequest = false, previousStage = SigningStage.Passphrase),
        )
        assertEquals(
            SigningStage.Confirm,
            deriveStage("Python: Reading device fingerprint...", hasPassphraseRequest = false, previousStage = SigningStage.Passphrase),
        )
    }

    @Test
    fun confirmHolds_untilSignaturesAreInserted() {
        assertEquals(
            SigningStage.Confirm,
            deriveStage("Python: Checking derivation paths...", hasPassphraseRequest = false, previousStage = SigningStage.Confirm),
        )
        assertEquals(
            SigningStage.Signing,
            deriveStage("Python: Inserting signatures into PSBT...", hasPassphraseRequest = false, previousStage = SigningStage.Confirm),
        )
    }

    @Test
    fun signingHolds_onUnknownMessage() {
        assertEquals(
            SigningStage.Signing,
            deriveStage("Python: some future progress message", hasPassphraseRequest = false, previousStage = SigningStage.Signing),
        )
    }

    @Test
    fun passphraseRequestWinsOverWaitingMessage() {
        // Pathological: message is stale "Connect Trezor" but passphrase
        // request is set. Waiting check still fires first because the
        // orchestrator only emits that progress string before the device is
        // open, so a passphrase request alongside it would be a logic bug
        // we'd want to surface — keep Waiting to reflect what the user sees.
        assertEquals(
            SigningStage.Waiting,
            deriveStage("Connect Trezor via USB-C cable", hasPassphraseRequest = true, previousStage = null),
        )
    }

    @Test
    fun deviceActionPrompt_confirmPrompts_useStandardCopy() {
        // Confirmation prompts keep the sheet's standard confirm-outputs copy.
        assertEquals(null, deviceActionPrompt("Python: Please confirm the output on your Trezor device."))
        assertEquals(null, deviceActionPrompt("Python: Please confirm the transaction on your Trezor device."))
        assertEquals(null, deviceActionPrompt("Python: Signing transaction — please confirm on your Trezor..."))
        assertEquals(null, deviceActionPrompt("Python: Warning shown on Trezor device — please review and confirm."))
    }

    @Test
    fun deviceActionPrompt_nonConfirmPrompts_shownVerbatim() {
        // PIN / on-device passphrase prompts would be misdescribed by
        // "Confirm each output" — surface the device's own instruction.
        assertEquals(
            "Please enter PIN on your Trezor device.",
            deviceActionPrompt("Python: Please enter PIN on your Trezor device."),
        )
        assertEquals(
            "Please enter passphrase on your Trezor device.",
            deviceActionPrompt("Python: Please enter passphrase on your Trezor device."),
        )
    }

    @Test
    fun deviceActionPrompt_nonDeviceMessages_returnNull() {
        assertEquals(null, deviceActionPrompt("Python: Preparing transaction..."))
        assertEquals(null, deviceActionPrompt("Connect Trezor via USB-C cable"))
    }

    @Test
    fun trezorConnection_mapping() {
        assertEquals(TrezorConnection.Waiting, deriveTrezorConnection(SigningStage.Waiting))
        assertEquals(TrezorConnection.Connected, deriveTrezorConnection(SigningStage.Passphrase))
        assertEquals(TrezorConnection.Connected, deriveTrezorConnection(SigningStage.Confirm))
        assertEquals(TrezorConnection.Connected, deriveTrezorConnection(SigningStage.Signing))
    }
}
