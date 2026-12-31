package com.bruna.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bruna.assistant.accessibility.BrunaAccessibilityService
import com.bruna.assistant.overlay.BrunaOverlayService
import com.bruna.assistant.ui.MainScreen
import com.bruna.assistant.ui.PermissionStatus
import com.bruna.assistant.ui.SettingsScreen
import com.bruna.assistant.ui.theme.BrunaTheme
import com.bruna.assistant.update.UpdateState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var permissionRefreshTick = mutableIntStateOf(0)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRefreshTick.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as BrunaApp

        // Silently check for new Bruna releases on GitHub every time the app opens
        lifecycleScope.launch {
            app.appUpdater.checkForUpdates(silentIfUpToDate = true)
        }

        // If launched via Android's ASSIST gesture, start listening immediately when mic is allowed
        if (intent?.action == Intent.ACTION_ASSIST && hasPermission(Manifest.permission.RECORD_AUDIO)) {
            app.agent.startListening()
        }

        setContent {
            BrunaTheme {
                var showSettings by remember { mutableStateOf(false) }

                val config by app.preferences.config.collectAsState()
                val phase by app.agent.phase.collectAsState()
                val statusLabel by app.agent.statusLabel.collectAsState()
                val partialText by app.voiceRecognizer.partialText.collectAsState()
                val amplitude by app.voiceRecognizer.amplitude.collectAsState()
                val messages by app.agent.messages.collectAsState()
                val lastError by app.agent.lastError.collectAsState()
                val accessibilityConnected by BrunaAccessibilityService.isConnected.collectAsState()
                val overlayRunning by BrunaOverlayService.isRunning.collectAsState()
                val updateState by app.appUpdater.state.collectAsState()

                val tick = permissionRefreshTick.intValue
                val permissions = remember(tick, accessibilityConnected, overlayRunning) {
                    PermissionStatus(
                        hasMic = hasPermission(Manifest.permission.RECORD_AUDIO),
                        hasContactsAndCall = hasPermission(Manifest.permission.READ_CONTACTS) &&
                            hasPermission(Manifest.permission.CALL_PHONE),
                        hasOverlay = Settings.canDrawOverlays(this),
                        hasAccessibility = accessibilityConnected,
                        isOverlayRunning = overlayRunning
                    )
                }

                if (showSettings) {
                    SettingsScreen(
                        config = config,
                        permissions = permissions,
                        updateState = updateState,
                        onSave = { app.preferences.saveConfig(it) },
                        onTestVoice = { app.agent.testBrunaVoice() },
                        onCheckUpdates = {
                            lifecycleScope.launch {
                                app.appUpdater.checkForUpdates(silentIfUpToDate = false)
                            }
                        },
                        onDownloadUpdate = { release ->
                            lifecycleScope.launch {
                                app.appUpdater.downloadAndInstall(release)
                            }
                        },
                        onInstallUpdate = { apkFile ->
                            app.appUpdater.launchInstaller(apkFile)
                        },
                        onOpenApiKeyPage = { openUrl("https://aistudio.google.com/apikey") },
                        onRequestMicAndContacts = { requestRuntimePermissions() },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                        onOpenOverlaySettings = { openOverlaySettings() },
                        onBack = { showSettings = false }
                    )
                } else {
                    MainScreen(
                        config = config,
                        phase = phase,
                        statusLabel = statusLabel,
                        partialTranscript = partialText,
                        amplitude = amplitude,
                        messages = messages,
                        lastError = lastError,
                        permissions = permissions,
                        updateState = updateState,
                        onOrbClick = {
                            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                                requestRuntimePermissions()
                            } else {
                                app.agent.toggleVoiceInteraction()
                            }
                        },
                        onToggleContinuousListening = {
                            val hasMic = hasPermission(Manifest.permission.RECORD_AUDIO)
                            if (!hasMic) {
                                requestRuntimePermissions()
                            }
                            app.agent.toggleContinuousListening(hasMic)
                        },
                        onDownloadUpdate = { release ->
                            lifecycleScope.launch {
                                app.appUpdater.downloadAndInstall(release)
                            }
                        },
                        onInstallUpdate = { apkFile ->
                            app.appUpdater.launchInstaller(apkFile)
                        },
                        onDismissUpdate = { app.appUpdater.dismissBanner() },
                        onShareImage = { file ->
                            com.bruna.assistant.actions.ImageStorageHelper.shareImage(this, file)
                        },
                        onSendText = { app.agent.sendUserCommand(it) },
                        onClearChat = { app.agent.clearConversation() },
                        onOpenSettings = { showSettings = true },
                        onRequestMicAndContacts = { requestRuntimePermissions() },
                        onOpenAccessibilitySettings = { openAccessibilitySettings() },
                        onToggleOverlayBubble = { toggleOverlayBubble() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRefreshTick.intValue++
        // If user just granted "Install unknown apps" permission while an APK was ready, launch installer
        val app = application as BrunaApp
        val st = app.appUpdater.state.value
        if (st is UpdateState.ReadyToInstall &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls())
        ) {
            // Keep banner visible so user can also re-tap if needed
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_ASSIST && hasPermission(Manifest.permission.RECORD_AUDIO)) {
            (application as BrunaApp).agent.startListening()
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun toggleOverlayBubble() {
        if (!Settings.canDrawOverlays(this)) {
            openOverlaySettings()
            return
        }
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            requestRuntimePermissions()
            return
        }
        if (BrunaOverlayService.isRunning.value) {
            BrunaOverlayService.stop(this)
        } else {
            BrunaOverlayService.start(this)
        }
    }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
