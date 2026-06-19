package com.remotesigner.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.remotesigner.bridge.SignerInfo
import com.remotesigner.bridge.TxInput
import com.remotesigner.bridge.TxOutput
import com.remotesigner.data.ContactWithFingerprints
import com.remotesigner.ui.components.Addr
import com.remotesigner.ui.components.AppButton
import com.remotesigner.ui.components.Eyebrow
import com.remotesigner.ui.components.Pill
import com.remotesigner.ui.components.PillTone
import com.remotesigner.ui.components.ScreenHeader
import com.remotesigner.ui.components.VaultCard
import com.remotesigner.ui.icons.AppIcons
import com.remotesigner.ui.theme.LocalVaultColors
import com.remotesigner.ui.theme.LocalVaultShapes
import com.remotesigner.ui.theme.LocalVaultTypography
import com.remotesigner.viewmodel.AppState

@Composable
fun TransactionReviewScreen(
    state: AppState.TransactionReview,
    contacts: List<ContactWithFingerprints>,
    onSign: () -> Unit,
    onCancel: () -> Unit,
    onSaveContact: (label: String, fingerprint: String, existingContactId: Long?) -> Unit,
    rateUsd: Double? = null,
) {
    var showAddDialog by remember { mutableStateOf<SignerInfo?>(null) }
    val colors = LocalVaultColors.current
    val density = LocalDensity.current
    // Measured height of the sticky Sign CTA + its gradient padding, in dp.
    // Drives the scroll content's bottom inset so nothing is clipped behind
    // the button regardless of font scale or future button-height changes.
    var ctaHeightDp by remember { mutableStateOf(0.dp) }
    // Multisig signal: prefer the model's totalSigs threshold, but fall back
    // to signer count so we don't mis-label a 1-of-1 PSBT (requiredSigs == 1)
    // as multisig, nor miss a parser that only populates the signer list.
    val isMultisig = state.totalSigs > 1 || state.signers.size > 1

    BackHandler(onBack = onCancel)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            // Re-apply the system-bar inset Scaffold used to provide. Insetting
            // the root Box (not just the scroll column) also lifts the sticky
            // Sign CTA above the nav bar — a single application, so the bottom
            // inset is not double-counted. Same intent as HomeScreen / Encrypt.
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            ScreenHeader(
                title = "Review transaction",
                onBack = onCancel,
                right = {
                    if (isMultisig) {
                        // Prefer the explicit threshold; fall back to a
                        // generic "Multisig" pill only when the parser
                        // delivered multiple signer rows but no threshold —
                        // showing "0 of 0" would be worse than a coarse
                        // but-correct label.
                        val pillText =
                            if (state.requiredSigs > 0 && state.totalSigs > 0)
                                "${state.requiredSigs} of ${state.totalSigs}"
                            else
                                "Multisig"
                        Pill(text = pillText, tone = PillTone.Accent)
                    } else {
                        Pill(text = "Single-sig", tone = PillTone.Neutral)
                    }
                },
            )

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                if (!state.description.isNullOrBlank()) {
                    DescriptionParagraph(state.description)
                    Spacer(Modifier.height(8.dp))
                }

                AmountHero(totalSentSats = state.totalSent, rateUsd = rateUsd)

                Spacer(Modifier.height(18.dp))
                SectionEyebrow("Sanity checks")
                Spacer(Modifier.height(8.dp))
                SanityChecksCard(state)

                Spacer(Modifier.height(22.dp))
                SectionEyebrow("Flow")
                Spacer(Modifier.height(8.dp))
                FlowCard(state, rateUsd = rateUsd)

                val memos = state.outputs.filter { it.hasMemo() }.map { it.opReturn!! }
                if (memos.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    SectionEyebrow("Memo · OP_RETURN")
                    Spacer(Modifier.height(8.dp))
                    MemoCard(memos)
                }

                if (isMultisig) {
                    Spacer(Modifier.height(18.dp))
                    SectionEyebrow(
                        if (state.requiredSigs > 0 && state.totalSigs > 0)
                            "Signers · ${state.requiredSigs} of ${state.totalSigs}"
                        else
                            "Signers"
                    )
                    Spacer(Modifier.height(8.dp))
                    SignersCard(
                        signers = state.signers,
                        onSignerTap = { showAddDialog = it },
                    )
                }

                Spacer(Modifier.height(18.dp))
                TotalsCard(
                    totalSentSats = state.totalSent,
                    feeSats = state.fee,
                    rateUsd = rateUsd,
                )

                Spacer(Modifier.height(ctaHeightDp))
            }
        }

        StickyCta(
            multisig = isMultisig,
            onSign = onSign,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { size ->
                    val newHeight = with(density) { size.height.toDp() }
                    if (newHeight != ctaHeightDp) ctaHeightDp = newHeight
                },
        )
    }

    showAddDialog?.let { signer ->
        QuickAddContactDialog(
            signer = signer,
            existingContacts = contacts,
            onDismiss = { showAddDialog = null },
            onSave = onSaveContact,
        )
    }
}

@Composable
private fun DescriptionParagraph(text: String) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Text(
        text = text,
        style = typography.bodyDim.copy(color = colors.textDim),
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun SectionEyebrow(text: String) {
    Eyebrow(text = text)
}

@Composable
private fun AmountHero(totalSentSats: Long, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column(modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) {
        Eyebrow(text = "Sending")
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatBtc(totalSentSats),
                style = typography.display.copy(
                    color = colors.text,
                    fontSize = 40.sp,
                ),
            )
            Text(
                text = "BTC",
                style = typography.monoSmall.copy(color = colors.textMute),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        // Approximate fiat + live rate (display-only); hidden when offline.
        if (rateUsd != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${formatFiatApprox(totalSentSats, rateUsd)} · ${formatBtcRate(rateUsd)}",
                style = typography.monoSmall.copy(color = colors.textMute),
            )
        }
    }
}

@Composable
private fun SanityChecksCard(state: AppState.TransactionReview) {
    val rows = buildList {
        state.warnings.forEach { warning ->
            add(
                RiskRowData(
                    tone = RiskTone.Warn,
                    label = warning,
                    detail = "Verify before signing.",
                )
            )
        }
        if (state.warnings.isEmpty()) {
            // The app has no destination address book, so we cannot claim
            // "all destinations recognized" — instead remind the user that
            // verification happens on the Trezor itself.
            add(
                RiskRowData(
                    tone = RiskTone.Info,
                    label = "Verify each destination on your Trezor",
                    detail = "Address checks are not available on this device yet.",
                )
            )
        }
        feeSizeRow(state.fee, state.totalSent)?.let(::add)
        val change = state.outputs.firstOrNull { it.isChange }
        if (change != null) {
            add(
                RiskRowData(
                    tone = RiskTone.Good,
                    label = "Change returns to your wallet",
                    detail = "${formatBtc(change.amount)} BTC returned",
                )
            )
        }
        if (state.outputs.any { it.hasMemo() }) {
            add(
                RiskRowData(
                    tone = RiskTone.Info,
                    label = "Transaction has a memo (OP_RETURN)",
                    detail = "Viewable below — does not affect signing.",
                )
            )
        }
    }
    VaultCard(pad = 0.dp) {
        Column {
            rows.forEachIndexed { i, r ->
                RiskRow(data = r, last = i == rows.lastIndex)
            }
        }
    }
}

/**
 * Tiered fee evaluation. We can't make absolute "sat/vB" claims without
 * vsize, but the ratio of fee to amount sent is a useful heuristic:
 * - <1% is small and expected,
 * - <5% is normal,
 * - >=5% is unusually large and surfaced as a warning so the user pauses.
 */
private fun feeSizeRow(feeSats: Long, totalSentSats: Long): RiskRowData? {
    if (totalSentSats <= 0L) return null
    val pct = feeSats.toDouble() / totalSentSats.toDouble() * 100.0
    val detail = String.format(java.util.Locale.US, "%.3f%% of amount sent", pct)
    return when {
        pct < 1.0 -> RiskRowData(RiskTone.Good, "Fee is small", detail)
        pct < 5.0 -> RiskRowData(RiskTone.Info, "Fee is normal", detail)
        else -> RiskRowData(RiskTone.Warn, "Fee is unusually large", detail)
    }
}

/**
 * Grouped, address-first ledger that mirrors what the Trezor verifies:
 * subordinated "From your wallet" inputs, then "Sending" (external recipients,
 * numbered 1..N in vout order when there's more than one), then "Returns to
 * you" (change + self), then the network fee. Grouping is presentational; the
 * PSBT's vout order is preserved within each group.
 */
@Composable
private fun FlowCard(state: AppState.TransactionReview, rateUsd: Double?) {
    // External recipients vs wallet-owned (change + self). OP_RETURN outputs
    // stay out of the Flow (rendered in the Memo card). List order == vout
    // order, so the send numbering below is sequential in vout order.
    val sends = state.outputs.filter { !it.isMine && !it.hasMemo() }
    val returns = state.outputs.filter { it.isMine }
    // The number is a cross-check against the Trezor's per-output prompts, which
    // only appear for multiple external sends; a single recipient gets a plain arrow.
    val numberSends = sends.size > 1
    val feeSubtitle = feePercentDetail(state.fee, state.totalSent)

    VaultCard {
        Column {
            var precededByGroup = false

            if (state.inputs.isNotEmpty()) {
                FlowGroupLabel("From your wallet")
                state.inputs.forEachIndexed { i, input ->
                    if (i > 0) HairlineDivider()
                    InputFlowRow(input = input, network = state.network, rateUsd = rateUsd)
                }
                precededByGroup = true
            }

            if (sends.isNotEmpty()) {
                if (precededByGroup) HairlineDivider()
                FlowGroupLabel(if (sends.size > 1) "Sending · ${sends.size}" else "Sending")
                sends.forEachIndexed { i, out ->
                    if (i > 0) HairlineDivider()
                    SendFlowRow(
                        out = out,
                        network = state.network,
                        number = if (numberSends) i + 1 else null,
                        rateUsd = rateUsd,
                    )
                }
                precededByGroup = true
            }

            if (returns.isNotEmpty()) {
                if (precededByGroup) HairlineDivider()
                FlowGroupLabel(
                    if (returns.size > 1) "Returns to you · ${returns.size}" else "Returns to you"
                )
                returns.forEachIndexed { i, out ->
                    if (i > 0) HairlineDivider()
                    ReturnFlowRow(out = out, network = state.network, rateUsd = rateUsd)
                }
                precededByGroup = true
            }

            if (precededByGroup) HairlineDivider()
            FeeFlowRow(feeSats = state.fee, subtitle = feeSubtitle, rateUsd = rateUsd)
        }
    }
}

@Composable
private fun FlowGroupLabel(text: String) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Text(
        text = text,
        style = typography.caption.copy(color = colors.textMute),
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
    )
}

/** Leading-icon + (address line, optional caption) row used by every flow group. */
@Composable
private fun FlowRowScaffold(
    leading: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(22.dp)
                .padding(top = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            leading()
        }
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

/** Address (primary mono line) on the left, amount on the right, optional caption below. */
@Composable
private fun FlowAddressLine(
    address: String,
    network: String,
    amountBtc: String,
    addressColor: Color,
    amountColor: Color,
    amountFiat: String? = null,
    caption: (@Composable () -> Unit)? = null,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                TappableAddress(address = address, network = network, color = addressColor)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountBtc,
                    style = typography.mono.copy(color = amountColor),
                )
                // Approximate fiat sub-line (display-only); hidden when offline.
                if (amountFiat != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = amountFiat,
                        style = typography.monoSmall.copy(color = colors.textMute),
                    )
                }
            }
        }
        if (caption != null) {
            Spacer(Modifier.height(3.dp))
            caption()
        }
    }
}

@Composable
private fun InputFlowRow(input: TxInput, network: String, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    FlowRowScaffold(leading = { InputChip() }) {
        FlowAddressLine(
            address = input.address,
            network = network,
            amountBtc = formatBtc(input.amount),
            addressColor = colors.textMute,
            amountColor = colors.textDim,
            amountFiat = rateUsd?.let { formatFiatApprox(input.amount, it) },
        )
    }
}

@Composable
private fun SendFlowRow(out: TxOutput, network: String, number: Int?, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    FlowRowScaffold(
        leading = {
            if (number != null) {
                SendNumberBadge(number)
            } else {
                IconPainted(icon = AppIcons.ArrowOut, tint = colors.text, sizeDp = 14)
            }
        },
    ) {
        FlowAddressLine(
            address = out.address,
            network = network,
            amountBtc = formatBtc(out.amount),
            addressColor = colors.text,
            amountColor = colors.text,
            amountFiat = rateUsd?.let { formatFiatApprox(out.amount, it) },
        )
    }
}

@Composable
private fun ReturnFlowRow(out: TxOutput, network: String, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    FlowRowScaffold(
        leading = { IconPainted(icon = AppIcons.ArrowReturn, tint = colors.good, sizeDp = 14) },
    ) {
        FlowAddressLine(
            address = out.address,
            network = network,
            amountBtc = formatBtc(out.amount),
            addressColor = colors.text,
            amountColor = colors.text,
            amountFiat = rateUsd?.let { formatFiatApprox(out.amount, it) },
            caption = { ReturnCaption(isChange = out.isChange, path = out.derivationPath) },
        )
    }
}

@Composable
private fun FeeFlowRow(feeSats: Long, subtitle: String, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    FlowRowScaffold(
        leading = {
            Text(
                text = "fee",
                style = typography.monoSmall.copy(color = colors.textDim, fontSize = 10.sp),
            )
        },
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "Network fee",
                    style = typography.bodyDim.copy(color = colors.text),
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatBtc(feeSats),
                        style = typography.mono.copy(color = colors.text),
                    )
                    // Approximate fiat sub-line (display-only); hidden when offline.
                    if (rateUsd != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = formatFiatApprox(feeSats, rateUsd),
                            style = typography.monoSmall.copy(color = colors.textMute),
                        )
                    }
                }
            }
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                FeeSubtitleText(subtitle)
            }
        }
    }
}

/** Filled, muted chip marking subordinated input rows. */
@Composable
private fun InputChip() {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(shapes.small)
            .background(colors.textMute),
    )
}

/** Sequential send index — the cross-check against the Trezor's prompt order. */
@Composable
private fun SendNumberBadge(n: Int) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val typography = LocalVaultTypography.current
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shapes.small)
            .border(1.dp, colors.accent, shapes.small)
            // A bare "N" glyph is meaningless to a screen reader and a fragile
            // test target; expose it as "Send N" and replace the child text node.
            .clearAndSetSemantics { contentDescription = "Send $n" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = n.toString(),
            style = typography.monoSmall.copy(color = colors.accent, fontSize = 11.sp),
        )
    }
}

@Composable
private fun ReturnCaption(isChange: Boolean, path: String?) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val role = if (isChange) "change" else "your wallet"
    val text = if (!path.isNullOrBlank()) "$role · $path" else role
    Text(
        text = text,
        style = typography.monoSmall.copy(color = colors.good),
    )
}

@Composable
private fun FeeSubtitleText(text: String) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Text(
        text = text,
        style = typography.monoSmall.copy(color = colors.textMute),
    )
}

@Composable
private fun MemoCard(memos: List<String>) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    VaultCard {
        // Straight quotes — Geist Mono renders ASCII quotes on the monospace
        // baseline; curly quotes fall back to a proportional glyph and look
        // misaligned next to the rest of the mono row.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            memos.forEach { memo ->
                Text(
                    text = "\"$memo\"",
                    style = typography.mono.copy(color = colors.text),
                )
            }
        }
    }
}

@Composable
private fun SignersCard(
    signers: List<SignerInfo>,
    onSignerTap: (SignerInfo) -> Unit,
) {
    VaultCard(pad = 0.dp) {
        Column {
            signers.forEachIndexed { i, s ->
                SignerRowVault(
                    signer = s,
                    last = i == signers.lastIndex,
                    onTap = if (s.contactLabel == null) {
                        { onSignerTap(s) }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun TotalsCard(totalSentSats: Long, feeSats: Long, rateUsd: Double?) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val totalFromWallet = totalSentSats + feeSats
    fun fiat(sats: Long): String? = rateUsd?.let { formatFiatApprox(sats, it) }
    VaultCard {
        Column {
            TotalsRow(
                label = "You're sending",
                value = "${formatBtc(totalSentSats)} BTC",
                subValue = fiat(totalSentSats),
                showDivider = true,
            )
            TotalsRow(
                label = "Fee",
                value = "${formatBtc(feeSats)} BTC",
                subValue = fiat(feeSats),
                showDivider = true,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Total from wallet",
                    style = typography.bodyDim.copy(color = colors.textDim),
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatBtc(totalFromWallet)} BTC",
                        style = typography.mono.copy(
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        textAlign = TextAlign.End,
                    )
                    fiat(totalFromWallet)?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = it,
                            style = typography.monoSmall.copy(color = colors.textMute),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalsRow(
    label: String,
    value: String,
    showDivider: Boolean,
    subValue: String? = null,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = label,
                style = typography.bodyDim.copy(color = colors.textDim),
                modifier = Modifier.weight(1f),
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = value,
                    style = typography.mono.copy(color = colors.text),
                    textAlign = TextAlign.End,
                )
                if (subValue != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subValue,
                        style = typography.monoSmall.copy(color = colors.textMute),
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        if (showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.line),
            )
        }
    }
}

@Composable
private fun StickyCta(
    multisig: Boolean,
    onSign: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalVaultColors.current
    val gradient = Brush.verticalGradient(
        0f to Color.Transparent,
        0.32f to colors.bg.copy(alpha = 0.6f),
        1f to colors.bg,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(gradient)
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
    ) {
        AppButton(
            text = if (multisig) "Sign my share on Trezor" else "Sign on Trezor",
            onClick = onSign,
        )
    }
}

// -- Risk row -----------------------------------------------------------------

private enum class RiskTone { Good, Warn, Info }

private data class RiskRowData(
    val tone: RiskTone,
    val label: String,
    val detail: String,
)

@Composable
private fun RiskRow(data: RiskRowData, last: Boolean) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val typography = LocalVaultTypography.current
    val (icon, color) = when (data.tone) {
        RiskTone.Good -> AppIcons.Check to colors.good
        RiskTone.Warn -> AppIcons.Warn to colors.warn
        RiskTone.Info -> AppIcons.Check to colors.textDim
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(shapes.small)
                    .border(1.dp, color, shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                IconPainted(icon = icon, tint = color, sizeDp = 14)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = data.label,
                    style = typography.bodyDim.copy(color = colors.text),
                )
                if (data.detail.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = data.detail,
                        style = typography.monoSmall.copy(color = colors.textDim),
                    )
                }
            }
        }
        if (!last) HairlineDivider()
    }
}

// -- Signer row --------------------------------------------------------------

@Composable
private fun SignerRowVault(
    signer: SignerInfo,
    last: Boolean,
    onTap: (() -> Unit)?,
) {
    val colors = LocalVaultColors.current
    val typography = LocalVaultTypography.current
    val rowModifier = Modifier
        .fillMaxWidth()
        .let { if (onTap != null) it.clickable(role = Role.Button, onClick = onTap) else it }
        .padding(horizontal = 14.dp, vertical = 12.dp)

    Column {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SignerStatusChip(signer = signer)
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = signer.contactLabel ?: "Cosigner ${signer.fingerprint}",
                        style = typography.bodyDim.copy(color = colors.text),
                    )
                    if (signer.isThisDevice) {
                        Text(
                            text = " · you",
                            style = typography.caption.copy(color = colors.accent),
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
                Text(
                    text = signer.fingerprint,
                    style = typography.monoSmall.copy(color = colors.textMute),
                )
            }
            Text(
                text = if (signer.signed) "SIGNED" else "PENDING",
                style = typography.eyebrow.copy(
                    color = if (signer.signed) colors.good else colors.textMute,
                ),
            )
        }
        if (!last) HairlineDivider()
    }
}

@Composable
private fun SignerStatusChip(signer: SignerInfo) {
    val colors = LocalVaultColors.current
    val shapes = LocalVaultShapes.current
    val borderColor = if (signer.signed) colors.good else colors.line
    val background = if (signer.signed) colors.good else Color.Transparent
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(shapes.small)
            .border(1.dp, borderColor, shapes.small)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (signer.signed) {
            IconPainted(icon = AppIcons.Check, tint = colors.accentInk, sizeDp = 14)
        } else {
            val dotColor = if (signer.isThisDevice) colors.accent else colors.textMute
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

// -- Shared bits -------------------------------------------------------------

@Composable
private fun HairlineDivider() {
    val colors = LocalVaultColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.line),
    )
}

@Composable
private fun IconPainted(icon: ImageVector, tint: Color, sizeDp: Int) {
    val painter = rememberVectorPainter(image = icon)
    Image(
        painter = painter,
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint),
        modifier = Modifier.size(sizeDp.dp),
    )
}

@Composable
private fun TappableAddress(address: String, network: String, color: Color? = null) {
    val context = LocalContext.current
    val colors = LocalVaultColors.current
    Box(
        modifier = Modifier.clickable(role = Role.Button) {
            val url = mempoolAddressUrl(address, network)
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        },
    ) {
        Addr(value = address, head = 8, tail = 8, color = color ?: colors.textMute)
    }
}

// Locale-pinned formatters: BTC and percentage strings must always use a
// '.' decimal separator. Defaulting to the process locale would render
// "0,05000000" on locales like de-DE / fr-FR — which is wrong for BTC and
// would break tests that match on the formatted text.
private fun TxOutput.hasMemo(): Boolean = !opReturn.isNullOrBlank()

private fun formatBtc(satoshis: Long): String =
    String.format(java.util.Locale.US, "%.8f", satoshis / 100_000_000.0)

private fun feePercentDetail(feeSats: Long, totalSentSats: Long): String {
    if (totalSentSats <= 0L) return ""
    val pct = feeSats.toDouble() / totalSentSats.toDouble() * 100.0
    return String.format(java.util.Locale.US, "%.3f%% of amount sent", pct)
}

// -- Quick-add contact dialog (unchanged behaviour) --------------------------

@Composable
private fun QuickAddContactDialog(
    signer: SignerInfo,
    existingContacts: List<ContactWithFingerprints>,
    onDismiss: () -> Unit,
    onSave: (label: String, fingerprint: String, existingContactId: Long?) -> Unit,
) {
    var label by remember { mutableStateOf(signer.contactLabel ?: "") }
    var selectedContactId by remember { mutableStateOf<Long?>(signer.contactId) }
    var showExisting by remember { mutableStateOf(signer.contactId != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (signer.contactLabel != null) "Edit Contact"
                else "Label Cosigner ${signer.fingerprint}"
            )
        },
        text = {
            Column {
                if (!showExisting) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { if (it.length <= MAX_LABEL_LENGTH) label = it },
                        label = { Text("Contact name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (existingContacts.isNotEmpty()) {
                        TextButton(onClick = { showExisting = true }) {
                            Text("Or add to existing contact")
                        }
                    }
                } else {
                    Text("Add to existing contact:")
                    Spacer(Modifier.height(8.dp))
                    existingContacts.forEach { cwf ->
                        val isSelected = selectedContactId == cwf.contact.id
                        TextButton(
                            onClick = { selectedContactId = cwf.contact.id },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(cwf.contact.label)
                            if (isSelected) {
                                Text(" ✓")
                            }
                        }
                    }
                    TextButton(onClick = {
                        showExisting = false
                        selectedContactId = null
                    }) {
                        Text("Or create new contact")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (showExisting && selectedContactId != null) {
                        onSave("", signer.fingerprint, selectedContactId)
                    } else if (label.trim().isNotEmpty()) {
                        onSave(label.trim(), signer.fingerprint, null)
                    }
                    onDismiss()
                },
                enabled = (showExisting && selectedContactId != null) || label.trim().isNotEmpty(),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
