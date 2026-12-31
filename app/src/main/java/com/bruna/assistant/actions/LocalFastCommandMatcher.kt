package com.bruna.assistant.actions

import org.json.JSONObject

data class FastLocalCommand(
    val toolName: String,
    val args: JSONObject,
    val spokenReply: String,
    val pauseHandsFreeAfter: Boolean = false
)

/**
 * Matches unambiguous, high-frequency voice commands locally in < 5ms
 * so Bruna responds and acts immediately without waiting for an LLM roundtrip.
 */
object LocalFastCommandMatcher {

    private val openAppRegex = Regex(
        "^(?:bruna\\s+)?(?:por favor\\s+)?(?:abrir|abre|abra)\\s+(?:o\\s+|a\\s+|meu\\s+|minha\\s+)?([a-z0-9][a-z0-9\\s]{1,26})$"
    )

    fun match(rawText: String): FastLocalCommand? {
        val norm = AndroidActionExecutor.normalize(rawText)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isBlank()) return null

        // Stop / pause listening
        if (norm in setOf(
                "para de ouvir", "parar de ouvir", "pausa", "pausar", "pausar conversa",
                "descansa bruna", "pode descansar", "tchau bruna", "silencio bruna"
            )
        ) {
            return FastLocalCommand(
                toolName = "set_continuous_listening",
                args = JSONObject().put("enabled", false),
                spokenReply = "Tá bom, vou descansar. Quando precisar é só tocar no microfone!",
                pauseHandsFreeAfter = true
            )
        }

        // Flashlight
        if (norm.matches(Regex("^(?:bruna\\s+)?(?:ligar|liga|acender|acende|ativar|ativa)\\s+(?:a\\s+)?lanterna$"))) {
            return FastLocalCommand(
                toolName = "toggle_flashlight",
                args = JSONObject().put("enabled", true),
                spokenReply = "Prontinho, lanterna ligada!"
            )
        }
        if (norm.matches(Regex("^(?:bruna\\s+)?(?:desligar|desliga|apagar|apaga|desativar|desativa)\\s+(?:a\\s+)?lanterna$"))) {
            return FastLocalCommand(
                toolName = "toggle_flashlight",
                args = JSONObject().put("enabled", false),
                spokenReply = "Lanterna desligada!"
            )
        }

        // Volume
        if (norm.matches(Regex("^(?:bruna\\s+)?(?:aumentar|aumenta|sobe|subir)\\s+(?:o\\s+)?volume$"))) {
            return FastLocalCommand(
                toolName = "adjust_volume",
                args = JSONObject().put("stream", "media").put("action", "up"),
                spokenReply = "Aumentei o volume."
            )
        }
        if (norm.matches(Regex("^(?:bruna\\s+)?(?:diminuir|diminui|abaixar|abaixa|baixar|baixa)\\s+(?:o\\s+)?volume$"))) {
            return FastLocalCommand(
                toolName = "adjust_volume",
                args = JSONObject().put("stream", "media").put("action", "down"),
                spokenReply = "Diminuí o volume."
            )
        }
        if (norm in setOf("silenciar", "silencia", "tira o som", "tirar o som", "mudo")) {
            return FastLocalCommand(
                toolName = "adjust_volume",
                args = JSONObject().put("stream", "media").put("action", "mute"),
                spokenReply = "Prontinho, deixei no mudo."
            )
        }

        // System navigation
        if (norm in setOf("voltar", "volta", "voltar tela", "bruna voltar")) {
            return FastLocalCommand(
                toolName = "press_system_button",
                args = JSONObject().put("button", "back"),
                spokenReply = "Voltei."
            )
        }
        if (norm in setOf("tela inicial", "ir para inicio", "ir pro inicio", "ir para casa", "home", "inicio")) {
            return FastLocalCommand(
                toolName = "press_system_button",
                args = JSONObject().put("button", "home"),
                spokenReply = "Prontinho, tela inicial."
            )
        }

        // Simple "Abrir <app>" without extra instructions (like "e manda mensagem...")
        val openMatch = openAppRegex.matchEntire(norm)
        if (openMatch != null) {
            val appName = openMatch.groupValues[1].trim()
            val hasCompoundWords = appName.contains(" e ") ||
                appName.contains(" para ") ||
                appName.contains(" pra ") ||
                appName.contains(" com ") ||
                appName.contains(" manda") ||
                appName.contains(" envia") ||
                appName.contains(" pesquisa") ||
                appName.contains(" procura")
            if (!hasCompoundWords && appName.split(" ").size <= 3) {
                return FastLocalCommand(
                    toolName = "open_app",
                    args = JSONObject().put("app_name", appName),
                    spokenReply = "Abrindo $appName pra você!"
                )
            }
        }

        return null
    }
}
