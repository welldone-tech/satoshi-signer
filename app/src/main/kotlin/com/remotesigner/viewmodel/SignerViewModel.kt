package com.remotesigner.viewmodel

import android.app.Application
import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.remotesigner.bridge.PythonBridgeInterface
import com.remotesigner.broadcast.CONFIRMATION_CAP
import com.remotesigner.broadcast.ConfirmationChecker
import com.remotesigner.broadcast.ConfirmationStatus
import com.remotesigner.broadcast.TransactionBroadcaster
import com.remotesigner.bridge.SigningOrchestrator
import com.remotesigner.bridge.SigningResult
import com.remotesigner.data.ContactRepository
import com.remotesigner.data.InboxRepository
import com.remotesigner.nfc.NfcReadResult
import com.remotesigner.ui.HIGH_FEE_THRESHOLD_SATS
import com.remotesigner.ui.formatBtcAmount
import com.remotesigner.data.InboxItemEntity
import com.remotesigner.data.InboxStatus
import com.remotesigner.nostr.NostrKeyManager
import com.remotesigner.nostr.NostrReceiver
import com.remotesigner.rate.RateRepository
import com.remotesigner.usb.SigningBridge
import com.remotesigner.usb.TrezorUsbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SignerViewModel(
    application: Application,
    private val pythonBridge: PythonBridgeInterface,
    private val contactRepository: ContactRepository,
    private val inboxRepository: InboxRepository,
    private val signingOrchestrator: SigningOrchestrator,
    val trezorUsb: TrezorUsbManager,
    val keyManager: NostrKeyManager,
    private val broadcaster: TransactionBroadcaster,
    private val confirmationChecker: ConfirmationChecker,
    private val rateRepository: RateRepository,
    private val confirmationPollIntervalMs: Long = 30_000L,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<AppState>(AppState.Home)
    val state: StateFlow<AppState> = _state.asStateFlow()

    val contacts = contactRepository.allWithFingerprints

    /** BTC→USD rate for the approximate (display-only) fiat sub-lines; null until fetched. */
    val rateUsd: StateFlow<Double?> = rateRepository.rateUsd

    private var currentPsbtBytes: ByteArray? = null
    private var currentNetwork: String = "main"
    private var currentDescription: String? = null
    private var currentAmountSats: Long? = null
    private var currentFeeSats: Long? = null
    private var signingJob: Job? = null
    private var confirmationJob: Job? = null
    val passphraseRequest: StateFlow<PassphraseRequest?> = signingOrchestrator.passphraseRequest
    val accountPathRequest: StateFlow<AccountPathRequest?> = signingOrchestrator.accountPathRequest

    private val _nfcWaitingForTag = MutableStateFlow(false)
    val nfcWaitingForTag: StateFlow<Boolean> = _nfcWaitingForTag.asStateFlow()
    private val _nfcTagResult = MutableStateFlow<NfcReadResult?>(null)
    val nfcTagResult: StateFlow<NfcReadResult?> = _nfcTagResult.asStateFlow()

    fun startNfcWaiting() {
        _nfcTagResult.value = null
        _nfcWaitingForTag.value = true
    }

    fun stopNfcWaiting() {
        _nfcWaitingForTag.value = false
        _nfcTagResult.value = null
    }

    fun onNfcTagResult(result: NfcReadResult) {
        if (result is NfcReadResult.Success) {
            try {
                val (privkey, pubkey) = keyManager.getOrCreateKeyPair()
                val decrypted = com.remotesigner.nostr.Nip04.decrypt(privkey, pubkey, result.passphrase)
                _nfcTagResult.value = NfcReadResult.Success(decrypted)
            } catch (_: Exception) {
                _nfcTagResult.value = NfcReadResult.Error(
                    "Could not decrypt NFC tag \u2014 was it encrypted with this phone\u2019s key?"
                )
            }
        } else {
            _nfcTagResult.value = result
        }
    }

    fun clearNfcResult() {
        _nfcTagResult.value = null
    }

    // --- Nostr inbox ---
    val inboxItems: StateFlow<List<InboxItemEntity>> = inboxRepository.items
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private var currentSigningInboxId: String? = null

    private val nostrReceiver = NostrReceiver(
        keyManager = keyManager,
        onItem = { item ->
            viewModelScope.launch(Dispatchers.IO) {
                inboxRepository.handleInboxEvent(item)
            }
        },
        scope = viewModelScope,
    )

    val relayConnectedCount: StateFlow<Int> = nostrReceiver.connectedCount
    val relayStatuses: StateFlow<Map<String, com.remotesigner.nostr.RelayStatus>> = nostrReceiver.relayStatuses

    private val inboxSeedJob: Job

    init {
        inboxSeedJob = viewModelScope.launch {
            val ids = inboxRepository.cleanupAndSeedIds()
            if (ids.isNotEmpty()) nostrReceiver.seedSeenIds(ids)
        }
        // Display-only fiat rate for the Home inbox cards; refreshed again per
        // review in parsePsbt. Never blocks signing — failures keep rate null.
        viewModelScope.launch { rateRepository.refresh() }
    }

    fun startNostrReceiver() {
        viewModelScope.launch {
            inboxSeedJob.join()
            nostrReceiver.connect()
        }
    }

    fun stopNostrReceiver() = nostrReceiver.disconnect()

    fun signInboxItem(item: InboxItemEntity) {
        currentSigningInboxId = item.id
        currentDescription = item.label.ifBlank { null }
        viewModelScope.launch { inboxRepository.updateStatus(item.id, InboxStatus.SIGNING) }
        loadPsbt(item.psbtBytes)
    }

    fun deleteInboxItem(id: String) {
        viewModelScope.launch { inboxRepository.updateStatus(id, InboxStatus.DELETED) }
    }

    fun openInboxResult(item: InboxItemEntity) {
        if (item.status != InboxStatus.SIGNED && item.status != InboxStatus.BROADCAST) return
        currentSigningInboxId = item.id
        currentPsbtBytes = item.psbtBytes
        // The inbox entity doesn't persist parsed amount/fee — clear the
        // stash so the Result's Amount/Fee rows hide cleanly instead of
        // surfacing values from a previously-parsed PSBT.
        currentAmountSats = null
        currentFeeSats = null
        stopConfirmationPolling()
        _state.value = AppState.Result(
            isComplete = true,
            rawHex = item.rawHex,
            txid = item.txid,
            broadcastStatus = if (item.txid != null) BroadcastStatus.SUCCESS else null,
            network = item.network,
        )
        // Reopened broadcast items already have a txid — resume live tracking.
        if (item.txid != null) startConfirmationPolling()
    }

    fun loadPsbt(uri: Uri) {
        currentDescription = null
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openInputStream(uri)?.readBytes()
                        ?: throw IllegalStateException("Could not read file")
                }
                parsePsbt(bytes)
            } catch (e: Exception) {
                _state.value = AppState.Error("Failed to read file: ${e.message}")
            }
        }
    }

    fun loadPsbt(bytes: ByteArray) {
        viewModelScope.launch { parsePsbt(bytes) }
    }

    private suspend fun parsePsbt(bytes: ByteArray) {
        // Freshen the fiat rate for the Review screen; fire-and-forget so a slow
        // or failing rate fetch never delays or blocks showing the transaction.
        viewModelScope.launch { rateRepository.refresh() }
        try {
            val result = withContext(Dispatchers.IO) {
                pythonBridge.parsePsbt(bytes)
            }
            currentPsbtBytes = bytes
            currentNetwork = result.network

            // Exclude every wallet-owned output (literal change *and* self-sends),
            // not just literal change — funds returning to the wallet aren't
            // "sent". Matches the Review screen's "Returns to you" grouping.
            // `|| it.isChange` enforces the isChange ⊆ isMine invariant here at
            // the calculation boundary, so any producer that sets isChange
            // without isMine still can't count change as sent.
            val totalSent = result.outputs
                .filter { !(it.isMine || it.isChange) }
                .sumOf { it.amount }
            currentAmountSats = totalSent
            currentFeeSats = result.fee
            val signers = contactRepository.enrichSigners(result.signers)

            val warnings = mutableListOf<String>()
            if (result.fee > HIGH_FEE_THRESHOLD_SATS) {
                warnings.add("Fee is unusually high: ${formatBtcAmount(result.fee)}")
            }

            _state.value = AppState.TransactionReview(
                inputs = result.inputs,
                outputs = result.outputs,
                fee = result.fee,
                totalSent = totalSent,
                status = result.status,
                signers = signers,
                warnings = warnings,
                requiredSigs = result.requiredSigs,
                totalSigs = result.totalSigs,
                network = currentNetwork,
                description = currentDescription,
            )
        } catch (e: Exception) {
            _state.value = AppState.Error("Invalid PSBT: ${e.message}")
        }
    }

    fun signWithTrezor() {
        val psbt = currentPsbtBytes ?: return

        _state.value = AppState.Signing("Connecting to Trezor...", log = "")

        signingJob = viewModelScope.launch {
            val result = signingOrchestrator.signWithTrezor(
                psbtBytes = psbt,
                network = currentNetwork,
                onProgress = { msg ->
                    _state.update { current ->
                        if (current is AppState.Signing) current.copy(message = msg, log = current.log + msg + "\n")
                        else current
                    }
                },
            )
            handleSigningResult(result)
        }
    }

    @VisibleForTesting
    internal fun signWithBridge(bridge: SigningBridge, psbtBytes: ByteArray, network: String) {
        _state.value = AppState.Signing("Signing...", log = "")
        signingJob = viewModelScope.launch {
            val result = signingOrchestrator.signWithBridge(
                bridge = bridge,
                psbtBytes = psbtBytes,
                network = network,
                onProgress = { msg ->
                    _state.update { current ->
                        if (current is AppState.Signing) current.copy(message = msg, log = current.log + msg + "\n")
                        else current
                    }
                },
                withPassphraseUI = false,
            )
            handleSigningResult(result)
        }
    }

    private suspend fun handleSigningResult(result: SigningResult) {
        // Clean up NFC state (was in doSignWithBridge.finally, now orchestrator doesn't own it)
        _nfcWaitingForTag.value = false
        _nfcTagResult.value = null

        val inboxId = currentSigningInboxId
        when (result) {
            is SigningResult.Complete -> {
                if (inboxId != null) {
                    val rawTx = result.rawHex
                    if (rawTx != null) {
                        inboxRepository.updateSigned(inboxId, InboxStatus.SIGNED, rawTx, result.network)
                    } else {
                        inboxRepository.updateStatus(inboxId, InboxStatus.SIGNED)
                    }
                }
                _state.value = AppState.Result(
                    isComplete = true,
                    rawHex = result.rawHex,
                    network = result.network,
                    amountSats = currentAmountSats,
                    feeSats = currentFeeSats,
                )
            }
            is SigningResult.Partial -> {
                _state.value = AppState.Result(
                    isComplete = false,
                    updatedPsbt = result.updatedPsbtBytes,
                    network = result.network,
                    amountSats = currentAmountSats,
                    feeSats = currentFeeSats,
                )
            }
            is SigningResult.Cancelled -> {
                if (inboxId != null) {
                    inboxRepository.updateStatus(inboxId, InboxStatus.PENDING)
                }
                if (currentPsbtBytes != null) {
                    parsePsbt(currentPsbtBytes!!)
                } else {
                    _state.value = AppState.Home
                }
            }
            is SigningResult.Error -> {
                if (inboxId != null) {
                    inboxRepository.updateStatus(inboxId, InboxStatus.FAILED)
                }
                _state.value = AppState.Error(
                    "${result.message}\n\n--- Log ---\n${result.log}"
                )
            }
        }
    }

    fun broadcast(targetNetwork: String) {
        val rawHex = (_state.value as? AppState.Result)?.rawHex ?: return

        // A re-broadcast (e.g. retry after a failure) supersedes any poller from
        // a prior attempt; clear the stale confirmation status too.
        stopConfirmationPolling()
        _state.update { state ->
            if (state is AppState.Result) {
                state.copy(broadcastStatus = BroadcastStatus.IN_FLIGHT, confirmationStatus = null)
            } else {
                state
            }
        }

        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    broadcaster.broadcast(rawHex, targetNetwork)
                }

                if (result.status == "ok") {
                    _state.update { state ->
                        if (state is AppState.Result) state.copy(
                            txid = result.txid,
                            broadcastStatus = BroadcastStatus.SUCCESS,
                            network = targetNetwork,
                        ) else state
                    }
                    val inboxId = currentSigningInboxId
                    if (inboxId != null && result.txid != null) {
                        inboxRepository.updateBroadcast(inboxId, InboxStatus.BROADCAST, result.txid, targetNetwork)
                    }
                    startConfirmationPolling()
                } else {
                    _state.update { state ->
                        if (state is AppState.Result) state.copy(
                            broadcastStatus = "${BroadcastStatus.FAILED_PREFIX}: ${result.message}",
                        ) else state
                    }
                }
            } catch (e: Exception) {
                _state.update { state ->
                    if (state is AppState.Result) state.copy(
                        broadcastStatus = "${BroadcastStatus.FAILED_PREFIX}: ${e.message}",
                    ) else state
                }
            }
        }
    }

    /**
     * Polls the esplora/mempool.space API for the broadcast txid's live status
     * and folds it into [AppState.Result.confirmationStatus]. Only runs once a tx
     * is actually on the network (broadcast succeeded with a txid) — the network
     * was already used to broadcast, so this doesn't weaken the offline-signing
     * posture. Stops once the tx reaches [CONFIRMATION_CAP]+ confirmations.
     */
    fun startConfirmationPolling() {
        val result = _state.value as? AppState.Result ?: return
        val txid = result.txid ?: return
        if (result.broadcastStatus != BroadcastStatus.SUCCESS) return
        if (confirmationJob?.isActive == true) return
        val network = result.network
        confirmationJob = viewModelScope.launch {
            while (isActive) {
                // check() suspends on a cancellation-aware HTTP call — no need to
                // wrap it in withContext(IO), and leaving the screen cancels the
                // in-flight request with the job.
                val status = confirmationChecker.check(txid, network)
                _state.update { state ->
                    // Guard against a stale poller writing onto a newer result.
                    if (state is AppState.Result && state.txid == txid) {
                        state.copy(confirmationStatus = status)
                    } else {
                        state
                    }
                }
                if (status is ConfirmationStatus.Confirmed && status.count >= CONFIRMATION_CAP) break
                delay(confirmationPollIntervalMs)
            }
        }
    }

    fun stopConfirmationPolling() {
        confirmationJob?.cancel()
        confirmationJob = null
    }

    fun cancelSigning() {
        stopConfirmationPolling()
        val inboxId = currentSigningInboxId
        if (inboxId != null) {
            viewModelScope.launch { inboxRepository.updateStatus(inboxId, InboxStatus.PENDING) }
        }
        signingOrchestrator.cancel()
        signingJob?.cancel()
        signingJob = null
        _nfcWaitingForTag.value = false
        _nfcTagResult.value = null
        if (currentPsbtBytes != null) {
            viewModelScope.launch { parsePsbt(currentPsbtBytes!!) }
        } else {
            _state.value = AppState.Home
        }
    }

    fun showContacts() {
        _state.value = AppState.Contacts
    }

    fun showEncryptPassphrase() {
        _state.value = AppState.EncryptPassphrase
    }

    fun encryptForNfc(plaintext: String): String {
        val (privkey, pubkey) = keyManager.getOrCreateKeyPair()
        return com.remotesigner.nostr.Nip04.encrypt(privkey, pubkey, plaintext)
    }

    fun saveContact(label: String, fingerprint: String, existingContactId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.saveContact(label, fingerprint, existingContactId)
            reEnrichSigners()
        }
    }

    fun addContact(label: String, npub: String?, fingerprint: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.addContact(label, npub, fingerprint)
            reEnrichSigners()
        }
    }

    fun updateContact(contactId: Long, newLabel: String, npub: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.updateContact(contactId, newLabel, npub)
        }
    }

    fun addFingerprintToContact(contactId: Long, fingerprint: String) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.addFingerprint(contactId, fingerprint)
            reEnrichSigners()
        }
    }

    fun deleteContact(contactId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.deleteContact(contactId)
            reEnrichSigners()
        }
    }

    fun deleteFingerprint(fingerprintId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            contactRepository.deleteFingerprint(fingerprintId)
            reEnrichSigners()
        }
    }

    private suspend fun reEnrichSigners() {
        val currentSigners = (_state.value as? AppState.TransactionReview)?.signers ?: return
        val enriched = contactRepository.enrichSigners(currentSigners)
        _state.update { state ->
            if (state is AppState.TransactionReview) state.copy(signers = enriched)
            else state
        }
    }

    fun goHome() {
        stopConfirmationPolling()
        val inboxId = currentSigningInboxId
        if (inboxId != null) {
            val currentState = _state.value
            viewModelScope.launch {
                when (currentState) {
                    is AppState.Result -> {
                        if (currentState.txid == null) {
                            inboxRepository.updateStatus(inboxId, InboxStatus.SIGNED)
                        }
                    }
                    is AppState.Error -> inboxRepository.updateStatus(inboxId, InboxStatus.FAILED)
                    else -> {}
                }
            }
            currentSigningInboxId = null
        }
        currentPsbtBytes = null
        currentDescription = null
        currentAmountSats = null
        currentFeeSats = null
        _state.value = AppState.Home
    }
}
