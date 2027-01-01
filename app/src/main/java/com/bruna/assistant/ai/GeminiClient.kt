package com.bruna.assistant.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class GeminiFunctionCall(
    val name: String,
    val args: JSONObject
)

data class GeminiTurnResult(
    val rawModelContent: JSONObject,
    val text: String,
    val functionCalls: List<GeminiFunctionCall>
)

data class GeneratedImageResult(
    val bytes: ByteArray,
    val mimeType: String,
    val caption: String
)

class GeminiApiException(val statusCode: Int, message: String) : IOException(message)

class GeminiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun generateTurn(
        apiKey: String,
        model: String,
        systemInstruction: String,
        contents: List<JSONObject>,
        tools: JSONArray
    ): GeminiTurnResult = withContext(Dispatchers.IO) {
        val modelsToTry = listOf(
            model.trim().ifBlank { "gemini-3.5-flash-lite" },
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-helium"
        ).distinct()

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            val contentsArray = JSONArray()
            contents.forEach { contentsArray.put(it) }
            put("contents", contentsArray)
            put("tools", tools)
            put(
                "generationConfig",
                JSONObject().put("maxOutputTokens", 300)
            )
        }
        val bodyStr = payload.toString()

        var lastError: Exception? = null
        for (attempt in 0..1) {
            for (modelId in modelsToTry) {
                val url = "$BASE_URL/models/$modelId:generateContent"
                val request = Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", apiKey.trim())
                    .header("Content-Type", "application/json")
                    .post(bodyStr.toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val bodyString = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val err = GeminiApiException(response.code, extractApiError(bodyString, response.code))
                        // Auto-fallback to next model on rate-limit, overload (503), or unavailable (404)
                        if (response.code == 429 || response.code == 503 || response.code == 404) {
                            lastError = err
                            return@use
                        }
                        throw err
                    }
                    return@withContext parseGenerateContentResponse(bodyString)
                }
            }
            if (attempt == 0) {
                kotlinx.coroutines.delay(900L)
            }
        }
        throw (lastError ?: IOException("Os servidores da IA estão bem ocupados agora. Tente novamente em alguns segundos!"))
    }

    /**
     * Streams raw 24kHz 16-bit mono PCM audio chunks in real time from Gemini 3.8 TTS
     * via SSE (`stream: true`), invoking [onPcmChunk] as soon as each audio chunk arrives.
     * Returns total PCM bytes received.
     */
    suspend fun streamNeuralSpeech(
        apiKey: String,
        model: String,
        voiceName: String,
        text: String,
        style: String = DEFAULT_BRUNA_TTS_STYLE,
        onPcmChunk: (ByteArray) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val url = "$BASE_URL/interactions"
        val payload = buildTtsPayload(
            model = model,
            voiceName = voiceName,
            text = text,
            style = style,
            mimeType = "audio/l16",
            stream = true
        )

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        var totalBytes = 0
        val call = httpClient.newCall(request)
        call.execute().use { response ->
            if (!response.isSuccessful) {
                val bodyString = response.body?.string().orEmpty()
                throw GeminiApiException(response.code, extractApiError(bodyString, response.code))
            }
            val source = response.body?.source()
                ?: throw IOException("Resposta de streaming de voz vazia.")

            while (!source.exhausted()) {
                coroutineContext.ensureActive()
                val line = source.readUtf8Line() ?: break
                val trimmed = line.trim()
                if (!trimmed.startsWith("data:")) continue
                val jsonPayload = trimmed.removePrefix("data:").trim()
                if (jsonPayload.isEmpty() || jsonPayload == "[DONE]") continue

                val pcm = parseAudioDeltaFromSseJson(jsonPayload)
                if (pcm != null && pcm.isNotEmpty()) {
                    totalBytes += pcm.size
                    onPcmChunk(pcm)
                }
            }
        }
        if (totalBytes == 0) {
            throw IOException("Nenhum áudio retornado no streaming TTS.")
        }
        totalBytes
    }

    /**
     * Unary fallback: returns complete WAV audio bytes from Gemini 3.8 TTS.
     */
    suspend fun synthesizeNeuralSpeech(
        apiKey: String,
        model: String,
        voiceName: String,
        text: String,
        style: String = DEFAULT_BRUNA_TTS_STYLE
    ): ByteArray = withContext(Dispatchers.IO) {
        val url = "$BASE_URL/interactions"
        val payload = buildTtsPayload(
            model = model,
            voiceName = voiceName,
            text = text,
            style = style,
            mimeType = "audio/wav",
            stream = false
        )

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val friendlyError = extractApiError(bodyString, response.code)
                throw GeminiApiException(response.code, friendlyError)
            }
            extractWavFromInteractionsResponse(bodyString)
        }
    }

    /**
     * Generates photorealistic images up to 4K with maximum availability:
     * - provider="auto": tries Nano Banana 3 (4K/2K/1K) and up to 4 Gemini image models,
     *   then seamlessly falls back to Pollinations Free Classic if Gemini hits quota/errors.
     */
    suspend fun generateImage(
        apiKey: String,
        preferredModel: String,
        prompt: String,
        aspectRatio: String = "1:1",
        provider: String = "auto",
        imageQuality: String = "4K"
    ): GeneratedImageResult = withContext(Dispatchers.IO) {
        val enhancedPrompt = enhanceRealisticPrompt(prompt)

        if (provider.equals("pollinations", ignoreCase = true)) {
            return@withContext generatePollinationsImage(enhancedPrompt, aspectRatio)
        }

        val candidatesToTry = listOf(
            preferredModel.trim().ifBlank { "gemini-nano-banana-3" },
            "gemini-nano-banana-3",
            "gemini-3.1-flash-image",
            "gemini-3.1-flash-lite-image",
            "gemini-2.5-flash-image"
        ).distinct()

        var lastError: Exception? = null
        val allowedRatios = setOf("1:1", "9:16", "16:9", "3:4", "4:3")
        val normalizedRatio = aspectRatio.trim().takeIf { it in allowedRatios }
        val allowedSizes = setOf("4K", "2K", "1K")
        val normalizedSize = imageQuality.trim().uppercase().takeIf { it in allowedSizes } ?: "4K"

        if (apiKey.isNotBlank()) {
            for (modelId in candidatesToTry) {
                val supportsImageSize = modelId.contains("nano-banana", ignoreCase = true) ||
                    modelId.contains("3.1-flash-image", ignoreCase = true)
                val sizeAttempts = if (supportsImageSize) listOf(normalizedSize, null) else listOf(null)

                for (sizeAttempt in sizeAttempts) {
                    val url = "$BASE_URL/models/$modelId:generateContent"
                    val imageConfig = JSONObject()
                    if (normalizedRatio != null) {
                        imageConfig.put("aspectRatio", normalizedRatio)
                    }
                    if (sizeAttempt != null) {
                        imageConfig.put("imageSize", sizeAttempt)
                    }

                    val genConfig = JSONObject().put(
                        "responseModalities",
                        JSONArray().put("IMAGE").put("TEXT")
                    )
                    if (imageConfig.length() > 0) {
                        genConfig.put("imageConfig", imageConfig)
                    }

                    val payload = JSONObject()
                        .put(
                            "contents",
                            JSONArray().put(
                                JSONObject()
                                    .put("role", "user")
                                    .put("parts", JSONArray().put(JSONObject().put("text", enhancedPrompt)))
                            )
                        )
                        .put("generationConfig", genConfig)

                    val request = Request.Builder()
                        .url(url)
                        .header("x-goog-api-key", apiKey.trim())
                        .header("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()

                    try {
                        httpClient.newCall(request).execute().use { response ->
                            val bodyString = response.body?.string().orEmpty()
                            if (!response.isSuccessful) {
                                lastError = GeminiApiException(
                                    response.code,
                                    extractApiError(bodyString, response.code)
                                )
                                // If 400 was caused by imageSize on this model, retry same model without imageSize; otherwise move to next model
                                if (response.code == 400 && sizeAttempt != null) {
                                    return@use
                                }
                                return@use
                            }
                            return@withContext parseGeneratedImageResponse(bodyString)
                        }
                    } catch (e: Exception) {
                        lastError = e
                    }
                    // If the error wasn't a 400 on imageSize, move directly to the next model
                    val apiErr = lastError as? GeminiApiException
                    if (apiErr == null || apiErr.statusCode != 400) break
                }
            }
        }

        // Seamless free fallback when Gemini image quota is exhausted or unavailable
        if (!provider.equals("gemini", ignoreCase = true)) {
            try {
                return@withContext generatePollinationsImage(enhancedPrompt, aspectRatio)
            } catch (pollinationsErr: Exception) {
                lastError = pollinationsErr
            }
        }

        throw (lastError ?: IOException("Não foi possível gerar a imagem agora."))
    }

    private suspend fun generatePollinationsImage(
        prompt: String,
        aspectRatio: String
    ): GeneratedImageResult = withContext(Dispatchers.IO) {
        val url = buildPollinationsUrl(prompt, aspectRatio, System.currentTimeMillis() % 1_000_000)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BrunaAssistant/1.5")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw GeminiApiException(
                    response.code,
                    if (response.code == 402 || response.code == 429) {
                        "O servidor gratuito de imagens pede ~45 segundos entre uma imagem e outra. Tente de novo em instantes!"
                    } else {
                        "Servidor gratuito de imagens ocupado (HTTP ${response.code})."
                    }
                )
            }
            val mime = response.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
            val bytes = response.body?.bytes()
                ?: throw IOException("Imagem vazia retornada pelo servidor.")
            if (bytes.size < 1024 || (!mime.startsWith("image/", ignoreCase = true) && mime.isNotBlank())) {
                throw IOException("O servidor gratuito não retornou uma imagem válida agora.")
            }
            GeneratedImageResult(
                bytes = bytes,
                mimeType = mime.ifBlank { "image/jpeg" },
                caption = "Gerada via Pollinations gratuito"
            )
        }
    }

    private fun buildTtsPayload(
        model: String,
        voiceName: String,
        text: String,
        style: String,
        mimeType: String,
        stream: Boolean
    ): JSONObject {
        val textPart = JSONObject()
            .put("type", "text")
            .put("text", text)
            .put(
                "annotations",
                JSONArray().put(
                    JSONObject()
                        .put("type", "speech_metadata")
                        .put("style", style)
                )
            )

        val responseFormat = JSONObject()
            .put("type", "audio")
            .put("mime_type", mimeType)
        if (mimeType == "audio/l16") {
            responseFormat.put("sample_rate", TTS_SAMPLE_RATE)
        }

        return JSONObject()
            .put("model", model)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("type", "user_input")
                        .put("content", JSONArray().put(textPart))
                )
            )
            .put("response_format", responseFormat)
            .put(
                "generation_config",
                JSONObject().put(
                    "speech_config",
                    JSONArray().put(
                        JSONObject().put("voice", voiceName)
                    )
                )
            )
            .apply {
                if (stream) put("stream", true)
            }
    }

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val TTS_SAMPLE_RATE = 24000
        const val DEFAULT_BRUNA_TTS_STYLE =
            "sweet, warm, gentle Brazilian Portuguese female voice in her 30s, natural conversational pace"

        internal fun parseAudioDeltaFromSseJson(rawJson: String): ByteArray? {
            return try {
                val obj = JSONObject(rawJson)
                if (obj.optString("event_type") != "step.delta") return null
                val delta = obj.optJSONObject("delta") ?: return null
                if (delta.optString("type") != "audio") return null
                val data = delta.optString("data", "")
                if (data.isBlank()) null else Base64.getDecoder().decode(data)
            } catch (_: Exception) {
                null
            }
        }

        internal fun parseGenerateContentResponse(rawJson: String): GeminiTurnResult {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates")
                ?: throw IOException("A API Gemini não retornou respostas.")
            if (candidates.length() == 0) {
                throw IOException("Nenhuma resposta gerada pela IA.")
            }

            val firstCandidate = candidates.getJSONObject(0)
            // Keep raw model content object intact so thoughtSignature fields are preserved!
            val content = firstCandidate.optJSONObject("content")
                ?: JSONObject().put("role", "model").put("parts", JSONArray())

            if (!content.has("role")) {
                content.put("role", "model")
            }

            val parts = content.optJSONArray("parts") ?: JSONArray()
            val textParts = mutableListOf<String>()
            val calls = mutableListOf<GeminiFunctionCall>()

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) {
                    continue
                }
                val text = part.optString("text", "")
                if (text.isNotBlank()) {
                    textParts.add(text)
                }
                val fnCall = part.optJSONObject("functionCall")
                if (fnCall != null) {
                    val name = fnCall.optString("name", "")
                    val args = fnCall.optJSONObject("args") ?: JSONObject()
                    if (name.isNotBlank()) {
                        calls.add(GeminiFunctionCall(name = name, args = args))
                    }
                }
            }

            return GeminiTurnResult(
                rawModelContent = content,
                text = textParts.joinToString("\n").trim(),
                functionCalls = calls
            )
        }

        internal fun extractWavFromInteractionsResponse(rawJson: String): ByteArray {
            val root = JSONObject(rawJson)
            val steps = root.optJSONArray("steps") ?: JSONArray()
            var base64Audio: String? = null

            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") == "model_output") {
                    val content = step.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val item = content.optJSONObject(j) ?: continue
                        if (item.optString("type") == "audio") {
                            val data = item.optString("data", "")
                            if (data.isNotBlank()) {
                                base64Audio = data
                            }
                        }
                    }
                }
            }

            val encoded = base64Audio
                ?: throw IOException("A API de voz Gemini não retornou áudio.")
            return Base64.getDecoder().decode(encoded)
        }

        internal fun parseGeneratedImageResponse(rawJson: String): GeneratedImageResult {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates")
                ?: throw IOException("A API de imagens não retornou candidatos.")
            if (candidates.length() == 0) {
                throw IOException("Nenhuma imagem foi gerada para esse pedido.")
            }

            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: JSONArray()

            var imageBytes: ByteArray? = null
            var mimeType = "image/png"
            val textParts = mutableListOf<String>()

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.optString("text", "")
                if (text.isNotBlank()) textParts.add(text)

                val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                if (inline != null) {
                    val b64 = inline.optString("data", "")
                    if (b64.isNotBlank()) {
                        mimeType = inline.optString("mimeType", inline.optString("mime_type", "image/png"))
                        imageBytes = Base64.getDecoder().decode(b64)
                    }
                }
            }

            val bytes = imageBytes
                ?: throw IOException(
                    textParts.firstOrNull()?.takeIf { it.isNotBlank() }
                        ?: "O modelo não devolveu uma imagem para esse pedido."
                )
            return GeneratedImageResult(
                bytes = bytes,
                mimeType = mimeType,
                caption = textParts.joinToString(" ").trim()
            )
        }

        internal fun enhanceRealisticPrompt(rawPrompt: String): String {
            val trimmed = rawPrompt.trim()
            val lower = trimmed.lowercase()
            val nonPhotoStyle = listOf("anime", "cartoon", "desenho", "pixel", "aquarela", "quadrinho", "ilustra", "3d", "logo")
            val alreadyStyled = nonPhotoStyle.any { lower.contains(it) } ||
                lower.contains("4k") || lower.contains("realista") || lower.contains("photorealistic")
            return if (alreadyStyled) {
                trimmed
            } else {
                "$trimmed, ultra-realistic 4K photography, natural cinematic lighting, lifelike textures, sharp DSLR focus, high dynamic range"
            }
        }

        internal fun buildPollinationsUrl(prompt: String, aspectRatio: String, seed: Long): String {
            val (w, h) = when (aspectRatio.trim()) {
                "9:16" -> 576 to 1024
                "16:9" -> 1024 to 576
                "3:4" -> 640 to 854
                "4:3" -> 854 to 640
                else -> 768 to 768
            }
            val encoded = java.net.URLEncoder.encode(prompt.trim().take(400), "UTF-8").replace("+", "%20")
            return "https://image.pollinations.ai/prompt/$encoded?width=$w&height=$h&seed=$seed&nologo=true"
        }

        internal fun extractApiError(bodyString: String, code: Int): String {
            return try {
                val json = JSONObject(bodyString)
                val msg = json.optJSONObject("error")?.optString("message").orEmpty()
                if (msg.isNotBlank()) "Erro Gemini ($code): $msg" else "Erro HTTP $code na API Gemini"
            } catch (_: Exception) {
                "Erro HTTP $code na API Gemini"
            }
        }
    }
}
