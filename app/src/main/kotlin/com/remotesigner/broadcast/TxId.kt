package com.remotesigner.broadcast

import java.security.MessageDigest

/**
 * Computes the display txid (big-endian hex, as block explorers show it) of a
 * fully serialized Bitcoin transaction given its raw hex.
 *
 * The txid is `reverse(SHA256(SHA256(legacy_serialization)))`, where the *legacy*
 * serialization excludes the segwit marker/flag and witness data. A naive
 * double-SHA256 over the full raw bytes yields the **wtxid** for segwit
 * transactions, which is not the identifier explorers display — and Trezor
 * produces segwit txs, so the witness must be stripped.
 *
 * Fail-closed: returns `null` on any malformed input (bad hex, truncated tx,
 * trailing bytes, overlong CompactSize) so callers can simply omit the TXID row
 * instead of crashing. The whole buffer must parse and be consumed exactly.
 */
fun txidFromRawTx(rawHex: String): String? {
    val bytes = rawHex.hexToBytesOrNull() ?: return null
    val legacy = legacySerialization(bytes) ?: return null
    return doubleSha256(legacy).reversedArray().toLowerHex()
}

/**
 * Returns the non-witness serialization used for txid hashing, or `null` if the
 * bytes are not a well-formed transaction. The transaction is fully walked
 * (inputs, outputs, witness, locktime) and the cursor must land exactly at the
 * end — both to honour the fail-closed contract and to locate the witness so it
 * can be stripped. For a legacy tx the result is the raw bytes unchanged; for a
 * segwit tx it is `version ++ inputs ++ outputs ++ locktime`.
 */
private fun legacySerialization(raw: ByteArray): ByteArray? {
    if (raw.size < 4) return null
    // A segwit tx carries marker 0x00 + flag 0x01 right after the 4-byte version.
    val segwit = raw.size >= 6 && raw[4] == 0x00.toByte() && raw[5] == 0x01.toByte()

    return try {
        val r = Reader(raw, pos = if (segwit) 6 else 4) // skip version (+ marker/flag)
        val nIn = r.readVarInt().toCountOrThrow(raw.size)
        // A segwit serialization only carries marker/flag when witnesses exist,
        // which requires at least one input (BIP144).
        if (segwit && nIn == 0) throw ParseException()
        repeat(nIn) {
            r.skip(32 + 4)            // prevout hash + index
            r.skip(r.readVarInt())    // scriptSig
            r.skip(4)                 // sequence
        }
        val nOut = r.readVarInt().toCountOrThrow(raw.size)
        repeat(nOut) {
            r.skip(8)                 // value
            r.skip(r.readVarInt())    // scriptPubKey
        }
        val endOfOutputs = r.pos
        if (segwit) {
            // One witness stack per input, then the 4-byte locktime.
            repeat(nIn) {
                val nItems = r.readVarInt().toCountOrThrow(raw.size)
                repeat(nItems) { r.skip(r.readVarInt()) }
            }
        }
        r.skip(4)                     // locktime
        // The whole buffer must be consumed exactly — trailing bytes are malformed.
        if (r.pos != raw.size) throw ParseException()

        if (segwit) {
            raw.copyOfRange(0, 4) +
                raw.copyOfRange(6, endOfOutputs) +
                raw.copyOfRange(raw.size - 4, raw.size)
        } else {
            raw
        }
    } catch (_: ParseException) {
        null
    }
}

private class ParseException : Exception()

/** Minimal bounds-checked little-endian reader; throws [ParseException] on overrun. */
private class Reader(private val data: ByteArray, var pos: Int) {
    private fun remaining(): Int = data.size - pos

    fun skip(n: Long) {
        // Compare via subtraction so an overlong CompactSize length can't overflow
        // `pos + n` and slip past the bound (which would later index out of range).
        if (n < 0 || n > remaining()) throw ParseException()
        pos += n.toInt()
    }

    private fun readByte(): Int {
        if (remaining() < 1) throw ParseException()
        return data[pos++].toInt() and 0xFF
    }

    private fun readLE(n: Int): Long {
        if (remaining() < n) throw ParseException()
        var v = 0L
        for (i in 0 until n) v = v or ((data[pos + i].toLong() and 0xFF) shl (8 * i))
        pos += n
        return v
    }

    /** Bitcoin CompactSize varint. */
    fun readVarInt(): Long = when (val first = readByte()) {
        0xFD -> readLE(2)
        0xFE -> readLE(4)
        0xFF -> readLE(8)
        else -> first.toLong()
    }
}

/** A tx can't have more inputs/outputs/witness items than it has bytes. */
private fun Long.toCountOrThrow(maxBytes: Int): Int {
    if (this < 0 || this > maxBytes) throw ParseException()
    return toInt()
}

private fun String.hexToBytesOrNull(): ByteArray? {
    if (isEmpty() || length % 2 != 0) return null
    val out = ByteArray(length / 2)
    var i = 0
    while (i < length) {
        val hi = this[i].hexVal()
        val lo = this[i + 1].hexVal()
        if (hi < 0 || lo < 0) return null
        out[i / 2] = ((hi shl 4) or lo).toByte()
        i += 2
    }
    return out
}

private fun Char.hexVal(): Int = when (this) {
    in '0'..'9' -> this - '0'
    in 'a'..'f' -> this - 'a' + 10
    in 'A'..'F' -> this - 'A' + 10
    else -> -1
}

private fun doubleSha256(b: ByteArray): ByteArray {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(md.digest(b))
}

private fun ByteArray.toLowerHex(): String = joinToString("") { "%02x".format(it) }
