package com.remotesigner.ui

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.remotesigner.broadcast.CONFIRMATION_CAP
import com.remotesigner.broadcast.ConfirmationStatus
import com.remotesigner.broadcast.txidFromRawTx
import com.remotesigner.ui.components.AppButton
import com.remotesigner.ui.components.AppButtonVariant
import com.remotesigner.ui.components.Addr
import com.remotesigner.ui.components.Eyebrow
import com.remotesigner.ui.components.LabeledRow
import com.remotesigner.ui.components.ScreenHeader
import com.remotesigner.ui.components.VaultCard
import com.remotesigner.ui.icons.AppIcons
import com.remotesigner.ui.theme.LocalVaultColors
import com.remotesigner.ui.theme.LocalVaultTypography
import com.remotesigner.viewmodel.AppState
import com.remotesigner.viewmodel.BroadcastStatus

private enum class ResultStage { SingleSigSigned, SingleSigBroadcast, MultisigPartial }

private data class HeroCopy(val eyebrow: String, val title: String, val subhead: String)

private fun AppState.Result.stage(): ResultStage = when {
    // A txid means a transaction is on the network; surface it regardless
    // of `isComplete`. The combination shouldn't occur (the producer never
    // sets txid on a Partial result), but if it ever does we'd rather show
    // the broadcast hero than hide a confirmed txid behind multisig copy.
    txid != null -> ResultStage.SingleSigBroadcast
    !isComplete -> ResultStage.MultisigPartial
    else -> ResultStage.SingleSigSigned
}

private fun heroCopyFor(stage: ResultStage): HeroCopy = when (stage) {
    ResultStage.SingleSigSigned -> HeroCopy(
        eyebrow = "Signature complete",
        title = "Transaction signed offline.",
        subhead = "You're still offline. Broadcast when you're ready.",
    )
    ResultStage.SingleSigBroadcast -> HeroCopy(
        eyebrow = "Live on the network",
        title = "Transaction broadcast.",
        subhead = "It's in the mempool — mempool.space accepted it.",
    )
    ResultStage.MultisigPartial -> HeroCopy(
        eyebrow = "Signature complete",
        title = "Your share is signed.",
        subhead = "Export the updated PSBT and send it to the next cosigner to complete the threshold.",
    )
}

private fun statusTextFor(state: AppState.Result, stage: ResultStage): String {
    // Multisig partial is owned by the cosigner-handoff flow; a leftover
    // broadcastStatus from a prior tab must never contradict the hero copy.
    if (stage == ResultStage.MultisigPartial) return "Awaiting cosigner"
    val bs = state.broadcastStatus
    return when {
        BroadcastStatus.isFailure(bs) -> "Broadcast failed"
        BroadcastStatus.isInFlight(bs) -> "Broadcasting…"
        // Once on the network, surface the live status the poller writes; until
        // the first poll returns we keep the static "Broadcast" label.
        stage == ResultStage.SingleSigBroadcast ->
            state.confirmationStatus?.let { confirmationLabel(it) } ?: "Broadcast"
        stage == ResultStage.SingleSigSigned -> "Signed"
        else -> "Signed"
    }
}

private fun confirmationLabel(status: ConfirmationStatus): String = when (status) {
    is ConfirmationStatus.InMempool -> "In mempool"
    is ConfirmationStatus.Confirmed -> when {
        status.count >= CONFIRMATION_CAP -> "$CONFIRMATION_CAP+ confirmations"
        status.count == 1 -> "1 confirmation"
        else -> "${status.count} confirmations"
    }
    is ConfirmationStatus.Unavailable -> "Status unavailable"
}

@Composable
fun ResultScreen(
    state: AppState.Result,
    onBroadcast: (String) -> Unit,
    onExportPsbt: (ByteArray) -> Unit,
    onHome: () -> Unit,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val context = LocalContext.current
    val stage = state.stage()
    val hero = heroCopyFor(stage)

    BackHandler(onBack = onHome)

    val headerTitle = if (stage == ResultStage.SingleSigBroadcast) "Broadcast" else "Signed"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            // Re-apply the system-bar inset Scaffold used to provide, so the
            // header clears the status bar and the footer clears the nav bar.
            // Same pattern as HomeScreen / EncryptPassphraseScreen.
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        ScreenHeader(title = headerTitle, onBack = onHome)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            SuccessIndicator()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Eyebrow(text = hero.eyebrow)
                Text(text = hero.title, style = typography.display.copy(color = colors.text))
                Text(text = hero.subhead, style = typography.bodyDim.copy(color = colors.textDim))
            }

            DetailsCard(state = state, stage = stage)

            // Surface the full failure reason — `broadcastStatus` carries the
            // network-level message (e.g. "Broadcast failed: connection
            // refused") which the Status row truncates to a generic label.
            // Users need the detail to know whether to retry or fix something.
            // Multisig partial owns its own flow, so a stale broadcastStatus
            // from a prior tab must not bleed in.
            val bannerMessage = state.errorMessage
                ?: state.broadcastStatus
                    ?.takeIf { stage != ResultStage.MultisigPartial && BroadcastStatus.isFailure(it) }
            bannerMessage?.let { ErrorBanner(message = it) }

            ActionButtons(
                state = state,
                stage = stage,
                onBroadcast = onBroadcast,
                onExportPsbt = onExportPsbt,
                onHome = onHome,
                onCopyText = { label, text ->
                    copyToClipboard(context, label = label, text = text, toast = "Copied")
                },
                onOpenMempool = { txid ->
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(mempoolTxUrl(txid, state.network)))
                    runCatching { context.startActivity(intent) }
                        .onFailure {
                            android.widget.Toast.makeText(
                                context,
                                "No app available to open mempool.space",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                },
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SuccessIndicator() {
    val colors = LocalVaultColors.current
    val painter = rememberVectorPainter(image = AppIcons.Check)
    // Prototype uses borderRadius = theme.radius (10) — a rounded square, not a circle.
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(shape)
            .border(width = 1.5.dp, color = colors.good, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painter,
            contentDescription = "Success",
            colorFilter = ColorFilter.tint(colors.good),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun DetailsCard(state: AppState.Result, stage: ResultStage) {
    val colors = LocalVaultColors.current
    val statusText = statusTextFor(state, stage)
    val statusColor = when {
        // See statusTextFor: multisig partial is owned by the cosigner flow
        // and must not pick up the failure colour from a stale status.
        stage == ResultStage.MultisigPartial -> colors.text
        BroadcastStatus.isFailure(state.broadcastStatus) -> colors.bad
        stage == ResultStage.SingleSigBroadcast -> when (state.confirmationStatus) {
            is ConfirmationStatus.InMempool -> colors.warn
            is ConfirmationStatus.Confirmed -> colors.good
            is ConfirmationStatus.Unavailable -> colors.textDim
            null -> colors.good
        }
        else -> colors.text
    }

    val rows: List<@Composable (showDivider: Boolean) -> Unit> = buildList {
        state.amountSats?.let { amount ->
            add { showDivider ->
                LabeledRow(
                    label = "Amount",
                    value = formatBtcAmount(amount),
                    showDivider = showDivider,
                )
            }
        }
        state.feeSats?.let { fee ->
            add { showDivider ->
                LabeledRow(
                    label = "Fee",
                    value = formatBtcAmount(fee),
                    showDivider = showDivider,
                )
            }
        }
        add { showDivider ->
            LabeledRow(
                label = "Status",
                value = statusText,
                mono = false,
                valueColor = statusColor,
                showDivider = showDivider,
            )
        }
        // Broadcast carries the network-returned txid; the signed (not-yet-
        // broadcast) single-sig state has no txid field but the design shows one,
        // so derive it from the signed raw tx. Multisig partial has no final txid.
        val displayTxid = state.txid
            ?: state.rawHex
                ?.takeIf { stage == ResultStage.SingleSigSigned }
                ?.let { txidFromRawTx(it) }
        displayTxid?.let { txid ->
            add { showDivider ->
                TxidRow(txid = txid, showDivider = showDivider)
            }
        }
    }

    if (rows.isEmpty()) return

    VaultCard {
        Column {
            rows.forEachIndexed { index, row ->
                row(index < rows.lastIndex)
            }
        }
    }
}

@Composable
private fun TxidRow(txid: String, showDivider: Boolean) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "TXID",
                style = typography.bodyDim.copy(color = colors.textDim),
                modifier = Modifier.weight(1f),
            )
            Addr(value = txid, head = 8, tail = 8)
        }
        if (showDivider) {
            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = colors.line)
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val painter = rememberVectorPainter(image = AppIcons.Warn)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, colors.bad, RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.bad),
                modifier = Modifier
                    .size(16.dp)
                    .padding(top = 2.dp),
            )
            Text(
                text = message,
                style = typography.bodyDim.copy(color = colors.bad),
            )
        }
    }
}

@Composable
private fun ActionButtons(
    state: AppState.Result,
    stage: ResultStage,
    onBroadcast: (String) -> Unit,
    onExportPsbt: (ByteArray) -> Unit,
    onHome: () -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    onOpenMempool: (txid: String) -> Unit,
) {
    // Keyed on the transaction identity so the latch resets if this
    // composable instance is ever reused for a different result.
    var broadcastClicked by remember(state.rawHex, state.txid) { mutableStateOf(false) }
    val broadcastFailed = BroadcastStatus.isFailure(state.broadcastStatus)
    val broadcasting = BroadcastStatus.isInFlight(state.broadcastStatus)
    val canBroadcast = (!broadcastClicked || broadcastFailed) && !broadcasting

    val primaryBroadcastIcon: @Composable () -> Unit = {
        IconImage(image = AppIcons.Broadcast, onAccent = true)
    }
    val secondaryBroadcastIcon: @Composable () -> Unit = {
        IconImage(image = AppIcons.Broadcast, onAccent = false)
    }
    val primaryFileIcon: @Composable () -> Unit = {
        IconImage(image = AppIcons.File, onAccent = true)
    }
    val secondaryCopyIcon: @Composable () -> Unit = {
        IconImage(image = AppIcons.Copy, onAccent = false)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (stage) {
            ResultStage.SingleSigSigned -> {
                if (!isMainnet(state.network)) {
                    AppButton(
                        text = "Broadcast to Testnet4",
                        variant = AppButtonVariant.Primary,
                        leadingIcon = primaryBroadcastIcon,
                        enabled = canBroadcast,
                        onClick = {
                            broadcastClicked = true
                            onBroadcast("testnet4")
                        },
                    )
                    AppButton(
                        text = "Broadcast to Testnet3",
                        variant = AppButtonVariant.Secondary,
                        leadingIcon = secondaryBroadcastIcon,
                        enabled = canBroadcast,
                        onClick = {
                            broadcastClicked = true
                            onBroadcast("testnet3")
                        },
                    )
                    AppButton(
                        text = "Broadcast to Signet",
                        variant = AppButtonVariant.Secondary,
                        leadingIcon = secondaryBroadcastIcon,
                        enabled = canBroadcast,
                        onClick = {
                            broadcastClicked = true
                            onBroadcast("signet")
                        },
                    )
                } else {
                    AppButton(
                        text = "Broadcast to Bitcoin network",
                        variant = AppButtonVariant.Primary,
                        leadingIcon = primaryBroadcastIcon,
                        enabled = canBroadcast,
                        onClick = {
                            broadcastClicked = true
                            onBroadcast(state.network)
                        },
                    )
                }
                state.rawHex?.let { hex ->
                    AppButton(
                        text = "Copy raw hex",
                        variant = AppButtonVariant.Secondary,
                        leadingIcon = secondaryCopyIcon,
                        onClick = { onCopyText("rawHex", hex) },
                    )
                }
            }
            ResultStage.SingleSigBroadcast -> {
                state.txid?.let { txid ->
                    AppButton(
                        text = "View on mempool.space",
                        variant = AppButtonVariant.Primary,
                        leadingIcon = primaryBroadcastIcon,
                        onClick = { onOpenMempool(txid) },
                    )
                }
                AppButton(
                    text = "Back to home",
                    variant = AppButtonVariant.Secondary,
                    onClick = onHome,
                )
            }
            ResultStage.MultisigPartial -> {
                val psbt = state.updatedPsbt
                if (psbt != null) {
                    AppButton(
                        text = "Share signed PSBT",
                        variant = AppButtonVariant.Primary,
                        leadingIcon = primaryFileIcon,
                        onClick = { onExportPsbt(psbt) },
                    )
                    AppButton(
                        text = "Copy PSBT (base64)",
                        variant = AppButtonVariant.Secondary,
                        leadingIcon = secondaryCopyIcon,
                        onClick = {
                            onCopyText("psbt", Base64.encodeToString(psbt, Base64.NO_WRAP))
                        },
                    )
                } else {
                    // Should not happen — SigningResult.Partial always carries
                    // the updated PSBT — but if it ever does, give the user a
                    // way back instead of a dead-end screen contradicting the
                    // "Export the PSBT" hero copy.
                    MissingPsbtFallback()
                    AppButton(
                        text = "Back to home",
                        variant = AppButtonVariant.Secondary,
                        onClick = onHome,
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingPsbtFallback() {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, colors.warn, RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        Text(
            text = "The updated PSBT isn't available on this device. Re-sign from the original PSBT to continue the threshold.",
            style = typography.bodyDim.copy(color = colors.warn),
        )
    }
}

@Composable
private fun IconImage(
    image: androidx.compose.ui.graphics.vector.ImageVector,
    onAccent: Boolean,
) {
    val colors = LocalVaultColors.current
    Image(
        painter = rememberVectorPainter(image = image),
        contentDescription = null,
        colorFilter = ColorFilter.tint(if (onAccent) colors.accentInk else colors.text),
        modifier = Modifier.size(16.dp),
    )
}
