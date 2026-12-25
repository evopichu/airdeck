package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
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
import kotlin.coroutines.resume

data class ScreenSnapshot(
    val packageName: String,
    val width: Int,
    val height: Int,
    val summaryText: String,
    val elementCount: Int
)

/**
 * Opt-in, lightweight AccessibilityService that only inspects the active window
 * on demand when the user actively runs an Airdeck command.
 *
 * Privacy safeguards:
 * - Password fields are strictly redacted as "[password]" and never exported.
 * - Zero background logging or continuous scraping between user commands.
 */
class AirdeckAccessibilityService : AccessibilityService() {

    private data class TrackedNode(
        val id: Int,
        val bounds: Rect,
        val label: String,
        val isEditable: Boolean,
        val isClickable: Boolean
    )

    private var lastNodes = emptyMap<Int, TrackedNode>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally lightweight: we only pull the node tree on demand during active runs.
    }

    override fun onInterrupt() {
        // No persistent speech/overlay queue to interrupt.
    }

    override fun onDestroy() {
        if (_instance === this) {
            _instance = null
            _isConnected.value = false
        }
        lastNodes = emptyMap()
        super.onDestroy()
    }

    fun captureScreen(): ScreenSnapshot {
        val dm = resources.displayMetrics
        val width = dm.widthPixels.coerceAtLeast(1)
        val height = dm.heightPixels.coerceAtLeast(1)
        val root = rootInActiveWindow
            ?: return ScreenSnapshot(
                packageName = "unknown",
                width = width,
                height = height,
                summaryText = "App: unknown\nScreen: ${width}x${height}\nElements: (screen unavailable or locked)",
                elementCount = 0
            )

        val pkg = root.packageName?.toString().orEmpty().ifBlank { "unknown" }
        val lines = mutableListOf<String>()
        val nextMap = mutableMapOf<Int, TrackedNode>()
        var nextId = 1

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24 || lines.size >= MAX_ELEMENTS) return
            if (!node.isVisibleToUser) return

            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val hasArea = bounds.width() > 4 && bounds.height() > 4 &&
                bounds.right > 0 && bounds.bottom > 0 &&
                bounds.left < width && bounds.top < height

            val isPassword = node.isPassword
            val rawText = if (isPassword) "[password]" else node.text?.toString()?.trim().orEmpty()
            val rawDesc = if (isPassword) "[password]" else node.contentDescription?.toString()?.trim().orEmpty()
            val rawHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isPassword) {
                node.hintText?.toString()?.trim().orEmpty()
            } else {
                ""
            }
            val displayText = when {
                rawText.isNotEmpty() -> rawText.take(90)
                rawDesc.isNotEmpty() -> rawDesc.take(90)
                rawHint.isNotEmpty() -> "(hint: ${rawHint.take(60)})"
                else -> ""
            }.replace('\n', ' ')

            val isEditable = node.isEditable
            val isClickable = node.isClickable || node.isCheckable || node.isSelected
            val isScrollable = node.isScrollable

            val shouldInclude = hasArea && (displayText.isNotEmpty() || isEditable) &&
                (isClickable || isEditable || isScrollable || displayText.length >= 2)

            if (shouldInclude) {
                val id = nextId++
                val role = when {
                    isEditable -> "input"
                    node.className?.contains("Button", ignoreCase = true) == true -> "btn"
                    node.isCheckable -> if (node.isChecked) "checked" else "unchecked"
                    isScrollable -> "list"
                    isClickable -> "tap"
                    else -> "text"
                }
                val cx = bounds.centerX().coerceIn(0, width)
                val cy = bounds.centerY().coerceIn(0, height)
                val safeLabel = displayText.ifBlank { role }
                lines.add("[$id] ($role) \"$safeLabel\" @$cx,$cy")
                nextMap[id] = TrackedNode(
                    id = id,
                    bounds = Rect(bounds),
                    label = safeLabel,
                    isEditable = isEditable,
                    isClickable = isClickable
                )
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (lines.size >= MAX_ELEMENTS) break
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) {
                    walk(child, depth + 1)
                }
            }
        }

        walk(root, 0)
        lastNodes = nextMap

        val summary = buildString {
            appendLine("App: $pkg")
            appendLine("Screen: ${width}x${height}")
            if (lines.isEmpty()) {
                append("Elements: (none visible)")
            } else {
                appendLine("Elements:")
                lines.forEach { appendLine(it) }
            }
        }.trimEnd()

        return ScreenSnapshot(
            packageName = pkg,
            width = width,
            height = height,
            summaryText = summary,
            elementCount = lines.size
        )
    }

    suspend fun tapNode(id: Int): Pair<Boolean, String> {
        val tracked = lastNodes[id]
            ?: return false to "Element [$id] is not on the current screen."
        val root = rootInActiveWindow
        val liveNode = root?.let { findNodeByBounds(it, tracked.bounds) }
        if (liveNode != null) {
            if (clickSelfOrAncestor(liveNode)) {
                return true to "Tapped \"${tracked.label}\""
            }
        }
        val ok = dispatchTap(tracked.bounds.centerX().toFloat(), tracked.bounds.centerY().toFloat())
        return ok to if (ok) "Tapped \"${tracked.label}\"" else "Could not tap \"${tracked.label}\""
    }

    suspend fun longPressNode(id: Int): Pair<Boolean, String> {
        val tracked = lastNodes[id]
            ?: return false to "Element [$id] is not on the current screen."
        val ok = dispatchSwipe(
            tracked.bounds.centerX().toFloat(),
            tracked.bounds.centerY().toFloat(),
            tracked.bounds.centerX().toFloat(),
            tracked.bounds.centerY().toFloat(),
            650L
        )
        return ok to if (ok) "Long-pressed \"${tracked.label}\"" else "Could not long-press \"${tracked.label}\""
    }

    suspend fun tapCoords(x: Int, y: Int): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        val cx = x.coerceIn(0, dm.widthPixels).toFloat()
        val cy = y.coerceIn(0, dm.heightPixels).toFloat()
        val ok = dispatchTap(cx, cy)
        return ok to if (ok) "Tapped ($x,$y)" else "Tap failed at ($x,$y)"
    }

    suspend fun typeText(id: Int?, text: String, submit: Boolean): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window to type into."
        val targetNode: AccessibilityNodeInfo? = when {
            id != null -> lastNodes[id]?.let { findNodeByBounds(root, it.bounds) }
            else -> root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
        }

        if (targetNode == null) {
            return false to "Could not find an input field to type into."
        }

        val nodeToEdit = if (targetNode.isEditable) targetNode else findFirstEditable(targetNode) ?: targetNode
        if (!nodeToEdit.isFocused) {
            nodeToEdit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            nodeToEdit.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = nodeToEdit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) {
            return false to "Field rejected text input."
        }

        if (submit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                nodeToEdit.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        return true to "Typed \"$text\"${if (submit) " and submitted" else ""}"
    }

    suspend fun scroll(direction: String): Pair<Boolean, String> {
        val dir = direction.trim().lowercase()
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()

        val root = rootInActiveWindow
        if (root != null && (dir == "down" || dir == "up")) {
            val scrollable = findFirstScrollable(root)
            if (scrollable != null) {
                val action = if (dir == "down") {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                }
                if (scrollable.performAction(action)) {
                    return true to "Scrolled $dir"
                }
            }
        }

        val (x1, y1, x2, y2) = when (dir) {
            "up" -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.78f)
            "left" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            "right" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            else -> listOf(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.28f)
        }
        val ok = dispatchSwipe(x1, y1, x2, y2, 320L)
        return ok to if (ok) "Scrolled $dir" else "Could not scroll $dir"
    }

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long = 320L): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        val ok = dispatchSwipe(
            x1.coerceIn(0, dm.widthPixels).toFloat(),
            y1.coerceIn(0, dm.heightPixels).toFloat(),
            x2.coerceIn(0, dm.widthPixels).toFloat(),
            y2.coerceIn(0, dm.heightPixels).toFloat(),
            durationMs.coerceIn(100L, 1500L)
        )
        return ok to if (ok) "Swiped ($x1,$y1) -> ($x2,$y2)" else "Swipe failed"
    }

    fun performGlobal(key: String): Pair<Boolean, String> {
        val action = when (key.trim().lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "overview", "recent" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false to "Unknown navigation action \"$key\"."
        }
        val ok = performGlobalAction(action)
        return ok to if (ok) "Pressed $key" else "Could not trigger $key"
    }

    private fun clickSelfOrAncestor(start: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = start
        repeat(4) {
            val node = cur ?: return false
            if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            cur = node.parent
        }
        return false
    }

    private fun findNodeByBounds(node: AccessibilityNodeInfo, target: Rect, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 24) return null
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r == target && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = node.getChild(i)?.let { findNodeByBounds(it, target, depth + 1) }
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 24) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = node.getChild(i)?.let { findFirstEditable(it, depth + 1) }
            if (found != null) return found
        }
        return null
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 20) return null
        if (node.isScrollable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = node.getChild(i)?.let { findFirstScrollable(it, depth + 1) }
            if (found != null) return found
        }
        return null
    }

    private suspend fun dispatchTap(x: Float, y: Float): Boolean {
        return dispatchSwipe(x, y, x, y, 60L)
    }

    private suspend fun dispatchSwipe(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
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

    companion object {
        private const val MAX_ELEMENTS = 65

        @Volatile
        private var _instance: AirdeckAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun instance(): AirdeckAccessibilityService? = _instance
    }
}
