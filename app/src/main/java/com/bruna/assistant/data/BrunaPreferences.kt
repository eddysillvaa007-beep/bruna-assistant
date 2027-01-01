package com.bruna.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BrunaPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        migrateIfNeeded()
    }

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<BrunaConfig> = _config.asStateFlow()

    private fun migrateIfNeeded() {
        val schema = prefs.getInt(KEY_SCHEMA_VERSION, 1)
        if (schema < CURRENT_SCHEMA_VERSION) {
            val editor = prefs.edit()
            if (schema < 2) {
                editor
                    .putBoolean(KEY_CONTINUOUS_LISTENING, true)
                    .putBoolean(KEY_CONFIRM_SENSITIVE, false)
            }
            if (schema < 3) {
                editor
                    .putString(KEY_IMAGE_MODEL, BrunaConfig.DEFAULT_IMAGE_MODEL)
                    .putString(KEY_IMAGE_QUALITY, BrunaConfig.DEFAULT_IMAGE_QUALITY)
                    .putString(KEY_IMAGE_PROVIDER, BrunaConfig.DEFAULT_IMAGE_PROVIDER)
                    .putBoolean(KEY_CONFIRM_SENSITIVE, false)
            }
            editor.putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION).apply()
        }
    }

    private fun readConfig(): BrunaConfig = BrunaConfig(
        apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
        userName = prefs.getString(KEY_USER_NAME, "") ?: "",
        llmModel = prefs.getString(KEY_LLM_MODEL, BrunaConfig.DEFAULT_LLM_MODEL) ?: BrunaConfig.DEFAULT_LLM_MODEL,
        imageModel = prefs.getString(KEY_IMAGE_MODEL, BrunaConfig.DEFAULT_IMAGE_MODEL) ?: BrunaConfig.DEFAULT_IMAGE_MODEL,
        imageQuality = prefs.getString(KEY_IMAGE_QUALITY, BrunaConfig.DEFAULT_IMAGE_QUALITY) ?: BrunaConfig.DEFAULT_IMAGE_QUALITY,
        imageProvider = prefs.getString(KEY_IMAGE_PROVIDER, BrunaConfig.DEFAULT_IMAGE_PROVIDER) ?: BrunaConfig.DEFAULT_IMAGE_PROVIDER,
        useNeuralVoice = prefs.getBoolean(KEY_USE_NEURAL_VOICE, true),
        ttsModel = prefs.getString(KEY_TTS_MODEL, BrunaConfig.DEFAULT_TTS_MODEL) ?: BrunaConfig.DEFAULT_TTS_MODEL,
        ttsVoice = prefs.getString(KEY_TTS_VOICE, BrunaConfig.DEFAULT_TTS_VOICE) ?: BrunaConfig.DEFAULT_TTS_VOICE,
        customVoiceId = prefs.getString(KEY_CUSTOM_VOICE_ID, "") ?: "",
        nativePitch = prefs.getFloat(KEY_NATIVE_PITCH, 1.07f),
        nativeSpeechRate = prefs.getFloat(KEY_NATIVE_RATE, 0.98f),
        continuousListening = prefs.getBoolean(KEY_CONTINUOUS_LISTENING, true),
        confirmSensitiveActions = prefs.getBoolean(KEY_CONFIRM_SENSITIVE, false)
    )

    fun setContinuousListening(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTINUOUS_LISTENING, enabled).apply()
        _config.value = readConfig()
    }

    fun updateSettings(transform: (BrunaConfig) -> BrunaConfig) {
        saveConfig(transform(_config.value))
    }

    fun saveConfig(newConfig: BrunaConfig) {
        prefs.edit()
            .putString(KEY_API_KEY, newConfig.apiKey.trim())
            .putString(KEY_USER_NAME, newConfig.userName.trim())
            .putString(KEY_LLM_MODEL, newConfig.llmModel.trim().ifEmpty { BrunaConfig.DEFAULT_LLM_MODEL })
            .putString(KEY_IMAGE_MODEL, newConfig.imageModel.trim().ifEmpty { BrunaConfig.DEFAULT_IMAGE_MODEL })
            .putString(KEY_IMAGE_QUALITY, newConfig.imageQuality.trim().ifEmpty { BrunaConfig.DEFAULT_IMAGE_QUALITY })
            .putString(KEY_IMAGE_PROVIDER, newConfig.imageProvider.trim().ifEmpty { BrunaConfig.DEFAULT_IMAGE_PROVIDER })
            .putBoolean(KEY_USE_NEURAL_VOICE, newConfig.useNeuralVoice)
            .putString(KEY_TTS_MODEL, newConfig.ttsModel.trim().ifEmpty { BrunaConfig.DEFAULT_TTS_MODEL })
            .putString(KEY_TTS_VOICE, newConfig.ttsVoice.trim().ifEmpty { BrunaConfig.DEFAULT_TTS_VOICE })
            .putString(KEY_CUSTOM_VOICE_ID, newConfig.customVoiceId.trim())
            .putFloat(KEY_NATIVE_PITCH, newConfig.nativePitch.coerceIn(0.75f, 1.35f))
            .putFloat(KEY_NATIVE_RATE, newConfig.nativeSpeechRate.coerceIn(0.7f, 1.35f))
            .putBoolean(KEY_CONTINUOUS_LISTENING, newConfig.continuousListening)
            .putBoolean(KEY_CONFIRM_SENSITIVE, newConfig.confirmSensitiveActions)
            .putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
            .apply()
        _config.value = readConfig()
    }

    companion object {
        private const val PREFS_NAME = "bruna_assistant_prefs"
        private const val CURRENT_SCHEMA_VERSION = 3
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_LLM_MODEL = "llm_model"
        private const val KEY_IMAGE_MODEL = "image_model"
        private const val KEY_IMAGE_QUALITY = "image_quality"
        private const val KEY_IMAGE_PROVIDER = "image_provider"
        private const val KEY_USE_NEURAL_VOICE = "use_neural_voice"
        private const val KEY_TTS_MODEL = "tts_model"
        private const val KEY_TTS_VOICE = "tts_voice"
        private const val KEY_CUSTOM_VOICE_ID = "custom_voice_id"
        private const val KEY_NATIVE_PITCH = "native_pitch"
        private const val KEY_NATIVE_RATE = "native_rate"
        private const val KEY_CONTINUOUS_LISTENING = "continuous_listening"
        private const val KEY_CONFIRM_SENSITIVE = "confirm_sensitive"
    }
}
