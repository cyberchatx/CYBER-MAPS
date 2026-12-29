package com.example.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Natives deutsches Text-to-Speech-Modul für Abbiegehinweise,
 * Sicherheitswarnungen und Pausenhinweise.
 */
class GermanTtsManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    var isEnabled: Boolean = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.GERMAN)
                    isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                    tts?.setSpeechRate(1.0f)
                }
            }
        } catch (_: Throwable) {
            isReady = false
        }
    }

    fun speak(text: String, flush: Boolean = false) {
        if (!isEnabled || !isReady || text.isBlank()) return
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, mode, null, "cyber_nav_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
