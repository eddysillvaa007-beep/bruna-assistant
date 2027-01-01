package com.bruna.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.bruna.assistant.BuildConfig
import com.bruna.assistant.data.BrunaConfig
import com.bruna.assistant.data.VoicePreset
import com.bruna.assistant.update.ReleaseInfo
import com.bruna.assistant.update.UpdateState
import com.bruna.assistant.ui.theme.CreamText
import com.bruna.assistant.ui.theme.MintSuccess
import com.bruna.assistant.ui.theme.PeachSecondary
import com.bruna.assistant.ui.theme.PlumBackground
import com.bruna.assistant.ui.theme.PlumSurface
import com.bruna.assistant.ui.theme.PlumSurfaceHigh
import com.bruna.assistant.ui.theme.RosePrimary
import com.bruna.assistant.ui.theme.SoftMutedText
import java.io.File
import java.util.Locale

@Composable
fun SettingsScreen(
    config: BrunaConfig,
    permissions: PermissionStatus,
    updateState: UpdateState,
    onSave: (BrunaConfig) -> Unit,
    onTestVoice: (BrunaConfig) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onOpenApiKeyPage: () -> Unit,
    onRequestMicAndContacts: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onBack: () -> Unit
) {
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var userName by remember(config) { mutableStateOf(config.userName) }
    var llmModel by remember(config) { mutableStateOf(config.llmModel) }
    var imageModel by remember(config) { mutableStateOf(config.imageModel) }
    var imageQuality by remember(config) { mutableStateOf(config.imageQuality) }
    var imageProvider by remember(config) { mutableStateOf(config.imageProvider) }
    var useNeuralVoice by remember(config) { mutableStateOf(config.useNeuralVoice) }
    var ttsModel by remember(config) { mutableStateOf(config.ttsModel) }
    var ttsVoice by remember(config) { mutableStateOf(config.ttsVoice) }
    var customVoiceId by remember(config) { mutableStateOf(config.customVoiceId) }
    var nativePitch by remember(config) { mutableFloatStateOf(config.nativePitch) }
    var nativeRate by remember(config) { mutableFloatStateOf(config.nativeSpeechRate) }
    var continuousListening by remember(config) { mutableStateOf(config.continuousListening) }
    var confirmSensitive by remember(config) { mutableStateOf(config.confirmSensitiveActions) }

    fun buildCurrentConfig() = BrunaConfig(
        apiKey = apiKey,
        userName = userName,
        llmModel = llmModel,
        imageModel = imageModel,
        imageQuality = imageQuality,
        imageProvider = imageProvider,
        useNeuralVoice = useNeuralVoice,
        ttsModel = ttsModel,
        ttsVoice = ttsVoice,
        customVoiceId = customVoiceId,
        nativePitch = nativePitch,
        nativeSpeechRate = nativeRate,
        continuousListening = continuousListening,
        confirmSensitiveActions = confirmSensitive
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PlumBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                onSave(buildCurrentConfig())
                onBack()
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = CreamText
                )
            }
            Text(
                text = "Configurações da Bruna",
                style = MaterialTheme.typography.titleLarge,
                color = CreamText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    onSave(buildCurrentConfig())
                    onBack()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RosePrimary,
                    contentColor = Color(0xFF280D15)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Salvar", fontWeight = FontWeight.SemiBold)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Gemini API Key & Personalization
            SectionCard(title = "1. Conexão com o Google Gemini") {
                Text(
                    text = "Crie sua chave gratuita no Google AI Studio e cole abaixo para ativar a inteligência e a voz neural da Bruna.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftMutedText
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Chave da API Gemini") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Mostrar chave",
                                tint = SoftMutedText
                            )
                        }
                    },
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onOpenApiKeyPage,
                    border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = RosePrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Pegar chave grátis no Google AI Studio", color = CreamText)
                }

                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it },
                    label = { Text("Como a Bruna deve te chamar? (opcional)") },
                    singleLine = true,
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 2. Voice Configuration (Bruna 30 anos, voz doce)
            SectionCard(title = "2. Voz da Bruna (Mulher 30 anos • Voz Doce)") {
                ToggleRow(
                    title = "Voz Neural em Streaming (Gemini TTS)",
                    subtitle = "Voz feminina bem doce e realista em tempo real. Desative esta chave se quiser a resposta ainda mais instantânea (~0,1s) usando a voz feminina do próprio Android.",
                    checked = useNeuralVoice,
                    onCheckedChange = { useNeuralVoice = it }
                )

                if (useNeuralVoice) {
                    Text(
                        text = "Escolha o timbre da Bruna:",
                        style = MaterialTheme.typography.labelLarge,
                        color = PeachSecondary
                    )
                    VoicePreset.ALL.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ttsVoice = preset.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = ttsVoice == preset.id && customVoiceId.isBlank(),
                                onClick = {
                                    ttsVoice = preset.id
                                    customVoiceId = ""
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                            )
                            Column {
                                Text(preset.displayName, color = CreamText, style = MaterialTheme.typography.bodyMedium)
                                Text(preset.description, color = SoftMutedText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Modelo de Voz Neural:",
                        style = MaterialTheme.typography.labelLarge,
                        color = PeachSecondary
                    )
                    BrunaConfig.TTS_MODELS.forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { ttsModel = id }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = ttsModel == id,
                                onClick = { ttsModel = id },
                                colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                            )
                            Text(label, color = CreamText, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    OutlinedTextField(
                        value = customVoiceId,
                        onValueChange = { customVoiceId = it },
                        label = { Text("ID de voz personalizada (opcional, ex.: voice_...)") },
                        singleLine = true,
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = String.format(Locale.ROOT, "Ajuste da voz nativa (fallback): Tom %.2f • Velocidade %.2f", nativePitch, nativeRate),
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftMutedText
                )
                Slider(
                    value = nativePitch,
                    onValueChange = { nativePitch = it },
                    valueRange = 0.85f..1.25f,
                    colors = SliderDefaults.colors(thumbColor = RosePrimary, activeTrackColor = RosePrimary)
                )
                Slider(
                    value = nativeRate,
                    onValueChange = { nativeRate = it },
                    valueRange = 0.80f..1.20f,
                    colors = SliderDefaults.colors(thumbColor = PeachSecondary, activeTrackColor = PeachSecondary)
                )

                Button(
                    onClick = {
                        val updated = buildCurrentConfig()
                        onSave(updated)
                        onTestVoice(updated)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PlumSurfaceHigh,
                        contentColor = CreamText
                    ),
                    border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RosePrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Testar voz da Bruna agora")
                }
            }

            // 3. Permissions & Android Control
            SectionCard(title = "3. Permissões de Controle do Celular") {
                PermissionRow(
                    title = "Microfone e Contatos/Ligações",
                    status = if (permissions.hasMic && permissions.hasContactsAndCall) "Permitido" else "Pendente",
                    ok = permissions.hasMic && permissions.hasContactsAndCall,
                    icon = if (permissions.hasMic) Icons.Rounded.Contacts else Icons.Rounded.Mic,
                    onClick = onRequestMicAndContacts
                )
                PermissionRow(
                    title = "Agente de Tela (Acessibilidade)",
                    status = if (permissions.hasAccessibility) "Ativo" else "Ativar nas Configurações",
                    ok = permissions.hasAccessibility,
                    icon = Icons.Rounded.AccessibilityNew,
                    onClick = onOpenAccessibilitySettings
                )
                PermissionRow(
                    title = "Bolha Flutuante sobre outros apps",
                    status = if (permissions.hasOverlay) "Permitido" else "Permitir sobreposição",
                    ok = permissions.hasOverlay,
                    icon = Icons.Rounded.BubbleChart,
                    onClick = onOpenOverlaySettings
                )
            }

            // 4. Behavior & AI Model
            SectionCard(title = "4. Comportamento e Modelo de IA") {
                ToggleRow(
                    title = "Conversa contínua (mãos livres)",
                    subtitle = "Volta a ouvir automaticamente assim que a Bruna termina de falar.",
                    checked = continuousListening,
                    onCheckedChange = { continuousListening = it }
                )
                ToggleRow(
                    title = "Confirmar ações sensíveis",
                    subtitle = "Pede confirmação por voz antes de ligar, enviar mensagens ou mexer em ações definitivas.",
                    checked = confirmSensitive,
                    onCheckedChange = { confirmSensitive = it }
                )

                Text(
                    text = "Modelo de inteligência:",
                    style = MaterialTheme.typography.labelLarge,
                    color = PeachSecondary
                )
                BrunaConfig.LLM_MODELS.forEach { (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { llmModel = id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = llmModel == id,
                            onClick = { llmModel = id },
                            colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                        )
                        Text(label, color = CreamText, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Provedor de criação de imagens:",
                    style = MaterialTheme.typography.labelLarge,
                    color = PeachSecondary
                )
                BrunaConfig.IMAGE_PROVIDERS.forEach { (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { imageProvider = id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = imageProvider == id,
                            onClick = { imageProvider = id },
                            colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                        )
                        Text(label, color = CreamText, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Resolução das imagens:",
                    style = MaterialTheme.typography.labelLarge,
                    color = PeachSecondary
                )
                BrunaConfig.IMAGE_QUALITIES.forEach { (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { imageQuality = id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = imageQuality == id,
                            onClick = { imageQuality = id },
                            colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                        )
                        Text(label, color = CreamText, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Modelo Gemini de imagens:",
                    style = MaterialTheme.typography.labelLarge,
                    color = PeachSecondary
                )
                BrunaConfig.IMAGE_MODELS.forEach { (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { imageModel = id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = imageModel == id,
                            onClick = { imageModel = id },
                            colors = RadioButtonDefaults.colors(selectedColor = RosePrimary)
                        )
                        Text(label, color = CreamText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // 5. Auto-Updater
            SectionCard(title = "5. Atualizações da Bruna (v${BuildConfig.VERSION_NAME})") {
                val statusMsg = when (updateState) {
                    is UpdateState.Idle -> "A Bruna procura novas atualizações automaticamente sempre que abre."
                    is UpdateState.Checking -> "Procurando nova versão..."
                    is UpdateState.UpToDate -> "Você já está na versão mais recente (v${BuildConfig.VERSION_NAME})!"
                    is UpdateState.Available -> "Nova versão disponível: ${updateState.release.versionTag}!"
                    is UpdateState.Downloading -> "Baixando ${updateState.release.versionTag}... ${updateState.percent}%"
                    is UpdateState.ReadyToInstall -> "Atualização ${updateState.release.versionTag} pronta para instalar."
                    is UpdateState.Error -> updateState.message
                }
                Text(statusMsg, color = SoftMutedText, style = MaterialTheme.typography.bodySmall)

                when (updateState) {
                    is UpdateState.Available -> {
                        Button(
                            onClick = { onDownloadUpdate(updateState.release) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MintSuccess,
                                contentColor = Color(0xFF0E241C)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Baixar e atualizar para ${updateState.release.versionTag}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    is UpdateState.ReadyToInstall -> {
                        Button(
                            onClick = { onInstallUpdate(updateState.apkFile) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MintSuccess,
                                contentColor = Color(0xFF0E241C)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Instalar ${updateState.release.versionTag} agora", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> {
                        OutlinedButton(
                            onClick = onCheckUpdates,
                            enabled = updateState !is UpdateState.Checking && updateState !is UpdateState.Downloading,
                            border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (updateState is UpdateState.Checking) "Verificando..." else "Procurar atualizações agora",
                                color = CreamText
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PlumSurface),
        border = BorderStroke(1.dp, PlumSurfaceHigh)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = RosePrimary,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = CreamText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, color = SoftMutedText, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF280D15),
                checkedTrackColor = RosePrimary
            )
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    status: String,
    ok: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (ok) MintSuccess else RosePrimary
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = CreamText, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = status,
                color = if (ok) MintSuccess else PeachSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            text = if (ok) "OK" else "Abrir",
            color = if (ok) MintSuccess else RosePrimary,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = PlumSurfaceHigh,
    unfocusedContainerColor = PlumSurfaceHigh,
    focusedBorderColor = RosePrimary,
    unfocusedBorderColor = Color.Transparent,
    focusedTextColor = CreamText,
    unfocusedTextColor = CreamText,
    focusedLabelColor = RosePrimary,
    unfocusedLabelColor = SoftMutedText
)
