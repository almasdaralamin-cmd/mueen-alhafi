package com.example.domain

import com.example.data.model.ForgettingPointUi
import com.example.data.model.RecitationAyah
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class RecitationWord(
    val index: Int,
    val ayahNumber: Int,
    val displayText: String,
    val normalizedText: String,
    val labelPrefix: String = ""
)

data class RecitationMistake(
    val wordIndex: Int,
    val ayahNumber: Int,
    val expectedWord: String,
    val mistakeType: String
)

/**
 * Represents a normalized ayah row used by offline Auto-Jump voice detection.
 */
data class IndexedAyah(
    val surahNumber: Int,
    val ayahNumber: Int,
    val normalizedText: String,
    val tokens: List<String>
)

data class AutoJumpMatch(
    val surahNumber: Int,
    val surahName: String,
    val ayahNumber: Int,
    val score: Double
)

/**
 * Parses unresolved forgetting-point location labels (e.g. `"سورة الفاتحة - آية 4 (مَالِكِ)"`)
 * back into `(surahName, ayahNumber)` pairs for targeted "مراجعة أخطائي" sessions.
 */
object WeakAyahParser {
    private val LOCATION_REGEX = Regex("سورة\\s+(.+?)\\s*[-—]\\s*آية\\s+(\\d+)")

    fun extractTargets(
        points: List<ForgettingPointUi>,
        surahNameToNumber: Map<String, Int>
    ): List<Pair<Int, Int>> {
        val seen = linkedSetOf<Pair<Int, Int>>()
        val normalizedMap = surahNameToNumber.entries.associate { (name, num) ->
            ArabicFuzzyMatcher.normalizeArabic(name) to num
        }
        for (pt in points) {
            if (pt.resolved) continue
            val m = LOCATION_REGEX.find(pt.locationText) ?: continue
            val rawName = m.groupValues[1].trim()
            val ayahNum = m.groupValues[2].toIntOrNull() ?: continue
            val surahNum = surahNameToNumber[rawName]
                ?: normalizedMap[ArabicFuzzyMatcher.normalizeArabic(rawName)]
                ?: continue
            seen.add(surahNum to ayahNum)
        }
        return seen.toList()
    }
}

/**
 * Pure-Kotlin Auto-Jump matcher finding the best starting `(surahNumber, ayahNumber)`
 * for 2+ spoken Arabic words against an indexed Quran corpus.
 */
object AutoJumpMatcher {
    fun findBestMatch(
        spokenText: String,
        index: List<IndexedAyah>,
        surahNames: Map<Int, String>,
        minScore: Double = 0.70
    ): AutoJumpMatch? {
        val spokenTokens = ArabicFuzzyMatcher.normalizeArabic(spokenText)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (spokenTokens.size < 2 || index.isEmpty()) return null

        val queryWindow = spokenTokens.take(6)
        var best: IndexedAyah? = null
        var bestScore = 0.0

        for (entry in index) {
            if (entry.tokens.isEmpty()) continue
            // Fast check: score best contiguous span match starting from beginning of ayah
            var exactOrCloseHits = 0.0
            val compareLen = min(queryWindow.size, entry.tokens.size)
            for (i in 0 until compareLen) {
                val s = ArabicFuzzyMatcher.similarity(queryWindow[i], entry.tokens[i])
                if (s >= 0.70) exactOrCloseHits += s
            }
            var candidateScore = exactOrCloseHits / queryWindow.size.toDouble()

            // Also check best sliding window inside longer ayahs if prefix didn't score strongly
            if (candidateScore < 0.85 && entry.tokens.size > queryWindow.size) {
                for (start in 1..(entry.tokens.size - queryWindow.size)) {
                    var windowHits = 0.0
                    for (i in queryWindow.indices) {
                        val s = ArabicFuzzyMatcher.similarity(queryWindow[i], entry.tokens[start + i])
                        if (s >= 0.70) windowHits += s
                    }
                    val sc = windowHits / queryWindow.size.toDouble()
                    if (sc > candidateScore) candidateScore = sc
                }
            }

            if (candidateScore > bestScore) {
                bestScore = candidateScore
                best = entry
            }
        }

        val winner = best ?: return null
        if (bestScore < minScore) return null
        return AutoJumpMatch(
            surahNumber = winner.surahNumber,
            surahName = surahNames[winner.surahNumber] ?: "سورة ${winner.surahNumber}",
            ayahNumber = winner.ayahNumber,
            score = bestScore
        )
    }
}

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
    val lastFeedback: String = "",
    val partialPendingIndex: Int = -1,
    val partialPendingCount: Int = 0,
    val partialRevealedIndices: Set<Int> = emptySet(),
    val finalRevealedIndices: Set<Int> = emptySet(),
    val revealEventCounter: Int = 0,
    val mistakeEventCounter: Int = 0,
    val isReviewMistakesMode: Boolean = false
) {
    val isComplete: Boolean get() = words.isNotEmpty() && cursorIndex >= words.size

    val currentAyahNumber: Int
        get() = when {
            words.isEmpty() -> 1
            cursorIndex < words.size -> words[cursorIndex].ayahNumber
            else -> words.last().ayahNumber
        }

    val currentAyahKey: String
        get() = when {
            words.isEmpty() -> ""
            cursorIndex < words.size -> "${words[cursorIndex].labelPrefix}${words[cursorIndex].ayahNumber}"
            else -> "${words.last().labelPrefix}${words.last().ayahNumber}"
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

    val onTimeRevealPercent: Int
        get() {
            if (revealedIndices.isEmpty()) return 0
            return ((partialRevealedIndices.size.toDouble() / revealedIndices.size.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }
}

object ArabicFuzzyMatcher {

    // Strips dagger alef (\u0670), standard diacritics, tatweel, Quranic stop signs,
    // and Arabic Extended-A marks used in digital-khatt-v2.db (e.g., ࣱ ࣰ ۢ).
    private val DIACRITICS_REGEX = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u08D3-\u08FF]")
    private val NON_ARABIC_LETTERS_REGEX = Regex("[^\u0621-\u064A0-9\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    // Uthmani script -> standard Arabic orthography equivalence map (after diacritics & hamza normalization).
    private val UTHMANI_WORD_MAP: Map<String, String> = mapOf(
        "صلوه" to "صلاه",
        "الصلوه" to "الصلاه",
        "زكوه" to "زكاه",
        "الزكوه" to "الزكاه",
        "حيوه" to "حياه",
        "الحيوه" to "الحياه",
        "ربوا" to "ربا",
        "الربوا" to "الربا",
        "الرحمان" to "الرحمن",
        "رحمان" to "رحمن",
        "العلمين" to "العالمين",
        "علمين" to "عالمين",
        "السموت" to "السماوات",
        "سموت" to "سماوات",
        "الكتب" to "الكتاب",
        "اسحق" to "اسحاق",
        "اسمعيل" to "اسماعيل",
        "ابرهم" to "ابراهيم",
        "ابرهيم" to "ابراهيم",
        "سليمن" to "سليمان",
        "لقمن" to "لقمان",
        "هرون" to "هارون",
        "قرءان" to "قران",
        "القرءان" to "القران",
        "لاف" to "ايلاف"
    )

    private val ATTACHED_PREFIXES = charArrayOf('و', 'ف', 'ب', 'ل', 'ك')

    // Ordered strictly longest-first so longer Muqatta'at match before shorter prefixes.
    private val MUQATTAAT_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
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
        phraseRegex("قاف") to "ق",
        phraseRegex("صاد") to "ص",
        phraseRegex("نون") to "ن"
    )

    private fun phraseRegex(pattern: String): Regex =
        Regex("(?<=^|\\s)(?:$pattern)(?=\\s|$)")

    // Phonetic confusion groups commonly swapped by on-device Arabic speech engines
    private val PHONETIC_GROUPS: List<Set<Char>> = listOf(
        setOf('س', 'ص'),
        setOf('ت', 'ط'),
        setOf('ذ', 'ز'),
        setOf('ض', 'ظ'),
        setOf('ك', 'ق')
    )

    private fun arePhoneticallyClose(a: Char, b: Char): Boolean =
        PHONETIC_GROUPS.any { a in it && b in it }

    private fun normalizeUthmaniToken(token: String): String {
        UTHMANI_WORD_MAP[token]?.let { return it }
        // Support common attached single-letter Arabic proclitics (و، ف، ب، ل، ك)
        if (token.length >= 4 && token[0] in ATTACHED_PREFIXES) {
            val rest = token.substring(1)
            UTHMANI_WORD_MAP[rest]?.let { return "${token[0]}$it" }
            // Also handle Uthmani `بِٱلْ` / `وَلِ` / `فَٱلْ`
            if (rest.startsWith("ل") && rest.length >= 4) {
                val inner = rest.substring(1)
                UTHMANI_WORD_MAP[inner]?.let { return "${token[0]}ل$it" }
            }
        }
        // Fallback for `قرءان` anywhere inside a word (e.g., `بقرءان` / `والقرءان`)
        if (token.contains("قرءان")) {
            return token.replace("قرءان", "قران")
        }
        return token
    }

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

        // Convert spoken Muqatta'at first (multi-word phrases before single words)
        for ((regex, replacement) in MUQATTAAT_REPLACEMENTS) {
            normalized = normalized.replace(regex, replacement)
        }

        // Apply Uthmani <-> standard spelling equivalences per word
        return normalized
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
            .joinToString(" ") { normalizeUthmaniToken(it) }
            .trim()
    }

    fun createSession(
        surahName: String,
        ayahs: List<RecitationAyah>,
        fromAyah: Int,
        toAyah: Int,
        isReviewMistakesMode: Boolean = false
    ): RecitationSessionState {
        val selected = if (isReviewMistakesMode) {
            ayahs
        } else {
            ayahs.filter { it.number in fromAyah..toAyah }
        }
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
                                normalizedText = normalizeArabic(token),
                                labelPrefix = if (isReviewMistakesMode) "${ayah.number}:" else ""
                            )
                        )
                    }
            }
        }
        return RecitationSessionState(
            surahName = surahName,
            words = words,
            isReviewMistakesMode = isReviewMistakesMode
        )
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
     * using a **5-word window**, **70% phonetic Levenshtein threshold**, and
     * **Zero-Lag Reveal** (`stabilityThreshold = 1` by default: reveals immediately upon matching).
     *
     * Callers needing a stricter multi-partial stability gate may explicitly pass `stabilityThreshold = 2`.
     */
    fun processPartialResult(
        state: RecitationSessionState,
        partialTranscript: String,
        similarityThreshold: Double = 0.70,
        windowSize: Int = 5,
        stabilityThreshold: Int = 1
    ): RecitationSessionState {
        if (state.isComplete) return state
        val tokens = normalizeArabic(partialTranscript)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return state

        val cursor = state.cursorIndex
        val maxIndex = min(state.words.lastIndex, cursor + windowSize - 1)
        val recentTokens = tokens.takeLast(windowSize)

        // 1) Check for 2 consecutive expected words matching -> instant reveal + short-word backfill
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
                allowShortWordBackfill = true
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
                val needed = if (idx == cursor) similarityThreshold else max(similarityThreshold, 0.75)
                if (score >= needed && score > bestScore) {
                    bestScore = score
                    bestIdx = idx
                }
            }
            if (bestIdx == -1) {
                for (token in recentTokens) {
                    for (idx in cursor..maxIndex) {
                        val score = similarity(token, state.words[idx].normalizedText)
                        val needed = if (idx == cursor) similarityThreshold else max(similarityThreshold, 0.75)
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

        // 3) Smart Backtrack: repeating words from current ayah is never logged as an error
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

        // Optional stability gate (default 1 = Zero-Lag instant reveal)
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
            allowShortWordBackfill = true
        )
    }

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

    private fun commitRevealUpTo(
        state: RecitationSessionState,
        targetIndex: Int,
        fromPartial: Boolean,
        allowShortWordBackfill: Boolean
    ): RecitationSessionState {
        val cursor = state.cursorIndex
        val backfilled = mutableSetOf<Int>()
        val newlySkipped = mutableSetOf<Int>()

        if (targetIndex > cursor) {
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

        val tail = tokens.last()
        return priorAyahIndices.any { idx ->
            similarity(tail, state.words[idx].normalizedText) >= threshold
        }
    }

    fun processFinalFallback(
        state: RecitationSessionState,
        finalTranscript: String,
        utteranceStartCursor: Int,
        similarityThreshold: Double = 0.70,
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
                    similarity(tokens[tokenPtr], state.words[wordPtr + 1].normalizedText) >= 0.75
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

    fun processSpokenInput(
        state: RecitationSessionState,
        spokenText: String,
        similarityThreshold: Double = 0.70,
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

        if (isCurrentAyahBacktrack(state, listOf(normalizedSpoken), threshold)) {
            return state.copy(lastFeedback = "إعادة موفّقة لبداية الآية...")
        }

        val searchEnd = min(state.words.lastIndex, cursor + maxSkip)
        for (lookAhead in (cursor + 1)..searchEnd) {
            val candidate = state.words[lookAhead]
            val score = similarity(normalizedSpoken, candidate.normalizedText)
            if (score >= max(threshold, 0.75)) {
                return commitRevealUpTo(
                    state = state,
                    targetIndex = lookAhead,
                    fromPartial = false,
                    allowShortWordBackfill = false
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
