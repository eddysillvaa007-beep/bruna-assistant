package com.bruna.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PlumBackground = Color(0xFF150E16)
val PlumSurface = Color(0xFF211724)
val PlumSurfaceHigh = Color(0xFF2E2033)
val RosePrimary = Color(0xFFF08CA2)
val PeachSecondary = Color(0xFFF7B298)
val LavenderAccent = Color(0xFFC899F0)
val CreamText = Color(0xFFFFF5F7)
val SoftMutedText = Color(0xFFCBB8C4)
val MintSuccess = Color(0xFF5CE0A8)
val AmberWarning = Color(0xFFFFC978)

private val BrunaDarkColors = darkColorScheme(
    primary = RosePrimary,
    onPrimary = Color(0xFF2B0E17),
    secondary = PeachSecondary,
    onSecondary = Color(0xFF2D150D),
    tertiary = LavenderAccent,
    background = PlumBackground,
    onBackground = CreamText,
    surface = PlumSurface,
    onSurface = CreamText,
    surfaceVariant = PlumSurfaceHigh,
    onSurfaceVariant = SoftMutedText,
    error = Color(0xFFFF7A8A),
    onError = Color(0xFF2E080E)
)

@Composable
fun BrunaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BrunaDarkColors,
        content = content
    )
}
