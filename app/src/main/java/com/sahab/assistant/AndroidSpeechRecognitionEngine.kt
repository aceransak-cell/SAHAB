package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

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
        fun onLevelChanged(rmsDb: Float)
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

                override fun onRmsChanged(rmsdB: Float) {
                    if (isCurrent()) listener.onLevelChanged(rmsdB)
                }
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
        } catch (error: SecurityException) {
            lastStartFailure = StartFailure.SECURITY
            Log.w(TAG, "Speech recognition start was denied", error)
            stop()
            false
        } catch (error: Exception) {
            lastStartFailure = StartFailure.START_EXCEPTION
            Log.w(TAG, "Speech recognition session could not start", error)
            stop()
            false
        }
    }

    /**
     * Requests a final recognition result for the current press-to-talk utterance.
     * Unlike stop(), this does not cancel the recognizer before Android returns
     * its final transcription callback.
     */
    fun finishUtterance() {
        try {
            recognizer?.stopListening()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to finalize the current speech session", error)
        }
    }

    fun stop() {
        generation++
        val old = recognizer
        recognizer = null
        try {
            old?.cancel()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to cancel the previous speech session", error)
        }
        try {
            old?.destroy()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to destroy the previous speech session", error)
        }
    }

    private fun finishSession(sessionRecognizer: SpeechRecognizer, session: Long) {
        if (generation != session || recognizer !== sessionRecognizer) return
        recognizer = null
        generation++
        try {
            sessionRecognizer.destroy()
        } catch (error: Exception) {
            Log.w(TAG, "Unable to destroy the completed speech session", error)
        }
    }

    private fun createIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, ARABIC_LANGUAGE_TAG)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, ARABIC_LANGUAGE_TAG)
            // Preserve the proven Arabic-first provider-default recognition path.
            // Do not force language switching or silence windows: installed models
            // and natural end-of-utterance detection are provider/device dependent.
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }

    private companion object {
        const val TAG = "SahabSpeechEngine"
        const val ARABIC_LANGUAGE_TAG = "ar"
    }
}
