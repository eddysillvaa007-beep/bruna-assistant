package com.bruna.assistant.accessibility

import android.graphics.Rect

data class ScreenElement(
    val id: Int,
    val label: String,
    val role: String,
    val viewId: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val bounds: Rect
) {
    val centerX: Int get() = bounds.centerX()
    val centerY: Int get() = bounds.centerY()

    fun toPromptLine(): String {
        val flags = buildList {
            if (editable) add("campo")
            if (clickable) add("clicável")
            if (scrollable) add("rolável")
        }.joinToString(",")
        val flagStr = if (flags.isNotEmpty()) "[$flags]" else ""
        val cleanLabel = label.replace("\n", " ").take(90)
        return "#$id $role$flagStr \"$cleanLabel\" (${centerX},${centerY})"
    }
}

data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val elements: List<ScreenElement>
) {
    fun toPromptText(): String {
        if (elements.isEmpty()) {
            return "App atual: $packageName (${screenWidth}x${screenHeight}). Nenhum elemento legível encontrado na tela (pode ser uma tela protegida como app de banco ou carregamento)."
        }
        val header = "App atual: $packageName | Tela: ${screenWidth}x${screenHeight} | Elementos (${elements.size}):"
        val body = elements.joinToString("\n") { it.toPromptLine() }
        return "$header\n$body"
    }
}
