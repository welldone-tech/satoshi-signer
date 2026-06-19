package com.remotesigner

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import com.remotesigner.nostr.RelayStatus
import com.remotesigner.ui.EncryptPassphraseScreen
import com.remotesigner.ui.HomeScreen
import com.remotesigner.ui.ResultScreen
import com.remotesigner.ui.SigningScreen
import com.remotesigner.ui.TransactionReviewScreen
import com.remotesigner.ui.theme.SatoshiSignerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

/**
 * Regenerates the README screenshots from the real Compose UI on a connected
 * device/emulator. Each test renders one screen exactly like [ScreenRenderTest]
 * / [HomeScreenTest] — `setContent { … }` with [TestFixtures] data — then
 * captures the host window to a PNG under the app's internal files dir
 * (`/data/data/<pkg>/files/screenshots/<name>.png`).
 *
 * This is not part of the normal acceptance sweep; it is driven explicitly by
 * `scripts/update_screenshots.sh`, which runs only this class, pulls the PNGs,
 * downscales them, and writes them into `docs/screenshots/`. The asserts also
 * make it a render smoke test: every README screen must produce a non-empty
 * bitmap.
 *
 * Run it directly with:
 *   ./gradlew connectedDebugAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.remotesigner.ReadmeScreenshotTest
 */
class ReadmeScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val npub = "npub1vkecsewm4fnfgpvncqv5x9rhrgrerjuh5qkyc309wdxph4xj44yqxjug6f"

    private fun outputDir(): File {
        // Internal app storage (`/data/data/<pkg>/files/screenshots`). On modern
        // Android the adb `shell` user can't read app-specific external dirs, but
        // `run-as <debuggable-pkg>` can read internal files — that's how
        // scripts/update_screenshots.sh pulls the captures.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        return File(ctx.filesDir, "screenshots").apply { mkdirs() }
    }

    private fun capture(name: String) {
        composeTestRule.waitForIdle()
        val bitmap = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        assertTrue(
            "Captured bitmap for $name must be non-empty",
            bitmap.width > 0 && bitmap.height > 0,
        )
        val file = File(outputDir(), "$name.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("Screenshot file $name.png must be written", file.length() > 0L)
    }

    @Test
    fun mainScreen() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                HomeScreen(
                    npub = npub,
                    relayCount = 2,
                    relayStatuses = mapOf(
                        "wss://relay.damus.io" to RelayStatus.CONNECTED,
                        "wss://nos.lol" to RelayStatus.CONNECTED,
                    ),
                    inboxItems = TestFixtures.sampleInboxItems,
                    onPsbtSelected = {},
                    onSignInboxItem = {},
                    onDeleteInboxItem = {},
                    contactsCount = 3,
                    nfcAvailable = true,
                    // Live BTC→USD rate so the inbox cards' approximate-fiat
                    // sub-lines render in the capture (hidden when rateUsd is null).
                    rateUsd = 96453.0,
                )
            }
        }
        capture("main_screen")
    }

    @Test
    fun transactionDetails() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                TransactionReviewScreen(
                    state = TestFixtures.reviewState,
                    contacts = emptyList(),
                    onSign = {},
                    onCancel = {},
                    onSaveContact = { _, _, _ -> },
                    // Render with a live BTC→USD rate so the approximate-fiat
                    // sub-lines (hero ≈ $… · 1 BTC = $…, flow rows, totals) show
                    // in the README capture — they're hidden when rateUsd is null.
                    rateUsd = 96453.0,
                )
            }
        }
        capture("transaction_details")
    }

    @Test
    fun passphrasePrompt() {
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
        capture("passphrase_prompt")
    }

    @Test
    fun signedScreen() {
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
        capture("signed_screen")
    }

    @Test
    fun encryptPassphrase() {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                EncryptPassphraseScreen(
                    onEncrypt = { it },
                    onBack = {},
                )
            }
        }
        capture("encrypt_passphrase")
    }
}
