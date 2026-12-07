package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.service.AuraAccessibilityService
import com.example.service.OverlayService

@Composable
fun VoiceSandboxSection(
    uiState: MainUiState,
    onTranscribedTextChange: (String) -> Unit,
    onClearText: () -> Unit,
    onCopyText: () -> Unit,
    onEnableMic: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val accessibilityConnected by AuraAccessibilityService.isServiceConnected.collectAsState()
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }

    fun openKeyboard() {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("voice_sandbox_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Test the floating mic", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tap the text field to open your keyboard. See the floating mic? Tap it, speak, then tap it again to stop.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = uiState.sandboxTranscribedText,
                onValueChange = onTranscribedTextChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp, max = 240.dp)
                    .focusRequester(focusRequester).testTag("sandbox_text_field"),
                shape = MaterialTheme.shapes.medium,
                placeholder = { Text("Your dictation will appear here.") }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showHelp = !showHelp
                        showDiagnostics = false
                    }
                ) { Text(if (showHelp) "Close mic help" else "I don’t see the mic") }
                IconButton(
                    onClick = onCopyText,
                    enabled = uiState.sandboxTranscribedText.isNotBlank(),
                    modifier = Modifier.testTag("copy_transcribed_text_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text")
                }
                IconButton(
                    onClick = onClearText,
                    enabled = uiState.sandboxTranscribedText.isNotBlank(),
                    modifier = Modifier.testTag("clear_transcribed_text_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear text")
                }
            }
            if (showHelp) {
                val (message, label, action) = when {
                    !uiState.hasAudioPermission -> Triple(
                        "VoFlow needs microphone access to record your voice.",
                        "Allow microphone", onRequestAudioPermission
                    )
                    !uiState.hasOverlayPermission -> Triple(
                        "Allow VoFlow to appear over other apps so the floating mic can appear above your keyboard.",
                        "Open overlay settings", onRequestOverlayPermission
                    )
                    !uiState.hasAccessibilityPermission || !accessibilityConnected -> Triple(
                        "Turn on the VoFlow accessibility service so it can find the text field and insert your dictation.",
                        "Open accessibility settings", onRequestAccessibilityPermission
                    )
                    !uiState.hasValidApiKey -> Triple(
                        "Save your Gemini API key so VoFlow can transcribe your recording.",
                        "Open VoFlow settings", onOpenSettings
                    )
                    !uiState.isOverlayServiceRunning -> Triple(
                        "The floating mic is off.",
                        "Turn on floating mic", onEnableMic
                    )
                    else -> Triple(
                        "Open the keyboard and look for the mic. You can bring it back here if it was moved or dismissed.",
                        "Show mic again", {
                            openKeyboard()
                            OverlayService.showFloatingMicAgain()
                        }
                    )
                }
                Text(message, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = action) { Text(label) }

                if (uiState.isOverlayServiceRunning && accessibilityConnected && uiState.hasAccessibilityPermission &&
                    uiState.hasAudioPermission && uiState.hasOverlayPermission && uiState.hasValidApiKey
                ) {
                    Text("Can you see the mic now?", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            showHelp = false
                            showDiagnostics = false
                            openKeyboard()
                        }) { Text("Yes") }
                        TextButton(onClick = { showDiagnostics = true }) { Text("Still missing") }
                    }
                    if (showDiagnostics) {
                        val fieldFocused by OverlayService.isEditableFocused.collectAsState()
                        val micVisible by OverlayService.isFloatingMicVisible.collectAsState()
                        Text("Floating mic diagnostics", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Accessibility service connected\n" +
                                (if (fieldFocused) "Text field detected" else "No focused text field detected") + "\n" +
                                (if (micVisible) "The mic window is visible" else "The mic window is hidden"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
