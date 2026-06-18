package com.remotesigner.bridge

data class TxInput(
    val address: String,
    val amount: Long,
)

/**
 * A parsed PSBT output.
 *
 * Ownership is derived at parse time from the PSBT's BIP32 derivations:
 * - [isMine] — wallet-owned (an output derivation's master fingerprint matches
 *   the inputs). Covers literal change *and* self-sends.
 * - [isChange] — the subset of owned outputs sitting on the internal chain
 *   (`path[-2] == 1`); implies [isMine].
 * - [derivationPath] — formatted path (e.g. `m/84'/0'/0'/1/4`) for owned
 *   outputs, `null` for external recipients.
 */
data class TxOutput(
    val address: String,
    val amount: Long,
    val isChange: Boolean,
    val opReturn: String? = null,
    val isMine: Boolean = false,
    val derivationPath: String? = null,
)

data class SignerInfo(
    val fingerprint: String,
    val signed: Boolean,
    val isThisDevice: Boolean = false,
    val contactLabel: String? = null,
    val contactId: Long? = null,
)

data class ParsedPsbtResult(
    val inputs: List<TxInput>,
    val outputs: List<TxOutput>,
    val fee: Long,
    val status: String,
    val signers: List<SignerInfo>,
    val network: String,
    val requiredSigs: Int = 0,
    val totalSigs: Int = 0,
)
