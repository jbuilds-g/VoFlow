package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun PermissionCard(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    actionButtonText: String,
    testTagPrefix: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    first: Boolean = true,
    last: Boolean = true
) {
    val status = if (isGranted) "Granted" else "Required"
    val rowModifier = modifier.testTag("${testTagPrefix}_card")
    SettingsRow(
        title = title,
        summary = "$description\n$status",
        first = first,
        last = last,
        modifier = if (isGranted) rowModifier else rowModifier.clickable(
            onClickLabel = actionButtonText,
            role = Role.Button,
            onClick = onActionClick
        ),
        leadingContent = {
            SettingsIcon(
                icon,
                if (isGranted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
            )
        },
        trailingContent = {
            Icon(
                if (isGranted) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    )
}
