package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DictationPreferencesSection(
    privateMode: Boolean,
    onPrivateMode: (Boolean) -> Unit,
    vocabulary: String,
    onVocabulary: (String) -> Unit,
    transcriptionMode: String,
    onModeSelect: (String) -> Unit,
    useExperimentalOpus: Boolean,
    isOpusSupported: Boolean,
    isBusy: Boolean,
    onExperimentalOpusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SettingsGroup("Transcription mode", Modifier.selectableGroup()) {
            SettingsChoiceRow(
                title = "Smart",
                summary = "Uses a second request to remove fillers and resolve corrections.",
                selected = transcriptionMode == "smart",
                last = false,
                onClick = { onModeSelect("smart") }
            )
            SettingsChoiceRow(
                title = "Quick",
                summary = "One request with basic cleanup. Dedicated transcription models return verbatim text.",
                selected = transcriptionMode == "quick",
                first = false,
                last = false,
                onClick = { onModeSelect("quick") }
            )
            SettingsChoiceRow(
                title = "Verbatim",
                summary = "Keeps your spoken wording as close to the original as possible.",
                selected = transcriptionMode == "verbatim",
                first = false,
                onClick = { onModeSelect("verbatim") }
            )
        }
        SettingsGroup("History") {
            SettingsRow(
                title = "Private mode",
                summary = "Skip local history. Audio still goes to Gemini.",
                enabled = !isBusy,
                modifier = Modifier.toggleable(privateMode, enabled = !isBusy, role = Role.Switch, onValueChange = onPrivateMode),
                trailingContent = { StateIconSwitch(privateMode, onCheckedChange = null, enabled = !isBusy) }
            )
        }
        androidx.compose.material3.OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = vocabulary,
            onValueChange = onVocabulary,
            label = { androidx.compose.material3.Text("Preferred spellings") },
            supportingText = { androidx.compose.material3.Text("Sent to Gemini with prompts. Up to 1,000 characters. Dedicated transcription models only use these in Smart editing.") },
            maxLines = 4
        )
        SettingsGroup("Recording format", Modifier.selectableGroup()) {
            SettingsChoiceRow(
                title = "AAC",
                summary = "Recommended for most devices.",
                selected = !useExperimentalOpus,
                enabled = !isBusy,
                last = false,
                onClick = { onExperimentalOpusChange(false) }
            )
            SettingsChoiceRow(
                title = "Opus",
                summary = if (isOpusSupported) {
                    "Experimental. Records in Ogg and falls back to AAC if Opus cannot start."
                } else {
                    "Requires Android 10 or newer."
                },
                selected = useExperimentalOpus,
                enabled = isOpusSupported && !isBusy,
                first = false,
                onClick = { onExperimentalOpusChange(true) }
            )
        }
    }
}
