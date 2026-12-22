package com.example.domain

import com.example.data.model.RecitationAyah
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RecitationWord(
    val index: Int,
    val ayahNumber: Int,
    val displayText: String,
    val normalizedText: String
)

data class RecitationMistake(
    val wordIndex: Int,
    val ayahNumber: Int,
    val expectedWord: String,
    val mistakeType: String
)

/**
 * Immutable session state for Tartil-style progressive reveal recitation.
 * Tracks a 2-consecutive-partial-result stability gate and on-time partial reveal ratio.
 */
data class RecitationSessionState(
    val surahName: String,
    val words: List<RecitationWord>,
    val cursorIndex: Int = 0,
    val revealedIndices: Set<Int> = emptySet(),
    val hintedIndices: Set<Int> = emptySet(),
    val skippedIndices: Set<Int> = emptySet(),
    val mistakes: List<RecitationMistake> = emptyList(),
    val lastFeedback: String = "",
    // 2-consecutive-partial stability tracking
    val partialPendingIndex: Int = -1,
    val partialPendingCount: Int = 0,
    // Metrics for on-time reveal rate
    val partialRevealedIndices: Set<Int> = emptySet(),
    val finalRevealedIndices: Set<Int> = emptySet()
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

    /**
     * Percentage of revealed words that were caught and revealed immediately
     * via streaming partial results (after 2 consecutive stable matches).
     */
    val onTimeRevealPercent: Int
        get() {
            if (revealedIndices.isEmpty()) return 0
            return ((partialRevealedIndices.size.toDouble() / revealedIndices.size.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }
}

object ArabicFuzzyMatcher {

    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val NON_ARABIC_LETTERS_REGEX = Regex("[^\u0621-\u064A0-9\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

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
     * Evaluates a live streaming partial transcript against expected words from [cursorIndex]
     * using a 3-word window (ignoring tashkeel).
     *
     * A word is revealed immediately ONLY once it remains stably matched in
     * **2 consecutive partial results** ([stabilityThreshold] = 2).
     */
    fun processPartialResult(
        state: RecitationSessionState,
        partialTranscript: String,
        similarityThreshold: Double = 0.72,
        windowSize: Int = 3,
        stabilityThreshold: Int = 2
    ): RecitationSessionState {
        if (state.isComplete) return state
        val tokens = normalizeArabic(partialTranscript)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return state

        val cursor = state.cursorIndex
        val maxIndex = min(state.words.lastIndex, cursor + windowSize - 1)
        // Prefer matching the current cursor word first if it appears in the recent tokens
        var bestIdx = -1
        var bestScore = 0.0
        val recentTokens = tokens.takeLast(windowSize)
        val cursorWord = state.words[cursor].normalizedText
        val cursorMatch = recentTokens.any { similarity(it, cursorWord) >= similarityThreshold }
        if (cursorMatch) {
            bestIdx = cursor
            bestScore = 1.0
        } else {
            val tailToken = tokens.last()
            for (idx in cursor..maxIndex) {
                val score = similarity(tailToken, state.words[idx].normalizedText)
                val needed = if (idx == cursor) similarityThreshold else max(similarityThreshold, 0.78)
                if (score >= needed && score > bestScore) {
                    bestScore = score
                    bestIdx = idx
                }
            }
            if (bestIdx == -1) {
                for (token in recentTokens) {
                    for (idx in cursor..maxIndex) {
                        val score = similarity(token, state.words[idx].normalizedText)
                        val needed = if (idx == cursor) similarityThreshold else max(similarityThreshold, 0.78)
                        if (score >= needed) {
                            bestIdx = idx
                            bestScore = score
                            break
                        }
                    }
                    if (bestIdx != -1) break
                }
            }
        }

        if (bestIdx == -1) {
            // No match in the 3-word window — reset pending streak without logging false hesitation
            return state.copy(partialPendingIndex = -1, partialPendingCount = 0)
        }

        val newCount = if (state.partialPendingIndex == bestIdx) state.partialPendingCount + 1 else 1
        if (newCount < stabilityThreshold) {
            // First hit — wait for a 2nd consecutive partial confirmation before revealing
            return state.copy(
                partialPendingIndex = bestIdx,
                partialPendingCount = newCount,
                lastFeedback = "جاري تثبيت الكلمة: ${state.words[bestIdx].displayText}..."
            )
        }

        // Stabilized in 2 consecutive partial results — reveal immediately!
        val newlySkipped = if (bestIdx > cursor) (cursor until bestIdx).toSet() else emptySet()
        val newMistakes = newlySkipped.map { idx ->
            val missed = state.words[idx]
            RecitationMistake(
                wordIndex = idx,
                ayahNumber = missed.ayahNumber,
                expectedWord = missed.displayText,
                mistakeType = "نسيان"
            )
        }
        return state.copy(
            cursorIndex = bestIdx + 1,
            revealedIndices = state.revealedIndices + newlySkipped + bestIdx,
            skippedIndices = state.skippedIndices + newlySkipped,
            mistakes = state.mistakes + newMistakes,
            partialRevealedIndices = state.partialRevealedIndices + bestIdx,
            partialPendingIndex = -1,
            partialPendingCount = 0,
            lastFeedback = if (newlySkipped.isEmpty()) {
                "كُشفت فوراً: ${state.words[bestIdx].displayText}"
            } else {
                "كُشفت بعد تخطي ${newlySkipped.size} كلمة: ${state.words[bestIdx].displayText}"
            }
        )
    }

    /**
     * Reconciles a finalized utterance against words revealed during the same utterance
     * by partial results, forwarding only any trailing words not yet revealed.
     */
    fun processFinalFallback(
        state: RecitationSessionState,
        finalTranscript: String,
        utteranceStartCursor: Int,
        similarityThreshold: Double = 0.72,
        maxSkip: Int = 3
    ): RecitationSessionState {
        if (state.isComplete) return state
        val tokens = normalizeArabic(finalTranscript)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return state

        // Skip leading tokens that already align with words revealed between utteranceStartCursor and cursorIndex
        val safeStart = utteranceStartCursor.coerceIn(0, state.cursorIndex)
        var wordPtr = safeStart
        var tokenPtr = 0
        while (wordPtr < state.cursorIndex && tokenPtr < tokens.size) {
            val score = similarity(tokens[tokenPtr], state.words[wordPtr].normalizedText)
            if (score >= similarityThreshold) {
                wordPtr++
                tokenPtr++
            } else {
                // Allow minor recognizer drift for an already-revealed word
                if (wordPtr + 1 < state.cursorIndex &&
                    similarity(tokens[tokenPtr], state.words[wordPtr + 1].normalizedText) >= 0.78
                ) {
                    wordPtr += 2
                    tokenPtr++
                } else {
                    break
                }
            }
        }

        val remaining = tokens.drop(tokenPtr)
        if (remaining.isEmpty()) {
            return state.copy(partialPendingIndex = -1, partialPendingCount = 0)
        }
        return processSpokenInput(
            state = state,
            spokenText = remaining.joinToString(" "),
            similarityThreshold = similarityThreshold,
            maxSkip = maxSkip
        )
    }

    /**
     * Processes one or more finalized spoken Arabic words against the current cursor.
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

        var current = state.copy(partialPendingIndex = -1, partialPendingCount = 0)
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
                finalRevealedIndices = state.finalRevealedIndices + cursor,
                lastFeedback = "أحسنت! مطابقة صحيحة: ${expected.displayText}"
            )
        }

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
                    finalRevealedIndices = state.finalRevealedIndices + lookAhead,
                    mistakes = state.mistakes + newMistakes,
                    lastFeedback = "تم تخطي ${newlySkipped.size} كلمة والوصول إلى: ${candidate.displayText}"
                )
            }
        }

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
            partialPendingIndex = -1,
            partialPendingCount = 0,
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
