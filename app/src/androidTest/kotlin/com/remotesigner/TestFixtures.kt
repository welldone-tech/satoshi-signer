package com.remotesigner

import com.remotesigner.bridge.SigningCallbackImpl
import com.remotesigner.viewmodel.AppState
import com.remotesigner.viewmodel.PassphraseRequest
import com.remotesigner.bridge.SignerInfo
import com.remotesigner.bridge.TxInput
import com.remotesigner.bridge.TxOutput

object TestFixtures {
    val sampleInputs = listOf(
        TxInput(address = "tb1q...sender", amount = 6_236_567L),
    )

    val sampleOutputs = listOf(
        TxOutput(
            address = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4",
            amount = 5_000_000L, // 0.05 BTC
            isChange = false,
        ),
        TxOutput(
            address = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
            amount = 1_234_567L, // ~0.01234567 BTC change
            isChange = true,
            isMine = true,
            derivationPath = "m/84'/0'/0'/1/4",
        ),
    )

    val sampleOpReturnOutput = TxOutput(
        address = "unknown",
        amount = 0L,
        isChange = false,
        opReturn = "Your ad here - https://aads.com/",
    )

    val sampleSigners = listOf(
        SignerInfo(fingerprint = "a1b2c3d4", signed = true, isThisDevice = true),
        SignerInfo(fingerprint = "e5f6a7b8", signed = false, isThisDevice = false),
    )

    val reviewState = AppState.TransactionReview(
        inputs = sampleInputs,
        outputs = sampleOutputs,
        fee = 2_100L,
        totalSent = 5_000_000L,
        status = "needs_sig",
        signers = sampleSigners,
        warnings = emptyList(),
    )

    val reviewStateWithOpReturn = AppState.TransactionReview(
        inputs = sampleInputs,
        outputs = listOf(sampleOpReturnOutput) + sampleOutputs,
        fee = 2_100L,
        totalSent = 5_000_000L,
        status = "needs_sig",
        signers = sampleSigners,
        warnings = emptyList(),
    )

    val reviewStateWithDescription = AppState.TransactionReview(
        inputs = sampleInputs,
        outputs = sampleOutputs,
        fee = 2_100L,
        totalSent = 5_000_000L,
        status = "needs_sig",
        signers = sampleSigners,
        warnings = emptyList(),
        description = "Payment for server hosting — March 2026",
    )

    val reviewStateSingleSigChange = AppState.TransactionReview(
        // inputs = outputs + fee = 5_000_000 + 1_234_567 + 2_000 = 6_236_567
        inputs = listOf(
            TxInput(
                address = "bc1qsenderxxxxxxxxxxxxxxxxxxxxxxxxxsigleinp",
                amount = 6_236_567L,
            ),
        ),
        outputs = listOf(
            TxOutput(
                address = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4",
                amount = 5_000_000L,
                isChange = false,
            ),
            TxOutput(
                address = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq",
                amount = 1_234_567L,
                isChange = true,
                isMine = true,
                derivationPath = "m/84'/0'/0'/1/4",
            ),
        ),
        fee = 2_000L,
        totalSent = 5_000_000L,
        status = "needs_sig",
        signers = listOf(
            SignerInfo(fingerprint = "a1b2c3d4", signed = false, isThisDevice = true)
        ),
        warnings = emptyList(),
        network = "main",
    )

    val reviewStateMultisigWithMemo = AppState.TransactionReview(
        // inputs = outputs + fee = 120_000_000 + 29_998_500 + 1_500 = 150_000_000
        inputs = listOf(
            TxInput(address = "bc1qmultisig...inputaddr", amount = 150_000_000L),
        ),
        outputs = listOf(
            TxOutput(
                address = "bc1qrecipient...treasuryaddr",
                amount = 120_000_000L,
                isChange = false,
            ),
            TxOutput(
                address = "bc1qchange...multisigchange",
                amount = 29_998_500L,
                isChange = true,
                isMine = true,
                derivationPath = "m/48'/0'/0'/2'/1/0",
            ),
            TxOutput(
                address = "unknown",
                amount = 0L,
                isChange = false,
                opReturn = "Q2 treasury rebalance",
            ),
        ),
        fee = 1_500L,
        totalSent = 120_000_000L,
        status = "needs_sig",
        signers = listOf(
            SignerInfo(fingerprint = "a1b2c3d4", signed = true, isThisDevice = false, contactLabel = "Alice"),
            SignerInfo(fingerprint = "e4fd37c8", signed = false, isThisDevice = true),
            SignerInfo(fingerprint = "f9e8d7c6", signed = false, isThisDevice = false, contactLabel = "Bob"),
        ),
        warnings = emptyList(),
        requiredSigs = 2,
        totalSigs = 3,
        network = "main",
    )

    val reviewStateFirstTimeAddress = AppState.TransactionReview(
        // inputs = outputs + fee = 5_000_000 + 2_100 = 5_002_100
        inputs = listOf(
            TxInput(
                address = "bc1qsenderxxxxxxxxxxxxxxxxxxxxxxxxxsigleinp",
                amount = 5_002_100L,
            ),
        ),
        outputs = listOf(
            TxOutput(
                address = "bc1qbrandnew...destination",
                amount = 5_000_000L,
                isChange = false,
            ),
        ),
        fee = 2_100L,
        totalSent = 5_000_000L,
        status = "needs_sig",
        signers = listOf(
            SignerInfo(fingerprint = "a1b2c3d4", signed = false, isThisDevice = true)
        ),
        warnings = listOf("First time sending to this address"),
        network = "main",
    )

    /** Single-sig, three external recipients + change — exercises sequential
     *  send numbering (1..3) and the "Sending · 3" / "Returns to you" groups. */
    val reviewStateMultiSend = AppState.TransactionReview(
        // inputs = sends + change + fee = (3_000_000 + 2_000_000 + 1_000_000) + 994_000 + 6_000
        inputs = listOf(
            TxInput(address = "bc1qsenderxxxxxxxxxxxxxxxxxxxxxxxxxmultiin", amount = 7_000_000L),
        ),
        outputs = listOf(
            TxOutput(address = "bc1qrecipient1xxxxxxxxxxxxxxxxxxxxxxxalpha", amount = 3_000_000L, isChange = false),
            TxOutput(address = "bc1qrecipient2xxxxxxxxxxxxxxxxxxxxxxxxbeta", amount = 2_000_000L, isChange = false),
            TxOutput(address = "bc1qrecipient3xxxxxxxxxxxxxxxxxxxxxxxgamma", amount = 1_000_000L, isChange = false),
            TxOutput(
                address = "bc1qchangexxxxxxxxxxxxxxxxxxxxxxxxxxxchange",
                amount = 994_000L,
                isChange = true,
                isMine = true,
                derivationPath = "m/84'/0'/0'/1/7",
            ),
        ),
        fee = 6_000L,
        totalSent = 6_000_000L,
        status = "needs_sig",
        signers = listOf(SignerInfo(fingerprint = "a1b2c3d4", signed = false, isThisDevice = true)),
        warnings = emptyList(),
        network = "main",
    )

    /** Single-sig with a self-send (owned, external chain) alongside change —
     *  exercises the "your wallet" vs "change" captions under "Returns to you · 2". */
    val reviewStateSelfSend = AppState.TransactionReview(
        // inputs = send + self + change + fee = 4_000_000 + 2_000_000 + 990_000 + 10_000
        inputs = listOf(
            TxInput(address = "bc1qsenderxxxxxxxxxxxxxxxxxxxxxxxxxxselfin", amount = 7_000_000L),
        ),
        outputs = listOf(
            TxOutput(address = "bc1qrecipientxxxxxxxxxxxxxxxxxxxxxxxxxdest", amount = 4_000_000L, isChange = false),
            TxOutput(
                address = "bc1qselfxxxxxxxxxxxxxxxxxxxxxxxxxxxxxselfad",
                amount = 2_000_000L,
                isChange = false,
                isMine = true,
                derivationPath = "m/84'/0'/0'/0/9",
            ),
            TxOutput(
                address = "bc1qchangexxxxxxxxxxxxxxxxxxxxxxxxxxxchange",
                amount = 990_000L,
                isChange = true,
                isMine = true,
                derivationPath = "m/84'/0'/0'/1/9",
            ),
        ),
        fee = 10_000L,
        totalSent = 4_000_000L,
        status = "needs_sig",
        signers = listOf(SignerInfo(fingerprint = "a1b2c3d4", signed = false, isThisDevice = true)),
        warnings = emptyList(),
        network = "main",
    )

    // Real producer message that maps to SigningStage.Signing — keeps the
    // modal confirm sheet out of tests that interact with the screen body.
    val signingState = AppState.Signing(message = "Python: Inserting signatures into PSBT...")

    val signingStateWithLog = AppState.Signing(
        message = "Python: Inserting signatures into PSBT...",
        log = "Opening USB connection...\nClaiming interface...\nPython: Parsing PSBT...\n",
    )

    /** Single-sig, broadcast already happened (txid set; stage is derived
     *  from `isComplete && txid != null`, not from `broadcastStatus`). */
    val resultComplete = AppState.Result(
        isComplete = true,
        txid = "a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1",
        rawHex = "01000000000101deadbeef00000000001976a914abc123def456abc123def456abc123def456abc12388ac00000000",
        amountSats = 5_000_000L,
        feeSats = 2_100L,
    )

    /** Single-sig, signed but not yet broadcast (mainnet). */
    val resultSignedMainnet = AppState.Result(
        isComplete = true,
        txid = null,
        rawHex = "01000000000101deadbeefabcdef",
        amountSats = 5_000_000L,
        feeSats = 2_100L,
    )

    /** Multisig, your share signed — awaiting cosigners. */
    val resultPartial = AppState.Result(
        isComplete = false,
        updatedPsbt = byteArrayOf(0x70, 0x73, 0x62, 0x74, 0xff.toByte()),
        amountSats = 5_000_000L,
        feeSats = 2_100L,
    )

    /** Single-sig, signed but not yet broadcast on testnet — exposes Testnet4/3/Signet. */
    val resultSignedTestnet = AppState.Result(
        isComplete = true,
        rawHex = "0200000001deadbeef",
        network = "test",
        amountSats = 5_000_000L,
        feeSats = 2_100L,
    )

    val errorState = AppState.Error(message = "USB device not found")

    val noOpCallback = SigningCallbackImpl(
        onStatusUpdate = { _ -> },
        onPassphraseRequest = { _ -> },
    )

    val passphraseRequestOnDevice = PassphraseRequest(
        availableOnDevice = true,
        callback = noOpCallback,
    )

    val passphraseRequestPhoneOnly = PassphraseRequest(
        availableOnDevice = false,
        callback = noOpCallback,
    )

    val sampleInboxItems = listOf(
        com.remotesigner.data.InboxItemEntity(
            id = "event1",
            psbtBytes = byteArrayOf(0x70, 0x73, 0x62, 0x74, 0xff.toByte()),
            label = "Payment to Alice",
            amountSats = 500_000L,
            senderNpub = "npub1a3x7...k9f2",
            receivedAt = System.currentTimeMillis() / 1000 - 120, // 2 min ago
            status = com.remotesigner.data.InboxStatus.PENDING,
        ),
        com.remotesigner.data.InboxItemEntity(
            id = "event2",
            psbtBytes = byteArrayOf(0x70, 0x73, 0x62, 0x74, 0xff.toByte()),
            label = "Unsigned transaction",
            amountSats = 10_000_000L,
            senderNpub = "npub1b4y8...m8g3",
            receivedAt = System.currentTimeMillis() / 1000 - 900, // 15 min ago
            status = com.remotesigner.data.InboxStatus.FAILED,
        ),
    )

    val signedInboxItem = com.remotesigner.data.InboxItemEntity(
        id = "event3",
        psbtBytes = byteArrayOf(0x70, 0x73, 0x62, 0x74, 0xff.toByte()),
        label = "Payment to Bob",
        amountSats = 1_000_000L,
        senderNpub = "npub1c5z9...n7h4",
        receivedAt = System.currentTimeMillis() / 1000 - 300,
        status = com.remotesigner.data.InboxStatus.SIGNED,
        rawHex = "0200000001deadbeef",
        network = "test",
    )

    val broadcastInboxItem = com.remotesigner.data.InboxItemEntity(
        id = "event4",
        psbtBytes = byteArrayOf(0x70, 0x73, 0x62, 0x74, 0xff.toByte()),
        label = "Payment to Carol",
        amountSats = 250_000L,
        senderNpub = "npub1d6a0...p8j5",
        receivedAt = System.currentTimeMillis() / 1000 - 600,
        status = com.remotesigner.data.InboxStatus.BROADCAST,
        rawHex = "0200000001cafebabe",
        txid = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
        network = "main",
    )
}
