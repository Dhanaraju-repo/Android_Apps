package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentAffairsContentCleanerTest {
    @Test
    fun `removes promo, author byline, phone, and personal email while preserving original source`() {
        val raw = """
            By Rajesh Kumar
            ISRO successfully launched the Earth Observation Satellite from Sriharikota for APPSC and UPSC aspirants.
            Call us at +91 9876543210 or email coach.promo@example.com
            Join our Telegram channel now! https://t.me/fake_promo
            Official release: https://pib.gov.in/PressReleasePage.aspx?PRID=12345
        """.trimIndent()

        val result = CurrentAffairsContentCleaner.cleanEnglishContent(raw)

        assertEquals("Original source must remain untouched", raw, result.originalText)
        assertTrue(result.requiresReview)
        assertTrue(result.cleanedText.contains("ISRO"))
        assertTrue(result.cleanedText.contains("APPSC"))
        assertTrue(result.cleanedText.contains("UPSC"))
        assertTrue(result.cleanedText.contains("https://pib.gov.in/PressReleasePage.aspx?PRID=12345"))
        assertFalse(result.cleanedText.contains("Rajesh Kumar"))
        assertFalse(result.cleanedText.contains("9876543210"))
        assertFalse(result.cleanedText.contains("coach.promo@example.com"))
        assertFalse(result.cleanedText.contains("Telegram"))
        assertFalse(result.cleanedText.contains("t.me/fake_promo"))
        assertTrue(result.removedItems.size >= 4)
    }

    @Test
    fun `clean official text passes through unchanged without flagging review`() {
        val raw = "The Reserve Bank of India (RBI) kept the repo rate unchanged as per Ministry of Finance notification."
        val result = CurrentAffairsContentCleaner.cleanEnglishContent(raw)

        assertFalse(result.requiresReview)
        assertEquals(raw, result.cleanedText)
        assertTrue(result.removedItems.isEmpty())
    }
}
