package com.remotesigner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.remotesigner.ui.components.AppButton
import com.remotesigner.ui.components.AppButtonVariant
import com.remotesigner.ui.components.Eyebrow
import com.remotesigner.ui.components.ScreenHeader
import com.remotesigner.ui.components.VaultCard
import com.remotesigner.ui.icons.AppIcons
import com.remotesigner.ui.theme.LocalVaultColors
import com.remotesigner.ui.theme.LocalVaultShapes
import com.remotesigner.ui.theme.LocalVaultTypography

@Composable
fun EncryptPassphraseScreen(
    onEncrypt: (String) -> String,
    onBack: () -> Unit,
) {
    val colors = LocalVaultColors.current

    var passphrase by remember { mutableStateOf("") }
    var encryptedResult by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            // Target SDK 35 enforces edge-to-edge on Android 15; without this
            // the header draws under the status bar and the footer under the
            // navigation bar. Same pattern as HomeScreen.
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        ScreenHeader(title = "Encrypt for NFC", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WarningBanner()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Eyebrow("Passphrase")
                PassphraseRow(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        encryptedResult = null
                    },
                )
            }

            AppButton(
                text = "Encrypt with your Nostr key",
                onClick = { encryptedResult = onEncrypt(passphrase) },
                enabled = passphrase.isNotEmpty(),
                variant = AppButtonVariant.Primary,
            )

            val cipher = encryptedResult
            if (cipher != null) {
                CiphertextResult(
                    ciphertext = cipher,
                    onCopy = {
                        copyToClipboard(
                            context,
                            "encrypted passphrase",
                            cipher,
                            "Copied to clipboard",
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun WarningBanner() {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val typography = LocalVaultTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shapes.card)
            .border(1.dp, colors.line, shapes.card)
            .background(colors.surface),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(colors.warn),
        )
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = rememberVectorPainter(AppIcons.Warn),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.warn),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp),
            )
            Text(
                text = "Don't rely on NFC tags as your only backup. " +
                    "Tags can break, and if you lose this phone the tag " +
                    "becomes unreadable. Memorize or securely store the " +
                    "passphrase elsewhere.",
                style = typography.body.copy(color = colors.textDim),
            )
        }
    }
}

@Composable
private fun PassphraseRow(
    value: String,
    onValueChange: (String) -> Unit,
) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val typography = LocalVaultTypography.current
    var revealed by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shapes.small)
            .border(1.dp, colors.line, shapes.small)
            .background(colors.surfaceSunken)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = typography.mono.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrect = false,
            ),
            visualTransformation = if (revealed) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .testTag("passphraseField")
                .semantics {
                    contentDescription = "Passphrase"
                    // Only while masked: a revealed field showing plaintext
                    // must not claim password semantics (mirrors the platform,
                    // where visible-password input types report isPassword =
                    // false).
                    if (!revealed) password()
                },
            decorationBox = { innerTextField ->
                // The decoration stretches the field's tappable surface across
                // the full 52dp row (a bare BasicTextField only accepts taps on
                // its single text line), and the placeholder renders inside the
                // field's decoration instead of as a sibling semantics node.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "Enter passphrase",
                            style = typography.mono.copy(color = colors.textMute),
                        )
                    }
                    innerTextField()
                }
            },
        )
        Spacer(modifier = Modifier.width(8.dp))
        ShowHideToggle(revealed = revealed, onClick = { revealed = !revealed })
    }
}

@Composable
private fun ShowHideToggle(revealed: Boolean, onClick: () -> Unit) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val typography = LocalVaultTypography.current
    val label = if (revealed) "Hide" else "Show"
    // 48dp minimum interactive area: plain foundation clickable gets no
    // Material minimum-size enforcement, so the touch target must be sized
    // explicitly (same invariant as ScreenHeader's BackButton).
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = if (revealed) "Hide passphrase" else "Show passphrase" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = typography.eyebrow.copy(color = colors.textDim),
        )
    }
}

@Composable
private fun CiphertextResult(
    ciphertext: String,
    onCopy: () -> Unit,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow("Ciphertext · ${ciphertext.length} chars")
        VaultCard {
            Text(
                text = ciphertext,
                style = typography.mono.copy(color = colors.text),
                modifier = Modifier.testTag("ciphertext"),
            )
        }
        // Same visual weight as HomeScreen's "Copy" (small, hug-content
        // secondary button). The "Tag writer…" companion from the SIG-8 spec
        // is intentionally absent — no tag-writer flow exists yet.
        AppButton(
            text = "Copy",
            onClick = onCopy,
            variant = AppButtonVariant.Secondary,
            small = true,
            fillMaxWidth = false,
            leadingIcon = {
                Image(
                    painter = rememberVectorPainter(AppIcons.Copy),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.text),
                    modifier = Modifier.size(16.dp),
                )
            },
        )
        Text(
            text = "Only this phone's Nostr key can decrypt this. " +
                "Write it to an NTAG213+ or YubiKey.",
            style = typography.monoSmall.copy(color = colors.textDim),
        )
    }
}
