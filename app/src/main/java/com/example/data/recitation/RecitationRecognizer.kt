package com.example.data.recitation

import com.example.domain.RecitationSessionState

/**
 * Abstraction for recitation recognition engines.
 * Allows switching seamlessly between offline [MockRecognizer] (airplane mode)
 * and a future authenticated HTTPS proxy client without storing API keys in the APK.
 */
interface RecitationRecognizer {
    val engineName: String
    val isOfflineCapable: Boolean
    fun simulateNextWord(session: RecitationSessionState): String?
    fun simulateSkipOneWord(session: RecitationSessionState): String?
    fun simulateNextPhrase(session: RecitationSessionState, maxWords: Int = 3): String?
}

/**
 * Offline airplane-mode recognizer for testing Tartil-style progressive reveal and
 * fuzzy matching locally without microphone uploads or API keys.
 */
class MockRecognizer : RecitationRecognizer {
    override val engineName: String = "وضع المحاكاة المحلي (Offline / وضع الطيران)"
    override val isOfflineCapable: Boolean = true

    override fun simulateNextWord(session: RecitationSessionState): String? {
        if (session.isComplete) return null
        return session.words[session.cursorIndex].displayText
    }

    override fun simulateSkipOneWord(session: RecitationSessionState): String? {
        val skipTarget = session.cursorIndex + 1
        if (skipTarget > session.words.lastIndex) return null
        return session.words[skipTarget].displayText
    }

    override fun simulateNextPhrase(session: RecitationSessionState, maxWords: Int): String? {
        if (session.isComplete) return null
        val end = (session.cursorIndex + maxWords).coerceAtMost(session.words.size)
        return session.words.subList(session.cursorIndex, end).joinToString(" ") { it.displayText }
    }
}
