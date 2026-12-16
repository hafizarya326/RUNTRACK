package com.runtrack.app.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pembaca pengumuman suara (TTS) 100% offline untuk TrackingService (layar mati tetap berbunyi).
 * Menggunakan AudioFocus sementara dengan mode ducking agar musik pelari mengecil sebentar
 * lalu kembali normal setelah pengumuman selesai. Aman jika perangkat tidak memiliki mesin TTS.
 */
class AudioCueAnnouncer(
    context: Context
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val utteranceCounter = AtomicInteger(0)

    private var tts: TextToSpeech? = null
    private var isReady: Boolean = false
    private var isInitializing: Boolean = false
    private var isReleased: Boolean = false
    private var pendingMessage: String? = null

    private val speechAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val audioFocusRequest: AudioFocusRequest = AudioFocusRequest.Builder(
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
    )
        .setAudioAttributes(speechAttributes)
        .setAcceptsDelayedFocusGain(false)
        .setOnAudioFocusChangeListener { /* Tidak perlu menghentikan tracking saat fokus berubah */ }
        .build()

    @Synchronized
    fun ensureInitialized() {
        if (isReleased || isReady || isInitializing) return
        isInitializing = true
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                onTtsInitialized(status)
            }
        }.onFailure {
            isInitializing = false
            isReady = false
            tts = null
        }
    }

    @Synchronized
    fun speak(message: String) {
        val clean = message.trim()
        if (clean.isEmpty() || isReleased) return
        if (!isReady) {
            pendingMessage = clean
            if (!isInitializing) {
                ensureInitialized()
            }
            return
        }
        speakNowLocked(clean)
    }

    @Synchronized
    fun shutdown() {
        if (isReleased) return
        isReleased = true
        isReady = false
        isInitializing = false
        pendingMessage = null
        abandonAudioFocus()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    @Synchronized
    private fun onTtsInitialized(status: Int) {
        isInitializing = false
        if (isReleased) {
            runCatching { tts?.shutdown() }
            tts = null
            return
        }
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            isReady = false
            runCatching { engine?.shutdown() }
            tts = null
            pendingMessage = null
            return
        }

        runCatching {
            engine.setAudioAttributes(speechAttributes)
            val idResult = engine.setLanguage(INDONESIAN_LOCALE)
            if (idResult == TextToSpeech.LANG_MISSING_DATA ||
                idResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                engine.setLanguage(Locale.getDefault())
            }
            engine.setSpeechRate(DEFAULT_SPEECH_RATE)
            engine.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        abandonAudioFocus()
                    }

                    @Suppress("OVERRIDE_DEPRECATION")
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        abandonAudioFocus()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        abandonAudioFocus()
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        abandonAudioFocus()
                    }
                }
            )
            isReady = true
            val queued = pendingMessage
            pendingMessage = null
            if (!queued.isNullOrBlank()) {
                speakNowLocked(queued)
            }
        }.onFailure {
            isReady = false
            pendingMessage = null
        }
    }

    private fun speakNowLocked(message: String) {
        val engine = tts ?: return
        runCatching {
            audioManager?.requestAudioFocus(audioFocusRequest)
            val utteranceId = "runtrack_cue_${utteranceCounter.incrementAndGet()}"
            val result = engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                abandonAudioFocus()
            }
        }.onFailure {
            abandonAudioFocus()
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            audioManager?.abandonAudioFocusRequest(audioFocusRequest)
        }
    }

    companion object {
        private val INDONESIAN_LOCALE: Locale = Locale.forLanguageTag("id-ID")
        private const val DEFAULT_SPEECH_RATE = 1.0f
    }
}
