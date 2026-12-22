package com.example.data.recitation

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.domain.SpeechDeltaExtractor

/**
 * Continuous Arabic speech recognition controller wrapping Android's built-in
 * [SpeechRecognizer] (zero API keys, zero proxy servers). Automatically toggles
 * [RecognizerIntent.EXTRA_PREFER_OFFLINE] based on validated network connectivity
 * (`NET_CAPABILITY_VALIDATED`) so online recognition maximizes accuracy when available
 * and falls back seamlessly to local on-device recognition when offline.
 */
class AndroidSpeechRecitationManager(
    context: Context,
    private val onPartialTranscript: (rawPartial: String) -> Unit,
    private val onFinalTokens: (rawFinal: String, newTokens: List<String>) -> Unit,
    private val onListeningStateChanged: (isListening: Boolean) -> Unit,
    private val onStatusMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val deltaExtractor = SpeechDeltaExtractor()

    private var speechRecognizer: SpeechRecognizer? = null
    private var shouldKeepListening: Boolean = false
    private var restartRunnable: Runnable? = null

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    private fun hasValidatedInternet(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    fun startListening() {
        if (!isAvailable) {
            onStatusMessage("خدمة التعرف الصوتي غير متاحة على هذا الجهاز.")
            shouldKeepListening = false
            onListeningStateChanged(false)
            return
        }
        shouldKeepListening = true
        mainHandler.post {
            ensureRecognizer()
            beginCycle()
        }
    }

    fun stopListening() {
        shouldKeepListening = false
        cancelPendingRestart()
        mainHandler.post {
            onListeningStateChanged(false)
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            deltaExtractor.resetUtterance()
        }
    }

    fun destroy() {
        shouldKeepListening = false
        cancelPendingRestart()
        mainHandler.post {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

    private fun ensureRecognizer() {
        if (speechRecognizer != null) return
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(createListener())
        }
    }

    private fun beginCycle() {
        if (!shouldKeepListening) return
        deltaExtractor.resetUtterance()
        val preferOffline = !hasValidatedInternet()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        runCatching {
            speechRecognizer?.startListening(intent)
            onListeningStateChanged(true)
            onStatusMessage(if (preferOffline) "الاستماع المحلي فعّال" else "الاستماع المباشر فعّال")
        }.onFailure {
            onListeningStateChanged(false)
            onStatusMessage("تعذر تشغيل الميكروفون.")
        }
    }

    private fun scheduleRestart(delayMs: Long = 200L) {
        cancelPendingRestart()
        if (!shouldKeepListening) return
        val task = Runnable {
            if (shouldKeepListening) beginCycle()
        }
        restartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            onListeningStateChanged(true)
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (shouldKeepListening) {
                        scheduleRestart(180L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    if (shouldKeepListening) scheduleRestart(420L)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    shouldKeepListening = false
                    onListeningStateChanged(false)
                    onStatusMessage("يرجى منح إذن الميكروفون لتفعيل التسميع.")
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    shouldKeepListening = false
                    onListeningStateChanged(false)
                    onStatusMessage("تعذر التقاط الصوت من الميكروفون.")
                }
                else -> {
                    if (shouldKeepListening) {
                        scheduleRestart(350L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val transcript = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (transcript.isNotBlank()) {
                onPartialTranscript(transcript)
            }
        }

        override fun onResults(results: Bundle?) {
            val transcript = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (transcript.isNotBlank()) {
                val delta = deltaExtractor.extractNewTokens(transcript)
                onFinalTokens(transcript, delta)
            }
            if (shouldKeepListening) {
                scheduleRestart(180L)
            } else {
                onListeningStateChanged(false)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
