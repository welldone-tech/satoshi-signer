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
 * Returns `null` on any malformed input (bad hex, truncated tx) so callers can
 * simply omit the TXID row instead of crashing.
 */
fun txidFromRawTx(rawHex: String): String? {
    val bytes = rawHex.hexToBytesOrNull() ?: return null
    val legacy = legacySerialization(bytes) ?: return null
    return doubleSha256(legacy).reversedArray().toLowerHex()
}

/**
 * Returns the non-witness serialization used for txid hashing. For a legacy tx
 * this is the raw bytes unchanged; for a segwit tx it is
 * `version ++ inputs ++ outputs ++ locktime` with the marker/flag and witness
 * stack removed.
 */
private fun legacySerialization(raw: ByteArray): ByteArray? {
    if (raw.size < 4) return null
    // A segwit tx carries marker 0x00 + flag 0x01 right after the 4-byte version.
    val segwit = raw.size >= 6 && raw[4] == 0x00.toByte() && raw[5] == 0x01.toByte()
    if (!segwit) return raw

    return try {
        val r = Reader(raw, pos = 6) // skip version(4) + marker(1) + flag(1)
        val nIn = r.readVarInt().toCountOrThrow(raw.size)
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
        // The witness sits between the outputs and the final 4-byte locktime, so
        // we don't need to parse it — just splice version + body + locktime.
        if (endOfOutputs > raw.size - 4) return null
        raw.copyOfRange(0, 4) +
            raw.copyOfRange(6, endOfOutputs) +
            raw.copyOfRange(raw.size - 4, raw.size)
    } catch (_: ParseException) {
        null
    }
}

private class ParseException : Exception()

/** Minimal bounds-checked little-endian reader; throws [ParseException] on overrun. */
private class Reader(private val data: ByteArray, var pos: Int) {
    fun skip(n: Long) {
        if (n < 0 || pos + n > data.size) throw ParseException()
        pos += n.toInt()
    }

    private fun readByte(): Int {
        if (pos + 1 > data.size) throw ParseException()
        return data[pos++].toInt() and 0xFF
    }

    private fun readLE(n: Int): Long {
        if (pos + n > data.size) throw ParseException()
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

/** A tx can't have more inputs/outputs than it has bytes; reject absurd counts. */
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
