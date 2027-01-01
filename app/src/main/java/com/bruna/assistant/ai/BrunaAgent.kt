package com.bruna.assistant.ai

import android.content.Context
import com.bruna.assistant.accessibility.BrunaAccessibilityService
import com.bruna.assistant.actions.AndroidActionExecutor
import com.bruna.assistant.actions.ImageStorageHelper
import com.bruna.assistant.data.AssistantPhase
import com.bruna.assistant.data.BrunaPreferences
import com.bruna.assistant.data.ChatMessage
import com.bruna.assistant.update.AppUpdater
import com.bruna.assistant.update.UpdateState
import com.bruna.assistant.voice.BrunaVoicePlayer
import com.bruna.assistant.voice.VoiceRecognizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class BrunaAgent(
    private val appContext: Context,
    private val preferences: BrunaPreferences,
    private val geminiClient: GeminiClient,
    private val actionExecutor: AndroidActionExecutor,
    val voiceRecognizer: VoiceRecognizer,
    val voicePlayer: BrunaVoicePlayer,
    private val appUpdater: AppUpdater
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null
    private var relistenJob: Job? = null

    @Volatile
    private var handsFreeSessionActive = false
    private var consecutiveSilentCycles = 0

    private val conversationHistory = mutableListOf<JSONObject>()
    private val toolsJson = BrunaTools.buildToolsJson()

    private val _phase = MutableStateFlow(AssistantPhase.IDLE)
    val phase: StateFlow<AssistantPhase> = _phase.asStateFlow()

    private val _statusLabel = MutableStateFlow("Toque uma vez para conversar sem apertar botão")
    val statusLabel: StateFlow<String> = _statusLabel.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = "Oi! Eu sou a Bruna. Toque uma vez no microfone e pode conversar comigo à vontade — assim que eu terminar de falar, eu já volto a te ouvir automaticamente!"
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun toggleVoiceInteraction() {
        when (_phase.value) {
            AssistantPhase.LISTENING -> {
                stopAll()
                _statusLabel.value = "Conversa pausada • toque para voltar"
            }
            AssistantPhase.SPEAKING,
            AssistantPhase.THINKING,
            AssistantPhase.ACTING -> {
                stopAll()
                startListening(activateHandsFree = preferences.config.value.continuousListening)
            }
            AssistantPhase.IDLE -> {
                startListening(activateHandsFree = preferences.config.value.continuousListening)
            }
        }
    }

    fun toggleContinuousListening(canUseMic: Boolean) {
        val next = !preferences.config.value.continuousListening
        preferences.setContinuousListening(next)
        if (next) {
            handsFreeSessionActive = true
            if (canUseMic && _phase.value == AssistantPhase.IDLE) {
                startListening(activateHandsFree = true)
            } else {
                _statusLabel.value = "Mãos livres ativado • pode falar!"
            }
        } else {
            handsFreeSessionActive = false
            relistenJob?.cancel()
            if (_phase.value == AssistantPhase.IDLE) {
                _statusLabel.value = "Toque para falar com a Bruna"
            }
        }
    }

    fun startListening(activateHandsFree: Boolean = preferences.config.value.continuousListening) {
        relistenJob?.cancel()
        _lastError.value = null
        voicePlayer.stop()
        if (activateHandsFree) {
            handsFreeSessionActive = true
        }
        _phase.value = AssistantPhase.LISTENING
        _statusLabel.value = if (handsFreeSessionActive && preferences.config.value.continuousListening) {
            "Conversa contínua • pode falar..."
        } else {
            "Estou te ouvindo..."
        }

        voiceRecognizer.startListening(
            onFinalResult = { spoken ->
                consecutiveSilentCycles = 0
                sendUserCommand(spoken)
            },
            onError = { err, isSilenceTimeout ->
                if (_phase.value != AssistantPhase.LISTENING) return@startListening

                val shouldRelisten = isSilenceTimeout &&
                    handsFreeSessionActive &&
                    preferences.config.value.continuousListening &&
                    consecutiveSilentCycles < MAX_SILENT_RELISTEN_CYCLES

                if (shouldRelisten) {
                    consecutiveSilentCycles++
                    relistenJob?.cancel()
                    relistenJob = scope.launch {
                        delay(450)
                        if (handsFreeSessionActive &&
                            preferences.config.value.continuousListening &&
                            _phase.value == AssistantPhase.LISTENING
                        ) {
                            startListening(activateHandsFree = true)
                        }
                    }
                    return@startListening
                }

                handsFreeSessionActive = false
                consecutiveSilentCycles = 0
                _phase.value = AssistantPhase.IDLE
                _statusLabel.value = if (isSilenceTimeout) {
                    "Conversa em espera • toque para falar"
                } else {
                    "Toque para falar com a Bruna"
                }
                if (err.isNotBlank() && !isSilenceTimeout) {
                    _lastError.value = err
                }
            }
        )
    }

    fun sendUserCommand(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return

        activeJob?.cancel()
        relistenJob?.cancel()
        voiceRecognizer.stopListening()
        voicePlayer.stop()
        _lastError.value = null

        val config = preferences.config.value
        appendMessage(ChatMessage(isUser = true, text = text))

        if (config.apiKey.isBlank()) {
            val setupMsg = "Antes de começarmos, abra as Configurações ali em cima e cole sua chave gratuita da API do Google Gemini."
            appendMessage(ChatMessage(isUser = false, text = setupMsg))
            _phase.value = AssistantPhase.IDLE
            _statusLabel.value = "Configure sua chave Gemini"
            scope.launch {
                voicePlayer.speak(setupMsg, config)
            }
            return
        }

        activeJob = scope.launch {
            try {
                // Ultra-fast local path (< 5ms) for unambiguous direct commands
                val fastCmd = com.bruna.assistant.actions.LocalFastCommandMatcher.match(text)
                if (fastCmd != null) {
                    _phase.value = AssistantPhase.ACTING
                    _statusLabel.value = friendlyToolStatus(fastCmd.toolName)

                    val (ok, badge, fallbackErr) = if (fastCmd.toolName == "set_continuous_listening") {
                        val enabled = fastCmd.args.optBoolean("enabled", false)
                        preferences.setContinuousListening(enabled)
                        handsFreeSessionActive = enabled
                        Triple(true, if (enabled) "Mãos livres ativado" else "Mãos livres pausado", "")
                    } else {
                        val exec = actionExecutor.execute(fastCmd.toolName, fastCmd.args)
                        Triple(exec.ok, exec.badge, exec.responseJson.optString("message"))
                    }

                    if (ok) {
                        val reply = fastCmd.spokenReply
                        appendMessage(ChatMessage(isUser = false, text = reply, actionBadges = listOf(badge)))
                        val latestCfg = preferences.config.value
                        _phase.value = AssistantPhase.SPEAKING
                        _statusLabel.value = "Bruna está falando..."
                        voicePlayer.speak(reply, latestCfg)

                        if (!fastCmd.pauseHandsFreeAfter && latestCfg.continuousListening && handsFreeSessionActive) {
                            delay(150)
                            consecutiveSilentCycles = 0
                            startListening(activateHandsFree = true)
                        } else {
                            handsFreeSessionActive = false
                            _phase.value = AssistantPhase.IDLE
                            _statusLabel.value = "Toque para falar com a Bruna"
                        }
                        return@launch
                    } else if (fallbackErr.isNotBlank() && fastCmd.toolName != "open_app") {
                        // Fall through to Gemini if local shortcut couldn't handle it
                    }
                }

                _phase.value = AssistantPhase.THINKING
                _statusLabel.value = "Bruna está pensando..."

                val userTurn = JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", text)))
                conversationHistory.add(userTurn)
                trimHistoryIfNeeded()

                val badges = mutableListOf<String>()
                var generatedImagePath: String? = null
                var finalAnswer = ""

                for (step in 1..MAX_AGENT_STEPS) {
                    val liveConfig = preferences.config.value
                    val accessibilityReady = BrunaAccessibilityService.isConnected.value
                    val systemPrompt = BrunaTools.buildSystemInstruction(
                        userName = liveConfig.userName,
                        confirmSensitive = liveConfig.confirmSensitiveActions,
                        accessibilityReady = accessibilityReady,
                        continuousListening = liveConfig.continuousListening
                    )

                    val turnResult = geminiClient.generateTurn(
                        apiKey = liveConfig.apiKey,
                        model = liveConfig.llmModel,
                        systemInstruction = systemPrompt,
                        contents = conversationHistory,
                        tools = toolsJson
                    )

                    // Preserve exact model response (including thoughtSignature) in history
                    conversationHistory.add(turnResult.rawModelContent)

                    if (turnResult.functionCalls.isEmpty()) {
                        finalAnswer = turnResult.text.ifBlank { "Prontinho!" }
                        break
                    }

                    // Execute all requested tool calls in sequence
                    val responseParts = JSONArray()
                    for (call in turnResult.functionCalls) {
                        _phase.value = AssistantPhase.ACTING
                        _statusLabel.value = friendlyToolStatus(call.name)

                        val responseJson = when (call.name) {
                            "set_continuous_listening" -> {
                                val enabled = call.args.optBoolean("enabled", true)
                                preferences.setContinuousListening(enabled)
                                handsFreeSessionActive = enabled
                                badges.add(if (enabled) "Mãos livres ativado" else "Mãos livres pausado")
                                JSONObject()
                                    .put("ok", true)
                                    .put(
                                        "message",
                                        if (enabled) {
                                            "Modo de conversa contínua ativado. Assim que você terminar de falar, o microfone voltará a ouvir automaticamente."
                                        } else {
                                            "Modo de conversa contínua desativado."
                                        }
                                    )
                            }
                            "check_app_update" -> {
                                val autoDl = call.args.optBoolean("auto_download", true)
                                when (val st = appUpdater.checkForUpdates(silentIfUpToDate = false)) {
                                    is UpdateState.Available -> {
                                        badges.add("Nova versão ${st.release.versionTag}")
                                        if (autoDl) {
                                            scope.launch { appUpdater.downloadAndInstall(st.release) }
                                            JSONObject().put("ok", true).put(
                                                "message",
                                                "Nova versão ${st.release.versionTag} encontrada! Já comecei a baixar aqui e vou abrir a tela de instalar assim que terminar."
                                            )
                                        } else {
                                            JSONObject().put("ok", true).put(
                                                "message",
                                                "Existe uma atualização ${st.release.versionTag} disponível no topo da tela."
                                            )
                                        }
                                    }
                                    is UpdateState.UpToDate -> {
                                        badges.add("App atualizado")
                                        JSONObject().put("ok", true).put("message", "O aplicativo da Bruna já está na versão mais recente.")
                                    }
                                    is UpdateState.Error -> {
                                        JSONObject().put("ok", false).put("message", st.message)
                                    }
                                    else -> {
                                        JSONObject().put("ok", true).put("message", "Verificação concluída.")
                                    }
                                }
                            }
                            "generate_image" -> {
                                val prompt = call.args.optString("prompt", "").trim()
                                val ratio = call.args.optString("aspect_ratio", "1:1").trim()
                                if (prompt.isBlank()) {
                                    JSONObject().put("ok", false).put("message", "Descrição da imagem vazia.")
                                } else {
                                    try {
                                        val img = geminiClient.generateImage(
                                            apiKey = liveConfig.apiKey,
                                            preferredModel = liveConfig.imageModel,
                                            prompt = prompt,
                                            aspectRatio = ratio,
                                            provider = liveConfig.imageProvider,
                                            imageQuality = liveConfig.imageQuality
                                        )
                                        val saved = ImageStorageHelper.saveGeneratedImage(
                                            context = appContext,
                                            bytes = img.bytes,
                                            mimeType = img.mimeType
                                        )
                                        generatedImagePath = saved.localFile.absolutePath
                                        badges.add(if (saved.savedToGallery) "Imagem ${liveConfig.imageQuality} na Galeria" else "Imagem criada")
                                        JSONObject()
                                            .put("ok", true)
                                            .put(
                                                "message",
                                                if (saved.savedToGallery) {
                                                    "Imagem criada com sucesso, exibida na tela e salva na Galeria (pasta Pictures/Bruna)."
                                                } else {
                                                    "Imagem criada com sucesso e exibida na tela."
                                                }
                                            )
                                    } catch (e: Exception) {
                                        badges.add("Erro ao gerar imagem")
                                        JSONObject()
                                            .put("ok", false)
                                            .put("message", e.message ?: "Não foi possível gerar a imagem.")
                                    }
                                }
                            }
                            "update_bruna_settings" -> {
                                val changes = mutableListOf<String>()
                                preferences.updateSettings { current ->
                                    var updated = current
                                    if (call.args.has("image_quality")) {
                                        val q = call.args.optString("image_quality").trim().uppercase()
                                        if (q in setOf("4K", "2K", "1K")) {
                                            updated = updated.copy(imageQuality = q)
                                            changes.add("Resolução $q")
                                        }
                                    }
                                    if (call.args.has("image_provider")) {
                                        val p = call.args.optString("image_provider").trim().lowercase()
                                        if (p in setOf("auto", "pollinations", "gemini")) {
                                            updated = updated.copy(imageProvider = p)
                                            changes.add("Provedor $p")
                                        }
                                    }
                                    if (call.args.has("use_neural_voice")) {
                                        val v = call.args.optBoolean("use_neural_voice")
                                        updated = updated.copy(useNeuralVoice = v)
                                        changes.add(if (v) "Voz neural" else "Voz instantânea")
                                    }
                                    if (call.args.has("tts_voice")) {
                                        val voice = call.args.optString("tts_voice").trim()
                                        if (voice.isNotBlank()) {
                                            updated = updated.copy(ttsVoice = voice)
                                            changes.add("Timbre $voice")
                                        }
                                    }
                                    if (call.args.has("continuous_listening")) {
                                        val c = call.args.optBoolean("continuous_listening")
                                        updated = updated.copy(continuousListening = c)
                                        handsFreeSessionActive = c
                                        changes.add(if (c) "Mãos livres ON" else "Mãos livres OFF")
                                    }
                                    if (call.args.has("confirm_sensitive")) {
                                        val cs = call.args.optBoolean("confirm_sensitive")
                                        updated = updated.copy(confirmSensitiveActions = cs)
                                        changes.add(if (cs) "Confirmação ON" else "Execução direta")
                                    }
                                    if (call.args.has("user_name")) {
                                        val n = call.args.optString("user_name").trim()
                                        if (n.isNotBlank()) {
                                            updated = updated.copy(userName = n)
                                            changes.add("Nome: $n")
                                        }
                                    }
                                    updated
                                }
                                badges.add("Configurações atualizadas")
                                JSONObject().put("ok", true).put(
                                    "message",
                                    if (changes.isEmpty()) "Configurações mantidas." else "Atualizei: ${changes.joinToString(", ")}."
                                )
                            }
                            else -> {
                                val exec = actionExecutor.execute(call.name, call.args)
                                badges.add(exec.badge)
                                exec.responseJson
                            }
                        }

                        val fnResponse = JSONObject()
                            .put("name", call.name)
                            .put("response", responseJson)
                        responseParts.put(JSONObject().put("functionResponse", fnResponse))
                    }

                    conversationHistory.add(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", responseParts)
                    )

                    _phase.value = AssistantPhase.THINKING
                    _statusLabel.value = "Concluindo..."
                }

                if (finalAnswer.isBlank()) {
                    finalAnswer = if (generatedImagePath != null) {
                        "Prontinho! Criei a sua imagem e já salvei na sua galeria."
                    } else {
                        "Prontinho, concluí os passos que você pediu."
                    }
                }

                appendMessage(
                    ChatMessage(
                        isUser = false,
                        text = finalAnswer,
                        actionBadges = badges.distinct(),
                        imagePath = generatedImagePath
                    )
                )

                val latestConfig = preferences.config.value
                _phase.value = AssistantPhase.SPEAKING
                _statusLabel.value = "Bruna está falando..."
                voicePlayer.speak(finalAnswer, latestConfig)

                if (latestConfig.continuousListening && handsFreeSessionActive) {
                    delay(150)
                    consecutiveSilentCycles = 0
                    startListening(activateHandsFree = true)
                } else {
                    _phase.value = AssistantPhase.IDLE
                    _statusLabel.value = "Toque para falar com a Bruna"
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val errText = e.message ?: "Tive um probleminha ao falar com o servidor."
                _lastError.value = errText
                val spokenFallback = "Desculpe, não consegui completar agora. $errText"
                appendMessage(ChatMessage(isUser = false, text = spokenFallback))
                handsFreeSessionActive = false
                _phase.value = AssistantPhase.IDLE
                _statusLabel.value = "Toque para tentar novamente"
            }
        }
    }

    fun testBrunaVoice() {
        val config = preferences.config.value
        val sample = if (config.userName.isNotBlank()) {
            "Oi ${config.userName}! Eu sou a Bruna. Que bom falar com você! Pode me pedir qualquer coisa no seu celular."
        } else {
            "Oi! Eu sou a Bruna, sua assistente virtual. Pode me pedir qualquer coisa no seu celular com a sua voz."
        }
        activeJob?.cancel()
        relistenJob?.cancel()
        activeJob = scope.launch {
            _phase.value = AssistantPhase.SPEAKING
            _statusLabel.value = "Testando a voz da Bruna..."
            voicePlayer.speak(sample, config)
            _phase.value = AssistantPhase.IDLE
            _statusLabel.value = "Toque para falar com a Bruna"
        }
    }

    fun clearConversation() {
        stopAll()
        conversationHistory.clear()
        _lastError.value = null
        _messages.value = listOf(
            ChatMessage(
                isUser = false,
                text = "Conversa limpa! O que você gostaria de fazer agora?"
            )
        )
    }

    fun stopAll() {
        handsFreeSessionActive = false
        consecutiveSilentCycles = 0
        relistenJob?.cancel()
        relistenJob = null
        activeJob?.cancel()
        activeJob = null
        voiceRecognizer.stopListening()
        voicePlayer.stop()
        _phase.value = AssistantPhase.IDLE
        _statusLabel.value = "Toque para falar com a Bruna"
    }

    private fun appendMessage(msg: ChatMessage) {
        _messages.value = (_messages.value + msg).takeLast(50)
    }

    private fun trimHistoryIfNeeded() {
        while (conversationHistory.size > MAX_HISTORY_ENTRIES) {
            conversationHistory.removeAt(0)
            while (conversationHistory.isNotEmpty() && !isPlainUserTextTurn(conversationHistory.first())) {
                conversationHistory.removeAt(0)
            }
        }
    }

    private fun isPlainUserTextTurn(turn: JSONObject): Boolean {
        if (turn.optString("role") != "user") return false
        val parts = turn.optJSONArray("parts") ?: return false
        if (parts.length() == 0) return false
        return parts.optJSONObject(0)?.has("text") == true
    }

    private fun friendlyToolStatus(toolName: String): String = when (toolName) {
        "open_app" -> "Abrindo aplicativo..."
        "open_whatsapp_chat" -> "Abrindo WhatsApp..."
        "make_phone_call" -> "Preparando ligação..."
        "send_sms" -> "Preparando mensagem..."
        "set_alarm" -> "Configurando alarme..."
        "set_timer" -> "Iniciando timer..."
        "open_url_or_search" -> "Pesquisando..."
        "play_music_or_video" -> "Buscando música ou vídeo..."
        "toggle_flashlight" -> "Ajustando lanterna..."
        "adjust_volume" -> "Ajustando volume..."
        "open_system_settings" -> "Abrindo configurações..."
        "get_screen_content" -> "Lendo a tela..."
        "tap_element", "tap_coordinates" -> "Tocando na tela..."
        "type_text" -> "Digitando..."
        "scroll_screen" -> "Rolando a tela..."
        "press_system_button" -> "Navegando..."
        "wait_seconds" -> "Aguardando tela carregar..."
        "set_continuous_listening" -> "Ajustando conversa contínua..."
        "check_app_update" -> "Procurando atualização..."
        "generate_image" -> "Criando sua imagem em 4K..."
        "update_bruna_settings" -> "Atualizando configurações..."
        else -> "Executando ação..."
    }

    companion object {
        private const val MAX_AGENT_STEPS = 10
        private const val MAX_HISTORY_ENTRIES = 12
        private const val MAX_SILENT_RELISTEN_CYCLES = 20
    }
}
