package com.bos.sphere.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactActionsTest {
    @Test fun digits() {
        assertEquals("447911123456", ContactLogic.digits("+44 7911-123 456"))
        assertEquals("", ContactLogic.digits("abc"))
        assertTrue(ContactLogic.hasUsableNumber("+44 7911"))
        assertFalse(ContactLogic.hasUsableNumber("123"))
    }

    @Test fun channelSelection() {
        assertEquals(emptyList<Channel>(), ContactLogic.channels(false, false, true, true, true))
        assertEquals(listOf(Channel.Email), ContactLogic.channels(false, true, true, true, true))
        assertEquals(listOf(Channel.Call, Channel.Sms), ContactLogic.channels(true, false, false, false, false))
        assertEquals(
            listOf(Channel.Call, Channel.Sms, Channel.Email, Channel.WhatsApp, Channel.Signal),
            ContactLogic.channels(true, true, true, false, true),
        )
    }

    @Test fun initials() {
        assertEquals("AL", ContactLogic.initials("Ada Byron Lovelace"))
        assertEquals("B", ContactLogic.initials("bob"))
        assertEquals("?", ContactLogic.initials("  "))
    }

    // W76: ContactSource.multi() dedupes a contact's multi-value fields with sameValue. Phone numbers are meant to
    // merge across formats ("+1 (555) 123-4567" and "5551234567" are the same number), but two distinct email
    // addresses that happen to share a digit run (a year, an employee id, ...) must not collapse into one.
    @Test fun sameValueDigitDedupeIsPhoneOnly() {
        // Two different formats of the same phone number: still one number.
        assertTrue(ContactLogic.sameValue("(555) 123-4567", "555-123-4567", byDigits = true))
        // Two distinct emails sharing only a digit run must stay distinct: only exact equality dedupes an email.
        assertFalse(ContactLogic.sameValue("jane2020@gmail.com", "jane2020@work.com", byDigits = false))
        assertTrue(ContactLogic.sameValue("jane2020@gmail.com", "jane2020@gmail.com", byDigits = false))
    }
}
