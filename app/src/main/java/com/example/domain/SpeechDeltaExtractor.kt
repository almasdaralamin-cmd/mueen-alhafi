package com.example.domain

/**
 * Tracks consumed tokens inside a single streaming SpeechRecognizer utterance so that
 * cumulative partial results (e.g. "قل" -> "قل هو" -> "قل هو الله") and final results
 * only forward newly spoken words to [ArabicFuzzyMatcher].
 */
class SpeechDeltaExtractor {
    private var consumedCount: Int = 0
    private var lastTokens: List<String> = emptyList()

    /**
     * Given a full partial or final transcript string for the current utterance,
     * returns only the newly added normalized tokens not yet forwarded.
     */
    fun extractNewTokens(transcript: String): List<String> {
        val currentTokens = ArabicFuzzyMatcher.normalizeArabic(transcript)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        if (currentTokens.isEmpty()) return emptyList()

        // If the recognizer revised the start of the utterance shorter than consumedCount,
        // compute the longest common prefix so we don't drop new words.
        var commonPrefix = 0
        val limit = minOf(lastTokens.size, currentTokens.size)
        while (commonPrefix < limit && lastTokens[commonPrefix] == currentTokens[commonPrefix]) {
            commonPrefix++
        }

        val startIndex = if (currentTokens.size >= consumedCount && commonPrefix >= minOf(consumedCount, lastTokens.size)) {
            consumedCount
        } else {
            commonPrefix
        }

        lastTokens = currentTokens
        if (startIndex >= currentTokens.size) return emptyList()

        val newTokens = currentTokens.subList(startIndex, currentTokens.size)
        consumedCount = currentTokens.size
        return newTokens
    }

    /**
     * Resets utterance state when SpeechRecognizer starts a new listening cycle.
     */
    fun resetUtterance() {
        consumedCount = 0
        lastTokens = emptyList()
    }
}
