package com.habitat.companion.v3.integration.voice

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import java.util.Locale

/**
 * Zero-permission system speech capture helper for "Yap My Tasks".
 * Delegates microphone capture strictly to Android's system speech UI via
 * [RecognizerIntent.ACTION_RECOGNIZE_SPEECH] — ZERO `RECORD_AUDIO` permission needed.
 *
 * Callers should always offer a plain-text / keyboard-dictation fallback when
 * no speech recognizer activity resolves on the device.
 */
object SpeechRecognizerIntentHelper {
    const val LOCALE_ENGLISH_US = "en-US"
    const val LOCALE_ARABIC_EGYPT = "ar-EG"

    fun buildSpeechIntent(
        prompt: String = "Speak your tasks for today",
        localeTag: String? = null
    ): Intent {
        val resolvedLocale = localeTag?.trim()?.takeIf { it.isNotEmpty() }
            ?: Locale.getDefault().toLanguageTag()
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, resolvedLocale)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
    }

    fun extractBestTranscript(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: return null
        return matches.firstOrNull { !it.isNullOrBlank() }?.trim()
    }
}
