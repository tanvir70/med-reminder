package com.pristha.medreminder.reminder

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.pristha.medreminder.util.Prefs
import java.util.Locale

/**
 * Built-in Android TTS, locale-switchable (plan §2). Bengali (bn-BD) is the
 * default; falls back to English if the Bengali voice data isn't installed.
 */
class TtsSpeaker(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var pendingText: String? = null
    private var pendingOnDone: (() -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            applyLanguage()
            // Progress callbacks land on TTS's own thread — hop back to main
            // before invoking onDone, since callers touch views/handlers there.
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    mainHandler.post { pendingOnDone?.invoke() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { pendingOnDone?.invoke() }
                }
            })
            pendingText?.let { speak(it) }
            pendingText = null
        }
    }

    private fun applyLanguage() {
        val engine = tts ?: return
        val locale =
            if (Prefs(context).ttsLanguage == "bn") Locale("bn", "BD") else Locale.US
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            engine.setLanguage(Locale.US)
        }
    }

    /** "Time to take {name}, {doseText}" in the caregiver-selected language (plan §5.3). */
    fun speakReminder(name: String, doseText: String, onDone: (() -> Unit)? = null) {
        val text = if (Prefs(context).ttsLanguage == "bn") {
            "$name খাওয়ার সময় হয়েছে। $doseText"
        } else {
            "Time to take $name. $doseText"
        }
        speak(text, onDone)
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        pendingOnDone = onDone
        if (!ready) {
            pendingText = text
            return
        }
        applyLanguage() // re-read prefs in case caregiver switched language
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medreminder_utterance")
    }

    fun stop() {
        pendingOnDone = null
        tts?.stop()
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ready = false
    }
}
