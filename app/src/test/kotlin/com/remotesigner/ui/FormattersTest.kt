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
}
