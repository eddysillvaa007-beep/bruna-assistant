# Bruna — Assistente Virtual por Voz para Android

**Bruna** é uma assistente virtual brasileira de 30 anos, com voz doce, natural e acolhedora, feita para controlar o seu celular Android por comando de voz — combinando **comandos diretos do sistema** com um **Agente de Tela (Serviço de Acessibilidade)** que consegue ler a tela, tocar em botões, digitar e navegar dentro de outros aplicativos.

## O que a Bruna consegue fazer

### 1. Comandos diretos no Android
- Abrir qualquer aplicativo instalado (incluindo apelidos como "zap", "insta", "configurações")
- Abrir conversas no **WhatsApp** com mensagem preenchida
- Fazer **ligações** e abrir **SMS** buscando nos seus contatos
- Configurar **alarmes** e **timers**
- Pesquisar no **Google** ou abrir sites
- Buscar e tocar músicas/vídeos no **Spotify**, **YouTube** e **YouTube Music**
- Ligar/desligar a **lanterna**, ajustar **volume**, consultar **hora/data/bateria** e abrir **Configurações** (Wi-Fi, Bluetooth, Tela, etc.)

### 2. Agente de Tela (Serviço de Acessibilidade)
- Lê os elementos visíveis na tela atual de qualquer aplicativo
- Toca em botões por nome ou coordenada
- Digita textos em campos de busca e formulários
- Rola a tela (cima, baixo, esquerda, direita) e aciona Voltar, Início, Recentes e Notificações
- Executa tarefas em vários passos automaticamente (ex.: abrir um app, buscar algo e tocar no resultado)
- **Proteção de segurança:** pede confirmação por voz antes de ações definitivas (ligações, envio de mensagens, exclusões, apps sensíveis)

### 3. Voz doce da Bruna
- **Voz Neural Gemini 3.8 Flash-Lite TTS** com presets femininos doces e naturais (`Vindemiatrix`, `Sulafat`, `Despina`, `Achernar`, `Aoede`, `Leda`) ou ID de voz personalizada do Google AI Studio
- **Fallback automático** para a melhor voz feminina `pt-BR` nativa do Android se estiver offline ou sem cota

### 4. Bolha Flutuante
- Ative a bolha flutuante para chamar a Bruna por voz de **dentro de qualquer aplicativo** (basta tocar na bolha)

## Como instalar e configurar no Android

1. Instale o APK gerado (`app/build/outputs/apk/debug/app-debug.apk`) no seu celular Android (habilite "Instalar apps desconhecidos" se solicitado).
2. Abra a **Bruna** e toque no ícone de **Configurações** (engrenagem no canto superior direito).
3. Crie uma chave gratuita da API do Google Gemini em [aistudio.google.com/apikey](https://aistudio.google.com/apikey) e cole em **Chave da API Gemini**.
4. Conceda as permissões:
   - **Microfone, Contatos e Ligações**
   - **Agente de Tela (Acessibilidade):** em *Configurações > Acessibilidade > Apps instalados > Bruna — Agente de Tela*, ative a chave.
   - *(Opcional)* **Sobrepor a outros apps:** para usar a bolha flutuante sobre WhatsApp, YouTube, Instagram etc.
   - *(Opcional)* **Assistente padrão:** em *Configurações > Apps > Apps padrão > App de assistente digital*, você pode escolher a **Bruna**.
5. Toque em **Testar voz da Bruna agora** nas Configurações e comece a conversar!

## Compilar localmente (Android Studio ou linha de comando)

```bash
gradle testDebugUnitTest assembleDebug
```
