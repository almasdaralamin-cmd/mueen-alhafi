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
 * Tracks a 2-consecutive-partial-result stability gate, 2-consecutive-word confirmation,
 * short-word backfill, smart ayah backtracking, and on-time partial reveal ratio.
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
    val finalRevealedIndices: Set<Int> = emptySet(),
    // Monotonic counters to trigger crisp haptic pulses on state transitions
    val revealEventCounter: Int = 0,
    val mistakeEventCounter: Int = 0
) {
    val isComplete: Boolean get() = words.isNotEmpty() && cursorIndex >= words.size

    val currentAyahNumber: Int
        get() = when {
            words.isEmpty() -> 1
            cursorIndex < words.size -> words[cursorIndex].ayahNumber
            else -> words.last().ayahNumber
        }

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
     * via streaming partial results.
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

    // Covers standard Arabic diacritics, tatweel, Quranic stop/annotation signs,
    // and Arabic Extended-A Quranic marks used in digital-khatt-v2.db (e.g., ࣱ ࣰ ۢ).
    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u08D3-\u08FF]")
    private val NON_ARABIC_LETTERS_REGEX = Regex("[^\u0621-\u064A0-9\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    // Ordered strictly longest-first so longer Muqatta'at match before shorter prefixes.
    private val MUQATTAAT_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        // Multi-word forms (normalized letters, hamzas already mapped to bare alef)
        phraseRegex("كاف هاء? ياء? عين صاد") to "كهيعص",
        phraseRegex("الف لام ميم صاد") to "المص",
        phraseRegex("الف لام ميم راء?") to "المر",
        phraseRegex("الف لام ميم") to "الم",
        phraseRegex("الف لام راء?") to "الر",
        phraseRegex("طا[ء]? سين ميم") to "طسم",
        phraseRegex("عين سين قاف") to "عسق",
        phraseRegex("طا[ء]? سين") to "طس",
        phraseRegex("طاسين") to "طس",
        phraseRegex("طا[ء]? هاء?") to "طه",
        phraseRegex("يا[ء]? سين") to "يس",
        phraseRegex("ياسين") to "يس",
        phraseRegex("حا[ء]? ميم") to "حم",
        phraseRegex("حاميم") to "حم",
        // Standalone single-letter spoken names
        phraseRegex("قاف") to "ق",
        phraseRegex("صاد") to "ص",
        phraseRegex("نون") to "ن"
    )

    private fun phraseRegex(pattern: String): Regex =
        Regex("(?<=^|\\s)(?:$pattern)(?=\\s|$)")

    // Phonetic confusion groups commonly swapped by on-device Arabic speech engines:
    // س/ص, ت/ط, ذ/ز, ض/ظ, ك/ق
    private val PHONETIC_GROUPS: List<Set<Char>> = listOf(
        setOf('س', 'ص'),
        setOf('ت', 'ط'),
        setOf('ذ', 'ز'),
        setOf('ض', 'ظ'),
        setOf('ك', 'ق')
    )

    private fun arePhoneticallyClose(a: Char, b: Char): Boolean =
        PHONETIC_GROUPS.any { a in it && b in it }

    fun normalizeArabic(input: String): String {
        if (input.isBlank()) return ""
        var normalized = input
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

        if (normalized.isEmpty()) return ""
        for ((regex, replacement) in MUQATTAAT_REPLACEMENTS) {
            normalized = normalized.replace(regex, replacement)
        }
        return normalized.replace(WHITESPACE_REGEX, " ").trim()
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

    /**
     * Flexible Levenshtein similarity in `[0.0, 1.0]` with reduced substitution cost (`0.5`)
     * for commonly confused Arabic phonetic pairs (س/ص، ت/ط، ذ/ز، ض/ظ، ك/ق).
     */
    fun similarity(a: String, b: String): Double {
        val na = normalizeArabic(a)
        val nb = normalizeArabic(b)
        if (na == nb) return 1.0
        if (na.isEmpty() || nb.isEmpty()) return 0.0
        val dist = weightedLevenshteinDistance(na, nb)
        val maxLen = max(na.length, nb.length)
        return (1.0 - dist / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    /**
     * Evaluates a live streaming partial transcript against expected words from [cursorIndex]
     * using a **5-word window** (ignoring tashkeel, normalizing Muqatta'at, 75% phonetic Levenshtein).
     *
     * Reveals immediately when EITHER:
     * 1. The matched word stays stable in **2 consecutive partial results** ([stabilityThreshold] = 2), OR
     * 2. **2 consecutive expected words** match inside the current partial transcript.
     *
     * Also automatically backfills any immediately preceding short word (length 2–3, e.g., "قُل", "هُوَ")
     * without logging it as a mistake, and gracefully ignores **Smart Backtrack** repeats of the
     * beginning of the current ayah.
     */
    fun processPartialResult(
        state: RecitationSessionState,
        partialTranscript: String,
        similarityThreshold: Double = 0.75,
        windowSize: Int = 5,
        stabilityThreshold: Int = 2
    ): RecitationSessionState {
        if (state.isComplete) return state
        val tokens = normalizeArabic(partialTranscript)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return state

        val cursor = state.cursorIndex
        val maxIndex = min(state.words.lastIndex, cursor + windowSize - 1)
        val recentTokens = tokens.takeLast(windowSize)

        // 1) Check for 2 consecutive expected words matching in the partial transcript -> immediate reveal!
        val consecutiveMatchEnd = findConsecutivePairMatchEnd(
            state = state,
            tokens = recentTokens,
            cursor = cursor,
            maxIndex = maxIndex,
            threshold = similarityThreshold
        )
        if (consecutiveMatchEnd != -1) {
            return commitRevealUpTo(
                state = state,
                targetIndex = consecutiveMatchEnd,
                fromPartial = true,
                allowShortWordBackfill = true,
                thresholdUsed = similarityThreshold
            )
        }

        // 2) Single-word match inside the 5-word window (preferring current cursor word first)
        var bestIdx = -1
        var bestScore = 0.0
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

        // 3) Smart Backtrack: if no forward word matched, check if reader restarted current ayah
        if (bestIdx == -1) {
            if (isCurrentAyahBacktrack(state, tokens, similarityThreshold)) {
                return state.copy(
                    partialPendingIndex = -1,
                    partialPendingCount = 0,
                    lastFeedback = "إعادة موفّقة لبداية الآية..."
                )
            }
            return state.copy(partialPendingIndex = -1, partialPendingCount = 0)
        }

        // Wait for 2 consecutive partial hits for single-word confirmation
        val newCount = if (state.partialPendingIndex == bestIdx) state.partialPendingCount + 1 else 1
        if (newCount < stabilityThreshold) {
            return state.copy(
                partialPendingIndex = bestIdx,
                partialPendingCount = newCount,
                lastFeedback = "جاري تثبيت الكلمة..."
            )
        }

        return commitRevealUpTo(
            state = state,
            targetIndex = bestIdx,
            fromPartial = true,
            allowShortWordBackfill = true,
            thresholdUsed = similarityThreshold
        )
    }

    /**
     * Checks if [tokens] contain two consecutive words matching `state.words[i]` and `state.words[i + 1]`
     * within `cursor..maxIndex`. Returns the ending index (`i + 1`) or `-1` if none matched.
     */
    private fun findConsecutivePairMatchEnd(
        state: RecitationSessionState,
        tokens: List<String>,
        cursor: Int,
        maxIndex: Int,
        threshold: Double
    ): Int {
        if (tokens.size < 2 || cursor >= state.words.lastIndex) return -1
        for (idx in cursor until maxIndex) {
            val w1 = state.words[idx].normalizedText
            val w2 = state.words[idx + 1].normalizedText
            for (t in 0 until tokens.lastIndex) {
                if (similarity(tokens[t], w1) >= threshold &&
                    similarity(tokens[t + 1], w2) >= threshold
                ) {
                    return idx + 1
                }
            }
        }
        return -1
    }

    /**
     * Reveals words from `cursor` through [targetIndex]. If [allowShortWordBackfill] is true,
     * short unrevealed words (normalized length 1..3, e.g., "قُل", "هُوَ", "مِن") immediately
     * preceding the matched target are revealed cleanly WITHOUT being logged as mistakes.
     */
    private fun commitRevealUpTo(
        state: RecitationSessionState,
        targetIndex: Int,
        fromPartial: Boolean,
        allowShortWordBackfill: Boolean,
        @Suppress("UNUSED_PARAMETER") thresholdUsed: Double
    ): RecitationSessionState {
        val cursor = state.cursorIndex
        val backfilled = mutableSetOf<Int>()
        val newlySkipped = mutableSetOf<Int>()

        if (targetIndex > cursor) {
            // Check preceding indices from cursor until targetIndex
            for (idx in cursor until targetIndex) {
                val len = state.words[idx].normalizedText.length
                if (allowShortWordBackfill && len in 1..3) {
                    backfilled.add(idx)
                } else {
                    newlySkipped.add(idx)
                }
            }
        }

        val newMistakes = newlySkipped.map { idx ->
            val missed = state.words[idx]
            RecitationMistake(
                wordIndex = idx,
                ayahNumber = missed.ayahNumber,
                expectedWord = missed.displayText,
                mistakeType = "نسيان"
            )
        }
        val allNewlyRevealed = (cursor..targetIndex).toSet()
        return state.copy(
            cursorIndex = targetIndex + 1,
            revealedIndices = state.revealedIndices + allNewlyRevealed,
            skippedIndices = state.skippedIndices + newlySkipped,
            mistakes = state.mistakes + newMistakes,
            partialRevealedIndices = if (fromPartial) {
                state.partialRevealedIndices + allNewlyRevealed
            } else state.partialRevealedIndices,
            finalRevealedIndices = if (!fromPartial) {
                state.finalRevealedIndices + allNewlyRevealed
            } else state.finalRevealedIndices,
            partialPendingIndex = -1,
            partialPendingCount = 0,
            revealEventCounter = state.revealEventCounter + 1,
            mistakeEventCounter = if (newlySkipped.isNotEmpty()) state.mistakeEventCounter + 1 else state.mistakeEventCounter,
            lastFeedback = if (newlySkipped.isEmpty()) {
                "كُشفت: ${state.words[targetIndex].displayText}"
            } else {
                "تخطي ${newlySkipped.size} كلمة إلى: ${state.words[targetIndex].displayText}"
            }
        )
    }

    /**
     * Detects when the reciter intentionally restarts from the beginning of the current ayah
     * to steady their recitation. Returns true if the spoken token(s) match already-revealed
     * words within the current ayah prior to [RecitationSessionState.cursorIndex].
     */
    private fun isCurrentAyahBacktrack(
        state: RecitationSessionState,
        tokens: List<String>,
        threshold: Double
    ): Boolean {
        val cursor = state.cursorIndex
        if (cursor <= 0 || tokens.isEmpty()) return false
        val ayahNum = state.currentAyahNumber
        val priorAyahIndices = (0 until cursor).filter { state.words[it].ayahNumber == ayahNum }
        if (priorAyahIndices.isEmpty()) return false

        // Single repeated word from the current ayah prefix
        if (tokens.size == 1) {
            return priorAyahIndices.any { idx ->
                similarity(tokens[0], state.words[idx].normalizedText) >= threshold
            }
        }
        // Contiguous subsequence match anywhere inside the current ayah prefix
        val tail = tokens.last()
        return priorAyahIndices.any { idx ->
            similarity(tail, state.words[idx].normalizedText) >= threshold
        }
    }

    /**
     * Reconciles a finalized utterance against words revealed during the same utterance
     * by partial results, forwarding only trailing unrevealed words.
     */
    fun processFinalFallback(
        state: RecitationSessionState,
        finalTranscript: String,
        utteranceStartCursor: Int,
        similarityThreshold: Double = 0.75,
        maxSkip: Int = 5
    ): RecitationSessionState {
        if (state.isComplete) return state
        val tokens = normalizeArabic(finalTranscript)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return state

        val safeStart = utteranceStartCursor.coerceIn(0, state.cursorIndex)
        var wordPtr = safeStart
        var tokenPtr = 0
        while (wordPtr < state.cursorIndex && tokenPtr < tokens.size) {
            val score = similarity(tokens[tokenPtr], state.words[wordPtr].normalizedText)
            if (score >= similarityThreshold) {
                wordPtr++
                tokenPtr++
            } else {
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
     * Processes one or more finalized spoken Arabic words against the current cursor,
     * preserving Smart Backtrack (no false errors when repeating the beginning of the current ayah).
     */
    fun processSpokenInput(
        state: RecitationSessionState,
        spokenText: String,
        similarityThreshold: Double = 0.75,
        maxSkip: Int = 5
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
                revealEventCounter = state.revealEventCounter + 1,
                lastFeedback = "أحسنت: ${expected.displayText}"
            )
        }

        // Smart Backtrack before searching ahead or logging hesitation:
        // Repeating a word already revealed in the current ayah is NEVER logged as an error.
        if (isCurrentAyahBacktrack(state, listOf(normalizedSpoken), threshold)) {
            return state.copy(lastFeedback = "إعادة موفّقة لبداية الآية...")
        }

        val searchEnd = min(state.words.lastIndex, cursor + maxSkip)
        for (lookAhead in (cursor + 1)..searchEnd) {
            val candidate = state.words[lookAhead]
            val score = similarity(normalizedSpoken, candidate.normalizedText)
            if (score >= max(threshold, 0.78)) {
                return commitRevealUpTo(
                    state = state,
                    targetIndex = lookAhead,
                    fromPartial = false,
                    allowShortWordBackfill = false,
                    thresholdUsed = threshold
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
            mistakeEventCounter = if (alreadyLogged) state.mistakeEventCounter else state.mistakeEventCounter + 1,
            lastFeedback = "أعد المحاولة أو اضغط التلميح."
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
            mistakeEventCounter = state.mistakeEventCounter + 1,
            lastFeedback = "تلميح: ${word.displayText}"
        )
    }

    /**
     * Weighted Levenshtein distance giving reduced cost (`0.5`) to Arabic phonetic confusion pairs
     * (س/ص, ت/ط, ذ/ز, ض/ظ, ك/ق) and standard cost (`1.0`) otherwise.
     */
    private fun weightedLevenshteinDistance(a: String, b: String): Double {
        val m = a.length
        val n = b.length
        if (m == 0) return n.toDouble()
        if (n == 0) return m.toDouble()

        var prev = DoubleArray(n + 1) { it.toDouble() }
        var curr = DoubleArray(n + 1)
        for (i in 1..m) {
            curr[0] = i.toDouble()
            for (j in 1..n) {
                val c1 = a[i - 1]
                val c2 = b[j - 1]
                val cost = when {
                    c1 == c2 -> 0.0
                    arePhoneticallyClose(c1, c2) -> 0.5
                    else -> 1.0
                }
                curr[j] = min(
                    min(curr[j - 1] + 1.0, prev[j] + 1.0),
                    prev[j - 1] + cost
                )
            }
            val swap = prev
            prev = curr
            curr = swap
        }
        return prev[n]
    }
}
