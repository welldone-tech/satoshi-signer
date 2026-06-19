package com.remotesigner.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun formatBtc_usesDotSeparator_underCommaLocale() {
        val previous = Locale.getDefault()
        try {
            // Locales like German render a comma decimal separator by default.
            Locale.setDefault(Locale.GERMANY)
            assertEquals("0.30533680 BTC", formatBtcAmount(30_533_680L))
            assertEquals("1.00000000 BTC", formatBtcAmount(100_000_000L))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun formatBtc_oneBitcoin() {
        assertEquals("1.00000000 BTC", formatBtcAmount(100_000_000L))
    }

    @Test
    fun formatBtc_zero() {
        assertEquals("0.00000000 BTC", formatBtcAmount(0L))
    }

    @Test
    fun formatBtc_oneSatoshi() {
        assertEquals("0.00000001 BTC", formatBtcAmount(1L))
    }

    @Test
    fun formatBtc_typicalFee() {
        assertEquals("0.00012345 BTC", formatBtcAmount(12_345L))
    }

    @Test
    fun formatBtc_largAmount() {
        assertEquals("21000000.00000000 BTC", formatBtcAmount(21_000_000_00_000_000L))
    }

    // --- formatFiatApprox ---

    @Test
    fun formatFiatApprox_matchesPrototypeValue() {
        // Prototype: 0.30533680 BTC ≈ $29,451 at ~$96,453 / BTC.
        assertEquals("≈ $29,451", formatFiatApprox(30_533_680L, 96_453.0))
    }

    @Test
    fun formatFiatApprox_wholeDollarsWithGrouping() {
        assertEquals("≈ $96,453", formatFiatApprox(100_000_000L, 96_453.0))
    }

    @Test
    fun formatFiatApprox_roundsToNearestDollar() {
        // 0.00012345 BTC * 96000 = $11.85 → $12
        assertEquals("≈ $12", formatFiatApprox(12_345L, 96_000.0))
    }

    @Test
    fun formatFiatApprox_smallAmountFallsBackToCents() {
        // 0.00000500 BTC * 96000 = $0.48 → shown with cents, not "$0"
        assertEquals("≈ $0.48", formatFiatApprox(500L, 96_000.0))
    }

    @Test
    fun formatFiatApprox_zero() {
        assertEquals("≈ $0", formatFiatApprox(0L, 96_000.0))
    }

    @Test
    fun formatFiatApprox_usesUsGroupingUnderCommaLocale() {
        val previous = Locale.getDefault()
        try {
            // German would group with "." and decimal with "," by default.
            Locale.setDefault(Locale.GERMANY)
            assertEquals("≈ $96,453", formatFiatApprox(100_000_000L, 96_453.0))
        } finally {
            Locale.setDefault(previous)
        }
    }

    // --- formatBtcRate ---

    @Test
    fun formatBtcRate_wholeDollarsWithGrouping() {
        assertEquals("1 BTC = $96,453", formatBtcRate(96_453.0))
    }

    @Test
    fun formatBtcRate_usesUsGroupingUnderCommaLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1 BTC = $1,234,567", formatBtcRate(1_234_567.0))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
