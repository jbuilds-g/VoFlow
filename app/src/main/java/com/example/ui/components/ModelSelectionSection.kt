package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.GeminiModel

@Composable
fun ModelSelectionSection(
    selectedModel: String,
    models: List<GeminiModel>,
    hasSavedApiKey: Boolean,
    isLoading: Boolean,
    loadError: String?,
    onRefresh: () -> Unit,
    onModelSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = models.firstOrNull { it.id == selectedModel }
    val colors = MaterialTheme.colorScheme
    val message = when {
        isLoading -> "Checking Gemini for available models…"
        loadError != null -> loadError
        !hasSavedApiKey -> "Save your API key to load models."
        models.isEmpty() -> "Gemini returned no eligible models for this key."
        selected == null -> "Your saved model is missing from this catalog. Choose an available model."
        else -> null
    }

    SettingsGroup("Model", modifier) {
        Box(Modifier.fillMaxWidth()) {
            SettingsLinkRow(
                title = "Gemini model",
                summary = selected?.displayName ?: selectedModel,
                enabled = models.isNotEmpty(),
                last = false,
                leadingContent = { SettingsIcon(Icons.Rounded.Tune, colors.secondaryContainer) }
            ) { expanded = true }
            DropdownMenu(
                expanded = expanded && models.isNotEmpty(),
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 360.dp)
            ) {
                models.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    model.displayName,
                                    fontWeight = if (model.id == selectedModel) FontWeight.Bold else FontWeight.Normal
                                )
                                if (model.displayName != model.id) {
                                    Text(model.id, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        },
                        onClick = {
                            onModelSelect(model.id)
                            expanded = false
                        }
                    )
                }
            }
        }
        val canRefresh = hasSavedApiKey && !isLoading
        SettingsRow(
            title = "Refresh models",
            first = false,
            last = message == null,
            enabled = canRefresh,
            modifier = Modifier.clickable(enabled = canRefresh, role = Role.Button, onClick = onRefresh),
            leadingContent = { SettingsIcon(Icons.Rounded.Refresh, colors.secondaryContainer) }
        )
        if (message != null) {
            SettingsRow(
                title = message,
                first = false,
                leadingContent = if (isLoading) {
                    { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }
                } else null
            )
        }
    }
}
