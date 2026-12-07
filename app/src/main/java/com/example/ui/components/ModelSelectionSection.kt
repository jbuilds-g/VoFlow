package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val colorScheme = MaterialTheme.colorScheme

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Gemini model",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = onRefresh,
                    enabled = hasSavedApiKey && !isLoading
                ) { Text("Refresh") }
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { expanded = true },
                    enabled = models.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(selected?.displayName ?: selectedModel)
                }
                DropdownMenu(
                    expanded = expanded && models.isNotEmpty(),
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.heightIn(max = 360.dp)
                ) {
                    models.forEach { model ->
                        DropdownMenuItem(
                            text = {
                                Column {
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
            val message = when {
                isLoading -> "Checking Gemini for available models…"
                loadError != null -> loadError
                !hasSavedApiKey -> "Save your API key to load models."
                models.isEmpty() -> "Gemini returned no eligible models for this key."
                selected == null -> "Your saved model is missing from this catalog. Choose an available model."
                else -> null
            }
            if (message != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (loadError != null) colorScheme.error else colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
