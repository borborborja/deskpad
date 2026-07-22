package com.deskpad.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeskpadStatus(
    val serviceEnabled: Boolean = false,
    val displayName: String? = null,
    val displayId: Int = Display.DEFAULT_DISPLAY,
    val hasExternalDisplay: Boolean = false,
    val canType: Boolean = false,
)

/**
 * Public Android APIs do not expose raw mouse-event injection to ordinary apps.
 * Deskpad therefore maintains a virtual pointer and maps clicks/scrolls to touch
 * gestures on the external display. Text is inserted into the focused editable
 * accessibility node.
 */
class DeskpadAccessibilityService : AccessibilityService() {

    private var lastEditableNode: AccessibilityNodeInfo? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshStatus()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val source = event?.source
        val eventDisplayId = windows.firstOrNull { it.id == event?.windowId }?.displayId
        if (
            source?.isEditable == true &&
            source.packageName?.toString() != packageName &&
            eventDisplayId == targetDisplay().displayId &&
            eventDisplayId != Display.DEFAULT_DISPLAY
        ) {
            lastEditableNode = source
        }
        refreshStatus()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        _status.value = DeskpadStatus()
        lastEditableNode = null
        super.onDestroy()
    }

    private fun targetDisplay(): Display {
        val manager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        return manager.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && it.state == Display.STATE_ON }
            ?: manager.getDisplay(Display.DEFAULT_DISPLAY)
    }

    private fun focusedEditableNode(): AccessibilityNodeInfo? {
        if (targetDisplay().displayId == Display.DEFAULT_DISPLAY) return null
        lastEditableNode?.let { cached ->
            if (cached.refresh() && cached.isEditable) return cached
        }
        val targetId = targetDisplay().displayId
        val candidates = windows.asSequence()
            .filter { it.displayId == targetId }
            .mapNotNull { it.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }
            .plus(sequenceOf(rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)))
            .filterNotNull()
        return candidates.firstOrNull { it.isEditable }?.also { lastEditableNode = it }
    }

    private fun refreshStatus() {
        val display = targetDisplay()
        val external = display.displayId != Display.DEFAULT_DISPLAY
        _status.value = DeskpadStatus(
            serviceEnabled = true,
            displayName = if (external) display.name else null,
            displayId = display.displayId,
            hasExternalDisplay = external,
            canType = external && focusedEditableNode() != null,
        )
    }

    private fun displaySize(): Pair<Int, Int> {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        targetDisplay().getRealMetrics(metrics)
        return metrics.widthPixels.coerceAtLeast(1) to metrics.heightPixels.coerceAtLeast(1)
    }

    fun tapAt(normalizedX: Float, normalizedY: Float, double: Boolean = false): Boolean {
        if (targetDisplay().displayId == Display.DEFAULT_DISPLAY) return false
        val (width, height) = displaySize()
        val x = (normalizedX.coerceIn(0f, 1f) * (width - 1)).coerceIn(1f, width - 2f)
        val y = (normalizedY.coerceIn(0f, 1f) * (height - 1)).coerceIn(1f, height - 2f)
        val path = Path().apply { moveTo(x, y) }
        val builder = GestureDescription.Builder().setDisplayId(targetDisplay().displayId)
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
        if (double) {
            builder.addStroke(GestureDescription.StrokeDescription(path, 130, 60))
        }
        return dispatchGesture(builder.build(), null, null)
    }

    fun scrollAt(normalizedX: Float, normalizedY: Float, amount: Float): Boolean {
        if (targetDisplay().displayId == Display.DEFAULT_DISPLAY) return false
        val (width, height) = displaySize()
        val x = normalizedX.coerceIn(.08f, .92f) * width
        val centerY = normalizedY.coerceIn(.18f, .82f) * height
        val distance = (height * .24f * amount.coerceIn(-2f, 2f)).coerceIn(-height * .4f, height * .4f)
        val startY = (centerY + distance / 2f).coerceIn(1f, height - 2f)
        val endY = (centerY - distance / 2f).coerceIn(1f, height - 2f)
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .setDisplayId(targetDisplay().displayId)
            .addStroke(GestureDescription.StrokeDescription(path, 0, 180))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun insertText(value: String): Boolean {
        val node = focusedEditableNode() ?: return false.also { refreshStatus() }
        val current = node.text?.toString().orEmpty()
        val start = node.textSelectionStart.takeIf { it >= 0 } ?: current.length
        val end = node.textSelectionEnd.takeIf { it >= 0 } ?: start
        val next = current.replaceRange(minOf(start, end), maxOf(start, end), value)
        return setText(node, next, minOf(start, end) + value.length)
    }

    fun backspace(): Boolean {
        val node = focusedEditableNode() ?: return false.also { refreshStatus() }
        val current = node.text?.toString().orEmpty()
        val start = node.textSelectionStart.takeIf { it >= 0 } ?: current.length
        val end = node.textSelectionEnd.takeIf { it >= 0 } ?: start
        if (current.isEmpty() || start == 0 && end == 0) return true
        val deleteStart = if (start == end) (start - 1).coerceAtLeast(0) else minOf(start, end)
        val deleteEnd = if (start == end) end else maxOf(start, end)
        return setText(node, current.removeRange(deleteStart, deleteEnd), deleteStart)
    }

    fun pressEnter(): Boolean {
        val node = focusedEditableNode() ?: return false.also { refreshStatus() }
        val action = AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER
        if (node.actionList.any { it.id == action.id } && node.performAction(action.id)) {
            return true
        }
        return insertText("\n")
    }

    private fun setText(node: AccessibilityNodeInfo, text: String, cursor: Int): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val changed = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (changed) {
            val selection = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selection)
        }
        refreshStatus()
        return changed
    }

    companion object {
        @Volatile
        private var instance: DeskpadAccessibilityService? = null

        private val _status = MutableStateFlow(DeskpadStatus())
        val status = _status.asStateFlow()

        fun tap(x: Float, y: Float, double: Boolean = false) = instance?.tapAt(x, y, double) ?: false
        fun scroll(x: Float, y: Float, amount: Float) = instance?.scrollAt(x, y, amount) ?: false
        fun type(value: String) = instance?.insertText(value) ?: false
        fun deleteBackward() = instance?.backspace() ?: false
        fun enter() = instance?.pressEnter() ?: false
        fun refresh() = instance?.refreshStatus()
    }
}
