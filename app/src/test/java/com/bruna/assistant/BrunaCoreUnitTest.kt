package com.bruna.assistant

import com.bruna.assistant.actions.AndroidActionExecutor
import com.bruna.assistant.ai.BrunaTools
import com.bruna.assistant.ai.GeminiClient
import com.bruna.assistant.voice.BrunaVoicePlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class BrunaCoreUnitTest {

    @Test
    fun parseGenerateContentResponse_preservesThoughtSignatureAndFunctionCall() {
        val rawJson = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [
                      {
                        "functionCall": {
                          "name": "open_app",
                          "args": { "app_name": "WhatsApp" }
                        },
                        "thoughtSignature": "enc_sig_abc123"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GeminiClient.parseGenerateContentResponse(rawJson)
        assertEquals(1, result.functionCalls.size)
        assertEquals("open_app", result.functionCalls[0].name)
        assertEquals("WhatsApp", result.functionCalls[0].args.getString("app_name"))
        val rawPart = result.rawModelContent.getJSONArray("parts").getJSONObject(0)
        assertEquals("enc_sig_abc123", rawPart.getString("thoughtSignature"))
    }

    @Test
    fun extractWavFromInteractionsResponse_decodesBase64Audio() {
        val sampleBytes = "RIFFtestWAV".toByteArray()
        val encoded = Base64.getEncoder().encodeToString(sampleBytes)
        val rawJson = """
            {
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "audio",
                      "mime_type": "audio/wav",
                      "data": "$encoded"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = GeminiClient.extractWavFromInteractionsResponse(rawJson)
        assertEquals("RIFFtestWAV", String(decoded))
    }

    @Test
    fun toolsSchema_containsDirectAndAccessibilityTools() {
        val tools = BrunaTools.buildToolsJson()
        val decls = tools.getJSONObject(0).getJSONArray("functionDeclarations")
        assertTrue(decls.length() >= 20)
    }

    @Test
    fun actionHelpers_normalizeBrazilianAliasesAndPhones() {
        assertEquals("whatsapp", AndroidActionExecutor.resolveAlias(AndroidActionExecutor.normalize("Zap")))
        assertEquals("configuracoes", AndroidActionExecutor.resolveAlias(AndroidActionExecutor.normalize("Configurações")))
        assertEquals("5511999998888", AndroidActionExecutor.normalizeBrazilianWhatsAppNumber("(11) 99999-8888"))
        assertEquals("5521988887777", AndroidActionExecutor.normalizeBrazilianWhatsAppNumber("+55 21 98888-7777"))
    }

    @Test
    fun speechSanitizer_stripsMarkdownAndUrls() {
        val cleaned = BrunaVoicePlayer.sanitizeForSpeech("**Prontinho!** Veja em https://example.com agora.")
        assertEquals("Prontinho! Veja em agora.", cleaned)
    }

    @Test
    fun parseAudioDeltaFromSseJson_extractsPcmBytes() {
        val pcmSample = byteArrayOf(1, 2, 3, 4)
        val encoded = Base64.getEncoder().encodeToString(pcmSample)
        val sseJson = """{"index":0,"delta":{"type":"audio","data":"$encoded"},"event_type":"step.delta"}"""
        val decoded = GeminiClient.parseAudioDeltaFromSseJson(sseJson)
        assertTrue(decoded != null && decoded.contentEquals(pcmSample))
    }

    @Test
    fun localFastCommandMatcher_matchesSimpleAndSkipsComplex() {
        val openWa = com.bruna.assistant.actions.LocalFastCommandMatcher.match("Abre o WhatsApp")
        assertEquals("open_app", openWa?.toolName)
        assertEquals("whatsapp", openWa?.args?.getString("app_name"))

        val complexWa = com.bruna.assistant.actions.LocalFastCommandMatcher.match("Abre o WhatsApp e manda oi pro João")
        assertEquals(null, complexWa)

        val flash = com.bruna.assistant.actions.LocalFastCommandMatcher.match("Ligar lanterna")
        assertEquals("toggle_flashlight", flash?.toolName)
        assertEquals(true, flash?.args?.getBoolean("enabled"))
    }

    @Test
    fun appUpdater_comparesVersionsAndParsesGitHubRelease() {
        assertTrue(com.bruna.assistant.update.AppUpdater.isNewerVersion("v1.4.0", "1.3.0"))
        assertTrue(com.bruna.assistant.update.AppUpdater.isNewerVersion("v2.0", "1.9.9"))
        assertTrue(!com.bruna.assistant.update.AppUpdater.isNewerVersion("v1.3.0", "1.3.0"))
        assertTrue(!com.bruna.assistant.update.AppUpdater.isNewerVersion("v1.2.0", "1.3.0"))

        val releaseJson = """
            {
              "tag_name": "v1.4.0",
              "name": "Bruna v1.4.0",
              "body": "Melhorias de voz",
              "assets": [
                {
                  "name": "Bruna-Assistente-v1.4.0.apk",
                  "size": 17000000,
                  "browser_download_url": "https://github.com/eddysillvaa007-beep/bruna-assistant/releases/download/v1.4.0/Bruna-Assistente-v1.4.0.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = com.bruna.assistant.update.AppUpdater.parseReleaseJson(releaseJson)
        assertEquals("v1.4.0", parsed?.versionTag)
        assertEquals(17000000L, parsed?.apkSizeBytes)
        assertTrue(parsed?.apkDownloadUrl?.endsWith(".apk") == true)

        val manifestJson = """
            {
              "version": "1.4.0",
              "notes": "Voz mais rápida",
              "apkUrl": "https://github.com/eddysillvaa007-beep/bruna-assistant/raw/releases/Bruna-Assistente-v1.4.0.apk",
              "sizeBytes": 17500000
            }
        """.trimIndent()
        val parsedManifest = com.bruna.assistant.update.AppUpdater.parseReleaseJson(manifestJson)
        assertEquals("v1.4.0", parsedManifest?.versionTag)
        assertEquals(17500000L, parsedManifest?.apkSizeBytes)
    }

    @Test
    fun parseGeneratedImageResponse_decodesInlineImageData() {
        val sampleImg = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        val encoded = Base64.getEncoder().encodeToString(sampleImg)
        val rawJson = """
            {
              "candidates": [
                {
                  "content": {
                    "role": "model",
                    "parts": [
                      { "text": "Aqui está sua imagem!" },
                      {
                        "inlineData": {
                          "mimeType": "image/png",
                          "data": "$encoded"
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = GeminiClient.parseGeneratedImageResponse(rawJson)
        assertEquals("image/png", parsed.mimeType)
        assertTrue(parsed.bytes.contentEquals(sampleImg))
        assertEquals("Aqui está sua imagem!", parsed.caption)
    }

    @Test
    fun buildPollinationsUrl_respectsAspectRatioAndEncodesPrompt() {
        val url = GeminiClient.buildPollinationsUrl("gato astronauta", "9:16", 42L)
        assertTrue(url.startsWith("https://image.pollinations.ai/prompt/gato%20astronauta"))
        assertTrue(url.contains("width=576&height=1024"))
        assertTrue(url.contains("seed=42"))
    }

    @Test
    fun enhanceRealisticPrompt_adds4kPhotoCuesUnlessNonPhotoStyle() {
        val enhanced = GeminiClient.enhanceRealisticPrompt("carro esportivo vermelho na chuva")
        assertTrue(enhanced.contains("4K"))
        assertTrue(enhanced.contains("ultra-realistic"))

        val anime = GeminiClient.enhanceRealisticPrompt("samurai em estilo anime")
        assertEquals("samurai em estilo anime", anime)
    }
}
