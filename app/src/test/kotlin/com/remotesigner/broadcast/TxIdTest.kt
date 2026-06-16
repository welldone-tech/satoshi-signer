package com.remotesigner.broadcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Vectors are machine-verified, not hand-transcribed: the legacy case is the
 * real Bitcoin genesis coinbase (its txid is public knowledge), and the segwit
 * case was generated and cross-checked against embit's `Transaction.txid()`
 * (the same PSBT lib the signer uses). See the SIG-14 plan for the generator.
 */
class TxIdTest {

    // Bitcoin genesis coinbase — a legacy (non-segwit) transaction.
    private val genesisRaw =
        "01000000010000000000000000000000000000000000000000000000000000000000000000" +
            "ffffffff4d04ffff001d0104455468652054696d65732030332f4a616e2f3230303920436" +
            "8616e63656c6c6f72206f6e206272696e6b206f66207365636f6e64206261696c6f757420" +
            "666f722062616e6b73ffffffff0100f2052a01000000434104678afdb0fe5548271967f1a" +
            "67130b7105cd6a828e03909a67962e0ea1f61deb649f6bc3f4cef38c4f35504e51ec112de" +
            "5c384df7ba0b8d578a4c702b6bf11d5fac00000000"
    private val genesisTxid =
        "4a5e1e4baab89f3a32518a88c31bc87f618f76673e2cc77ab2127b7afdeda33b"

    // Segwit tx: marker/flag + witness present. The txid must be computed over
    // the *legacy* serialization (no witness) — a naive double-SHA256 over the
    // full bytes would yield the wtxid, which is wrong.
    private val segwitRaw =
        "0200000000010111111111111111111111111111111111111111111111111111111111111" +
            "11111" + "0000000000ffffffff0100f2052a0100000016001411111111111111111111" +
            "111111111111111111110202aabb01cc00000000"
    private val segwitTxid =
        "fa3092d91344c9b691f64f5067a4ffc58ce4269e856c4f9bc72479a7a7580d86"

    @Test
    fun `legacy tx txid matches the genesis coinbase`() {
        assertEquals(genesisTxid, txidFromRawTx(genesisRaw))
    }

    @Test
    fun `segwit tx txid strips witness data`() {
        assertEquals(segwitTxid, txidFromRawTx(segwitRaw))
    }

    @Test
    fun `uppercase hex is accepted`() {
        assertEquals(genesisTxid, txidFromRawTx(genesisRaw.uppercase()))
    }

    @Test
    fun `returns null for empty input`() {
        assertNull(txidFromRawTx(""))
    }

    @Test
    fun `returns null for odd-length hex`() {
        assertNull(txidFromRawTx("abc"))
    }

    @Test
    fun `returns null for non-hex input`() {
        assertNull(txidFromRawTx("nothexnothexnothex"))
    }

    @Test
    fun `returns null for truncated segwit tx`() {
        // Valid prefix that claims one input but is cut off mid-parse.
        assertNull(txidFromRawTx("0200000000010111"))
    }

    @Test
    fun `returns null for truncated legacy tx`() {
        // Just a version field — no inputs/outputs/locktime follow.
        assertNull(txidFromRawTx("01000000"))
        // Claims one input then stops.
        assertNull(txidFromRawTx("010000000100"))
    }

    @Test
    fun `returns null for legacy tx with trailing bytes`() {
        // A valid tx plus garbage must not be accepted (exact-consume contract).
        assertNull(txidFromRawTx(genesisRaw + "deadbeef"))
    }

    @Test
    fun `returns null for overlong CompactSize without throwing`() {
        // Legacy tx whose scriptSig length is an 8-byte CompactSize close to
        // Long.MAX_VALUE (0x7ffffffffffffffe, little-endian). The bounds check
        // must reject it via subtraction — `pos + n` would otherwise overflow,
        // slip past the guard, and later throw AIOOBE instead of returning null.
        // assertNull also proves no exception escapes the function.
        val malformed = "01000000" +                                  // version
            "01" +                                                    // 1 input
            "0000000000000000000000000000000000000000000000000000000000000000" + // prevout hash
            "00000000" +                                              // prevout index
            "ff" + "feffffffffffff7f"                                 // scriptSig len varint
        assertNull(txidFromRawTx(malformed))
    }
}
