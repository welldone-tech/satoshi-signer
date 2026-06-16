package com.remotesigner

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.remotesigner.nfc.NfcReadResult
import com.remotesigner.ui.EncryptPassphraseScreen
import com.remotesigner.viewmodel.AppState
import com.remotesigner.ui.ErrorScreen
import com.remotesigner.ui.ResultScreen
import com.remotesigner.ui.SigningScreen
import com.remotesigner.ui.TransactionReviewScreen
import com.remotesigner.ui.theme.SatoshiSignerTheme
import org.junit.Rule
import org.junit.Test

class ScreenRenderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun transactionReviewScreen_displaysDetails() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                TransactionReviewScreen(
                    state = TestFixtures.reviewState,
                    contacts = emptyList(),
                    onSign = {},
                    onCancel = {},
                    onSaveContact = { _, _, _ -> },
                )
            }
        }
        composeTestRule.onNodeWithText("Review transaction").assertIsDisplayed()
        // reviewState has two signers, so the screen renders the multisig CTA.
        composeTestRule.onNodeWithText("Sign my share on Trezor").assertIsDisplayed()
    }

    @Test
    fun transactionReviewScreen_displaysOpReturn() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                TransactionReviewScreen(
                    state = TestFixtures.reviewStateWithOpReturn,
                    contacts = emptyList(),
                    onSign = {},
                    onCancel = {},
                    onSaveContact = { _, _, _ -> },
                )
            }
        }
        // The OP_RETURN card sits below the fold on the shorter physical-device
        // viewport (SIG-12 added the system-bar inset) — scroll each into view,
        // matching TransactionReviewScreenTest.multisigWithMemo_renders.
        composeTestRule.onNodeWithText("MEMO · OP_RETURN").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("\"Your ad here - https://aads.com/\"")
            .performScrollTo().assertIsDisplayed()
    }

    @Test
    fun transactionReviewScreen_displaysDescription() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                TransactionReviewScreen(
                    state = TestFixtures.reviewStateWithDescription,
                    contacts = emptyList(),
                    onSign = {},
                    onCancel = {},
                    onSaveContact = { _, _, _ -> },
                )
            }
        }
        composeTestRule.onNodeWithText("Payment for server hosting — March 2026")
            .assertIsDisplayed()
    }

    @Test
    fun transactionReviewScreen_hidesDescriptionWhenNull() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                TransactionReviewScreen(
                    state = TestFixtures.reviewState,
                    contacts = emptyList(),
                    onSign = {},
                    onCancel = {},
                    onSaveContact = { _, _, _ -> },
                )
            }
        }
        // reviewState has description = null (default)
        composeTestRule.onNodeWithText("Review transaction").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign my share on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("Payment for server hosting — March 2026")
            .assertDoesNotExist()
    }

    @Test
    fun signingScreen_displaysProgress() {
        val state = TestFixtures.signingState
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = state.message,
                    log = state.log,
                    passphraseRequest = null,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Signing").assertIsDisplayed()
        // Eyebrow uppercases its text.
        composeTestRule.onNodeWithText("TREZOR SAFE 3 · USB-C").assertIsDisplayed()
        composeTestRule.onNodeWithText("STAY OFFLINE").assertIsDisplayed()
    }

    @Test
    fun resultScreen_singleSigSigned_rendersSignedHero() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = TestFixtures.resultSignedMainnet,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        // "Signed" appears exactly twice: header title + Status row value.
        composeTestRule.onAllNodesWithText("Signed").assertCountEquals(2)
        // Eyebrow (uppercased) + display title + subhead
        composeTestRule.onNodeWithText("SIGNATURE COMPLETE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transaction signed offline.").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "You're still offline. Broadcast when you're ready."
        ).assertIsDisplayed()
        // Action buttons
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy raw hex").assertIsDisplayed()
        // Broadcast-only buttons absent
        composeTestRule.onNodeWithText("View on mempool.space").assertDoesNotExist()
        composeTestRule.onNodeWithText("Back to home").assertDoesNotExist()
    }

    @Test
    fun resultScreen_singleSigSigned_showsTxidDerivedFromRawTx() {
        // SIG-14: the signed (not-yet-broadcast) single-sig state shows the
        // transaction's TXID, derived from the signed raw tx, to match the
        // prototype. rawHex below is a valid segwit tx (marker/flag + witness).
        val signed = AppState.Result(
            isComplete = true,
            txid = null,
            rawHex = "0200000000010111111111111111111111111111111111111111111111" +
                "111111111111111111110000000000ffffffff0100f2052a010000001600141111" +
                "1111111111111111111111111111111111110202aabb01cc00000000",
            network = "main",
            amountSats = 5_000_000L,
            feeSats = 2_100L,
        )
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = signed,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("TXID").assertIsDisplayed()
        // Assert the derived value, not just the label — guards against showing
        // a wtxid or placeholder. Addr renders head 8 + … + tail 8 of the txid
        // fa3092d91344c9b691f64f5067a4ffc58ce4269e856c4f9bc72479a7a7580d86.
        composeTestRule.onNodeWithText("fa3092d9…a7580d86").assertIsDisplayed()
    }

    @Test
    fun resultScreen_singleSigBroadcast_rendersBroadcastHero() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = TestFixtures.resultComplete,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        // "Broadcast" appears exactly twice: header title + Status row value.
        composeTestRule.onAllNodesWithText("Broadcast").assertCountEquals(2)
        composeTestRule.onNodeWithText("LIVE ON THE NETWORK").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transaction broadcast.").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "It's in the mempool — mempool.space accepted it."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("View on mempool.space").assertIsDisplayed()
        composeTestRule.onNodeWithText("Back to home").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertDoesNotExist()
        composeTestRule.onNodeWithText("Copy raw hex").assertDoesNotExist()
    }

    @Test
    fun resultScreen_multisigPartial_rendersAwaitingCosignerHero() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = TestFixtures.resultPartial,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Signed").assertIsDisplayed()
        composeTestRule.onNodeWithText("SIGNATURE COMPLETE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your share is signed.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Share signed PSBT").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy PSBT (base64)").assertIsDisplayed()
        // Broadcast actions are not present in multisig partial
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertDoesNotExist()
        composeTestRule.onNodeWithText("View on mempool.space").assertDoesNotExist()
    }

    @Test
    fun errorScreen_displaysMessageAndButtons() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ErrorScreen(
                    message = TestFixtures.errorState.message,
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Error").assertIsDisplayed()
        composeTestRule.onNodeWithText(TestFixtures.errorState.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy Error").assertIsDisplayed()
    }

    @Test
    fun errorScreen_withSigningLog() {
        val longMessage = "Signing error: timeout\n\n--- Log ---\nOpening USB...\nClaiming interface...\nPython: Parsing PSBT...\nPython: Signing...\nConnection lost"
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ErrorScreen(
                    message = longMessage,
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Error").assertIsDisplayed()
        composeTestRule.onNodeWithText(longMessage).assertIsDisplayed()
    }

    @Test
    fun signingScreen_logHiddenByDefault() {
        val state = TestFixtures.signingStateWithLog
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = state.message,
                    log = state.log,
                    passphraseRequest = null,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Show log").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEBUG LOG").assertDoesNotExist()
        composeTestRule.onNodeWithText(state.log).assertDoesNotExist()
    }

    @Test
    fun signingScreen_showLogRevealsDebugLog() {
        val state = TestFixtures.signingStateWithLog
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = state.message,
                    log = state.log,
                    passphraseRequest = null,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Show log").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hide log").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEBUG LOG").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy").assertIsDisplayed()
        composeTestRule.onNodeWithText(state.log).assertIsDisplayed()
    }

    @Test
    fun signingScreen_hideLogCollapsesDebugLog() {
        val state = TestFixtures.signingStateWithLog
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = state.message,
                    log = state.log,
                    passphraseRequest = null,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Show log").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hide log").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Show log").assertIsDisplayed()
        composeTestRule.onNodeWithText("DEBUG LOG").assertDoesNotExist()
        composeTestRule.onNodeWithText(state.log).assertDoesNotExist()
    }

    @Test
    fun signingScreen_displaysCancelButton() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = null,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Cancel signing").assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_onDeviceAvailable() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("PASSPHRASE REQUIRED").assertIsDisplayed()
        composeTestRule.onNodeWithText("Where do you want to enter it?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Type on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("Type on this phone").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue").assertIsDisplayed()
        // The sheet's "Cancel" plus the screen's "Cancel signing"
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel signing").assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_phoneOnly_preselectsPhoneAndShowsField() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestPhoneOnly,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("PASSPHRASE REQUIRED").assertIsDisplayed()
        composeTestRule.onNodeWithTag("passphraseField").assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_phoneMode_revealsPassphraseField() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Type on this phone").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("passphraseField").assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_showsNfcOption_whenAvailable() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    nfcAvailable = true,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Type on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("Type on this phone").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tap an NFC tag").assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_hidesNfcOption_whenUnavailable() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    nfcAvailable = false,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Type on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("Type on this phone").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tap an NFC tag").assertDoesNotExist()
    }

    @Test
    fun signingScreen_passphraseSheet_nfcMode_showsAffordance() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    nfcAvailable = true,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Tap an NFC tag").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(
            "Tap Continue, then hold the NFC tag to the back of the phone.",
        ).assertIsDisplayed()
    }

    @Test
    fun signingScreen_passphraseSheet_nfcErrorShown() {
        var nfcTagResult by mutableStateOf<NfcReadResult?>(null)

        composeTestRule.setContent {
            SatoshiSignerTheme {
                SigningScreen(
                    message = "Signing...",
                    log = "",
                    passphraseRequest = TestFixtures.passphraseRequestOnDevice,
                    accountPathRequest = null,
                    nfcAvailable = true,
                    nfcTagResult = nfcTagResult,
                    onCancel = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Tap an NFC tag").performClick()
        composeTestRule.runOnIdle {
            nfcTagResult = NfcReadResult.Error("No text found on tag")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("No text found on tag").assertIsDisplayed()
    }

    @Test
    fun encryptPassphraseScreen_rendersInitialState() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                EncryptPassphraseScreen(
                    onEncrypt = { it },
                    onBack = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Encrypt for NFC").assertIsDisplayed()
        composeTestRule.onNodeWithText("Encrypt with your Nostr key").assertIsDisplayed()
    }

    @Test
    fun encryptPassphraseScreen_showsResultAfterEncrypt() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                EncryptPassphraseScreen(
                    onEncrypt = { "fakeCipherText?iv=fakeIv" },
                    onBack = {},
                )
            }
        }
        composeTestRule.onNodeWithTag("passphraseField")
            .performTextInput("test passphrase")
        composeTestRule.onNodeWithText("Encrypt with your Nostr key").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("fakeCipherText?iv=fakeIv").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy").assertIsDisplayed()
    }

    @Test
    fun resultScreen_testnet_showsThreeBroadcastButtons() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = TestFixtures.resultSignedTestnet,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Broadcast to Testnet4").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Testnet3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Signet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertDoesNotExist()
    }

    @Test
    fun resultScreen_mainnet_showsSingleBroadcastButton() {
        val mainnetResult = AppState.Result(
            isComplete = true,
            rawHex = "0200000001deadbeef",
            network = "main",
            amountSats = 5_000_000L,
            feeSats = 2_100L,
        )
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = mainnetResult,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Testnet4").assertDoesNotExist()
    }

    @Test
    fun resultScreen_broadcastFailed_surfacesFullReasonAndPermitsRetry() {
        // Drives a real broadcast lifecycle so the test actually catches a
        // missing re-enable branch: tap once on a clean state (which sets
        // the internal `broadcastClicked` latch), then transition the state
        // to broadcast-failed and tap again. Without the `|| broadcastFailed`
        // re-enable, the second tap would be swallowed and the assertion
        // would catch it.
        val stateHolder = mutableStateOf(TestFixtures.resultSignedMainnet)
        var broadcastCalls = 0
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = stateHolder.value,
                    onBroadcast = { broadcastCalls++ },
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        // First click — happy path. Sets the screen's internal `broadcastClicked`.
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(1, broadcastCalls)

        // Producer reports failure. Now `broadcastClicked` is still true,
        // but the re-enable branch should put the button back into action.
        composeTestRule.runOnUiThread {
            stateHolder.value = TestFixtures.resultSignedMainnet.copy(
                broadcastStatus = "Broadcast failed: connection refused",
            )
        }
        composeTestRule.waitForIdle()

        // Status row shows the generic label.
        composeTestRule.onNodeWithText("Broadcast failed").assertIsDisplayed()
        // Error banner surfaces the full reason so the user knows whether
        // to retry or fix something — codex review SIG-6 round 1.
        composeTestRule.onNodeWithText(
            "Broadcast failed: connection refused",
            substring = true,
        ).assertIsDisplayed()
        // Second click — must increment because the re-enable branch fired.
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(2, broadcastCalls)
    }

    @Test
    fun resultScreen_broadcasting_disablesPrimaryAction() {
        val inFlight = TestFixtures.resultSignedMainnet.copy(
            broadcastStatus = "Broadcasting...",
        )
        var broadcastCalls = 0
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = inFlight,
                    onBroadcast = { broadcastCalls++ },
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(
            "Broadcast button must be disabled while a broadcast is in flight",
            0, broadcastCalls,
        )
    }

    @Test
    fun resultScreen_differentResult_resetsBroadcastLatch() {
        // The clicked-latch is remember-keyed on (rawHex, txid); showing a
        // different transaction through the same composable instance must
        // re-enable the primary CTA — codex review round 2.
        val stateHolder = mutableStateOf(TestFixtures.resultSignedMainnet)
        var broadcastCalls = 0
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = stateHolder.value,
                    onBroadcast = { broadcastCalls++ },
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(1, broadcastCalls)

        // A different signed transaction arrives (different rawHex).
        composeTestRule.runOnUiThread {
            stateHolder.value = TestFixtures.resultSignedMainnet.copy(
                rawHex = "02000000000101cafebabe",
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").performClick()
        composeTestRule.waitForIdle()
        org.junit.Assert.assertEquals(
            "Latch must reset for a different transaction",
            2, broadcastCalls,
        )
    }

    @Test
    fun resultScreen_explicitTestnetVariant_stillShowsThreeBroadcastButtons() {
        // Regression: inbox-reopened or future-parser values like "testnet4"
        // / "signet" must not slip past the testnet detector and offer a
        // mainnet-labelled "Broadcast to Bitcoin network" CTA.
        val explicit = AppState.Result(
            isComplete = true,
            txid = null,
            rawHex = "0200000001deadbeef",
            network = "signet",
            amountSats = 5_000_000L,
            feeSats = 2_100L,
        )
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ResultScreen(
                    state = explicit,
                    onBroadcast = {},
                    onExportPsbt = {},
                    onHome = {},
                )
            }
        }
        composeTestRule.onNodeWithText("Broadcast to Testnet4").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Testnet3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Signet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Broadcast to Bitcoin network").assertDoesNotExist()
    }
}
