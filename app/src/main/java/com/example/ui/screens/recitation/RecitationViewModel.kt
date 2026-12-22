package com.example.ui.screens.recitation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.RecitationPassage
import com.example.domain.ArabicFuzzyMatcher
import com.example.domain.AutoJumpMatch
import com.example.domain.RecitationSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class RecitationHapticEvent {
    WORD_REVEALED,
    MISTAKE_LOGGED,
    SESSION_COMPLETE
}

/**
 * Dedicated ViewModel executing all Arabic fuzzy matching, Zero-Lag instant reveal (70%),
 * short-word backfilling, smart ayah backtracking, and Auto-Jump voice detection off the
 * main thread on [Dispatchers.Default].
 */
class RecitationViewModel : ViewModel() {

    private val matcherMutex = Mutex()
    private var autoJumpInFlight = false
    private var pendingAutoJumpTranscript: String? = null

    private var activePassage: RecitationPassage? = null
    private var utteranceStartCursor: Int = 0

    private val _fromAyah = MutableStateFlow(1)
    val fromAyah: StateFlow<Int> = _fromAyah.asStateFlow()

    private val _toAyah = MutableStateFlow(1)
    val toAyah: StateFlow<Int> = _toAyah.asStateFlow()

    private val _sessionState = MutableStateFlow(
        ArabicFuzzyMatcher.createSession("", emptyList(), 1, 1)
    )
    val sessionState: StateFlow<RecitationSessionState> = _sessionState.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _showFirstLetterHint = MutableStateFlow(false)
    val showFirstLetterHint: StateFlow<Boolean> = _showFirstLetterHint.asStateFlow()

    private val _showSimulatorControls = MutableStateFlow(false)
    val showSimulatorControls: StateFlow<Boolean> = _showSimulatorControls.asStateFlow()

    private val _autoJumpMode = MutableStateFlow(false)
    val autoJumpMode: StateFlow<Boolean> = _autoJumpMode.asStateFlow()

    private val _sessionSaved = MutableStateFlow(false)
    val sessionSaved: StateFlow<Boolean> = _sessionSaved.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<RecitationHapticEvent>(extraBufferCapacity = 8)
    val hapticEvents: SharedFlow<RecitationHapticEvent> = _hapticEvents.asSharedFlow()

    /**
     * Loads a passage from the verified local Quran database.
     * - For Auto-Jump: starts right at [startAyahOverride] through `startAyahOverride + 19`.
     * - For Review Mistakes (`surahNumber == -1`): loads all targeted weak ayahs.
     * - For long surahs (> 25 ayahs, such as Al-Baqarah): defaults to ayahs `1..20`.
     */
    fun bindPassage(passage: RecitationPassage?, startAyahOverride: Int? = null) {
        if (passage == null || passage.ayahs.isEmpty()) return
        val isReviewMode = passage.surahNumber == -1
        val current = activePassage
        val samePassage = current?.surahNumber == passage.surahNumber &&
            current.ayahs.size == passage.ayahs.size &&
            current.ayahs.firstOrNull()?.text == passage.ayahs.firstOrNull()?.text &&
            startAyahOverride == null
        if (samePassage) return

        activePassage = passage
        val minAyah = passage.ayahs.first().number
        val maxAyah = passage.ayahs.last().number
        val (resolvedFrom, resolvedTo) = when {
            isReviewMode -> 1 to passage.ayahs.size
            startAyahOverride != null -> {
                val f = startAyahOverride.coerceIn(minAyah, maxAyah)
                val t = (f + 19).coerceAtMost(maxAyah)
                f to t
            }
            passage.ayahs.size > 25 -> minAyah to (minAyah + 19).coerceAtMost(maxAyah)
            else -> minAyah to maxAyah
        }
        _fromAyah.value = resolvedFrom
        _toAyah.value = resolvedTo
        _autoJumpMode.value = false
        rebuildSession(passage, resolvedFrom, resolvedTo, isReviewMode)

        // If Auto-Jump captured an utterance while jumping, immediately match those words!
        val trailing = pendingAutoJumpTranscript
        if (!trailing.isNullOrBlank()) {
            pendingAutoJumpTranscript = null
            viewModelScope.launch(Dispatchers.Default) {
                matcherMutex.withLock {
                    val fresh = ArabicFuzzyMatcher.createSession(
                        surahName = passage.surahName,
                        ayahs = passage.ayahs,
                        fromAyah = resolvedFrom,
                        toAyah = resolvedTo,
                        isReviewMistakesMode = isReviewMode
                    )
                    val matched = ArabicFuzzyMatcher.processPartialResult(
                        state = fresh,
                        partialTranscript = trailing,
                        similarityThreshold = 0.70,
                        windowSize = 5,
                        stabilityThreshold = 1
                    )
                    _sessionState.value = matched
                    emitHaptics(fresh, matched)
                }
            }
        }
    }

    fun enableAutoJumpMode() {
        _autoJumpMode.value = true
    }

    fun disableAutoJumpMode() {
        _autoJumpMode.value = false
    }

    fun updateRange(newFrom: Int, newTo: Int) {
        val passage = activePassage ?: return
        if (passage.surahNumber == -1) return
        val minAyah = passage.ayahs.first().number
        val maxAyah = passage.ayahs.last().number
        val safeFrom = newFrom.coerceIn(minAyah, maxAyah)
        val safeTo = newTo.coerceIn(safeFrom, maxAyah)
        _fromAyah.value = safeFrom
        _toAyah.value = safeTo
        rebuildSession(passage, safeFrom, safeTo, isReviewMode = false)
    }

    fun resetSession() {
        val passage = activePassage ?: return
        rebuildSession(passage, _fromAyah.value, _toAyah.value, passage.surahNumber == -1)
    }

    private fun rebuildSession(
        passage: RecitationPassage,
        from: Int,
        to: Int,
        isReviewMode: Boolean
    ) {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.Default) {
                matcherMutex.withLock {
                    utteranceStartCursor = 0
                    ArabicFuzzyMatcher.createSession(
                        surahName = passage.surahName,
                        ayahs = passage.ayahs,
                        fromAyah = from,
                        toAyah = to,
                        isReviewMistakesMode = isReviewMode
                    )
                }
            }
            _sessionSaved.value = false
            _sessionState.value = fresh
        }
    }

    fun setListening(listening: Boolean) {
        _isListening.value = listening
        if (listening) {
            utteranceStartCursor = _sessionState.value.cursorIndex
        }
    }

    fun toggleFirstLetterHint() {
        _showFirstLetterHint.value = !_showFirstLetterHint.value
    }

    fun toggleSimulatorControls() {
        _showSimulatorControls.value = !_showSimulatorControls.value
    }

    fun markSaved() {
        _sessionSaved.value = true
    }

    fun onPartialTranscript(
        rawPartial: String,
        onAutoJumpQuery: (suspend (String) -> AutoJumpMatch?)? = null
    ) {
        if (rawPartial.isBlank()) return
        if (_autoJumpMode.value && onAutoJumpQuery != null) {
            tryAutoJump(rawPartial, onAutoJumpQuery)
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) return@withLock
                // Zero-Lag Reveal: 70% threshold, 5-word window, stabilityThreshold = 1
                val next = ArabicFuzzyMatcher.processPartialResult(
                    state = prev,
                    partialTranscript = rawPartial,
                    similarityThreshold = 0.70,
                    windowSize = 5,
                    stabilityThreshold = 1
                )
                if (next != prev) {
                    _sessionState.value = next
                    emitHaptics(prev, next)
                }
            }
        }
    }

    fun onFinalTranscript(
        rawFinal: String,
        onAutoJumpQuery: (suspend (String) -> AutoJumpMatch?)? = null
    ) {
        if (rawFinal.isBlank()) return
        if (_autoJumpMode.value && onAutoJumpQuery != null) {
            tryAutoJump(rawFinal, onAutoJumpQuery)
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) {
                    utteranceStartCursor = prev.cursorIndex
                    return@withLock
                }
                val next = ArabicFuzzyMatcher.processFinalFallback(
                    state = prev,
                    finalTranscript = rawFinal,
                    utteranceStartCursor = utteranceStartCursor,
                    similarityThreshold = 0.70,
                    maxSkip = 5
                )
                utteranceStartCursor = next.cursorIndex
                if (next != prev) {
                    _sessionState.value = next
                    emitHaptics(prev, next)
                }
            }
        }
    }

    private fun tryAutoJump(
        transcript: String,
        onAutoJumpQuery: suspend (String) -> AutoJumpMatch?
    ) {
        if (autoJumpInFlight) return
        val tokens = transcript.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size < 2) return
        autoJumpInFlight = true
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val match = onAutoJumpQuery(transcript)
                if (match != null) {
                    pendingAutoJumpTranscript = transcript
                    _autoJumpMode.value = false
                }
            } finally {
                autoJumpInFlight = false
            }
        }
    }

    fun onSimulatedInput(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) return@withLock
                val next = ArabicFuzzyMatcher.processSpokenInput(
                    state = prev,
                    spokenText = text,
                    similarityThreshold = 0.70,
                    maxSkip = 5
                )
                utteranceStartCursor = next.cursorIndex
                if (next != prev) {
                    _sessionState.value = next
                    emitHaptics(prev, next)
                }
            }
        }
    }

    fun onHintClicked() {
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) return@withLock
                val next = ArabicFuzzyMatcher.applyHint(prev)
                utteranceStartCursor = next.cursorIndex
                _sessionState.value = next
                emitHaptics(prev, next)
            }
        }
    }

    private fun emitHaptics(prev: RecitationSessionState, next: RecitationSessionState) {
        when {
            !prev.isComplete && next.isComplete -> {
                _hapticEvents.tryEmit(RecitationHapticEvent.SESSION_COMPLETE)
            }
            next.mistakeEventCounter > prev.mistakeEventCounter -> {
                _hapticEvents.tryEmit(RecitationHapticEvent.MISTAKE_LOGGED)
            }
            next.revealEventCounter > prev.revealEventCounter -> {
                _hapticEvents.tryEmit(RecitationHapticEvent.WORD_REVEALED)
            }
        }
    }
}
