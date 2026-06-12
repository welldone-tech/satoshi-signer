package com.remotesigner.ui.signing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remotesigner.ui.components.AppButton
import com.remotesigner.ui.components.AppButtonVariant
import com.remotesigner.ui.components.Eyebrow
import com.remotesigner.ui.components.SheetHandle
import com.remotesigner.ui.components.Spinner
import com.remotesigner.ui.theme.LocalVaultColors
import com.remotesigner.ui.theme.LocalVaultTypography

/**
 * [prompt] is a verbatim device prompt to show instead of the standard
 * confirm-outputs copy (see [deviceActionPrompt]) — e.g. "Please enter PIN
 * on your Trezor device." The sheet is rendered behind a non-dismissible
 * scrim, so [onCancel] is the only touch-reachable way to abort.
 */
@Composable
fun ConfirmOnDeviceSheetContent(
    onCancel: () -> Unit,
    prompt: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column(modifier = modifier.fillMaxWidth()) {
        SheetHandle()
        Eyebrow(text = "On your Trezor")
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = prompt ?: "Confirm each output on the device.",
            style = typography.title.copy(
                color = colors.text,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spinner(size = 18.dp)
            Text(
                text = if (prompt == null) {
                    "Waiting for you to press the confirm button…"
                } else {
                    "Waiting for you to finish on the device…"
                },
                style = typography.monoSmall.copy(color = colors.textDim),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        AppButton(
            text = "Cancel signing",
            onClick = onCancel,
            variant = AppButtonVariant.Ghost,
        )
    }
}
