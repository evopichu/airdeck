package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight on-device voice controller supporting both:
 * 1) Direct one-shot voice commands (tap mic)
 * 2) Foreground "Hey Airdeck" wake-word mode (automatically pauses when app is closed to save battery)
 */
class VoiceController(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalCommand: (String) -> Unit,
    private val onWakeTriggered: () -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private var wakeModeActive = false
    private var awaitingCommandAfterWake = false
    private var activeSession = false
    private var isReleased = false

    private val restartWakeRunnable = Runnable {
        if (wakeModeActive && !activeSession && !isReleased) {
            beginRecognition(isWakePass = true)
        }
    }

    fun isSpeechAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun setWakeModeEnabled(enabled: Boolean) {
        if (wakeModeActive == enabled) return
        wakeModeActive = enabled
        mainHandler.removeCallbacks(restartWakeRunnable)
        if (enabled && isSpeechAvailable()) {
            if (!activeSession) beginRecognition(isWakePass = true)
        } else {
            awaitingCommandAfterWake = false
            if (!activeSession) destroyRecognizer()
        }
    }

    fun pauseForBackground() {
        mainHandler.removeCallbacks(restartWakeRunnable)
        destroyRecognizer()
        onListeningChanged(false)
    }

    fun resumeForForeground() {
        if (wakeModeActive && !activeSession && isSpeechAvailable() && !isReleased) {
            mainHandler.postDelayed(restartWakeRunnable, 350L)
        }
    }

    fun startDirectListening() {
        if (!isSpeechAvailable()) {
            onError("Speech recognition is not available on this device.")
            return
        }
        mainHandler.removeCallbacks(restartWakeRunnable)
        awaitingCommandAfterWake = true
        beginRecognition(isWakePass = false)
    }

    fun stopDirectListening() {
        awaitingCommandAfterWake = false
        activeSession = false
        destroyRecognizer()
        onListeningChanged(false)
        if (wakeModeActive && !isReleased) {
            mainHandler.postDelayed(restartWakeRunnable, 500L)
        }
    }

    private fun beginRecognition(isWakePass: Boolean) {
        destroyRecognizer()
        activeSession = !isWakePass
        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (!isWakePass || awaitingCommandAfterWake) {
                            onListeningChanged(true)
                        }
                    }

                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() {
                        if (!isWakePass) onListeningChanged(false)
                    }

                    override fun onError(error: Int) {
                        activeSession = false
                        if (!isWakePass) {
                            onListeningChanged(false)
                            awaitingCommandAfterWake = false
                            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_CLIENT) {
                                onError("Voice capture error ($error).")
                            }
                        }
                        if (wakeModeActive && !isReleased) {
                            val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 600L
                            mainHandler.removeCallbacks(restartWakeRunnable)
                            mainHandler.postDelayed(restartWakeRunnable, delayMs)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        activeSession = false
                        val heard = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()

                        if (isWakePass && !awaitingCommandAfterWake) {
                            val commandAfterWake = extractAfterWakePhrase(heard)
                            if (commandAfterWake != null) {
                                onWakeTriggered()
                                if (commandAfterWake.isNotBlank()) {
                                    onFinalCommand(commandAfterWake)
                                    scheduleWakeRestart(700L)
                                } else {
                                    // User said only "Hey Airdeck" — keep glowing and listen for command
                                    awaitingCommandAfterWake = true
                                    mainHandler.postDelayed({ beginRecognition(isWakePass = false) }, 120L)
                                }
                                return
                            }
                            scheduleWakeRestart(450L)
                        } else {
                            onListeningChanged(false)
                            awaitingCommandAfterWake = false
                            if (heard.isNotBlank()) {
                                onFinalCommand(heard)
                            }
                            scheduleWakeRestart(650L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isEmpty()) return

                        if (isWakePass && !awaitingCommandAfterWake) {
                            if (containsWakePhrase(partial)) {
                                onWakeTriggered()
                            }
                        } else {
                            onPartialText(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
            recognizer = sr
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            activeSession = false
            if (!isWakePass) onError("Unable to start microphone.")
        }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (wakeModeActive && !isReleased) {
            mainHandler.removeCallbacks(restartWakeRunnable)
            mainHandler.postDelayed(restartWakeRunnable, delayMs)
        }
    }

    private fun containsWakePhrase(raw: String): Boolean {
        val lower = raw.lowercase(Locale.ROOT)
        return WAKE_PHRASES.any { lower.contains(it) }
    }

    private fun extractAfterWakePhrase(raw: String): String? {
        val lower = raw.lowercase(Locale.ROOT)
        for (phrase in WAKE_PHRASES) {
            val idx = lower.indexOf(phrase)
            if (idx >= 0) {
                return raw.substring(idx + phrase.length).trim(' ', ',', '.', ':', '-')
            }
        }
        return null
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    fun speak(text: String) {
        val clipped = text.take(400)
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.language = Locale.getDefault()
                    tts?.speak(clipped, TextToSpeech.QUEUE_FLUSH, null, "airdeck_reply")
                }
            }
        } else if (ttsReady) {
            tts?.speak(clipped, TextToSpeech.QUEUE_FLUSH, null, "airdeck_reply")
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        isReleased = true
        wakeModeActive = false
        mainHandler.removeCallbacks(restartWakeRunnable)
        destroyRecognizer()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }

    companion object {
        private val WAKE_PHRASES = listOf("hey airdeck", "hey air deck", "ok airdeck", "airdeck")
    }
}
