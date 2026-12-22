package com.example.data.recitation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.domain.SpeechDeltaExtractor

/**
 * Continuous Arabic (`ar-SA`) speech recognition controller wrapping Android's built-in
 * [SpeechRecognizer]. Streams raw partial transcripts for 2-consecutive-result stability
 * verification AND delta-extracted final tokens, restarting automatically on silence.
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

    fun startListening() {
        if (!isAvailable) {
            onStatusMessage("خدمة التعرف على الصوت غير متاحة على هذا الجهاز — يمكنك استخدام وضع المحاكاة أدناه.")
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
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        runCatching {
            speechRecognizer?.startListening(intent)
            onListeningStateChanged(true)
            onStatusMessage("جاري الاستماع باللغة العربية (ar-SA)...")
        }.onFailure {
            onListeningStateChanged(false)
            onStatusMessage("تعذر تشغيل الميكروفون. تأكد من تفعيل خدمة Google الصوتية أو استخدم المحاكاة.")
        }
    }

    private fun scheduleRestart(delayMs: Long = 220L) {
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
            onStatusMessage("تفضل بالتلاوة... جاري الاستماع بالنتائج الجزئية")
        }

        override fun onBeginningOfSpeech() {
            onStatusMessage("جاري التقاط التلاوة...")
        }

        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            onStatusMessage("جاري تثبيت الكلمات...")
        }

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (shouldKeepListening) {
                        onStatusMessage("صمت مؤقت — إعادة تشغيل الاستماع تلقائياً...")
                        scheduleRestart(200L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    if (shouldKeepListening) scheduleRestart(450L)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    shouldKeepListening = false
                    onListeningStateChanged(false)
                    onStatusMessage("يرجى منح إذن الميكروفون لتفعيل التسميع المباشر.")
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    shouldKeepListening = false
                    onListeningStateChanged(false)
                    onStatusMessage("خطأ في التقاط الصوت من الميكروفون.")
                }
                else -> {
                    if (shouldKeepListening) {
                        onStatusMessage("انقطاع مؤقت — إعادة المحاولة تلقائياً...")
                        scheduleRestart(400L)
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
                scheduleRestart(200L)
            } else {
                onListeningStateChanged(false)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
