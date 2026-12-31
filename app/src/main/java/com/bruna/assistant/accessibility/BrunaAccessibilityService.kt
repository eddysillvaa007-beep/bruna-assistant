package com.bruna.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.Normalizer
import kotlin.coroutines.resume

class BrunaAccessibilityService : AccessibilityService() {

    @Volatile
    private var lastSnapshot: ScreenSnapshot? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _currentPackage.value = pkg
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    fun captureScreen(): ScreenSnapshot {
        val dm = resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val root = rootInActiveWindow
            ?: return ScreenSnapshot(_currentPackage.value, width, height, emptyList())

        val pkg = root.packageName?.toString() ?: _currentPackage.value
        val collected = mutableListOf<ScreenElement>()
        val seenKeys = HashSet<String>()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24 || collected.size >= MAX_ELEMENTS) return
            if (!node.isVisibleToUser) return

            val rect = Rect()
            node.getBoundsInScreen(rect)
            val validBounds = rect.width() > 2 && rect.height() > 2 &&
                rect.right > 0 && rect.bottom > 0 &&
                rect.left < width && rect.top < height

            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim().orEmpty()
            } else {
                ""
            }
            val label = when {
                text.isNotBlank() && desc.isNotBlank() && !desc.equals(text, ignoreCase = true) -> "$text ($desc)"
                text.isNotBlank() -> text
                desc.isNotBlank() -> desc
                hint.isNotBlank() -> hint
                else -> ""
            }

            val isInteractive = node.isClickable || node.isEditable || node.isCheckable
            if (validBounds && (label.isNotBlank() || node.isEditable)) {
                val role = shortClassName(node.className?.toString())
                val dedupKey = "${label.lowercase()}|${rect.centerX() / 12}|${rect.centerY() / 12}|${node.isEditable}"
                if ((isInteractive || label.isNotBlank()) && seenKeys.add(dedupKey)) {
                    collected.add(
                        ScreenElement(
                            id = collected.size + 1,
                            label = label.ifBlank { "campo de texto" },
                            role = role,
                            viewId = node.viewIdResourceName.orEmpty(),
                            clickable = node.isClickable || hasClickableParent(node),
                            editable = node.isEditable,
                            scrollable = node.isScrollable,
                            bounds = rect
                        )
                    )
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                traverse(child, depth + 1)
            }
        }

        traverse(root, 0)

        val snapshot = ScreenSnapshot(
            packageName = pkg,
            screenWidth = width,
            screenHeight = height,
            elements = collected
        )
        lastSnapshot = snapshot
        return snapshot
    }

    suspend fun tapElement(elementId: Int?, textFallback: String?): Pair<Boolean, String> {
        val snapshot = lastSnapshot ?: captureScreen()
        val target = when {
            elementId != null -> snapshot.elements.firstOrNull { it.id == elementId }
            !textFallback.isNullOrBlank() -> findBestMatchingElement(snapshot.elements, textFallback)
            else -> null
        }

        if (target == null && !textFallback.isNullOrBlank()) {
            // Refresh screen once and retry text match
            val fresh = captureScreen()
            val freshTarget = findBestMatchingElement(fresh.elements, textFallback)
            if (freshTarget != null) {
                return clickElementOrCoords(freshTarget)
            }
            return false to "Não encontrei \"$textFallback\" na tela atual."
        }

        if (target == null) {
            return false to "Elemento #$elementId não encontrado. Chame get_screen_content novamente."
        }

        return clickElementOrCoords(target)
    }

    private suspend fun clickElementOrCoords(element: ScreenElement): Pair<Boolean, String> {
        // First try semantic node click if we can locate the node at the same bounds
        val root = rootInActiveWindow
        if (root != null) {
            val matchedNode = findNodeAtBounds(root, element.bounds)
            if (matchedNode != null) {
                val clickableNode = findClickableNode(matchedNode)
                if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true to "Toquei em \"${element.label.take(40)}\"."
                }
            }
        }

        // Reliable fallback: physical gesture tap at center coordinates
        val gestured = tapCoordinates(element.centerX, element.centerY)
        return if (gestured) {
            true to "Toquei em \"${element.label.take(40)}\" (${element.centerX}, ${element.centerY})."
        } else {
            false to "Não foi possível tocar em \"${element.label.take(40)}\"."
        }
    }

    suspend fun tapCoordinates(x: Int, y: Int): Boolean {
        val dm = resources.displayMetrics
        val safeX = x.coerceIn(1, dm.widthPixels - 1).toFloat()
        val safeY = y.coerceIn(1, dm.heightPixels - 1).toFloat()

        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun typeText(text: String, elementId: Int?, pressEnter: Boolean): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "Nenhuma janela ativa encontrada."
        var targetNode: AccessibilityNodeInfo? = null

        if (elementId != null) {
            val snapshot = lastSnapshot ?: captureScreen()
            val elem = snapshot.elements.firstOrNull { it.id == elementId }
            if (elem != null) {
                targetNode = findEditableAtBounds(root, elem.bounds) ?: findNodeAtBounds(root, elem.bounds)
                if (targetNode == null) {
                    tapCoordinates(elem.centerX, elem.centerY)
                }
            }
        }

        if (targetNode == null) {
            targetNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditable(root)
        }

        if (targetNode == null) {
            return false to "Não encontrei um campo de texto ativo na tela."
        }

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var typed = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        if (!typed) {
            // Fallback via clipboard paste
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Bruna", text))
            typed = targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }

        if (!typed) {
            return false to "Não consegui inserir o texto nesse campo."
        }

        if (pressEnter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }

        return true to "Digitei \"$text\" no campo."
    }

    suspend fun scrollScreen(direction: String): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()

        val (startX, startY, endX, endY) = when (direction.lowercase()) {
            "down" -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.25f)
            "up" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.75f)
            "left" -> listOf(w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f)
            "right" -> listOf(w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.25f)
        }

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 320L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGestureSuspend(gesture)
        return if (ok) {
            true to "Rolei a tela ($direction)."
        } else {
            false to "Não consegui rolar a tela."
        }
    }

    fun pressGlobalButton(button: String): Pair<Boolean, String> {
        val action = when (button.lowercase()) {
            "back", "voltar" -> GLOBAL_ACTION_BACK
            "home", "inicio", "início" -> GLOBAL_ACTION_HOME
            "recents", "recentes" -> GLOBAL_ACTION_RECENTS
            "notifications", "notificacoes", "notificações" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings", "atalhos" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false to "Botão global desconhecido: $button"
        }
        val ok = performGlobalAction(action)
        return if (ok) true to "Acionei $button." else false to "Não consegui acionar $button."
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    private fun findBestMatchingElement(elements: List<ScreenElement>, query: String): ScreenElement? {
        val normQuery = normalize(query)
        return elements.firstOrNull { normalize(it.label) == normQuery }
            ?: elements.firstOrNull { normalize(it.label).contains(normQuery) }
            ?: elements.firstOrNull { normQuery.contains(normalize(it.label)) && it.label.length >= 3 }
    }

    private fun findNodeAtBounds(root: AccessibilityNodeInfo, targetBounds: Rect): AccessibilityNodeInfo? {
        val rect = Rect()
        root.getBoundsInScreen(rect)
        if (rect == targetBounds) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findNodeAtBounds(child, targetBounds)
            if (found != null) return found
        }
        return null
    }

    private fun findEditableAtBounds(root: AccessibilityNodeInfo, targetBounds: Rect): AccessibilityNodeInfo? {
        val rect = Rect()
        root.getBoundsInScreen(rect)
        if (root.isEditable && Rect.intersects(rect, targetBounds)) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findEditableAtBounds(child, targetBounds)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (root.isEditable && root.isVisibleToUser) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val found = findFirstEditable(child)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 5) {
            if (cur.isClickable) return cur
            cur = cur.parent
            hops++
        }
        return null
    }

    private fun hasClickableParent(node: AccessibilityNodeInfo): Boolean {
        var p = node.parent
        var hops = 0
        while (p != null && hops < 3) {
            if (p.isClickable) return true
            p = p.parent
            hops++
        }
        return false
    }

    private fun shortClassName(className: String?): String {
        val simple = className?.substringAfterLast('.') ?: "View"
        return when {
            simple.contains("EditText", ignoreCase = true) -> "Campo"
            simple.contains("Button", ignoreCase = true) -> "Botão"
            simple.contains("Switch", ignoreCase = true) || simple.contains("CheckBox", ignoreCase = true) -> "Seletor"
            simple.contains("Image", ignoreCase = true) -> "Ícone"
            simple.contains("Text", ignoreCase = true) -> "Texto"
            else -> simple
        }
    }

    private fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value.lowercase().trim(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{Mn}+"), "")
    }

    companion object {
        private const val MAX_ELEMENTS = 75

        @Volatile
        var instance: BrunaAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _currentPackage = MutableStateFlow("")
        val currentPackage: StateFlow<String> = _currentPackage.asStateFlow()
    }
}
