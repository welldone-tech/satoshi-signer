package com.remotesigner.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.remotesigner.ui.theme.SatoshiSignerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Parameterised over `darkTheme` so light-only or dark-only regressions on the
 * redesigned Encrypt-for-NFC screen surface in CI. Mirrors the
 * `PrimitivesTest` style introduced in SIG-2.
 */
@RunWith(Parameterized::class)
class EncryptPassphraseScreenTest(private val darkTheme: Boolean) {

    companion object {
        private const val CTA = "Encrypt with your Nostr key"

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

    private fun passphraseField(): SemanticsNodeInteraction =
        composeTestRule.onNodeWithTag("passphraseField")

    private fun typeAndEncrypt(passphrase: String) {
        passphraseField().performTextInput(passphrase)
        composeTestRule.onNodeWithText(CTA).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun empty_rendersHeaderWarningEyebrowAndDisabledCta() {
        setThemedContent {
            EncryptPassphraseScreen(onEncrypt = { it }, onBack = {})
        }
        composeTestRule.onNodeWithText("Encrypt for NFC").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Don't rely on NFC tags as your only backup.", substring = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("PASSPHRASE").assertIsDisplayed()
        composeTestRule.onNodeWithText("Show").assertIsDisplayed()
        composeTestRule.onNodeWithText(CTA).assertIsNotEnabled()
    }

    @Test
    fun ciphertext_resultCardShowsCharsCopyAndFooterHint() {
        setThemedContent {
            EncryptPassphraseScreen(
                onEncrypt = { "FAKE_CIPHER_BASE64?iv=AAA" },
                onBack = {},
            )
        }
        passphraseField().performTextInput("hunter2")
        composeTestRule.onNodeWithText(CTA)
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("FAKE_CIPHER_BASE64?iv=AAA").assertIsDisplayed()
        // Eyebrow renders uppercase; ciphertext is 25 chars.
        composeTestRule.onNodeWithText("CIPHERTEXT · 25 CHARS").assertIsDisplayed()
        // Match the Copy action by both text and click-action so the assertion
        // does not collapse onto a stray "Copy" label that might appear in
        // future primitive changes.
        composeTestRule
            .onNode(hasText("Copy") and hasClickAction())
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Only this phone's Nostr key can decrypt this.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun showHideToggle_revealsPlaintext() {
        setThemedContent {
            EncryptPassphraseScreen(onEncrypt = { it }, onBack = {})
        }
        passphraseField().performTextInput("plain-secret")
        composeTestRule.waitForIdle()
        // While hidden the plaintext must not be rendered anywhere on screen —
        // the visual transformation should mask the field. Catching a regression
        // here is the security-sensitive guarantee of the toggle.
        composeTestRule.onAllNodesWithText("plain-secret").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription("Show passphrase").assertIsDisplayed()
        // While masked the field carries password semantics.
        passphraseField().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))

        composeTestRule.onNodeWithContentDescription("Show passphrase").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("plain-secret").assertIsDisplayed()
        // Toggle flips label + content description.
        composeTestRule.onNodeWithContentDescription("Hide passphrase").assertIsDisplayed()
        // A revealed field showing plaintext must not claim password semantics.
        passphraseField().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Password))

        // Toggling back hides the plaintext again.
        composeTestRule.onNodeWithContentDescription("Hide passphrase").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("plain-secret").assertCountEquals(0)
        passphraseField().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
    }

    @Test
    fun showHideToggle_meetsMinimumTouchTarget() {
        // The toggle is a plain foundation clickable, which gets no Material
        // minimum-size enforcement — the 48dp accessibility touch target must
        // be sized explicitly (same invariant as ScreenHeader's BackButton).
        setThemedContent {
            EncryptPassphraseScreen(onEncrypt = { it }, onBack = {})
        }
        composeTestRule.onNodeWithContentDescription("Show passphrase")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun longPassphrase_isAcceptedAndEncryptedInFull() {
        // Regression guard: a passphrase wider than the single-line input row
        // must still be captured in full and round-trip through onEncrypt.
        // `BasicTextField(singleLine = true)` applies `Modifier.horizontalScroll`
        // internally to keep the cursor visible, so long passphrases scroll
        // rather than getting clipped or truncated.
        val longPassphrase = "a".repeat(120) + "TAIL_MARKER_END"
        var captured: String? = null
        setThemedContent {
            EncryptPassphraseScreen(
                onEncrypt = { plaintext ->
                    captured = plaintext
                    "CIPHER_FOR_LONG_PASS"
                },
                onBack = {},
            )
        }
        passphraseField().performTextInput(longPassphrase)
        composeTestRule.waitForIdle()
        // CTA must be enabled — i.e. the field reports its non-empty state.
        composeTestRule.onNodeWithText(CTA).assertIsEnabled()
        composeTestRule.onNodeWithText(CTA).performClick()
        composeTestRule.waitForIdle()
        // Plaintext captured by onEncrypt must equal what we typed — proves no
        // truncation/clipping happened on the way through the input row.
        assertEquals(longPassphrase, captured)
        composeTestRule.onNodeWithText("CIPHER_FOR_LONG_PASS").assertIsDisplayed()
    }

    @Test
    fun back_dispatchesOnBack() {
        var backs = 0
        setThemedContent {
            EncryptPassphraseScreen(onEncrypt = { it }, onBack = { backs++ })
        }
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun typingAfterEncrypt_clearsResultCard() {
        setThemedContent {
            EncryptPassphraseScreen(
                onEncrypt = { "FAKE_CIPHER" },
                onBack = {},
            )
        }
        typeAndEncrypt("hunter2")
        composeTestRule.onNodeWithText("FAKE_CIPHER").assertIsDisplayed()

        // Typing more invalidates the prior result (passphrase no longer matches the ciphertext).
        passphraseField().performTextInput("x")
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("FAKE_CIPHER").assertCountEquals(0)
    }
}
