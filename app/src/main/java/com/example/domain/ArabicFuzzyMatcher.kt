package com.example.domain

import com.example.data.model.RecitationAyah
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A single tokenized word belonging to a recitation passage.
 */
data class RecitationWord(
    val index: Int,
    val ayahNumber: Int,
    val displayText: String,
    val normalizedText: String
)

/**
 * Represents a mistake or hint recorded during a recitation session.
 */
data class RecitationMistake(
    val wordIndex: Int,
    val ayahNumber: Int,
    val expectedWord: String,
    val mistakeType: String // "نسيان" (hint/skipped) or "تردد" (mismatch)
)

/**
 * Immutable session state for Tartil-style progressive reveal recitation.
 */
data class RecitationSessionState(
    val surahName: String,
    val words: List<RecitationWord>,
    val cursorIndex: Int = 0,
    val revealedIndices: Set<Int> = emptySet(),
    val hintedIndices: Set<Int> = emptySet(),
    val skippedIndices: Set<Int> = emptySet(),
    val mistakes: List<RecitationMistake> = emptyList(),
    val lastFeedback: String = ""
) {
    val isComplete: Boolean get() = words.isNotEmpty() && cursorIndex >= words.size

    val accuracyPercent: Int
        get() {
            if (revealedIndices.isEmpty()) return 0
            val uniqueMissed = (hintedIndices + skippedIndices).size
            val correctCount = (revealedIndices.size - uniqueMissed).coerceAtLeast(0)
            return ((correctCount.toDouble() / revealedIndices.size.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }
}

/**
 * Pure Kotlin Arabic fuzzy matching engine for testing word recall in recitation sessions.
 * Removes diacritics/tashkeel, unifies letter variants, supports Levenshtein similarity,
 * and handles skipped words cleanly without losing sync.
 */
object ArabicFuzzyMatcher {

    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NON_ARABIC_LETTERS_REGEX = Regex("[^\u0621-\u064A0-9\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Normalizes Arabic text for comparison by removing tashkeel, tatweel, punctuation,
     * and unifying Alef/Ya/Hamza/Ta-Marbuta forms.
     */
    fun normalizeArabic(input: String): String {
        if (input.isBlank()) return ""
        return input
            .replace(DIACRITICS_REGEX, "")
            .replace('ٱ', 'ا')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace('ة', 'ه')
            .replace(NON_ARABIC_LETTERS_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    /**
     * Builds a fresh recitation session state from a selected range of Ayahs.
     */
    fun createSession(
        surahName: String,
        ayahs: List<RecitationAyah>,
        fromAyah: Int,
        toAyah: Int
    ): RecitationSessionState {
        val selected = ayahs.filter { it.number in fromAyah..toAyah }
        var globalIdx = 0
        val words = buildList {
            selected.forEach { ayah ->
                ayah.text.split(WHITESPACE_REGEX)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { token ->
                        add(
                            RecitationWord(
                                index = globalIdx++,
                                ayahNumber = ayah.number,
                                displayText = token,
                                normalizedText = normalizeArabic(token)
                            )
                        )
                    }
            }
        }
        return RecitationSessionState(surahName = surahName, words = words)
    }

    /**
     * Returns normalized Levenshtein similarity in [0.0, 1.0].
     */
    fun similarity(a: String, b: String): Double {
        val na = normalizeArabic(a)
        val nb = normalizeArabic(b)
        if (na == nb) return 1.0
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        val dist = levenshteinDistance(na, nb)
        val maxLen = max(na.length, nb.length)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    /**
     * Processes one or more spoken Arabic words against the current recitation cursor.
     * Supports:
     * - Exact & fuzzy matching (threshold >= 0.72)
     * - Look-ahead recovery for skipped words (up to [maxSkip] words ahead)
     */
    fun processSpokenInput(
        state: RecitationSessionState,
        spokenText: String,
        similarityThreshold: Double = 0.72,
        maxSkip: Int = 3
    ): RecitationSessionState {
        val tokens = normalizeArabic(spokenText)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }

        if (tokens.isEmpty() || state.isComplete) return state

        var current = state
        for (token in tokens) {
            if (current.isComplete) break
            current = matchSingleToken(current, token, similarityThreshold, maxSkip)
        }
        return current
    }

    private fun matchSingleToken(
        state: RecitationSessionState,
        normalizedSpoken: String,
        threshold: Double,
        maxSkip: Int
    ): RecitationSessionState {
        val cursor = state.cursorIndex
        val expected = state.words[cursor]
        val directScore = similarity(normalizedSpoken, expected.normalizedText)

        if (directScore >= threshold) {
            return state.copy(
                cursorIndex = cursor + 1,
                revealedIndices = state.revealedIndices + cursor,
                lastFeedback = "أحسنت! مطابقة صحيحة: ${expected.displayText}"
            )
        }

        // Look ahead to handle skipped words gracefully
        val searchEnd = min(state.words.lastIndex, cursor + maxSkip)
        for (lookAhead in (cursor + 1)..searchEnd) {
            val candidate = state.words[lookAhead]
            val score = similarity(normalizedSpoken, candidate.normalizedText)
            if (score >= max(threshold, 0.78)) {
                val newlySkipped = (cursor until lookAhead).toSet()
                val newMistakes = newlySkipped.map { idx ->
                    val missedWord = state.words[idx]
                    RecitationMistake(
                        wordIndex = idx,
                        ayahNumber = missedWord.ayahNumber,
                        expectedWord = missedWord.displayText,
                        mistakeType = "نسيان"
                    )
                }
                return state.copy(
                    cursorIndex = lookAhead + 1,
                    revealedIndices = state.revealedIndices + newlySkipped + lookAhead,
                    skippedIndices = state.skippedIndices + newlySkipped,
                    mistakes = state.mistakes + newMistakes,
                    lastFeedback = "تم تخطي ${newlySkipped.size} كلمة والوصول إلى: ${candidate.displayText}"
                )
            }
        }

        // No match within look-ahead window -> record hesitation mistake without advancing cursor
        val mistake = RecitationMistake(
            wordIndex = cursor,
            ayahNumber = expected.ayahNumber,
            expectedWord = expected.displayText,
            mistakeType = "تردد"
        )
        val alreadyLogged = state.mistakes.any { it.wordIndex == cursor && it.mistakeType == "تردد" }
        return state.copy(
            mistakes = if (alreadyLogged) state.mistakes else state.mistakes + mistake,
            lastFeedback = "لم تتطابق الكلمة — أعد المحاولة أو استخدم زر التلميح."
        )
    }

    /**
     * Reveals the next expected word and logs it automatically as a forgetting mistake ("نسيان").
     */
    fun applyHint(state: RecitationSessionState): RecitationSessionState {
        if (state.isComplete) return state
        val cursor = state.cursorIndex
        val word = state.words[cursor]
        val mistake = RecitationMistake(
            wordIndex = cursor,
            ayahNumber = word.ayahNumber,
            expectedWord = word.displayText,
            mistakeType = "نسيان"
        )
        val alreadyLogged = state.mistakes.any { it.wordIndex == cursor && it.mistakeType == "نسيان" }
        return state.copy(
            cursorIndex = cursor + 1,
            revealedIndices = state.revealedIndices + cursor,
            hintedIndices = state.hintedIndices + cursor,
            mistakes = if (alreadyLogged) state.mistakes else state.mistakes + mistake,
            lastFeedback = "تلميح (الآية ${word.ayahNumber}): ${word.displayText}"
        )
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m

        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            for (j in 0..n) prev[j] = curr[j]
        }
        return prev[n]
    }
}
