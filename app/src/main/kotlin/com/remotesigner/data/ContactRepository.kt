package com.remotesigner.data

import com.remotesigner.bridge.SignerInfo
import com.remotesigner.ui.MAX_LABEL_LENGTH
import kotlinx.coroutines.flow.Flow

class ContactRepository(private val contactDao: ContactDao) {

    val allWithFingerprints: Flow<List<ContactWithFingerprints>> =
        contactDao.getAllWithFingerprints()

    suspend fun enrichSigners(signers: List<SignerInfo>): List<SignerInfo> {
        val fingerprints = signers.map { it.fingerprint }
        val contactMap = contactDao.findByFingerprints(fingerprints)
            .flatMap { cwf -> cwf.fingerprints.map { fp -> fp.fingerprint to cwf } }
            .toMap()
        return signers.map { signer ->
            val contact = contactMap[signer.fingerprint]
            signer.copy(
                contactLabel = contact?.contact?.label,
                contactId = contact?.contact?.id,
            )
        }
    }

    // Returns null when the label is blank/too long; the UI gates this via
    // saveEnabled before calling. A non-null but malformed `fingerprint` is
    // silently dropped (contact is still created), again guarded upstream by
    // the sheet's fingerprintInvalid check — callers needing strict error
    // propagation should validate before this point.
    suspend fun addContact(label: String, npub: String?, fingerprint: String?): Long? {
        val trimmedLabel = label.trim()
        if (trimmedLabel.isEmpty() || trimmedLabel.length > MAX_LABEL_LENGTH) return null
        val cleanedNpub = npub?.trim()?.ifEmpty { null }
        val id = contactDao.insertContact(Contact(label = trimmedLabel, npub = cleanedNpub))
        val normalizedFp = fingerprint?.let { FingerprintValidator.normalize(it) }
        if (normalizedFp != null) {
            contactDao.insertFingerprint(
                ContactFingerprint(contactId = id, fingerprint = normalizedFp)
            )
        }
        return id
    }

    suspend fun saveContact(label: String, fingerprint: String, existingContactId: Long?) {
        val normalized = FingerprintValidator.normalize(fingerprint) ?: return
        if (existingContactId != null) {
            val updated = contactDao.updateFingerprintContact(existingContactId, normalized)
            if (updated == 0) {
                contactDao.insertFingerprint(
                    ContactFingerprint(contactId = existingContactId, fingerprint = normalized)
                )
            }
        } else {
            val trimmed = label.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_LABEL_LENGTH) return
            val id = contactDao.insertContact(Contact(label = trimmed))
            contactDao.insertFingerprint(
                ContactFingerprint(contactId = id, fingerprint = normalized)
            )
        }
    }

    suspend fun updateContact(contactId: Long, newLabel: String, npub: String?) {
        val trimmed = newLabel.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_LABEL_LENGTH) return
        contactDao.updateContact(
            Contact(id = contactId, label = trimmed, npub = npub?.trim()?.ifEmpty { null })
        )
    }

    suspend fun addFingerprint(contactId: Long, fingerprint: String) {
        val normalized = FingerprintValidator.normalize(fingerprint) ?: return
        contactDao.insertFingerprint(
            ContactFingerprint(contactId = contactId, fingerprint = normalized)
        )
    }

    suspend fun deleteContact(contactId: Long) = contactDao.deleteContact(contactId)
    suspend fun deleteFingerprint(fingerprintId: Long) = contactDao.deleteFingerprint(fingerprintId)
}
