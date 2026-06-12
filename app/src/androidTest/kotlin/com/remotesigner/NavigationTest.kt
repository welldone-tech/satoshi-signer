package com.remotesigner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.remotesigner.ui.HomeScreen
import com.remotesigner.ui.ResultScreen
import com.remotesigner.ui.SigningScreen
import com.remotesigner.ui.TransactionReviewScreen
import com.remotesigner.ui.theme.SatoshiSignerTheme
import com.remotesigner.viewmodel.AppState
import org.junit.Rule
import org.junit.Test
class NavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun stateChange_showsCorrectScreen() {
        var state by mutableStateOf<AppState>(AppState.Home)

        composeTestRule.setContent {
            SatoshiSignerTheme {
                when (val current = state) {
                    is AppState.Home -> HomeScreen(
                        npub = "npub1test",
                        relayCount = 0,
                        relayStatuses = emptyMap(),
                        inboxItems = emptyList(),
                        onPsbtSelected = {},
                        onSignInboxItem = {},
                        onDeleteInboxItem = {},
                    )
                    is AppState.TransactionReview -> TransactionReviewScreen(
                        state = current,
                        contacts = emptyList(),
                        onSign = {},
                        onCancel = {},
                        onSaveContact = { _, _, _ -> },
                    )
                    is AppState.Signing -> SigningScreen(
                        message = current.message,
                        log = current.log,
                        passphraseRequest = null,
                        accountPathRequest = null,
                        onCancel = {},
                    )
                    is AppState.Result -> ResultScreen(
                        state = current,
                        onBroadcast = {},
                        onExportPsbt = {},
                        onHome = {},
                    )
                    is AppState.Error -> Unit
                    is AppState.Contacts -> Unit
                    is AppState.EncryptPassphrase -> Unit
                }
            }
        }

        // Home screen is shown initially
        composeTestRule.onNodeWithText("Satoshi Signer").assertIsDisplayed()

        // Transition to TransactionReview
        state = TestFixtures.reviewState
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Review transaction").assertIsDisplayed()

        // Transition to Signing — the redesigned screen renders stage copy,
        // not the raw progress message.
        state = TestFixtures.signingState
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("TREZOR SAFE 3 · USB-C").assertIsDisplayed()

        // Transition to Result (complete; fixture carries a txid, so the
        // Vault redesign renders the broadcast-stage hero)
        state = TestFixtures.resultComplete
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Transaction broadcast.").assertIsDisplayed()
    }
}
