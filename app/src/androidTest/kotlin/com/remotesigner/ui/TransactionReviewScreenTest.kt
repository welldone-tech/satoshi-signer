package com.remotesigner.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.remotesigner.TestFixtures
import com.remotesigner.ui.theme.SatoshiSignerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Snapshot-equivalent renders for the redesigned TransactionReviewScreen.
 *
 * Each fixture renders in both `darkTheme = true` and `darkTheme = false` so
 * light-only or dark-only regressions surface. Cases mirror the SIG-4 ticket:
 * single-sig with change, multisig with memo, single-sig with first-time
 * address (warning).
 */
@RunWith(Parameterized::class)
class TransactionReviewScreenTest(private val darkTheme: Boolean) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "darkTheme={0}")
        fun modes(): List<Array<Any>> = listOf(arrayOf(true), arrayOf(false))
    }

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setThemedContent(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            SatoshiSignerTheme(darkTheme = darkTheme) { content() }
        }
    }

    @Test
    fun singleSigWithChange_renders() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithText("Review transaction").assertIsDisplayed()
        composeTestRule.onNodeWithText("SINGLE-SIG").assertIsDisplayed()
        composeTestRule.onNodeWithText("SENDING").assertIsDisplayed()
        composeTestRule.onNodeWithText("SANITY CHECKS").assertIsDisplayed()
        composeTestRule.onNodeWithText("FLOW").assertIsDisplayed()
        composeTestRule.onNodeWithText("Change returns to your wallet").assertIsDisplayed()
        composeTestRule.onNodeWithText("You're sending").assertIsDisplayed()
        // Below the fold on the shorter physical-device viewport (SIG-12 inset) —
        // scroll into view, matching multisigWithMemo_renders.
        composeTestRule.onNodeWithText("Total from wallet").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("MEMO · OP_RETURN").assertDoesNotExist()
        composeTestRule.onAllNodesWithText("Signers", substring = true).fetchSemanticsNodes().let {
            assertEquals(0, it.size)
        }
    }

    @Test
    fun singleSigWithChange_feeIsSmall_showsGoodTone() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // 2_000 / 5_000_000 = 0.04% — well under the 1% "small" threshold.
        composeTestRule.onNodeWithText("Fee is small").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fee is reasonable").assertDoesNotExist()
        composeTestRule.onNodeWithText("Fee is unusually large").assertDoesNotExist()
    }

    @Test
    fun multisigWithMemo_renders() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateMultisigWithMemo,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithText("Review transaction").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 OF 3").assertIsDisplayed()
        // Sections below the fold on small screens — scroll each into view.
        composeTestRule.onNodeWithText("SIGNERS · 2 OF 3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("MEMO · OP_RETURN").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("\"Q2 treasury rebalance\"").performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Sign my share on Trezor").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("SIGNED").performScrollTo().assertIsDisplayed()
        val pendingNodes =
            composeTestRule.onAllNodesWithText("PENDING").fetchSemanticsNodes()
        assertTrue(
            "Expected at least one PENDING signer row, found ${pendingNodes.size}",
            pendingNodes.size >= 1,
        )
    }

    @Test
    fun singleSigWithFirstTimeAddress_renders() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateFirstTimeAddress,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithText("First time sending to this address").assertIsDisplayed()
        composeTestRule.onNodeWithText("All destinations recognized").assertDoesNotExist()
        composeTestRule.onNodeWithText("Verify each destination on your Trezor").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign on Trezor").assertIsDisplayed()
    }

    @Test
    fun singleSigWithChange_flowLedger_groupsAndChangeCaption_render() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // Grouped, address-first ledger: subordinated inputs, external sends,
        // wallet-owned returns. Group labels are mixed-case (distinct from the
        // uppercase "SENDING" amount-hero eyebrow).
        composeTestRule.onNodeWithText("From your wallet").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Sending").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Returns to you").performScrollTo().assertIsDisplayed()
        // Literal change shows the green "change · <path>" caption.
        composeTestRule.onNodeWithText("change · m/84'/0'/0'/1/4").performScrollTo()
            .assertIsDisplayed()
        // The old flat-list labels are gone.
        composeTestRule.onNodeWithText("Change (your wallet)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Destination").assertDoesNotExist()
    }

    @Test
    fun multiSend_numbersSendsSequentially() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateMultiSend,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // More than one external send -> "Sending · N" with sequential 1..N
        // badges. Query the badges by their content description ("Send N") so
        // the assertion targets the actual badge node, not any digit elsewhere.
        composeTestRule.onNodeWithText("Sending · 3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Send 1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Send 2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Send 3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Returns to you").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun selfSend_showsYourWalletAndChangeCaptions() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSelfSend,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // Two wallet-owned outputs: a self-send ("your wallet") and literal change.
        composeTestRule.onNodeWithText("Returns to you · 2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("your wallet · m/84'/0'/0'/0/9").performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("change · m/84'/0'/0'/1/9").performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun noWarnings_showsTrezorVerifyReminder_notFalsePositive() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // We deliberately do NOT claim "All destinations recognized" — the
        // app has no destination address book. Instead show the user a
        // neutral reminder to verify on the Trezor itself.
        composeTestRule.onNodeWithText("All destinations recognized").assertDoesNotExist()
        composeTestRule.onNodeWithText("Verify each destination on your Trezor")
            .assertIsDisplayed()
    }

    @Test
    fun quickAddDialog_opensOnUnlabeledSigner_tap() {
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateMultisigWithMemo,
                contacts = emptyList(),
                onSign = {},
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        // Tap the unlabelled current-device signer row (e4fd37c8) — should
        // open the quick-add dialog. The labelled rows (Alice, Bob) are not
        // clickable, so the dialog title's `e4fd37c8` is unambiguous.
        // Scroll past the signers card (to the totals below it) so the target
        // row clears the sticky CTA overlay — performScrollTo alone parks the
        // row at the viewport's bottom edge, where the tap hits the CTA.
        composeTestRule.onNodeWithText("Total from wallet").performScrollTo()
        composeTestRule.onNodeWithText("Cosigner e4fd37c8").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Label Cosigner e4fd37c8").assertIsDisplayed()
        composeTestRule.onNodeWithText("Contact name").assertIsDisplayed()
    }

    @Test
    fun back_invokes_onCancel() {
        var cancelled = 0
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = {},
                onCancel = { cancelled++ },
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun signCta_invokes_onSign() {
        var signed = 0
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateSingleSigChange,
                contacts = emptyList(),
                onSign = { signed++ },
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithText("Sign on Trezor").performClick()
        assertEquals(1, signed)
    }

    @Test
    fun signCta_multisig_invokes_onSign() {
        var signed = 0
        setThemedContent {
            TransactionReviewScreen(
                state = TestFixtures.reviewStateMultisigWithMemo,
                contacts = emptyList(),
                onSign = { signed++ },
                onCancel = {},
                onSaveContact = { _, _, _ -> },
            )
        }
        composeTestRule.onNodeWithText("Sign my share on Trezor").performClick()
        assertEquals(1, signed)
    }
}
