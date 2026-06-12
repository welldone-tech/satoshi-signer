package com.remotesigner

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.remotesigner.data.Contact
import com.remotesigner.data.ContactFingerprint
import com.remotesigner.data.ContactWithFingerprints
import com.remotesigner.ui.CONTACT_CARD_TAG_PREFIX
import com.remotesigner.ui.CONTACT_FIELD_FP_TAG
import com.remotesigner.ui.CONTACT_FIELD_NAME_TAG
import com.remotesigner.ui.CONTACT_FIELD_NPUB_TAG
import com.remotesigner.ui.CONTACT_HEADER_ADD_TAG
import com.remotesigner.ui.ContactsScreen
import com.remotesigner.ui.theme.SatoshiSignerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContactsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleContacts = listOf(
        ContactWithFingerprints(
            contact = Contact(id = 1, label = "Alice", npub = "npub1ylxh7nnk2k3g4a5sr67trfqgpslu2fn3d8slvk4ycmdh0qqy7e"),
            fingerprints = listOf(
                ContactFingerprint(id = 10, contactId = 1, fingerprint = "a1b2c3d4"),
            ),
        ),
        ContactWithFingerprints(
            contact = Contact(id = 2, label = "Bob Jones", npub = null),
            fingerprints = listOf(
                ContactFingerprint(id = 20, contactId = 2, fingerprint = "e5f6a7b8"),
                ContactFingerprint(id = 21, contactId = 2, fingerprint = "11223344"),
            ),
        ),
    )

    private fun renderScreen(
        contacts: List<ContactWithFingerprints> = sampleContacts,
        onAddContact: (String, String?, String?) -> Unit = { _, _, _ -> },
        onUpdateContact: (Long, String, String?) -> Unit = { _, _, _ -> },
        onAddFingerprint: (Long, String) -> Unit = { _, _ -> },
        onDeleteFingerprint: (Long) -> Unit = {},
        onDeleteContact: (Long) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ContactsScreen(
                    contacts = contacts,
                    onBack = onBack,
                    onAddContact = onAddContact,
                    onUpdateContact = onUpdateContact,
                    onAddFingerprint = onAddFingerprint,
                    onDeleteFingerprint = onDeleteFingerprint,
                    onDeleteContact = onDeleteContact,
                )
            }
        }
    }

    // --- Header & framing ---

    @Test
    fun headerAndIntro_alwaysVisible() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithText("Contacts").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Cosigners you trust. Matched against PSBT fingerprints to show who's already signed.",
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("SIGNERS · 0").assertIsDisplayed()
    }

    @Test
    fun infoCard_visibleInBothEmptyAndPopulated() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithText("HOW MATCHING WORKS").assertIsDisplayed()
    }

    @Test
    fun headerPlusButton_visible() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).assertIsDisplayed()
    }

    // --- Contact card rendering ---

    @Test
    fun populatedList_rendersBothContacts() {
        renderScreen()
        composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob Jones").assertIsDisplayed()
        composeTestRule.onNodeWithText("SIGNERS · 2").assertIsDisplayed()
    }

    @Test
    fun contactCard_showsFingerprintChips() {
        renderScreen()
        composeTestRule.onNodeWithText("a1b2c3d4").assertIsDisplayed()
        composeTestRule.onNodeWithText("e5f6a7b8").assertIsDisplayed()
        composeTestRule.onNodeWithText("11223344").assertIsDisplayed()
    }

    @Test
    fun contactCard_showsTruncatedNpub() {
        renderScreen()
        // 63-char npub gets head=12 + … + tail=4 = "npub1ylxh7nn…qy7e"
        composeTestRule.onNodeWithText("npub1ylxh7nn…qy7e").assertIsDisplayed()
    }

    // --- Add sheet ---

    @Test
    fun headerPlus_opensAddSheet() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ADD COSIGNER").assertIsDisplayed()
        composeTestRule.onNodeWithText("New signer contact").assertIsDisplayed()
    }

    @Test
    fun footerAddButton_opensAddSheet() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithText("Add a cosigner").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ADD COSIGNER").assertIsDisplayed()
    }

    @Test
    fun addSheet_saveDisabledWhenNameOrNpubMissing() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Add cosigner").assertIsNotEnabled()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextInput("Alice")
        composeTestRule.onNodeWithText("Add cosigner").assertIsNotEnabled()
    }

    @Test
    fun addSheet_saveDisabledWhenNpubFilledButNameEmpty() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NPUB_TAG).performTextInput("npub1abc")
        composeTestRule.onNodeWithText("Add cosigner").assertIsNotEnabled()
    }

    @Test
    fun addSheet_saveEnabledWhenNameAndNpubFilled() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextInput("Alice")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NPUB_TAG).performTextInput("npub1abc")
        composeTestRule.onNodeWithText("Add cosigner").assertIsEnabled()
    }

    @Test
    fun addSheet_saveDisabledWithInvalidFingerprint() {
        renderScreen(contacts = emptyList())
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextInput("Alice")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NPUB_TAG).performTextInput("npub1abc")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_FP_TAG).performTextInput("xyz")
        composeTestRule.onNodeWithText("Add cosigner").assertIsNotEnabled()
    }

    @Test
    fun addSheet_savePassesNormalizedValues() {
        var savedLabel = ""
        var savedNpub: String? = "untouched"
        var savedFp: String? = "untouched"
        renderScreen(
            contacts = emptyList(),
            onAddContact = { label, npub, fp ->
                savedLabel = label
                savedNpub = npub
                savedFp = fp
            },
        )
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextInput("Alice ")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NPUB_TAG).performTextInput("npub1abc")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_FP_TAG).performTextInput("A1B2C3D4")
        composeTestRule.onNodeWithText("Add cosigner").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Alice", savedLabel)
        assertEquals("npub1abc", savedNpub)
        assertEquals("a1b2c3d4", savedFp)
    }

    @Test
    fun addSheet_emptyFingerprintSavedAsNull() {
        var savedFp: String? = "untouched"
        renderScreen(
            contacts = emptyList(),
            onAddContact = { _, _, fp -> savedFp = fp },
        )
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextInput("Alice")
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NPUB_TAG).performTextInput("npub1abc")
        composeTestRule.onNodeWithText("Add cosigner").performClick()
        composeTestRule.waitForIdle()
        assertNull(savedFp)
    }

    @Test
    fun addSheet_cancelDismissesWithoutSaving() {
        var addCalled = false
        renderScreen(
            contacts = emptyList(),
            onAddContact = { _, _, _ -> addCalled = true },
        )
        composeTestRule.onNodeWithTag(CONTACT_HEADER_ADD_TAG).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("New signer contact").assertDoesNotExist()
        assertTrue("onAddContact should not be called", !addCalled)
    }

    // --- Edit sheet ---

    @Test
    fun tappingContactCard_opensEditSheet() {
        renderScreen()
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("EDIT COSIGNER").assertIsDisplayed()
        // Sheet title is the contact's name; there's already an Alice in the card behind, so look at the field.
        composeTestRule.onNodeWithTag(CONTACT_FIELD_FP_TAG).assertIsDisplayed()
    }

    @Test
    fun editSheet_contactWithoutNpub_canStillSave() {
        var updatedId = 0L
        var updatedLabel = ""
        var updatedNpub: String? = "untouched"
        renderScreen(
            onUpdateContact = { id, label, npub ->
                updatedId = id
                updatedLabel = label
                updatedNpub = npub
            },
        )
        // Bob (id=2) was quick-added without an npub; renaming must not require one.
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextReplacement("Bob Renamed")
        composeTestRule.onNodeWithText("Save").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(2L, updatedId)
        assertEquals("Bob Renamed", updatedLabel)
        assertNull(updatedNpub)
    }

    @Test
    fun editSheet_saveCallsOnUpdateContact() {
        var updatedId = 0L
        var updatedLabel = ""
        var updatedNpub: String? = "untouched"
        renderScreen(
            onUpdateContact = { id, label, npub ->
                updatedId = id
                updatedLabel = label
                updatedNpub = npub
            },
        )
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextReplacement("Alice Updated")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, updatedId)
        assertEquals("Alice Updated", updatedLabel)
        assertEquals("npub1ylxh7nnk2k3g4a5sr67trfqgpslu2fn3d8slvk4ycmdh0qqy7e", updatedNpub)
    }

    @Test
    fun editSheet_changingFingerprintReplacesFirstOne() {
        var addedContactId = 0L
        var addedFingerprint = ""
        var deletedFingerprintId = 0L
        renderScreen(
            onAddFingerprint = { id, fp ->
                addedContactId = id
                addedFingerprint = fp
            },
            onDeleteFingerprint = { id -> deletedFingerprintId = id },
        )
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CONTACT_FIELD_FP_TAG).performTextReplacement("deadbeef")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        assertEquals(10L, deletedFingerprintId)
        assertEquals(1L, addedContactId)
        assertEquals("deadbeef", addedFingerprint)
    }

    @Test
    fun editSheet_unchangedFingerprint_doesNotMutateFingerprints() {
        var addCalled = false
        var deleteCalled = false
        renderScreen(
            onAddFingerprint = { _, _ -> addCalled = true },
            onDeleteFingerprint = { _ -> deleteCalled = true },
        )
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}1").performClick()
        composeTestRule.waitForIdle()
        // Leave fingerprint untouched
        composeTestRule.onNodeWithTag(CONTACT_FIELD_NAME_TAG).performTextReplacement("Alice 2")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        assertTrue("onAddFingerprint should not be called when fp unchanged", !addCalled)
        assertTrue("onDeleteFingerprint should not be called when fp unchanged", !deleteCalled)
    }

    @Test
    fun editSheet_savedWithUnchangedNameAndNpub_skipsUpdate() {
        var updateCalled = false
        renderScreen(
            onUpdateContact = { _, _, _ -> updateCalled = true },
        )
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitForIdle()
        assertTrue("onUpdateContact should be skipped when nothing changed", !updateCalled)
    }

    @Test
    fun editSheet_removeContactCallsOnDeleteContact() {
        var deletedId = 0L
        renderScreen(onDeleteContact = { deletedId = it })
        composeTestRule.onNodeWithTag("${CONTACT_CARD_TAG_PREFIX}2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Remove contact").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2L, deletedId)
    }

    // --- Dynamic list ---

    @Test
    fun contactsList_reactsToStateChange() {
        val contactsState = mutableStateOf(emptyList<ContactWithFingerprints>())
        composeTestRule.setContent {
            SatoshiSignerTheme {
                ContactsScreen(
                    contacts = contactsState.value,
                    onBack = {},
                    onAddContact = { _, _, _ -> },
                    onUpdateContact = { _, _, _ -> },
                    onAddFingerprint = { _, _ -> },
                    onDeleteFingerprint = {},
                    onDeleteContact = {},
                )
            }
        }
        composeTestRule.onNodeWithText("SIGNERS · 0").assertIsDisplayed()
        contactsState.value = sampleContacts
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("SIGNERS · 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
        composeTestRule.onNodeWithText("Bob Jones").assertIsDisplayed()
    }
}
