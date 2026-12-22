package com.example

import com.example.data.assets.OfficialAssetParser
import com.example.data.model.RecitationAyah
import com.example.data.recitation.MockRecognizer
import com.example.data.recitation.SafeExternalLinks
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
    fun `safe external links enforces https only urls and builds safe shamela search link`() {
        assertTrue(SafeExternalLinks.isValidHttpsUrl("https://shamela.ws/book/123"))
        assertFalse(SafeExternalLinks.isValidHttpsUrl("http://shamela.ws"))
        assertFalse(SafeExternalLinks.isValidHttpsUrl("javascript:alert(1)"))
        assertFalse(SafeExternalLinks.isValidHttpsUrl("file:///etc/passwd"))
        assertFalse(SafeExternalLinks.isValidHttpsUrl(""))

        val searchUrl = SafeExternalLinks.buildShamelaSearchUrl("تفسير ابن كثير")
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

    @Test
    fun `partial results test on full Al-Fatihah enforces 2-consecutive stability gate and 100 percent on-time reveal`() {
        val fatihah = listOf(
            RecitationAyah(1, "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"),
            RecitationAyah(2, "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ"),
            RecitationAyah(3, "الرَّحْمَنِ الرَّحِيمِ"),
            RecitationAyah(4, "مَالِكِ يَوْمِ الدِّينِ"),
            RecitationAyah(5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ"),
            RecitationAyah(6, "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ"),
            RecitationAyah(7, "صِرَاطَ الَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ الْمَغْضُوبِ عَلَيْهِمْ وَلَا الضَّالِّينَ")
        )
        var session = ArabicFuzzyMatcher.createSession("الفاتحة", fatihah, 1, 7)
        val totalWords = session.words.size
        assertEquals(29, totalWords)

        val spokenBuffer = mutableListOf<String>()
        for (idx in 0 until totalWords) {
            val plainWord = ArabicFuzzyMatcher.normalizeArabic(session.words[idx].displayText)
            spokenBuffer.add(plainWord)
            val partialText = spokenBuffer.takeLast(3).joinToString(" ")

            // 1st partial match MUST NOT reveal yet when stabilityThreshold = 2
            val afterFirst = ArabicFuzzyMatcher.processPartialResult(session, partialText, stabilityThreshold = 2)
            assertEquals("Word $idx must wait for 2nd partial", idx, afterFirst.cursorIndex)
            assertEquals(1, afterFirst.partialPendingCount)

            // 2nd consecutive partial match MUST reveal immediately
            val afterSecond = ArabicFuzzyMatcher.processPartialResult(afterFirst, partialText, stabilityThreshold = 2)
            assertEquals("Word $idx must reveal on 2nd partial", idx + 1, afterSecond.cursorIndex)
            assertTrue(afterSecond.partialRevealedIndices.contains(idx))
            session = afterSecond
        }

        // Reconciling finalized utterance emits zero false hesitations
        val reconciled = ArabicFuzzyMatcher.processFinalFallback(
            state = session,
            finalTranscript = "ولا الضالين",
            utteranceStartCursor = 27
        )
        assertTrue(reconciled.isComplete)
        assertTrue(reconciled.mistakes.isEmpty())
        assertEquals(100, reconciled.accuracyPercent)
        assertEquals(100, reconciled.onTimeRevealPercent)
    }

    @Test
    fun `partial results test on full Al-Ikhlas rejects single transient partial and computes exact on-time reveal rate`() {
        val fullIkhlas = listOf(
            RecitationAyah(1, "قُلْ هُوَ اللَّهُ أَحَدٌ"),
            RecitationAyah(2, "اللَّهُ الصَّمَدُ"),
            RecitationAyah(3, "لَمْ يَلِدْ وَلَمْ يُولَدْ"),
            RecitationAyah(4, "وَلَمْ يَكُنْ لَهُ كُفُوًا أَحَدٌ")
        )
        var session = ArabicFuzzyMatcher.createSession("الإخلاص", fullIkhlas, 1, 4)
        assertEquals(15, session.words.size)

        // Single partial followed by noise MUST reset stability gate without revealing
        val hitOnce = ArabicFuzzyMatcher.processPartialResult(session, "قل", stabilityThreshold = 2)
        assertEquals(0, hitOnce.cursorIndex)
        val afterNoise = ArabicFuzzyMatcher.processPartialResult(hitOnce, "صوت غير مطابق", stabilityThreshold = 2)
        assertEquals(0, afterNoise.cursorIndex)
        assertEquals(0, afterNoise.partialPendingCount)

        // Stream first 14 words with 2 consecutive unvocalized partials each
        for (idx in 0 until 14) {
            val plain = ArabicFuzzyMatcher.normalizeArabic(afterNoise.words[idx].displayText)
            session = ArabicFuzzyMatcher.processPartialResult(session, plain, stabilityThreshold = 2)
            session = ArabicFuzzyMatcher.processPartialResult(session, plain, stabilityThreshold = 2)
            assertEquals(idx + 1, session.cursorIndex)
        }
        assertEquals(14, session.partialRevealedIndices.size)

        // Final word "أحد" missed by partials -> caught by onResults fallback
        val utteranceStart = 12
        session = ArabicFuzzyMatcher.processFinalFallback(
            state = session,
            finalTranscript = "له كفوا احد",
            utteranceStartCursor = utteranceStart
        )
        assertTrue(session.isComplete)
        assertTrue(session.mistakes.isEmpty())
        assertEquals(100, session.accuracyPercent)
        // 14 / 15 revealed on-time via partials = 93%
        assertEquals(93, session.onTimeRevealPercent)
    }

    @Test
    fun `user dhikr review url allowlist accepts only https on dorar shamela sunnah`() {
        assertTrue(SafeExternalLinks.isAllowedDhikrReviewUrl("https://dorar.net/hadith/sharh/123"))
        assertTrue(SafeExternalLinks.isAllowedDhikrReviewUrl("https://www.shamela.ws/book/1/2"))
        assertTrue(SafeExternalLinks.isAllowedDhikrReviewUrl("https://sunnah.com/muslim:597"))

        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl("http://dorar.net/hadith/1"))
        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl("https://example.com/hadith"))
        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl("https://evil-dorar.net/hadith"))
        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl("https://sunnah.com.evil.org/1"))
        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl("javascript:alert(1)"))
        assertFalse(SafeExternalLinks.isAllowedDhikrReviewUrl(""))
    }

    @Test
    fun `user dhikr status becomes VERIFIED only when all rules pass`() {
        val verified = com.example.data.model.UserDhikrVerification.evaluateStatus(
            text = "سبحان الله العظيم",
            bookName = "صحيح البخاري",
            hadithOrPage = "6406",
            reviewUrl = "https://sunnah.com/bukhari:6406",
            hadithGrade = "صحيح",
            gradedBy = "البخاري",
            userConfirmedReview = true
        )
        assertEquals(com.example.data.model.UserDhikrStatus.VERIFIED, verified)

        // Hassan also accepted
        val hassan = com.example.data.model.UserDhikrVerification.evaluateStatus(
            text = "ذكر",
            bookName = "كتاب",
            hadithOrPage = "10",
            reviewUrl = "https://dorar.net/h/abc",
            hadithGrade = "حسن",
            gradedBy = "الترمذي",
            userConfirmedReview = true
        )
        assertEquals(com.example.data.model.UserDhikrStatus.VERIFIED, hassan)

        // Unchecked confirmation -> PENDING_REVIEW
        val unconfirmed = com.example.data.model.UserDhikrVerification.evaluateStatus(
            text = "ذكر",
            bookName = "كتاب",
            hadithOrPage = "10",
            reviewUrl = "https://dorar.net/h/abc",
            hadithGrade = "صحيح",
            gradedBy = "مسلم",
            userConfirmedReview = false
        )
        assertEquals(com.example.data.model.UserDhikrStatus.PENDING_REVIEW, unconfirmed)

        // Weak grade -> PENDING_REVIEW
        val weak = com.example.data.model.UserDhikrVerification.evaluateStatus(
            text = "ذكر",
            bookName = "كتاب",
            hadithOrPage = "10",
            reviewUrl = "https://shamela.ws/book/1/2",
            hadithGrade = "ضعيف",
            gradedBy = "فلان",
            userConfirmedReview = true
        )
        assertEquals(com.example.data.model.UserDhikrStatus.PENDING_REVIEW, weak)

        // Missing grader -> PENDING_REVIEW
        val missingGrader = com.example.data.model.UserDhikrVerification.evaluateStatus(
            text = "ذكر",
            bookName = "كتاب",
            hadithOrPage = "10",
            reviewUrl = "https://shamela.ws/book/1/2",
            hadithGrade = "صحيح",
            gradedBy = "",
            userConfirmedReview = true
        )
        assertEquals(com.example.data.model.UserDhikrStatus.PENDING_REVIEW, missingGrader)
    }

    @Test
    fun `official asset parser filters ayah markers strips html and extracts surah overview`() {
        assertTrue(OfficialAssetParser.isAyahNumberMarker("\u06DD١"))
        assertTrue(OfficialAssetParser.isAyahNumberMarker("١٢"))
        assertTrue(OfficialAssetParser.isAyahNumberMarker("   "))
        assertFalse(OfficialAssetParser.isAyahNumberMarker("بِسۡمِ"))
        assertFalse(OfficialAssetParser.isAyahNumberMarker("أَحَدٌ"))

        val sampleHtml = "<div class=ar lang=ar><h3>تسمية السورة</h3><p>• سُمِّيَتْ سُورَةُ الفَاتِحَةِ؛ لِافْتِتَاحِ الكِتَابِ بِهَا.</p><h3>من مقاصد السورة</h3><p>• تَحْقِيقُ التَّوْحِيدِ.</p><h3>التفسير</h3><p>باسم الله.</p></div>"
        val plain = OfficialAssetParser.stripHtmlToPlainArabic(sampleHtml)
        assertFalse(plain.contains("<"))
        assertFalse(plain.contains(">"))
        assertTrue(plain.contains("تسمية السورة"))
        assertTrue(plain.contains("من مقاصد السورة"))

        val overview = OfficialAssetParser.extractSurahOverviewFromHtml(sampleHtml)
        assertTrue(overview != null)
        assertTrue(overview!!.first.contains("الفَاتِحَةِ"))
        assertTrue(overview.second.contains("التَّوْحِيدِ"))
        assertFalse(overview.second.contains("باسم الله"))

        assertEquals(null, OfficialAssetParser.extractSurahOverviewFromHtml("باسم الله أبدأ قراءة القرآن"))
    }

    @Test
    fun `normalization handles decomposed hamza marks from digital-khatt-v2 db`() {
        // Decomposed alef + hamza above (\u0627\u0654) as stored in digital-khatt-v2.db
        val decomposedAhad = "\u0627\u0654\u064E\u062D\u064E\u062F\u064C"
        assertEquals("احد", ArabicFuzzyMatcher.normalizeArabic(decomposedAhad))
    }

    @Test
    fun `all 14 spoken Muqattaat normalize accurately without altering regular words`() {
        assertEquals("ق", ArabicFuzzyMatcher.normalizeArabic("قاف"))
        assertEquals("ص", ArabicFuzzyMatcher.normalizeArabic("صاد"))
        assertEquals("ن", ArabicFuzzyMatcher.normalizeArabic("نون"))
        assertEquals("طه", ArabicFuzzyMatcher.normalizeArabic("طا ها"))
        assertEquals("طه", ArabicFuzzyMatcher.normalizeArabic("طه"))
        assertEquals("طس", ArabicFuzzyMatcher.normalizeArabic("طا سين"))
        assertEquals("طس", ArabicFuzzyMatcher.normalizeArabic("طاسين"))
        assertEquals("يس", ArabicFuzzyMatcher.normalizeArabic("يا سين"))
        assertEquals("يس", ArabicFuzzyMatcher.normalizeArabic("ياسين"))
        assertEquals("حم", ArabicFuzzyMatcher.normalizeArabic("حا ميم"))
        assertEquals("حم", ArabicFuzzyMatcher.normalizeArabic("حاميم"))
        assertEquals("الم", ArabicFuzzyMatcher.normalizeArabic("الف لام ميم"))
        assertEquals("المص", ArabicFuzzyMatcher.normalizeArabic("الف لام ميم صاد"))
        assertEquals("الر", ArabicFuzzyMatcher.normalizeArabic("الف لام را"))
        assertEquals("المر", ArabicFuzzyMatcher.normalizeArabic("الف لام ميم را"))
        assertEquals("كهيعص", ArabicFuzzyMatcher.normalizeArabic("كاف ها يا عين صاد"))
        assertEquals("طسم", ArabicFuzzyMatcher.normalizeArabic("طا سين ميم"))
        assertEquals("عسق", ArabicFuzzyMatcher.normalizeArabic("عين سين قاف"))

        // Regular words containing similar substrings must NOT be corrupted
        assertEquals("قافله", ArabicFuzzyMatcher.normalizeArabic("قافلة"))
        assertEquals("صادقين", ArabicFuzzyMatcher.normalizeArabic("صادقين"))
        assertEquals("مومنون", ArabicFuzzyMatcher.normalizeArabic("مؤمنون"))
    }

    @Test
    fun `phonetic Levenshtein accepts commonly confused arabic consonant pairs at 75 percent`() {
        assertTrue(ArabicFuzzyMatcher.similarity("السمد", "الصمد") >= 0.75)   // س/ص
        assertTrue(ArabicFuzzyMatcher.similarity("تسم", "طسم") >= 0.75)      // ت/ط
        assertTrue(ArabicFuzzyMatcher.similarity("زال", "ذال") >= 0.75)      // ذ/ز
        assertTrue(ArabicFuzzyMatcher.similarity("الظالين", "الضالين") >= 0.75) // ض/ظ
        assertTrue(ArabicFuzzyMatcher.similarity("كل", "قل") >= 0.75)        // ك/ق
    }

    @Test
    fun `two consecutive words reveal immediately and backfill preceding short word without mistake`() {
        val fullIkhlas = listOf(
            RecitationAyah(1, "قُلْ هُوَ اللَّهُ أَحَدٌ")
        )
        val session = ArabicFuzzyMatcher.createSession("الإخلاص", fullIkhlas, 1, 1)

        // Recognizer missed initial short word "قل" and streamed "هو الله" in a single partial
        val after = ArabicFuzzyMatcher.processPartialResult(session, "هو الله")
        assertEquals(3, after.cursorIndex)
        assertTrue(after.revealedIndices.containsAll(setOf(0, 1, 2)))
        assertTrue(after.mistakes.isEmpty())
    }

    @Test
    fun `smart backtrack ignores repeated words from current ayah without logging errors`() {
        val ayahs = listOf(
            RecitationAyah(1, "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ")
        )
        var session = ArabicFuzzyMatcher.createSession("الفاتحة", ayahs, 1, 1)
        // Reveal first 2 words ("بسم", "الله")
        session = ArabicFuzzyMatcher.processSpokenInput(session, "بسم الله")
        assertEquals(2, session.cursorIndex)
        assertTrue(session.mistakes.isEmpty())

        // Reader restarts from beginning of current ayah to steady recitation
        val afterBacktrack = ArabicFuzzyMatcher.processPartialResult(session, "بسم الله")
        assertEquals(2, afterBacktrack.cursorIndex)
        assertTrue(afterBacktrack.mistakes.isEmpty())

        val afterFinalBacktrack = ArabicFuzzyMatcher.processSpokenInput(afterBacktrack, "بسم")
        assertEquals(2, afterFinalBacktrack.cursorIndex)
        assertTrue(afterFinalBacktrack.mistakes.isEmpty())
    }

    @Test
    fun `surah Qaf real DB text with Muqattaat and Extended-A tanween reveals smoothly`() {
        val qafAyahs = listOf(
            RecitationAyah(1, "قٓۚ وَٱلْقُرْءَانِ ٱلْمَجِيدِ"),
            RecitationAyah(2, "بَلْ عَجِبُوٓا۟ أَن جَآءَهُم مُّنذِرࣱ مِّنْهُمْ فَقَالَ ٱلْكَٰفِرُونَ هَٰذَا شَيْءٌ عَجِيبٌ")
        )
        var session = ArabicFuzzyMatcher.createSession("ق", qafAyahs, 1, 2)
        assertEquals(14, session.words.size)
        // Extended-A tanween ࣱ on منذرࣱ must normalize cleanly to "منذر"
        assertEquals("منذر", ArabicFuzzyMatcher.normalizeArabic("مُّنذِرࣱ"))
        // Spoken "قاف" matches DB "قٓۚ"
        val spokenQaf = "قاف والقران المجيد"
        session = ArabicFuzzyMatcher.processPartialResult(session, spokenQaf)
        // Consecutive pair match reveals ayah 1 immediately!
        assertTrue(session.cursorIndex >= 2)
        assertTrue(session.mistakes.isEmpty())

        // Complete ayah 1 & 2 cleanly via spoken words
        val ayah2Spoken = "بل عجبوا ان جاءهم منذر منهم فقال الكافرون هذا شيء عجيب"
        val remainingTokens = listOf("المجيد") + ayah2Spoken.split(" ")
        for (word in remainingTokens) {
            if (session.isComplete) break
            session = ArabicFuzzyMatcher.processPartialResult(session, word)
            session = ArabicFuzzyMatcher.processPartialResult(session, word)
        }
        assertTrue(session.isComplete)
        assertTrue(session.mistakes.isEmpty())
        assertEquals(100, session.accuracyPercent)
        assertEquals(100, session.onTimeRevealPercent)
    }

    @Test
    fun `uthmani script equivalence maps match standard arabic spelling including proclitics`() {
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("صلوة"), ArabicFuzzyMatcher.normalizeArabic("صلاة"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("زكوة"), ArabicFuzzyMatcher.normalizeArabic("زكاة"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("حيوة"), ArabicFuzzyMatcher.normalizeArabic("حياة"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("ربوا"), ArabicFuzzyMatcher.normalizeArabic("ربا"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("الرحمان"), ArabicFuzzyMatcher.normalizeArabic("ٱلرَّحْمَٰنِ"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("العلمين"), ArabicFuzzyMatcher.normalizeArabic("العالمين"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("السموت"), ArabicFuzzyMatcher.normalizeArabic("السماوات"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("الكتب"), ArabicFuzzyMatcher.normalizeArabic("الكتاب"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("اسحق"), ArabicFuzzyMatcher.normalizeArabic("اسحاق"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("اسمعيل"), ArabicFuzzyMatcher.normalizeArabic("اسماعيل"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("ابرهم"), ArabicFuzzyMatcher.normalizeArabic("ابراهيم"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("سليمن"), ArabicFuzzyMatcher.normalizeArabic("سليمان"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("لقمن"), ArabicFuzzyMatcher.normalizeArabic("لقمان"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("هرون"), ArabicFuzzyMatcher.normalizeArabic("هارون"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("قرءان"), ArabicFuzzyMatcher.normalizeArabic("قران"))
        assertEquals(ArabicFuzzyMatcher.normalizeArabic("لاف"), ArabicFuzzyMatcher.normalizeArabic("ايلاف"))

        // Attached proclitics (و، ب، ل)
        assertEquals("والصلاه", ArabicFuzzyMatcher.normalizeArabic("وَٱلصَّلَوٰةَ"))
        assertEquals("الربا", ArabicFuzzyMatcher.normalizeArabic("ٱلرِّبَوٰا۟"))
        assertEquals("والقران", ArabicFuzzyMatcher.normalizeArabic("وَٱلْقُرْءَانِ"))
    }

    @Test
    fun `zero-lag instant reveal at 70 percent works immediately on Al-Fatihah, An-Nas, and Al-Baqarah`() {
        // 1) Al-Fatihah (29 words) — single partial per word reveals INSTANTLY with zero lag
        val fatihah = listOf(
            RecitationAyah(1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
            RecitationAyah(2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
            RecitationAyah(3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
            RecitationAyah(4, "مَٰلِكِ يَوْمِ ٱلدِّينِ"),
            RecitationAyah(5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ"),
            RecitationAyah(6, "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ"),
            RecitationAyah(7, "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ")
        )
        var sFatihah = ArabicFuzzyMatcher.createSession("الفاتحة", fatihah, 1, 7)
        val fatihahSpoken = "بسم الله الرحمان الرحيم الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين اياك نعبد واياك نستعين اهدنا الصراط المستقيم صراط الذين انعمت عليهم غير المغضوب عليهم ولا الضالين".split(" ")
        fatihahSpoken.forEachIndexed { idx, w ->
            sFatihah = ArabicFuzzyMatcher.processPartialResult(sFatihah, w)
            assertEquals("Zero-lag word $idx ($w)", idx + 1, sFatihah.cursorIndex)
        }
        assertTrue(sFatihah.isComplete)
        assertEquals(100, sFatihah.accuracyPercent)
        assertEquals(100, sFatihah.onTimeRevealPercent)

        // 2) An-Nas (20 words)
        val nas = listOf(
            RecitationAyah(1, "قُلْ أَعُوذُ بِرَبِّ ٱلنَّاسِ"),
            RecitationAyah(2, "مَلِكِ ٱلنَّاسِ"),
            RecitationAyah(3, "إِلَٰهِ ٱلنَّاسِ"),
            RecitationAyah(4, "مِن شَرِّ ٱلْوَسْوَاسِ ٱلْخَنَّاسِ"),
            RecitationAyah(5, "ٱلَّذِي يُوَسْوِسُ فِي صُدُورِ ٱلنَّاسِ"),
            RecitationAyah(6, "مِنَ ٱلْجِنَّةِ وَٱلنَّاسِ")
        )
        var sNas = ArabicFuzzyMatcher.createSession("الناس", nas, 1, 6)
        assertEquals(20, sNas.words.size)
        val nasSpoken = "قل اعوذ برب الناس ملك الناس اله الناس من شر الوسواس الخناس الذي يوسوس في صدور الناس من الجنة والناس".split(" ")
        nasSpoken.forEach { w ->
            sNas = ArabicFuzzyMatcher.processPartialResult(sNas, w)
        }
        assertTrue(sNas.isComplete)
        assertEquals(100, sNas.accuracyPercent)

        // 3) Al-Baqarah 2:1-3 (Muqatta'at الم + الكتاب + الصلاة)
        val baqarah = listOf(
            RecitationAyah(1, "الٓمٓ"),
            RecitationAyah(2, "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَۛ فِيهِۛ هُدࣰى لِّلْمُتَّقِينَ"),
            RecitationAyah(3, "ٱلَّذِينَ يُؤْمِنُونَ بِٱلْغَيْبِ وَيُقِيمُونَ ٱلصَّلَوٰةَ وَمِمَّا رَزَقْنَٰهُمْ يُنفِقُونَ")
        )
        var sBaqarah = ArabicFuzzyMatcher.createSession("البقرة", baqarah, 1, 3)
        val baqarahTokens = listOf("الف لام ميم") +
            "ذلك الكتاب لا ريب فيه هدى للمتقين الذين يؤمنون بالغيب ويقيمون الصلاة ومما رزقناهم ينفقون".split(" ")
        baqarahTokens.forEach { w ->
            sBaqarah = ArabicFuzzyMatcher.processPartialResult(sBaqarah, w)
        }
        assertTrue(sBaqarah.isComplete)
        assertEquals(100, sBaqarah.accuracyPercent)
    }

    @Test
    fun `auto jump matcher detects surah and ayah from spoken phrase and weak ayah parser extracts mistakes`() {
        val names = mapOf(1 to "الفاتحة", 2 to "البقرة", 50 to "ق", 114 to "الناس")
        val index = listOf(
            com.example.domain.IndexedAyah(1, 2, "الحمد لله رب العالمين", listOf("الحمد", "لله", "رب", "العالمين")),
            com.example.domain.IndexedAyah(2, 2, "ذلك الكتاب لا ريب فيه هدي للمتقين", listOf("ذلك", "الكتاب", "لا", "ريب", "فيه", "هدي", "للمتقين")),
            com.example.domain.IndexedAyah(50, 1, "ق والقران المجيد", listOf("ق", "والقران", "المجيد")),
            com.example.domain.IndexedAyah(114, 1, "قل اعوذ برب الناس", listOf("قل", "اعوذ", "برب", "الناس"))
        )

        val mNas = com.example.domain.AutoJumpMatcher.findBestMatch("قل اعوذ برب الناس", index, names)
        assertEquals(114, mNas?.surahNumber)
        assertEquals(1, mNas?.ayahNumber)

        val mQaf = com.example.domain.AutoJumpMatcher.findBestMatch("قاف والقرآن المجيد", index, names)
        assertEquals(50, mQaf?.surahNumber)
        assertEquals(1, mQaf?.ayahNumber)

        val mBaqarah = com.example.domain.AutoJumpMatcher.findBestMatch("ذلك الكتاب لا ريب فيه", index, names)
        assertEquals(2, mBaqarah?.surahNumber)
        assertEquals(2, mBaqarah?.ayahNumber)

        val points = listOf(
            com.example.data.model.ForgettingPointUi(1L, 1L, "سورة الفاتحة - آية 4 (مَالِكِ)", "نسيان", false, 0L),
            com.example.data.model.ForgettingPointUi(2L, 1L, "سورة الناس - آية 2 (مَلِكِ)", "نسيان", true, 0L),
            com.example.data.model.ForgettingPointUi(3L, 1L, "سورة ق - آية 1 (قٓۚ)", "تردد", false, 0L)
        )
        val targets = com.example.domain.WeakAyahParser.extractTargets(
            points = points,
            surahNameToNumber = mapOf("الفاتحة" to 1, "الناس" to 114, "ق" to 50)
        )
        assertEquals(listOf(1 to 4, 50 to 1), targets)
    }
}



