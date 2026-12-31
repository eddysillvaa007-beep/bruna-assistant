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

class GeminiApiException(val statusCode: Int, message: String) : IOException(message)

class GeminiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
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
        val url = "$BASE_URL/models/$model:generateContent"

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
            parseGenerateContentResponse(bodyString)
        }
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
