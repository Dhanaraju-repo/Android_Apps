package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFormatterTest {

    @Test
    fun studentSanitizerRemovesExternalImagesAndUrlsButKeepsLinkText() {
        val source = """
            <p>Concept explanation with <a href="https://example.org/ref">reference text</a>.</p>
            <figure><img src="https://cdn.example.org/photo.jpg"><figcaption>Photo caption</figcaption></figure>
            ![External diagram](https://images.example.org/diagram.png)
            See https://example.org/article for more.
            Source: Example Publishing
            www.example.org
        """.trimIndent()

        val formatted = ArticleFormatter.sanitizeForStudent(source)

        assertTrue(formatted.contains("reference text"))
        assertTrue(formatted.contains("Concept explanation"))
        assertFalse(formatted.contains("https://"))
        assertFalse(formatted.contains("photo.jpg"))
        assertFalse(formatted.contains("diagram.png"))
        assertFalse(formatted.contains("Photo caption"))
        assertFalse(formatted.contains("Example Publishing"))
        assertFalse(formatted.contains("www.example.org"))
    }

    @Test
    fun speechFormattingKeepsVisibleMultilingualArticleTextAndDropsHiddenNavigation() {
        val source = """
            <h2>శీర్షిక</h2>
            <p>నిజమైన పాఠ్యం <a href="/internal/topic" data-url="https://hidden.example/path">అంతర్గత వివరణ</a>.</p>
            <div hidden>https://hidden.example/hidden</div>
            <p style="display:none">దాచిన విషయం</p>
            <nav><a href="/next">తదుపరి వ్యాసం</a></nav>
            <div role="navigation"><a href="/previous">మునుపటి వ్యాసం</a></div>
            <script>window.location = "https://hidden.example/script";</script>
            Read [వివరాలు](/internal/guide "https://hidden.example/title").
            [reference][source]
            [source]: https://hidden.example/reference
        """.trimIndent()

        val spoken = ArticleFormatter.formatForSpeech(
            title = "పాఠ్య శీర్షిక",
            summary = "",
            content = source
        )

        assertTrue(spoken.contains("పాఠ్య శీర్షిక"))
        assertTrue(spoken.contains("శీర్షిక"))
        assertTrue(spoken.contains("నిజమైన పాఠ్యం"))
        assertTrue(spoken.contains("అంతర్గత వివరణ"))
        assertTrue(spoken.contains("వివరాలు"))
        assertTrue(spoken.contains("reference"))
        assertFalse(spoken.contains("hidden.example"))
        assertFalse(spoken.contains("దాచిన విషయం"))
        assertFalse(spoken.contains("తదుపరి వ్యాసం"))
        assertFalse(spoken.contains("మునుపటి వ్యాసం"))
        assertFalse(spoken.contains("/internal/"))
        assertFalse(spoken.contains("href"))
    }

    @Test
    fun speechWordRangesMapRepeatedAndLocalizedWordsToTheirVisibleOccurrence() {
        val body = ArticleFormatter.formatForSpeech(
            title = "",
            summary = "",
            content = "# శీర్షిక\nRepeat the fact. Repeat the fact."
        )
        val activeRepeatedWordIndex = ArticleFormatter.speechWordCount("శీర్షిక Repeat the fact.")

        assertEquals(2, ArticleFormatter.speechWordOffsetBeforeContent("శీర్షిక", "సారాంశం"))
        assertEquals(0..5, ArticleFormatter.findSpeechWordRange("Repeat", body, activeRepeatedWordIndex))
        assertEquals(null, ArticleFormatter.findSpeechWordRange("https://hidden.example", body, 0))
    }

    @Test
    fun htmlArticleDisplayPreservesHeadingsAndParagraphTextWithoutMarkup() {
        val formatted = ArticleFormatter.formatForArticleDisplay(
            "<h2>శీర్షిక</h2><p>మొదటి పేరా.</p><p>రెండవ పేరా.</p>"
        )

        assertTrue(formatted.contains("## శీర్షిక"))
        assertTrue(formatted.contains("మొదటి పేరా."))
        assertTrue(formatted.contains("రెండవ పేరా."))
        assertFalse(formatted.contains("<h2>"))
        assertFalse(formatted.contains("<p>"))
    }

    @Test
    fun educationalFormattingPreservesOriginalContentForRestoration() {
        val original = "# Introduction\n\nA supported fact is 42.\n\nA supported fact is 42."

        val structured = ArticleFormatter.processAdminArticle(original)

        assertEquals(original, ArticleFormatter.restoreOriginalContent(structured))
        assertEquals(1, structured.formattedContent.split("A supported fact is 42.").size - 1)
        assertTrue(structured.sections.contains("Introduction"))
        assertTrue(ArticleFormatter.validateContentIntegrity(original, structured.formattedContent))
    }

    @Test
    fun bilingualAlignmentPreservesSentencePunctuation() {
        val pairs = ArticleFormatter.alignBilingualSentences(
            "First fact is clear. Second fact follows!",
            "మొదటి వాస్తవం స్పష్టం. రెండవ వాస్తవం తరువాత!"
        )

        assertEquals("First fact is clear.", pairs[0].first)
        assertEquals("Second fact follows!", pairs[1].first)
    }
}
