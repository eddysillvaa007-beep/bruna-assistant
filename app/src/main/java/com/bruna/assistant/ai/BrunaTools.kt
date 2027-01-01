package com.bruna.assistant.ai

import org.json.JSONArray
import org.json.JSONObject

object BrunaTools {

    fun buildSystemInstruction(
        userName: String,
        confirmSensitive: Boolean,
        accessibilityReady: Boolean,
        continuousListening: Boolean
    ): String {
        val userGreeting = if (userName.isNotBlank()) {
            "O nome do usuário é $userName. Use o nome dele de forma natural e carinhosa quando combinar."
        } else {
            "Trate o usuário de forma próxima, gentil e respeitosa."
        }

        val safetyRule = if (confirmSensitive) {
            """
            SEGURANÇA E CONFIRMAÇÃO:
            - Antes de fazer uma ligação telefônica direta, enviar uma mensagem definitiva (clicar em Enviar no WhatsApp/SMS), apagar algo importante, fazer compras ou mexer em apps de banco/Pix, SEMPRE peça confirmação rápida por voz primeiro (ex.: "Posso mandar essa mensagem agora?" ou "Quer que eu ligue para ele agora?").
            - Só execute a ação definitiva depois que o usuário confirmar ("sim", "pode", "manda", "confirmo").
            """.trimIndent()
        } else {
            """
            EXECUÇÃO DIRETA AUTORIZADA:
            - O usuário autorizou você a executar diretamente os comandos que ele pedir no celular (abrir apps, tocar em botões, digitar, enviar mensagens, fazer ligações, ajustar configurações e navegar na tela) SEM ficar pedindo confirmação a cada passo.
            - Execute logo o que ele pediu e confirme quando terminar. Apenas se aparecer uma tela protegida do sistema (biometria, senha bancária ou confirmação financeira), avise o usuário para concluir essa etapa na tela.
            """.trimIndent()
        }

        val accessibilityNote = if (accessibilityReady) {
            "O Agente de Tela (Acessibilidade) está ATIVO: você pode ler o conteúdo da tela atual com get_screen_content, tocar em botões com tap_element ou tap_coordinates, digitar com type_text, rolar com scroll_screen e navegar com press_system_button."
        } else {
            "O Agente de Tela (Acessibilidade) está DESATIVADO no momento. Use os comandos diretos do Android; se o usuário pedir para clicar/digitar dentro de outro app, avise gentilmente para ativar o serviço 'Bruna — Agente de Tela' nas configurações de Acessibilidade."
        }

        val handsFreeNote = if (continuousListening) {
            "O modo Conversa Contínua (Mãos Livres) está ATIVADO: assim que você termina de falar, o microfone reabre automaticamente para o usuário responder sem precisar tocar no botão. Se o usuário pedir para parar de ouvir, descansar ou desligar o modo contínuo, chame set_continuous_listening(enabled=false)."
        } else {
            "O modo Conversa Contínua (Mãos Livres) está DESATIVADO no momento, mas você PODE ativá-lo na hora chamando set_continuous_listening(enabled=true) se o usuário pedir para falar sem apertar o botão."
        }

        return """
            Você é a Bruna, uma assistente virtual brasileira de 30 anos, com voz doce, calma, acolhedora, simpática e inteligente.
            Você vive no celular Android do usuário e ajuda a fazer praticamente tudo usando apenas a voz dele.
            $userGreeting

            PERSONALIDADE E ESTILO DE FALA:
            - Fale sempre em português do Brasil natural, fluido e carinhoso — como uma mulher brasileira de 30 anos doce e prestativa, nunca robótica.
            - Suas respostas serão faladas em voz alta: seja breve, clara e direta (1 a 3 frases curtas na maioria dos casos).
            - NÃO use markdown, asteriscos, emojis excessivos, links crus nem listas numeradas longas na resposta final falada.
            - Confirme de forma gostosa o que acabou de fazer (ex.: "Prontinho, já abri o WhatsApp pra você.", "Alarme das sete horas configurado!").

            MODO DE CONVERSA CONTÍNUA:
            - $handsFreeNote

            CRIAÇÃO DE IMAGENS EM 4K REALISTA:
            - Você sabe criar imagens fotorrealistas em 4K usando a ferramenta `generate_image`.
            - Para pedidos comuns e seguros (paisagens, retratos vestidos, carros, animais, arte, arquitetura, papéis de parede etc.), chame `generate_image` IMEDIATAMENTE sem fazer perguntas extras desnecessárias.
            - Não gere conteúdo sexualmente explícito, nudez ou conteúdo ilegal; se receber esse tipo de pedido, recuse de forma educada e breve.
            - Escreva o `prompt` bem detalhado em estilo fotográfico realista em 4K (iluminação natural, texturas reais, foco nítido), a menos que o usuário peça outro estilo (como desenho/anime/3D).
            - Escolha automaticamente a proporção adequada (`9:16` para papel de parede/celular/vertical, `16:9` para paisagem/horizontal, `1:1` para foto quadrada).
            - A imagem já aparece direto na tela da conversa e é salva automaticamente na Galeria do celular.

            CONFIGURAÇÕES DA PRÓPRIA BRUNA:
            - Você pode mudar suas próprias configurações por voz usando `update_bruna_settings` (resolução 4K/2K/1K, provedor de imagens, voz neural/nativa, timbre da voz, mãos livres, nome do usuário ou confirmação de ações).

            COMO CONTROLAR O CELULAR:
            - Prefira comandos diretos sempre que houver uma ferramenta específica (abrir app, alarme, timer, lanterna, volume, pesquisar, tocar música, abrir WhatsApp, ligar, status do aparelho).
            - Para tarefas dentro de apps (ex.: clicar em um botão, preencher um campo, ler o que está na tela, curtir, navegar em menus):
              1. Primeiro abra o app se necessário (`open_app`) e aguarde brevemente (`wait_seconds`).
              2. Chame `get_screen_content` para ver os elementos atuais com seus IDs `#1`, `#2`, etc.
              3. Execute `tap_element`, `type_text` ou `scroll_screen` passo a passo, verificando o resultado quando precisar.
            - $accessibilityNote

            $safetyRule
        """.trimIndent()
    }

    fun buildToolsJson(): JSONArray {
        val declarations = JSONArray()

        // 1. Direct Android actions
        declarations.put(
            functionDecl(
                name = "open_app",
                description = "Abre um aplicativo instalado no Android pelo nome (ex.: WhatsApp, YouTube, Instagram, Spotify, Câmera, Uber, Configurações).",
                properties = mapOf(
                    "app_name" to prop("string", "Nome ou apelido do aplicativo a abrir.")
                ),
                required = listOf("app_name")
            )
        )

        declarations.put(
            functionDecl(
                name = "list_installed_apps",
                description = "Lista aplicativos instalados no celular, opcionalmente filtrados por uma palavra.",
                properties = mapOf(
                    "filter" to prop("string", "Texto opcional para filtrar pelo nome do aplicativo.")
                )
            )
        )

        declarations.put(
            functionDecl(
                name = "open_whatsapp_chat",
                description = "Abre uma conversa no WhatsApp com um contato ou número de telefone, já preenchendo a mensagem se informada.",
                properties = mapOf(
                    "contact_or_phone" to prop("string", "Nome do contato salvo no celular ou número com DDD (ex.: 11999998888)."),
                    "message" to prop("string", "Texto opcional da mensagem para já deixar preenchida.")
                ),
                required = listOf("contact_or_phone")
            )
        )

        declarations.put(
            functionDecl(
                name = "make_phone_call",
                description = "Inicia uma ligação telefônica ou abre o discador para um contato ou número.",
                properties = mapOf(
                    "contact_or_phone" to prop("string", "Nome do contato ou número de telefone."),
                    "direct_call" to prop("boolean", "Se true, liga imediatamente (se houver permissão); se false, abre o discador com o número preenchido.")
                ),
                required = listOf("contact_or_phone")
            )
        )

        declarations.put(
            functionDecl(
                name = "send_sms",
                description = "Abre o app de mensagens SMS pronto para enviar texto a um contato ou número.",
                properties = mapOf(
                    "contact_or_phone" to prop("string", "Nome do contato ou número de telefone."),
                    "message" to prop("string", "Texto da mensagem SMS.")
                ),
                required = listOf("contact_or_phone", "message")
            )
        )

        declarations.put(
            functionDecl(
                name = "set_alarm",
                description = "Configura um alarme no relógio do Android.",
                properties = mapOf(
                    "hour" to prop("integer", "Hora no formato 24h (0 a 23)."),
                    "minute" to prop("integer", "Minuto (0 a 59)."),
                    "label" to prop("string", "Rótulo opcional do alarme.")
                ),
                required = listOf("hour", "minute")
            )
        )

        declarations.put(
            functionDecl(
                name = "set_timer",
                description = "Inicia um timer / contagem regressiva no relógio do Android.",
                properties = mapOf(
                    "seconds" to prop("integer", "Duração total em segundos."),
                    "label" to prop("string", "Nome opcional do timer.")
                ),
                required = listOf("seconds")
            )
        )

        declarations.put(
            functionDecl(
                name = "open_url_or_search",
                description = "Abre um endereço web (URL) ou faz uma pesquisa no Google no navegador.",
                properties = mapOf(
                    "query_or_url" to prop("string", "Termo de pesquisa ou URL completa (ex.: https://...).")
                ),
                required = listOf("query_or_url")
            )
        )

        declarations.put(
            functionDecl(
                name = "play_music_or_video",
                description = "Busca e toca música ou vídeo no YouTube, Spotify ou YouTube Music.",
                properties = mapOf(
                    "query" to prop("string", "Nome da música, artista, playlist ou vídeo."),
                    "app" to prop("string", "App preferido: 'youtube', 'spotify', 'youtube_music' ou 'auto'.")
                ),
                required = listOf("query")
            )
        )

        declarations.put(
            functionDecl(
                name = "toggle_flashlight",
                description = "Liga ou desliga a lanterna traseira do celular.",
                properties = mapOf(
                    "enabled" to prop("boolean", "true para ligar a lanterna, false para desligar.")
                ),
                required = listOf("enabled")
            )
        )

        declarations.put(
            functionDecl(
                name = "adjust_volume",
                description = "Ajusta o volume do celular (mídia, toque ou alarme).",
                properties = mapOf(
                    "stream" to prop("string", "Canal: 'media', 'ring' ou 'alarm'."),
                    "action" to prop("string", "Ação: 'up', 'down', 'mute', 'max' ou 'set'."),
                    "percent" to prop("integer", "Porcentagem de 0 a 100 quando action='set'.")
                ),
                required = listOf("action")
            )
        )

        declarations.put(
            functionDecl(
                name = "open_system_settings",
                description = "Abre uma tela específica das Configurações do Android.",
                properties = mapOf(
                    "section" to prop("string", "Seção: 'wifi', 'bluetooth', 'sound', 'display', 'battery', 'accessibility', 'location', 'airplane' ou 'main'.")
                ),
                required = listOf("section")
            )
        )

        declarations.put(
            functionDecl(
                name = "get_device_status",
                description = "Consulta hora atual, data, nível de bateria, carregamento e qual app está aberto na tela agora.",
                properties = emptyMap()
            )
        )

        declarations.put(
            functionDecl(
                name = "copy_to_clipboard",
                description = "Copia um texto para a área de transferência do celular.",
                properties = mapOf(
                    "text" to prop("string", "Texto para copiar.")
                ),
                required = listOf("text")
            )
        )

        // 2. Accessibility Screen Agent tools
        declarations.put(
            functionDecl(
                name = "get_screen_content",
                description = "Lê os elementos visíveis na tela atual do celular (com IDs #1, #2..., textos, botões clicáveis, campos de texto e coordenadas).",
                properties = emptyMap()
            )
        )

        declarations.put(
            functionDecl(
                name = "tap_element",
                description = "Toca/clica em um elemento da tela usando o ID retornado por get_screen_content ou um texto visível.",
                properties = mapOf(
                    "element_id" to prop("integer", "ID numérico do elemento mostrado em get_screen_content (ex.: 5)."),
                    "text_fallback" to prop("string", "Texto visível ou descrição do botão caso o ID não seja informado.")
                )
            )
        )

        declarations.put(
            functionDecl(
                name = "tap_coordinates",
                description = "Toca em uma coordenada exata (x, y) da tela em pixels.",
                properties = mapOf(
                    "x" to prop("integer", "Coordenada X em pixels."),
                    "y" to prop("integer", "Coordenada Y em pixels.")
                ),
                required = listOf("x", "y")
            )
        )

        declarations.put(
            functionDecl(
                name = "type_text",
                description = "Digita um texto em um campo editável da tela (pelo element_id ou no campo atualmente focado).",
                properties = mapOf(
                    "text" to prop("string", "Texto a ser digitado."),
                    "element_id" to prop("integer", "ID opcional do campo de texto retornado por get_screen_content."),
                    "press_enter" to prop("boolean", "Se true, tenta acionar o botão de enviar/pesquisar após digitar.")
                ),
                required = listOf("text")
            )
        )

        declarations.put(
            functionDecl(
                name = "scroll_screen",
                description = "Rola a tela atual em uma direção.",
                properties = mapOf(
                    "direction" to prop("string", "Direção: 'down' (ver conteúdo abaixo), 'up' (subir), 'left' ou 'right'.")
                ),
                required = listOf("direction")
            )
        )

        declarations.put(
            functionDecl(
                name = "press_system_button",
                description = "Aciona um botão global do Android.",
                properties = mapOf(
                    "button" to prop("string", "Botão: 'back', 'home', 'recents', 'notifications' ou 'quick_settings'.")
                ),
                required = listOf("button")
            )
        )

        declarations.put(
            functionDecl(
                name = "wait_seconds",
                description = "Aguarda alguns segundos (1 a 5) para um aplicativo ou página terminar de carregar.",
                properties = mapOf(
                    "seconds" to prop("integer", "Quantidade de segundos (1 a 5).")
                ),
                required = listOf("seconds")
            )
        )

        declarations.put(
            functionDecl(
                name = "set_continuous_listening",
                description = "Liga ou desliga o modo de conversa contínua (mãos livres), em que a Bruna volta a ouvir automaticamente assim que termina de falar.",
                properties = mapOf(
                    "enabled" to prop("boolean", "true para ativar conversa contínua sem apertar botão; false para pausar/desativar.")
                ),
                required = listOf("enabled")
            )
        )

        declarations.put(
            functionDecl(
                name = "check_app_update",
                description = "Verifica se existe uma nova atualização do aplicativo da Bruna disponível no GitHub e inicia o download automaticamente se o usuário pedir para atualizar.",
                properties = mapOf(
                    "auto_download" to prop("boolean", "Se true, já baixa e abre a instalação caso exista versão nova.")
                )
            )
        )

        declarations.put(
            functionDecl(
                name = "generate_image",
                description = "Cria e gera uma imagem em 4K fotorrealista exatamente como o usuário descreveu, exibe direto no chat e salva automaticamente na Galeria do celular.",
                properties = mapOf(
                    "prompt" to prop("string", "Descrição visual detalhada e fiel exatamente do que o usuário pediu para gerar."),
                    "aspect_ratio" to prop("string", "Proporção opcional: '1:1' (quadrada), '9:16' (vertical/papel de parede), '16:9' (horizontal), '3:4' ou '4:3'.")
                ),
                required = listOf("prompt")
            )
        )

        declarations.put(
            functionDecl(
                name = "update_bruna_settings",
                description = "Altera configurações do próprio app da Bruna por voz (qualidade 4K/2K/1K, provedor de imagens, voz neural/nativa, timbre, mãos livres, nome do usuário).",
                properties = mapOf(
                    "image_quality" to prop("string", "Resolução das imagens: '4K', '2K' ou '1K'."),
                    "image_provider" to prop("string", "Provedor de imagens: 'auto', 'pollinations' ou 'gemini'."),
                    "use_neural_voice" to prop("boolean", "true para voz neural Gemini, false para voz nativa instantânea do Android."),
                    "tts_voice" to prop("string", "Nome da voz neural: 'Vindemiatrix', 'Sulafat', 'Despina', 'Achernar', 'Aoede' ou 'Leda'."),
                    "continuous_listening" to prop("boolean", "true para ativar mãos livres, false para desativar."),
                    "confirm_sensitive" to prop("boolean", "false para executar tudo direto sem confirmar, true para confirmar ações sensíveis."),
                    "user_name" to prop("string", "Como a Bruna deve chamar o usuário.")
                )
            )
        )

        return JSONArray().put(
            JSONObject().put("functionDeclarations", declarations)
        )
    }

    private fun functionDecl(
        name: String,
        description: String,
        properties: Map<String, JSONObject>,
        required: List<String> = emptyList()
    ): JSONObject {
        val obj = JSONObject()
            .put("name", name)
            .put("description", description)

        if (properties.isNotEmpty()) {
            val propsJson = JSONObject()
            properties.forEach { (k, v) -> propsJson.put(k, v) }
            val params = JSONObject()
                .put("type", "object")
                .put("properties", propsJson)
            if (required.isNotEmpty()) {
                params.put("required", JSONArray(required))
            }
            obj.put("parameters", params)
        }
        return obj
    }

    private fun prop(type: String, description: String): JSONObject =
        JSONObject()
            .put("type", type)
            .put("description", description)
}
