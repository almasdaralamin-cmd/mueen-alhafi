package com.example

import com.example.data.model.RecitationAyah
import com.example.data.recitation.MockRecognizer
import com.example.data.recitation.ProxyConfig
import com.example.data.repository.RecitationResultAggregator
import com.example.domain.ArabicFuzzyMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMatcherTest {

    private val ikhlasAyahs = listOf(
        RecitationAyah(1, "قُلْ هُوَ اللَّهُ أَحَدٌ"),
        RecitationAyah(2, "اللَّهُ الصَّمَدُ")
    )

    @Test
    fun `normalization removes tashkeel and unifies arabic variants`() {
        assertEquals("قل هو الله احد", ArabicFuzzyMatcher.normalizeArabic("قُلْ هُوَ اللَّهُ أَحَدٌ"))
        assertEquals("اياك نستعين", ArabicFuzzyMatcher.normalizeArabic("إِيَّاكَ نَسْتَعِينُ"))
        assertEquals("الهدي", ArabicFuzzyMatcher.normalizeArabic("الهُدى"))
        assertEquals("رحمه", ArabicFuzzyMatcher.normalizeArabic("رَحْمَةٌ"))
    }

    @Test
    fun `exact and fuzzy spoken matches advance cursor cleanly`() {
        var session = ArabicFuzzyMatcher.createSession("الإخلاص", ikhlasAyahs, 1, 2)
        assertEquals(6, session.words.size)

        // Exact phrase without diacritics
        session = ArabicFuzzyMatcher.processSpokenInput(session, "قل هو الله احد")
        assertEquals(4, session.cursorIndex)
        assertEquals(100, session.accuracyPercent)
        assertTrue(session.mistakes.isEmpty())

        // Remaining ayah with slight spelling variance
        session = ArabicFuzzyMatcher.processSpokenInput(session, "الله الصمد")
        assertTrue(session.isComplete)
        assertEquals(100, session.accuracyPercent)
    }

    @Test
    fun `skipping a word recovers sync and logs forgetting mistake`() {
        var session = ArabicFuzzyMatcher.createSession("الإخلاص", ikhlasAyahs, 1, 2)
        // Skip "هو" (index 1) and speak "الله" (index 2)
        session = ArabicFuzzyMatcher.processSpokenInput(session, "قل الله")

        assertEquals(3, session.cursorIndex)
        assertTrue(session.skippedIndices.contains(1))
        assertEquals(1, session.mistakes.size)
        assertEquals("نسيان", session.mistakes.first().mistakeType)
        assertEquals("هُوَ", session.mistakes.first().expectedWord)
        assertTrue(session.accuracyPercent < 100)
    }

    @Test
    fun `hint reveals next word and logs forgetting entry linked to person`() {
        var session = ArabicFuzzyMatcher.createSession("الإخلاص", ikhlasAyahs, 1, 2)
        session = ArabicFuzzyMatcher.applyHint(session)

        assertEquals(1, session.cursorIndex)
        assertTrue(session.revealedIndices.contains(0))
        assertTrue(session.hintedIndices.contains(0))

        val records = RecitationResultAggregator.buildForgettingEntries(session)
        assertEquals(1, records.size)
        assertEquals("نسيان", records.first().mistakeType)
        assertTrue(records.first().locationText.contains("الإخلاص"))
        assertTrue(records.first().locationText.contains("آية 1"))
    }

    @Test
    fun `mock recognizer works offline for airplane mode simulation`() {
        val recognizer = MockRecognizer()
        val session = ArabicFuzzyMatcher.createSession("الإخلاص", ikhlasAyahs, 1, 2)
        assertTrue(recognizer.isOfflineCapable)
        assertEquals("قُلْ", recognizer.simulateNextWord(session))
        assertEquals("هُوَ", recognizer.simulateSkipOneWord(session))
        assertEquals("قُلْ هُوَ اللَّهُ", recognizer.simulateNextPhrase(session, 3))
    }

    @Test
    fun `proxy config enforces https only urls and builds safe shamela search link`() {
        assertTrue(ProxyConfig.isValidHttpsUrl("https://shamela.ws/book/123"))
        assertFalse(ProxyConfig.isValidHttpsUrl("http://shamela.ws"))
        assertFalse(ProxyConfig.isValidHttpsUrl("javascript:alert(1)"))
        assertFalse(ProxyConfig.isValidHttpsUrl("file:///etc/passwd"))
        assertFalse(ProxyConfig.isValidHttpsUrl(""))

        val searchUrl = ProxyConfig.buildShamelaSearchUrl("تفسير ابن كثير")
        assertTrue(searchUrl.startsWith("https://shamela.ws/search?q="))
    }

    @Test
    fun `session mastery impact blends current mastery with recitation accuracy`() {
        assertEquals(80, RecitationResultAggregator.computeSessionMasteryImpact(0, 80))
        assertEquals(88, RecitationResultAggregator.computeSessionMasteryImpact(80, 100))
        assertEquals(68, RecitationResultAggregator.computeSessionMasteryImpact(80, 50))
    }

    @Test
    fun `speech delta extractor forwards only newly spoken words across partial updates`() {
        val extractor = com.example.domain.SpeechDeltaExtractor()

        assertEquals(listOf("قل"), extractor.extractNewTokens("قُلْ"))
        assertEquals(listOf("هو"), extractor.extractNewTokens("قل هو"))
        assertEquals(listOf("الله", "احد"), extractor.extractNewTokens("قل هو الله احد"))
        // Repeating the final transcript emits zero duplicate tokens
        assertTrue(extractor.extractNewTokens("قُلْ هُوَ اللَّهُ أَحَدٌ").isEmpty())

        // Resetting for a new listening cycle emits tokens again
        extractor.resetUtterance()
        assertEquals(listOf("الله", "الصمد"), extractor.extractNewTokens("الله الصمد"))
    }
}
