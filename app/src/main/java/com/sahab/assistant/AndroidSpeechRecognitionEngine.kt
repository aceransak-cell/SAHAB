package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Thin owner for one Android system speech-recognition session.
 *
 * A fresh recognizer is created for each utterance and destroyed before the
 * next session. This avoids reusing a recognizer after terminal callbacks.
 */
internal class AndroidSpeechRecognitionEngine(context: Context) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0L

    enum class StartFailure {
        NONE,
        SERVICE_UNAVAILABLE,
        SECURITY,
        START_EXCEPTION
    }

    var lastStartFailure: StartFailure = StartFailure.NONE
        private set

    interface Listener {
        fun onReady()
        fun onBeginning()
        fun onEnd()
        fun onPartial(text: String)
        fun onResult(text: String)
        fun onError(error: Int)
    }

    fun start(listener: Listener): Boolean {
        stop()
        lastStartFailure = StartFailure.NONE
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            lastStartFailure = StartFailure.SERVICE_UNAVAILABLE
            return false
        }

        val session = ++generation
        return try {
            val created = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = created
            created.setRecognitionListener(object : RecognitionListener {
                private fun isCurrent(): Boolean =
                    generation == session && recognizer === created

                override fun onReadyForSpeech(params: Bundle?) {
                    if (isCurrent()) listener.onReady()
                }

                override fun onBeginningOfSpeech() {
                    if (isCurrent()) listener.onBeginning()
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (isCurrent()) listener.onEnd()
                }

                override fun onError(error: Int) {
                    if (!isCurrent()) return
                    finishSession(created, session)
                    listener.onError(error)
                }

                override fun onResults(results: Bundle?) {
                    if (!isCurrent()) return
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    finishSession(created, session)
                    listener.onResult(text)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!isCurrent()) return
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                        .trim()
                    if (text.isNotBlank()) listener.onPartial(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            created.startListening(createIntent())
            true
        } catch (_: SecurityException) {
            lastStartFailure = StartFailure.SECURITY
            stop()
            false
        } catch (_: Exception) {
            lastStartFailure = StartFailure.START_EXCEPTION
            stop()
            false
        }
    }

    fun stop() {
        generation++
        val old = recognizer
        recognizer = null
        try {
            old?.cancel()
        } catch (_: Exception) {
        }
        try {
            old?.destroy()
        } catch (_: Exception) {
        }
    }

    private fun finishSession(sessionRecognizer: SpeechRecognizer, session: Long) {
        if (generation != session || recognizer !== sessionRecognizer) return
        recognizer = null
        generation++
        try {
            sessionRecognizer.destroy()
        } catch (_: Exception) {
        }
    }

    private fun createIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, ARABIC_LANGUAGE_TAG)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, ARABIC_LANGUAGE_TAG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ providers may switch among Arabic, English, Russian, and
                // Swedish when the corresponding speech models are installed. Providers can ignore
                // this hint, so actual language support remains device-dependent.
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_BALANCED
                )
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    arrayListOf(ARABIC_LANGUAGE_TAG, ENGLISH_LANGUAGE_TAG, RUSSIAN_LANGUAGE_TAG, SWEDISH_LANGUAGE_TAG)
                )
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Best-effort end-of-utterance tuning. Providers may ignore these
            // hints; the service watchdog remains the independent recovery path.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }

    private companion object {
        const val ARABIC_LANGUAGE_TAG = "ar"
        const val ENGLISH_LANGUAGE_TAG = "en-US"
        const val RUSSIAN_LANGUAGE_TAG = "ru-RU"
        const val SWEDISH_LANGUAGE_TAG = "sv-SE"
    }
}
