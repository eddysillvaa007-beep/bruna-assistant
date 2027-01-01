package com.bruna.assistant.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bruna.assistant.data.AssistantPhase
import com.bruna.assistant.data.BrunaConfig
import com.bruna.assistant.data.ChatMessage
import com.bruna.assistant.update.ReleaseInfo
import com.bruna.assistant.update.UpdateState
import com.bruna.assistant.ui.theme.AmberWarning
import com.bruna.assistant.ui.theme.CreamText
import com.bruna.assistant.ui.theme.LavenderAccent
import com.bruna.assistant.ui.theme.MintSuccess
import com.bruna.assistant.ui.theme.PeachSecondary
import com.bruna.assistant.ui.theme.PlumBackground
import com.bruna.assistant.ui.theme.PlumSurface
import com.bruna.assistant.ui.theme.PlumSurfaceHigh
import com.bruna.assistant.ui.theme.RosePrimary
import com.bruna.assistant.ui.theme.SoftMutedText
import java.io.File

data class PermissionStatus(
    val hasMic: Boolean,
    val hasContactsAndCall: Boolean,
    val hasOverlay: Boolean,
    val hasAccessibility: Boolean,
    val isOverlayRunning: Boolean
)

@Composable
fun MainScreen(
    config: BrunaConfig,
    phase: AssistantPhase,
    statusLabel: String,
    partialTranscript: String,
    amplitude: Float,
    messages: List<ChatMessage>,
    lastError: String?,
    permissions: PermissionStatus,
    updateState: UpdateState,
    onOrbClick: () -> Unit,
    onToggleContinuousListening: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onDismissUpdate: () -> Unit,
    onShareImage: (File) -> Unit,
    onSendText: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestMicAndContacts: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleOverlayBubble: () -> Unit
) {
    var typedText by remember { mutableStateOf("") }
    var previewImageFile by remember { mutableStateOf<File?>(null) }
    val listState = rememberLazyListState()

    previewImageFile?.let { file ->
        FullscreenImageDialog(
            file = file,
            onShare = { onShareImage(file) },
            onDismiss = { previewImageFile = null }
        )
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val needsSetup = config.apiKey.isBlank() || !permissions.hasMic || !permissions.hasAccessibility

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1D1120), PlumBackground, Color(0xFF100A11))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(RosePrimary, PeachSecondary))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "B",
                    color = Color(0xFF280D15),
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Bruna",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = CreamText
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (permissions.hasAccessibility) MintSuccess else AmberWarning)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = (if (permissions.hasAccessibility) {
                            "Agente de Tela ativo"
                        } else {
                            "Modo comandos diretos"
                        }) + " • v${com.bruna.assistant.BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftMutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onToggleOverlayBubble) {
                Icon(
                    imageVector = Icons.Rounded.BubbleChart,
                    contentDescription = "Bolha flutuante",
                    tint = if (permissions.isOverlayRunning) MintSuccess else SoftMutedText
                )
            }
            IconButton(onClick = onClearChat) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Limpar conversa",
                    tint = SoftMutedText
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Configurações",
                    tint = CreamText
                )
            }
        }

        // 1-Tap In-App Update Banner
        UpdateBanner(
            state = updateState,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onDismiss = onDismissUpdate
        )

        // Compact Setup Banner when key permissions or API key are missing
        AnimatedVisibility(visible = needsSetup) {
            SetupChecklistCard(
                hasApiKey = config.apiKey.isNotBlank(),
                hasMic = permissions.hasMic,
                hasAccessibility = permissions.hasAccessibility,
                onOpenSettings = onOpenSettings,
                onRequestMic = onRequestMicAndContacts,
                onOpenAccessibility = onOpenAccessibilitySettings
            )
        }

        // Conversation Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onImageClick = { previewImageFile = it },
                    onShareImage = onShareImage
                )
            }
        }

        // Error Banner (if any)
        AnimatedVisibility(visible = !lastError.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF3A1822),
                border = BorderStroke(1.dp, Color(0xFF8C3346))
            ) {
                Text(
                    text = lastError.orEmpty(),
                    color = Color(0xFFFFC8D0),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Quick Voice Suggestion Chips
        val suggestions = remember {
            listOf(
                "Criar imagem de um leão futurista",
                "Abrir WhatsApp",
                "Colocar alarme às 7h",
                "Ligar lanterna",
                "Tocar música relaxante",
                "O que está na minha tela?"
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { suggestion ->
                AssistChip(
                    onClick = { onSendText(suggestion) },
                    label = {
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.labelMedium,
                            color = CreamText
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = PlumSurfaceHigh
                    ),
                    border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.25f))
                )
            }
        }

        // Centerpiece Bruna Voice Orb + Status
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (phase == AssistantPhase.LISTENING && partialTranscript.isNotBlank()) {
                Text(
                    text = "\"$partialTranscript\"",
                    color = PeachSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }

            BrunaVoiceOrb(
                phase = phase,
                amplitude = amplitude,
                onClick = onOrbClick
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodySmall,
                color = SoftMutedText
            )

            Spacer(Modifier.height(6.dp))

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggleContinuousListening),
                shape = RoundedCornerShape(16.dp),
                color = if (config.continuousListening) MintSuccess.copy(alpha = 0.14f) else PlumSurfaceHigh,
                border = BorderStroke(
                    1.dp,
                    if (config.continuousListening) MintSuccess.copy(alpha = 0.55f) else SoftMutedText.copy(alpha = 0.25f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hearing,
                        contentDescription = null,
                        tint = if (config.continuousListening) MintSuccess else SoftMutedText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (config.continuousListening) {
                            "Mãos livres: ATIVO (fala sem apertar botão)"
                        } else {
                            "Mãos livres: DESLIGADO (toque para ativar)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (config.continuousListening) MintSuccess else SoftMutedText
                    )
                }
            }
        }

        // Optional Text Command Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = typedText,
                onValueChange = { typedText = it },
                placeholder = { Text("Ou digite um comando para a Bruna...", color = SoftMutedText) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = PlumSurface,
                    unfocusedContainerColor = PlumSurface,
                    focusedBorderColor = RosePrimary,
                    unfocusedBorderColor = PlumSurfaceHigh,
                    focusedTextColor = CreamText,
                    unfocusedTextColor = CreamText
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = typedText.isNotBlank()) {
                        val toSend = typedText.trim()
                        if (toSend.isNotBlank()) {
                            typedText = ""
                            onSendText(toSend)
                        }
                    },
                color = if (typedText.isNotBlank()) RosePrimary else PlumSurfaceHigh
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Enviar",
                        tint = if (typedText.isNotBlank()) Color(0xFF280D15) else SoftMutedText
                    )
                }
            }
        }
    }
}

@Composable
private fun BrunaVoiceOrb(
    phase: AssistantPhase,
    amplitude: Float,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val breathe by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val ampScale by animateFloatAsState(
        targetValue = if (phase == AssistantPhase.LISTENING) 1f + amplitude * 0.25f else 1f,
        animationSpec = tween(110),
        label = "ampScale"
    )

    val outerScale = when (phase) {
        AssistantPhase.LISTENING -> ampScale * 1.06f
        AssistantPhase.SPEAKING -> breathe * 1.08f
        AssistantPhase.THINKING, AssistantPhase.ACTING -> breathe * 1.04f
        AssistantPhase.IDLE -> breathe
    }

    val orbColors = when (phase) {
        AssistantPhase.IDLE -> listOf(RosePrimary, PeachSecondary)
        AssistantPhase.LISTENING -> listOf(Color(0xFFFF5C8A), Color(0xFFFFAE6B))
        AssistantPhase.THINKING, AssistantPhase.ACTING -> listOf(LavenderAccent, RosePrimary)
        AssistantPhase.SPEAKING -> listOf(MintSuccess, Color(0xFF8BE8C3))
    }

    Box(
        modifier = Modifier
            .size(116.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Soft ambient glow ring
        Box(
            modifier = Modifier
                .size(106.dp)
                .scale(outerScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orbColors.first().copy(alpha = 0.42f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Core Bruna Orb
        Box(
            modifier = Modifier
                .size(78.dp)
                .scale(if (phase == AssistantPhase.LISTENING) ampScale else 1f)
                .clip(CircleShape)
                .background(Brush.linearGradient(orbColors)),
            contentAlignment = Alignment.Center
        ) {
            val icon = when (phase) {
                AssistantPhase.IDLE -> Icons.Rounded.Mic
                AssistantPhase.LISTENING -> Icons.Rounded.GraphicEq
                AssistantPhase.THINKING, AssistantPhase.ACTING -> Icons.Rounded.AutoAwesome
                AssistantPhase.SPEAKING -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            Icon(
                imageVector = icon,
                contentDescription = "Falar com a Bruna",
                tint = Color(0xFF280D15),
                modifier = Modifier.size(34.dp)
            )
        }

        if (phase == AssistantPhase.SPEAKING || phase == AssistantPhase.LISTENING) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(PlumSurfaceHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Parar",
                    tint = CreamText,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onImageClick: (File) -> Unit,
    onShareImage: (File) -> Unit
) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleColor = if (message.isUser) RosePrimary.copy(alpha = 0.22f) else PlumSurface
    val borderColor = if (message.isUser) RosePrimary.copy(alpha = 0.5f) else PlumSurfaceHigh

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 316.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp
            ),
            color = bubbleColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = if (message.isUser) "Você" else "Bruna",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.isUser) PeachSecondary else RosePrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CreamText,
                    lineHeight = 20.sp
                )

                val imgPath = message.imagePath
                if (!imgPath.isNullOrBlank()) {
                    val imgFile = remember(imgPath) { File(imgPath) }
                    val bitmap = remember(imgPath) {
                        if (imgFile.exists()) {
                            BitmapFactory.decodeFile(imgFile.absolutePath)?.asImageBitmap()
                        } else {
                            null
                        }
                    }
                    if (bitmap != null) {
                        Spacer(Modifier.height(8.dp))
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Imagem criada pela Bruna",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onImageClick(imgFile) }
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onShareImage(imgFile) },
                                shape = RoundedCornerShape(10.dp),
                                color = RosePrimary.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Compartilhar",
                                        tint = RosePrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Compartilhar",
                                        color = CreamText,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                if (message.actionBadges.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        message.actionBadges.forEach { badge ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MintSuccess.copy(alpha = 0.14f),
                                border = BorderStroke(0.5.dp, MintSuccess.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "✓ $badge",
                                    color = MintSuccess,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenImageDialog(
    file: File,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val bitmap = remember(file.absolutePath) {
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEE0D080E))
                .clickable(onClick = onDismiss)
                .padding(16.dp)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Imagem ampliada",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.84f)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onShare),
                    color = PlumSurfaceHigh
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Compartilhar",
                        tint = CreamText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    color = PlumSurfaceHigh
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar",
                        tint = CreamText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    hasApiKey: Boolean,
    hasMic: Boolean,
    hasAccessibility: Boolean,
    onOpenSettings: () -> Unit,
    onRequestMic: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PlumSurface),
        border = BorderStroke(1.dp, RosePrimary.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Ative a Bruna em 3 passos rápidos:",
                style = MaterialTheme.typography.labelLarge,
                color = PeachSecondary,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SetupActionPill(
                    done = hasApiKey,
                    label = if (hasApiKey) "Chave Gemini OK" else "1. Chave Gemini",
                    icon = if (hasApiKey) Icons.Rounded.CheckCircle else Icons.Rounded.Key,
                    onClick = onOpenSettings
                )
                SetupActionPill(
                    done = hasMic,
                    label = if (hasMic) "Microfone OK" else "2. Microfone",
                    icon = if (hasMic) Icons.Rounded.CheckCircle else Icons.Rounded.Mic,
                    onClick = onRequestMic
                )
                SetupActionPill(
                    done = hasAccessibility,
                    label = if (hasAccessibility) "Agente de Tela OK" else "3. Controle de Tela",
                    icon = if (hasAccessibility) Icons.Rounded.CheckCircle else Icons.Rounded.AccessibilityNew,
                    onClick = onOpenAccessibility
                )
            }
        }
    }
}

@Composable
private fun SetupActionPill(
    done: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (done) MintSuccess.copy(alpha = 0.14f) else RosePrimary.copy(alpha = 0.16f),
        border = BorderStroke(
            1.dp,
            if (done) MintSuccess.copy(alpha = 0.5f) else RosePrimary.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (done) MintSuccess else RosePrimary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = CreamText
            )
        }
    }
}

@Composable
private fun UpdateBanner(
    state: UpdateState,
    onDownload: (ReleaseInfo) -> Unit,
    onInstall: (File) -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        is UpdateState.Available -> {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2D27)),
                border = BorderStroke(1.dp, MintSuccess.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nova atualização da Bruna (${state.release.versionTag})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MintSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Toque para baixar e atualizar direto no app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CreamText
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onDownload(state.release) },
                        shape = RoundedCornerShape(12.dp),
                        color = MintSuccess
                    ) {
                        Text(
                            text = "Atualizar",
                            color = Color(0xFF0E241C),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
        is UpdateState.Downloading -> {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2D27)),
                border = BorderStroke(1.dp, MintSuccess.copy(alpha = 0.65f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Baixando Bruna ${state.release.versionTag}... ${state.percent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintSuccess
                    )
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { state.percent / 100f },
                        color = MintSuccess,
                        trackColor = PlumSurfaceHigh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        is UpdateState.ReadyToInstall -> {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2D27)),
                border = BorderStroke(1.dp, MintSuccess)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bruna ${state.release.versionTag} baixada!",
                            style = MaterialTheme.typography.labelLarge,
                            color = MintSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Toque em Instalar para concluir a atualização.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CreamText
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onInstall(state.apkFile) },
                        shape = RoundedCornerShape(12.dp),
                        color = MintSuccess
                    ) {
                        Text(
                            text = "Instalar",
                            color = Color(0xFF0E241C),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
        is UpdateState.Error -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable(onClick = onDismiss),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF3A1822)
            ) {
                Text(
                    text = state.message,
                    color = Color(0xFFFFC8D0),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        else -> Unit
    }
}
