package com.remotesigner.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

const val SECONDS_PER_DAY: Long = 86_400
const val PENDING_EXPIRY_SECONDS: Long = SECONDS_PER_DAY
const val SIGNED_EXPIRY_SECONDS: Long = SECONDS_PER_DAY * 7
const val SUBSCRIPTION_LOOKBACK_SECONDS: Long = SECONDS_PER_DAY
const val HIGH_FEE_THRESHOLD_SATS: Long = 1_000_000
const val MAX_LABEL_LENGTH: Int = 50

// Always use Locale.US so BTC amounts render with a dot decimal separator,
// regardless of the device default locale (ru/de/fr/… would use a comma).
fun formatBtcAmount(satoshis: Long): String =
    String.format(Locale.US, "%.8f BTC", satoshis / 100_000_000.0)

// Approximate fiat value of a satoshi amount at the given BTC→USD rate, e.g.
// "≈ $29,451". Display-only and intentionally coarse — whole dollars with comma
// grouping, falling back to cents only for sub-$1 values so small fees still
// read meaningfully. Pinned to Locale.US (like formatBtcAmount) so the grouping
// separator is independent of the device locale.
fun formatFiatApprox(satoshis: Long, usdPerBtc: Double): String =
    "≈ ${formatUsd(satoshis / 100_000_000.0 * usdPerBtc)}"

// The BTC→USD rate as shown on the Review hero, e.g. "1 BTC = $96,453".
fun formatBtcRate(usdPerBtc: Double): String = "1 BTC = ${formatUsd(usdPerBtc)}"

private fun formatUsd(amount: Double): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val pattern = if (amount != 0.0 && abs(amount) < 1.0) "#,##0.00" else "#,##0"
    return "$" + DecimalFormat(pattern, symbols).format(amount)
}

fun copyToClipboard(context: Context, label: String, text: String, toast: String = "Copied") {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}
