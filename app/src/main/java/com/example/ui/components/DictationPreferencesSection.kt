package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DictationPreferencesSection(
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
                summary = "Removes filler words and applies formatting.",
                selected = transcriptionMode == "smart",
                last = false,
                onClick = { onModeSelect("smart") }
            )
            SettingsChoiceRow(
                title = "Verbatim",
                summary = "Keeps your spoken wording as close to the original as possible.",
                selected = transcriptionMode == "verbatim",
                first = false,
                onClick = { onModeSelect("verbatim") }
            )
        }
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
