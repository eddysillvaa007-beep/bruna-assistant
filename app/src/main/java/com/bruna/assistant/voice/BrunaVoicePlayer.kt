package com.bruna.assistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.bruna.assistant.ai.GeminiClient
import com.bruna.assistant.data.BrunaConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

class BrunaVoicePlayer(
    private val context: Context,
    private val geminiClient: GeminiClient
) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var activeAudioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var lastAudioFile: File? = null

    init {
        initNativeTts()
    }

    private fun initNativeTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val brLocale = Locale("pt", "BR")
                tts?.language = brLocale
                selectBestFemaleBrazilianVoice()
                ttsReady = true
            }
        }
    }

    private fun selectBestFemaleBrazilianVoice() {
        val engine = tts ?: return
        val voices = try {
            engine.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }

        val brVoices = voices.filter { voice ->
            voice.locale.language.equals("pt", ignoreCase = true) &&
                (voice.locale.country.equals("BR", ignoreCase = true) || voice.name.contains("pt-br", ignoreCase = true))
        }

        if (brVoices.isEmpty()) return

        val ranked = brVoices.sortedWith(
            compareByDescending<Voice> { isLikelyFemaleVoice(it) }
                .thenByDescending { it.quality }
                .thenBy { it.isNetworkConnectionRequired }
        )
        ranked.firstOrNull()?.let { best ->
            try {
                engine.voice = best
            } catch (_: Exception) {
            }
        }
    }

    private fun isLikelyFemaleVoice(voice: Voice): Boolean {
        val n = voice.name.lowercase(Locale.ROOT)
        if (n.contains("male") && !n.contains("female")) return false
        if (n.contains("ptb") || n.contains("ptc") || n.contains("ptg")) return false
        return n.contains("female") ||
            n.contains("ptd") ||
            n.contains("pte") ||
            n.contains("ptf") ||
            n.contains("sfs") ||
            n.contains("afs") ||
            n.contains("maria") ||
            n.contains("luciana") ||
            n.contains("fernanda")
    }

    /**
     * Speaks Bruna's text using real-time streaming Gemini 3.8 Neural TTS (AudioTrack PCM 24kHz)
     * for ultra-low time-to-first-audio, with smooth fallback to Android native pt-BR female TTS.
     */
    suspend fun speak(text: String, config: BrunaConfig): Boolean {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) return false

        stop()

        if (config.useNeuralVoice && config.apiKey.isNotBlank()) {
            try {
                streamNeuralAudio(cleanText, config)
                return true
            } catch (ce: CancellationException) {
                stopAudioTrack()
                throw ce
            } catch (_: Exception) {
                stopAudioTrack()
                // Fallback directly to instant Android native pt-BR female voice (no extra wait!)
            }
        }

        speakNative(cleanText, config.nativePitch, config.nativeSpeechRate)
        return false
    }

    private suspend fun streamNeuralAudio(text: String, config: BrunaConfig) = withContext(Dispatchers.IO) {
        val sampleRate = GeminiClient.TTS_SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeAudioTrack = track
        var started = false
        var totalFramesWritten = 0L
        try {
            geminiClient.streamNeuralSpeech(
                apiKey = config.apiKey,
                model = config.ttsModel,
                voiceName = config.effectiveVoiceName,
                text = text
            ) { pcmChunk ->
                if (!started) {
                    track.play()
                    started = true
                }
                var offset = 0
                while (offset < pcmChunk.size) {
                    val written = track.write(
                        pcmChunk,
                        offset,
                        pcmChunk.size - offset,
                        AudioTrack.WRITE_BLOCKING
                    )
                    if (written <= 0) break
                    offset += written
                    totalFramesWritten += (written / 2)
                }
            }
            if (started) {
                // Wait smoothly for the final buffered PCM frames to finish playing
                val deadline = System.currentTimeMillis() + 1200L
                while (System.currentTimeMillis() < deadline) {
                    val played = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (played >= totalFramesWritten) break
                    kotlinx.coroutines.delay(40)
                }
                track.stop()
            }
        } finally {
            try {
                track.release()
            } catch (_: Exception) {
            }
            if (activeAudioTrack === track) {
                activeAudioTrack = null
            }
        }
    }

    private suspend fun speakNative(text: String, pitch: Float, rate: Float) {
        val engine = tts ?: return
        if (!ttsReady) return

        suspendCancellableCoroutine<Unit> { cont ->
            val utteranceId = UUID.randomUUID().toString()
            engine.setPitch(pitch.coerceIn(0.75f, 1.35f))
            engine.setSpeechRate(rate.coerceIn(0.7f, 1.35f))
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Unit)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Unit)
                    }
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Unit)
                    }
                }
            })

            cont.invokeOnCancellation {
                try {
                    engine.stop()
                } catch (_: Exception) {
                }
            }

            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(Unit)
            }
        }
    }

    fun stop() {
        stopAudioTrack()
        stopMediaPlayer()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    private fun stopAudioTrack() {
        try {
            activeAudioTrack?.let { track ->
                track.pause()
                track.flush()
                track.stop()
            }
        } catch (_: Exception) {
        }
    }

    private fun stopMediaPlayer() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        lastAudioFile?.delete()
    }

    companion object {
        internal fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("[*_`~#]"), "")
                .replace(Regex("https?://\\S+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
