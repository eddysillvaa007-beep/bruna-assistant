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
    val imagePath: String? = null,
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
    val imageModel: String = DEFAULT_IMAGE_MODEL,
    val imageQuality: String = DEFAULT_IMAGE_QUALITY,
    val imageProvider: String = DEFAULT_IMAGE_PROVIDER,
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
        const val DEFAULT_IMAGE_MODEL = "gemini-nano-banana-3"
        const val DEFAULT_IMAGE_QUALITY = "4K"
        const val DEFAULT_IMAGE_PROVIDER = "auto"
        const val DEFAULT_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        const val DEFAULT_TTS_VOICE = "Vindemiatrix"

        val LLM_MODELS = listOf(
            "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite (Rápido e econômico)",
            "gemini-2.5-flash-lite" to "Gemini 2.5 Flash-Lite (Compatível / leve)",
            "gemini-3.8-flash" to "Gemini 3.8 Flash (Mais inteligente)"
        )

        val IMAGE_PROVIDERS = listOf(
            "auto" to "Automático: Gemini 4K + Pollinations grátis (Recomendado)",
            "pollinations" to "Somente Pollinations Grátis (não gasta cota Gemini)",
            "gemini" to "Somente Gemini (Nano Banana 4K)"
        )

        val IMAGE_QUALITIES = listOf(
            "4K" to "4K Ultra Realista (Máxima nitidez)",
            "2K" to "2K Alta Definição (Mais rápido)",
            "1K" to "1K Padrão (Econômico)"
        )

        val IMAGE_MODELS = listOf(
            "gemini-nano-banana-3" to "Nano Banana 3 (4K Ultra Realista • Recomendado)",
            "gemini-3.1-flash-image" to "Nano Banana 2 (Equilibrado)",
            "gemini-3.1-flash-lite-image" to "Nano Banana 2 Lite (Mais rápido)"
        )

        val TTS_MODELS = listOf(
            "gemini-3.8-flash-lite-tts" to "Gemini 3.8 Flash-Lite TTS (Rápida)",
            "gemini-3.8-flash-tts" to "Gemini 3.8 Flash TTS (Máxima expressividade)"
        )
    }
}
