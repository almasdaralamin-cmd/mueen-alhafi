package com.example.ui.screens.recitation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.RecitationPassage
import com.example.domain.ArabicFuzzyMatcher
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
 * Dedicated ViewModel executing all Arabic fuzzy matching, partial-result stability checks,
 * short-word backfilling, and smart ayah backtracking strictly on [Dispatchers.Default]
 * so the main UI thread never drops frames or triggers ANR during long surahs.
 */
class RecitationViewModel : ViewModel() {

    private val matcherMutex = Mutex()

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

    private val _sessionSaved = MutableStateFlow(false)
    val sessionSaved: StateFlow<Boolean> = _sessionSaved.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<RecitationHapticEvent>(extraBufferCapacity = 8)
    val hapticEvents: SharedFlow<RecitationHapticEvent> = _hapticEvents.asSharedFlow()

    /**
     * Loads a passage from the verified local Quran database. For long surahs (> 25 ayahs,
     * such as Al-Baqarah), defaults to ayahs `1..20` for smooth, focused recitation.
     */
    fun bindPassage(passage: RecitationPassage?) {
        if (passage == null || passage.ayahs.isEmpty()) return
        val current = activePassage
        if (current?.surahNumber == passage.surahNumber && current.ayahs.size == passage.ayahs.size) {
            return
        }
        activePassage = passage
        val minAyah = passage.ayahs.first().number
        val maxAyah = passage.ayahs.last().number
        val defaultEnd = if (passage.ayahs.size > 25) {
            (minAyah + 19).coerceAtMost(maxAyah)
        } else {
            maxAyah
        }
        _fromAyah.value = minAyah
        _toAyah.value = defaultEnd
        rebuildSession(passage, minAyah, defaultEnd)
    }

    fun updateRange(newFrom: Int, newTo: Int) {
        val passage = activePassage ?: return
        val minAyah = passage.ayahs.first().number
        val maxAyah = passage.ayahs.last().number
        val safeFrom = newFrom.coerceIn(minAyah, maxAyah)
        val safeTo = newTo.coerceIn(safeFrom, maxAyah)
        _fromAyah.value = safeFrom
        _toAyah.value = safeTo
        rebuildSession(passage, safeFrom, safeTo)
    }

    fun resetSession() {
        val passage = activePassage ?: return
        rebuildSession(passage, _fromAyah.value, _toAyah.value)
    }

    private fun rebuildSession(passage: RecitationPassage, from: Int, to: Int) {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.Default) {
                matcherMutex.withLock {
                    utteranceStartCursor = 0
                    ArabicFuzzyMatcher.createSession(
                        surahName = passage.surahName,
                        ayahs = passage.ayahs,
                        fromAyah = from,
                        toAyah = to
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

    fun onPartialTranscript(rawPartial: String) {
        if (rawPartial.isBlank()) return
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) return@withLock
                val next = ArabicFuzzyMatcher.processPartialResult(
                    state = prev,
                    partialTranscript = rawPartial,
                    similarityThreshold = 0.75,
                    windowSize = 5,
                    stabilityThreshold = 2
                )
                if (next != prev) {
                    _sessionState.value = next
                    emitHaptics(prev, next)
                }
            }
        }
    }

    fun onFinalTranscript(rawFinal: String) {
        if (rawFinal.isBlank()) return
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
                    similarityThreshold = 0.75,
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

    fun onSimulatedInput(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch(Dispatchers.Default) {
            matcherMutex.withLock {
                val prev = _sessionState.value
                if (prev.isComplete) return@withLock
                val next = ArabicFuzzyMatcher.processSpokenInput(
                    state = prev,
                    spokenText = text,
                    similarityThreshold = 0.75,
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
