package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import com.example.data.DiagnosticLog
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
        undo?.let { if (invalidatesEditor(event, it.editor)) forgetUndo() }
        val editor = capturedEditor
        if (editor != null && invalidatesEditor(event, editor)) {
            DiagnosticLog.add("Dictation target changed (event ${event.eventType}, change ${event.contentChangeTypes})")
            capturedEditor = null
        }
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
            val interactiveWindows = windows
            // Touching the non-focusable mic can make its window accessibility-active.
            // Input focus still belongs to the original application window.
            if (interactiveWindows.any { it.id == editor.windowId && it.isFocused &&
                    it.type == AccessibilityWindowInfo.TYPE_APPLICATION }) return false
            val type = source?.window?.type ?: interactiveWindows.firstOrNull { it.id == event.windowId }?.type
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
                    if (change != 0 && change != AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE) return true
                    // A refresh confined to the focused editor is common even without an IME session.
                    if (source == editor) return focusedEditor() != editor
                    // Containers can redraw the entire chat while the same named pane and editor remain.
                    val pane = capture.pane ?: return true
                    val focused = focusedEditor() ?: return true
                    focused != editor || editorPane(focused) != pane
                }
            }
            else -> true
        }
    }

    private fun checkFocusAndUpdateOverlay(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            lastFocusEventEditor = event.source?.takeIf { it.isEditable && it.isFocused && !it.isPassword }
        }
        OverlayService.updateEditableFocusState(focusedEditor() != null)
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
        forgetUndo()
        lastFocusEventEditor = null
        Log.w(TAG, "AuraAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
            _isServiceConnected.value = false
        }
    }

    private data class Pane(val node: AccessibilityNodeInfo, val title: String)
    private data class Editor(val node: AccessibilityNodeInfo, val windowTitle: String?, val input: EditorInfo?, val pane: Pane?)

    private fun editorPane(node: AccessibilityNodeInfo): Pane? {
        if (Build.VERSION.SDK_INT < 28) return null
        var ancestor = node.parent
        while (ancestor != null) {
            val title = ancestor.paneTitle?.toString()
            if (!title.isNullOrBlank()) return Pane(ancestor, title)
            ancestor = ancestor.parent
        }
        return null
    }

    private data class Undo(
        val editor: Editor, val original: String, val start: Int, val end: Int, val edit: SelectionEdit
    )
    private var undo: Undo? = null
    private var imePending = false

    fun forgetUndo() { undo = null }
    fun hasUndo() = undo != null

    private fun matches(node: AccessibilityNodeInfo, expected: Editor): Boolean =
        node.isFocused && node.isEditable && node.isEnabled && !node.isPassword &&
            node == expected.node && node.windowId == expected.node.windowId &&
            node.window?.title?.toString() == expected.windowTitle &&
            node.packageName != null && node.packageName == expected.node.packageName &&
            node.viewIdResourceName == expected.node.viewIdResourceName && editorPane(node) == expected.pane

    fun undoLast(): Boolean {
        val saved = undo ?: return false
        forgetUndo()
        val node = focusedEditor() ?: return false
        if (!node.refresh() || !matches(node, saved.editor) || node.text?.toString() != saved.edit.text ||
            node.textSelectionStart != saved.edit.cursor || node.textSelectionEnd != saved.edit.cursor) return false
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, saved.original)
            })) return false
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, saved.start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, saved.end)
        })
        return true
    }

    // IME commitText has no acknowledgement. Do not resend an unconfirmed commit.
    suspend fun confirmDelivery(): Boolean {
        if (!imePending) return true
        imePending = false
        val saved = undo ?: return false
        repeat(3) {
            kotlinx.coroutines.delay(80)
            if (undo !== saved) return false
            val node = focusedEditor()
            if (node != null && node.refresh() && matches(node, saved.editor) &&
                node.text?.toString() == saved.edit.text) return true
        }
        forgetUndo()
        return false
    }

    private var capturedEditor: Editor? = null
    private var lastFocusEventEditor: AccessibilityNodeInfo? = null

    private fun focusedEditor(): AccessibilityNodeInfo? {
        val appWindow = windows.singleOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused }
        val root = if (appWindow != null) appWindow.root else rootInActiveWindow
        val node = root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: lastFocusEventEditor?.takeIf {
                it.windowId == (appWindow?.id ?: root?.windowId) && it.refresh()
            }
        return node?.takeIf {
            (appWindow == null || it.windowId == appWindow.id) &&
                it.isEditable && it.isFocused && it.isEnabled && !it.isPassword && it.isVisibleToUser
        }
    }

    fun clearCapturedEditor() {
        capturedEditor = null
    }

    fun captureEditor() {
        forgetUndo()
        imePending = false
        capturedEditor = focusedEditor()?.let { node ->
            val input = if (Build.VERSION.SDK_INT >= 33) inputMethod?.currentInputEditorInfo else null
            Editor(node, node.window?.title?.toString(), input?.takeIf { it.packageName == node.packageName?.toString() }, editorPane(node))
        }
        if (capturedEditor == null) DiagnosticLog.add("No focused editable field at recording or insertion")
    }

    private fun inputStillTargets(editor: Editor): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val original = editor.input ?: return false
        val current = inputMethod?.currentInputEditorInfo ?: return false
        if (current === original) return true
        // A keyboard restart creates new EditorInfo even when the app, window and field
        // remain focused. Require an explicit field identifier before using that connection.
        if (current.packageName != original.packageName || current.fieldId != original.fieldId ||
            current.fieldName != original.fieldName || current.inputType != original.inputType) return false
        return original.fieldId > 0 || !original.fieldName.isNullOrBlank()
    }

    suspend fun deliverTranscription(text: String): Boolean {
        // When the mic changes state Android can briefly return no focus or a stale node.
        // Retry discovery of the original target only. A navigation event cancels the capture.
        repeat(3) {
            if (insertInCapturedEditor(text)) return true
            if (capturedEditor == null) return false
            kotlinx.coroutines.delay(100)
        }
        val inserted = insertInCapturedEditor(text)
        capturedEditor = null
        if (!inserted) DiagnosticLog.add("Automatic insertion could not verify the focused field")
        return inserted
    }

    fun insertInCapturedEditor(newText: String): Boolean {
        val expected = capturedEditor ?: return false
        val node = focusedEditor() ?: return false
        if (!node.refresh()) return false
        capturedEditor = null
        if (!matches(node, expected)) {
            DiagnosticLog.add("Automatic insertion stopped because the editor identity changed")
            return false
        }

        val hint = Build.VERSION.SDK_INT >= 26 && node.isShowingHintText
        val original = if (hint) "" else node.text?.toString().orEmpty()
        val start = node.textSelectionStart
        val end = node.textSelectionEnd
        val snapshot = if (start in 0..original.length && end in 0..original.length &&
            (hint || node.text != null)) {
            selectionEdit(original, start, end, newText)?.let { Undo(expected, original, start, end, it) }
        } else null

        // IME commit works with rich editors that do not implement ACTION_SET_TEXT or
        // expose selection offsets. Android applies it at the current selection.
        if (Build.VERSION.SDK_INT >= 33 && inputStillTargets(expected)) {
            val connection = inputMethod?.currentInputConnection
            if (connection != null) {
                val previous = node.text ?: ""
                val append = !node.isShowingHintText && previous.isNotEmpty() &&
                    node.textSelectionStart == previous.length && node.textSelectionEnd == previous.length &&
                    !previous.last().isWhitespace()
                undo = snapshot
                imePending = true
                connection.commitText(if (append) " $newText" else newText, 1, null)
                return true
            }
        }

        val showingHint = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            node.isShowingHintText
        val text = if (showingHint) "" else node.text?.toString().orEmpty()
        val edit = selectionEdit(text, node.textSelectionStart, node.textSelectionEnd, newText)
        if (edit == null) {
            DiagnosticLog.add("Editor did not expose a valid text selection")
            return false
        }
        val inserted = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, edit.text)
        })
        if (inserted) {
            undo = snapshot
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, edit.cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, edit.cursor)
            })
        }
        if (!inserted) DiagnosticLog.add("Editor declined the set-text action")
        return inserted
    }
}
