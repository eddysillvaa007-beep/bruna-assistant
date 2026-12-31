package com.bruna.assistant.data

enum class AssistantPhase {
    IDLE,
    LISTENING,
    THINKING,
    ACTING,
    SPEAKING
}

data class ChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val actionBadges: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

data class VoicePreset(
    val id: String,
    val displayName: String,
    val description: String
) {
    companion object {
        val ALL = listOf(
            VoicePreset("Vindemiatrix", "Vindemiatrix (Recomendada)", "Doce, gentil e acolhedora"),
            VoicePreset("Sulafat", "Sulafat", "Calorosa, madura e envolvente"),
            VoicePreset("Despina", "Despina", "Suave, macia e tranquila"),
            VoicePreset("Achernar", "Achernar", "Delicada e calma"),
            VoicePreset("Aoede", "Aoede", "Leve, natural e simpática"),
            VoicePreset("Leda", "Leda", "Jovem e expressiva")
        )
    }
}

data class BrunaConfig(
    val apiKey: String = "",
    val userName: String = "",
    val llmModel: String = DEFAULT_LLM_MODEL,
    val useNeuralVoice: Boolean = true,
    val ttsModel: String = DEFAULT_TTS_MODEL,
    val ttsVoice: String = DEFAULT_TTS_VOICE,
    val customVoiceId: String = "",
    val nativePitch: Float = 1.07f,
    val nativeSpeechRate: Float = 0.98f,
    val continuousListening: Boolean = true,
    val confirmSensitiveActions: Boolean = false
) {
    val effectiveVoiceName: String
        get() = customVoiceId.trim().ifEmpty { ttsVoice }

    companion object {
        const val DEFAULT_LLM_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        const val DEFAULT_TTS_VOICE = "Vindemiatrix"

        val LLM_MODELS = listOf(
            "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite (Rápido e econômico)",
            "gemini-2.5-flash-lite" to "Gemini 2.5 Flash-Lite (Compatível / leve)",
            "gemini-3.8-flash" to "Gemini 3.8 Flash (Mais inteligente)"
        )

        val TTS_MODELS = listOf(
            "gemini-3.8-flash-lite-tts" to "Gemini 3.8 Flash-Lite TTS (Rápida)",
            "gemini-3.8-flash-tts" to "Gemini 3.8 Flash TTS (Máxima expressividade)"
        )
    }
}
