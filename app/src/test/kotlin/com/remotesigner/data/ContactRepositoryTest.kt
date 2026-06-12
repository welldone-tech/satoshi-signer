package com.remotesigner.data

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactRepositoryTest {

    private val dao: ContactDao = mockk(relaxed = true)
    private val repo = ContactRepository(dao)

    @Test
    fun `addContact normalizes whitespace-only npub to null`() = runBlocking {
        val inserted = slot<Contact>()
        coEvery { dao.insertContact(capture(inserted)) } returns 1L

        repo.addContact(label = "Alice", npub = "   ", fingerprint = null)

        assertNull(inserted.captured.npub)
    }

    @Test
    fun `addContact trims npub before persisting`() = runBlocking {
        val inserted = slot<Contact>()
        coEvery { dao.insertContact(capture(inserted)) } returns 1L

        repo.addContact(label = "Alice", npub = "  npub1abc  ", fingerprint = null)

        assertEquals("npub1abc", inserted.captured.npub)
    }

    @Test
    fun `addContact accepts malformed npub as-is by design`() = runBlocking {
        // npub format validation is intentionally out of scope (plan: "spec
        // leaves npub format flexible"); this pins the behavior explicitly.
        val inserted = slot<Contact>()
        coEvery { dao.insertContact(capture(inserted)) } returns 1L

        repo.addContact(label = "Alice", npub = "not-an-npub", fingerprint = null)

        assertEquals("not-an-npub", inserted.captured.npub)
    }

    @Test
    fun `addContact returns null and inserts nothing for blank label`() = runBlocking {
        val id = repo.addContact(label = "   ", npub = "npub1abc", fingerprint = null)

        assertNull(id)
        coVerify(exactly = 0) { dao.insertContact(any()) }
    }

    @Test
    fun `addContact silently drops malformed fingerprint but creates contact`() = runBlocking {
        coEvery { dao.insertContact(any()) } returns 7L

        val id = repo.addContact(label = "Alice", npub = "npub1abc", fingerprint = "nothex!!")

        assertEquals(7L, id)
        coVerify(exactly = 0) { dao.insertFingerprint(any()) }
    }

    @Test
    fun `addContact normalizes valid fingerprint and links it`() = runBlocking {
        coEvery { dao.insertContact(any()) } returns 7L
        val fp = slot<ContactFingerprint>()
        coEvery { dao.insertFingerprint(capture(fp)) } returns 10L

        repo.addContact(label = "Alice", npub = "npub1abc", fingerprint = "A1B2C3D4")

        assertEquals("a1b2c3d4", fp.captured.fingerprint)
        assertEquals(7L, fp.captured.contactId)
    }
}
