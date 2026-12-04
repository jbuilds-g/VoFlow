package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.inputmethod.EditorInfo
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * AuraAccessibilityService monitors focus events to dynamically show/hide the floating overlay
 * button only when editable text fields are active, and injects/appends transcribed text into targeted inputs.
 */
class AuraAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "AuraAccessibility"

        @Volatile
        var instance: AuraAccessibilityService? = null
            private set

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        /**
         * Verifies if AuraAccessibilityService is enabled in Android System Accessibility settings.
         */
        fun isAccessibilitySettingsEnabled(context: Context): Boolean {
            val expectedFullName = "${context.packageName}/${AuraAccessibilityService::class.java.canonicalName}"
            val simpleName = "${context.packageName}/.service.AuraAccessibilityService"
            val enabledServicesSetting = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val colonSplitter = TextUtils.SimpleStringSplitter(':')
            colonSplitter.setString(enabledServicesSetting)

            while (colonSplitter.hasNext()) {
                val componentName = colonSplitter.next()
                if (componentName.equals(expectedFullName, ignoreCase = true) ||
                    componentName.equals(simpleName, ignoreCase = true) ||
                    componentName.contains("AuraAccessibilityService")
                ) {
                    return true
                }
            }
            return false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isServiceConnected.value = true
        Log.d(TAG, "AuraAccessibilityService connected.")

        val info = serviceInfo ?: AccessibilityServiceInfo()
        info.eventTypes = AccessibilityEvent.TYPE_VIEW_FOCUSED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        info.notificationTimeout = 0
        info.flags = info.flags or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        if (Build.VERSION.SDK_INT >= 33) info.flags = info.flags or AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        serviceInfo = info

        checkFocusAndUpdateOverlay(null)
    }

    /**
     * Monitors AccessibilityEvent.TYPE_VIEW_FOCUSED and TYPE_WINDOW_STATE_CHANGED.
     * Sets floating overlay button to VISIBLE only when node.isEditable == true.
     * Automatically sets overlay visibility to GONE when no editable field is focused.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val editor = capturedEditor
        if (editor != null && invalidatesEditor(event, editor)) capturedEditor = null
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                checkFocusAndUpdateOverlay(event)
            }
        }
    }

    private fun invalidatesEditor(event: AccessibilityEvent, capture: Editor): Boolean {
        val editor = capture.node
        val source = event.source
        if (event.windowId != editor.windowId) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return false
            // The keyboard and floating mic can announce changes while the app retains input focus.
            val type = source?.window?.type ?: windows.firstOrNull { it.id == event.windowId }?.type
            if (type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
                (type == AccessibilityWindowInfo.TYPE_SYSTEM && event.packageName == packageName)) return false
            return true
        }
        return when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> source != editor
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // A refresh of the editor's text is ordinary typing. A subtree replacement
                // can be navigation to another chat that reuses the same editor node.
                val change = event.contentChangeTypes
                val editorUpdates = AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT or
                    AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION or
                    AccessibilityEvent.CONTENT_CHANGE_TYPE_STATE_DESCRIPTION
                if (change != 0 && (change and editorUpdates.inv()) == 0 && source != null) {
                    // Text inside the composer and cosmetic updates elsewhere do not replace the editor.
                    source != editor && change != AccessibilityEvent.CONTENT_CHANGE_TYPE_STATE_DESCRIPTION
                } else {
                    // Some editors report their own refresh as an unspecified or subtree change.
                    // Only keep that node when Android still owns the very same input session.
                    source != editor || (change != 0 && change != AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) ||
                        !sameInputSession(capture)
                }
            }
            else -> true
        }
    }

    private fun checkFocusAndUpdateOverlay(event: AccessibilityEvent?) {
        val sourceNode = event?.source
        val root = rootInActiveWindow
        val focusedNode = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

        val isEditable = (sourceNode != null && sourceNode.isEditable) ||
                (focusedNode != null && focusedNode.isEditable)

        OverlayService.updateEditableFocusState(isEditable)
    }

    /**
     * Returns the top edge of the active on-screen keyboard in screen coordinates.
     * Used by the floating overlay to keep the drag-to-dismiss target visible above the IME.
     */
    fun getInputMethodTop(): Int? {
        val inputMethodWindow = windows.firstOrNull {
            it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD
        } ?: return null

        val bounds = Rect()
        inputMethodWindow.getBoundsInScreen(bounds)
        return bounds.top.takeIf { bounds.height() > 0 }
    }

    override fun onInterrupt() {
        capturedEditor = null
        Log.w(TAG, "AuraAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
            _isServiceConnected.value = false
        }
    }

    private data class Editor(val node: AccessibilityNodeInfo, val windowTitle: String?, val input: EditorInfo?)

    private var capturedEditor: Editor? = null

    private fun focusedEditor() = (rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT))
        ?.takeIf { it.isEditable && it.isFocused && it.isEnabled && !it.isPassword && it.isVisibleToUser }

    fun clearCapturedEditor() {
        capturedEditor = null
    }

    fun captureEditor() {
        capturedEditor = focusedEditor()?.let { node ->
            val input = if (Build.VERSION.SDK_INT >= 33) inputMethod?.currentInputEditorInfo else null
            Editor(node, node.window?.title?.toString(), input?.takeIf { it.packageName == node.packageName?.toString() })
        }
    }

    private fun sameInputSession(editor: Editor): Boolean =
        Build.VERSION.SDK_INT >= 33 && editor.input != null && inputMethod?.currentInputEditorInfo === editor.input

    fun insertInCapturedEditor(newText: String): Boolean {
        val expected = capturedEditor ?: return false
        capturedEditor = null
        val node = focusedEditor() ?: return false
        if (expected.input != null && !sameInputSession(expected)) return false
        if (!node.refresh() || !node.isFocused || !node.isEditable || node.isPassword ||
            node != expected.node || node.windowId != expected.node.windowId ||
            node.window?.title?.toString() != expected.windowTitle ||
            node.packageName == null || node.packageName != expected.node.packageName ||
            node.viewIdResourceName != expected.node.viewIdResourceName) return false

        // IME commit works with rich editors that do not implement ACTION_SET_TEXT or
        // expose selection offsets. Android applies it at the current selection.
        if (Build.VERSION.SDK_INT >= 33 && expected.input != null) {
            val connection = inputMethod?.currentInputConnection
            if (connection != null) {
                val previous = node.text.orEmpty()
                val append = !node.isShowingHintText && previous.isNotEmpty() &&
                    node.textSelectionStart == previous.length && node.textSelectionEnd == previous.length &&
                    !previous.last().isWhitespace()
                connection.commitText(if (append) " $newText" else newText, 1, null)
                return true
            }
        }

        val showingHint = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            node.isShowingHintText
        val text = if (showingHint) "" else node.text?.toString().orEmpty()
        val edit = selectionEdit(text, node.textSelectionStart, node.textSelectionEnd, newText)
            ?: return false
        val inserted = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, edit.text)
        })
        if (inserted) {
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, edit.cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, edit.cursor)
            })
        }
        return inserted
    }
}
