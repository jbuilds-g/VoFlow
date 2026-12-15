package com.example.ui.components

import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.BorderStroke
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import com.example.BuildConfig
import com.example.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DiagnosticLog
import com.example.data.GeminiModel
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal enum class SettingsPage(val title: String) {
    ROOT("Settings"),
    AI("AI & Models"),
    DICTATION("Dictation"),
    PERMISSIONS("Permissions"),
    APPEARANCE("Appearance"),
    DIAGNOSTICS("Diagnostics & logs"),
    ABOUT("About VoFlow")
}

@Composable
internal fun SettingsScreen(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    isValidatingApiKey: Boolean,
    apiKeyValidationResult: String?,
    isApiKeyValid: Boolean?,
    onValidateApiKey: () -> Unit,
    selectedModel: String,
    availableModels: List<GeminiModel>,
    hasSavedApiKey: Boolean,
    onModelSelect: (String) -> Unit,
    transcriptionMode: String,
    onModeSelect: (String) -> Unit,
    useExperimentalOpus: Boolean,
    isOpusSupported: Boolean,
    isDictationBusy: Boolean,
    onExperimentalOpusChange: (Boolean) -> Unit,
    hasAudioPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    isLoadingModels: Boolean,
    modelsLoadError: String?,
    onRefreshModels: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    page: SettingsPage,
    onOpenPage: (SettingsPage) -> Unit,
    appearance: AppearanceMode,
    onAppearanceChange: (AppearanceMode) -> Unit,
    dynamicColors: Boolean,
    onDynamicColorsChange: (Boolean) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val scrollState = key(page) { rememberScrollState() }
    val logEntries by DiagnosticLog.entries.collectAsState()
    var logsCopied by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var githubProfile by remember { mutableStateOf<GithubProfile?>(null) }
    var githubAvatar by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(page) {
        if (page != SettingsPage.ABOUT || githubProfile != null) return@LaunchedEffect
        val profile = fetchGithubProfile("jbuilds-g")
        githubProfile = profile
        if (profile?.avatarUrl != null) {
            githubAvatar = fetchGithubAvatar(profile.avatarUrl)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        when (page) {
            SettingsPage.ROOT -> SettingsIndex(onOpenPage)
            SettingsPage.AI -> {
                ApiKeySection(
                    apiKey = apiKey,
                    onApiKeyChange = onApiKeyChange,
                    isValidating = isValidatingApiKey,
                    validationResult = apiKeyValidationResult,
                    isValidationSuccess = isApiKeyValid,
                    onValidateKey = onValidateApiKey,
                    modifier = Modifier.fillMaxWidth()
                )

                ModelSelectionSection(
                    selectedModel = selectedModel,
                    models = availableModels,
                    isLoading = isLoadingModels,
                    loadError = modelsLoadError,
                    hasSavedApiKey = hasSavedApiKey,
                    onRefresh = onRefreshModels,
                    onModelSelect = onModelSelect,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SettingsPage.DICTATION -> {
                DictationPreferencesSection(
                    transcriptionMode = transcriptionMode,
                    onModeSelect = onModeSelect,
                    useExperimentalOpus = useExperimentalOpus,
                    isOpusSupported = isOpusSupported,
                    isBusy = isDictationBusy,
                    onExperimentalOpusChange = onExperimentalOpusChange,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SettingsPage.PERMISSIONS -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PermissionCard(
                        title = "Microphone Access",
                        description = "Captures the audio used for voice dictation.",
                        icon = Icons.Rounded.Mic,
                        isGranted = hasAudioPermission,
                        actionButtonText = "Grant Audio Permission",
                        testTagPrefix = "about_permission_audio",
                        onActionClick = onRequestAudioPermission
                    )
                    PermissionCard(
                        title = "Display Over Other Apps",
                        description = "Allows the floating dictation button to appear above other apps.",
                        icon = Icons.Rounded.Layers,
                        isGranted = hasOverlayPermission,
                        actionButtonText = "Allow Draw Over Apps",
                        testTagPrefix = "about_permission_overlay",
                        onActionClick = onRequestOverlayPermission
                    )
                    PermissionCard(
                        title = "Accessibility Service",
                        description = "Detects editable fields and inserts dictated text into the active app.",
                        icon = Icons.Rounded.Accessibility,
                        isGranted = hasAccessibilityPermission,
                        actionButtonText = "Enable Accessibility",
                        testTagPrefix = "about_permission_accessibility",
                        onActionClick = onRequestAccessibilityPermission
                    )
                }
            }

            SettingsPage.APPEARANCE -> AppearanceSettings(
                appearance, onAppearanceChange, dynamicColors, onDynamicColorsChange
            )
            SettingsPage.ABOUT -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colorScheme.primaryContainer,
                                modifier = Modifier.size(104.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("VoFlow", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("AI Voice Dictation", style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                            }
                            Box(
                                modifier = Modifier.clip(MaterialTheme.shapes.medium).background(colorScheme.primaryContainer)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colorScheme.onPrimaryContainer)
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                        Text("Developer", style = MaterialTheme.typography.labelLarge, color = colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(8.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/jbuilds-g")))
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerHighest)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(52.dp).clip(CircleShape).background(colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (githubAvatar != null) {
                                        Image(
                                            bitmap = githubAvatar!!.asImageBitmap(),
                                            contentDescription = "GitHub profile picture",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_github),
                                            contentDescription = "GitHub profile",
                                            tint = colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        githubProfile?.name ?: "JBuilds",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "@${githubProfile?.login ?: "jbuilds-g"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { showLicenseDialog = true }, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Licenses")
                            }
                            OutlinedButton(
                                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/jbuilds-g/VoFlow"))) },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_github),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("View Source", maxLines = 1)
                            }
                        }
                    }
                }

                AboutArchitectureCard()
            }

            SettingsPage.DIAGNOSTICS -> {
                DiagnosticLogsCard(
                    expanded = true,
                    entries = logEntries,
                    onToggle = {},
                    onClear = { DiagnosticLog.clear() },
                    onCopy = {
                        val text = logEntries.joinToString("\\n") { entry ->
                            "${entry.timestamp}  ${entry.message}"
                        }
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText("VoFlow diagnostic logs", text))
                        logsCopied = true
                    },
                    copyLabel = if (logsCopied) "Logs copied" else "Copy logs"
                )
            }
        }
    }

    if (page == SettingsPage.ABOUT && showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("Licenses") },
            text = {
                val fontLicense = remember(context) {
                    context.resources.openRawResource(R.raw.google_sans_flex_license).bufferedReader().use { it.readText() }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        """MIT License

Copyright (c) 2026 JBuilds

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.""",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(fontLicense, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenseDialog = false }) {
                    Text("Done")
                }
            }
        )
    }
}


@Composable
private fun SettingsIndex(onOpenPage: (SettingsPage) -> Unit) {
    SettingsLinks("VoFlow",
        SettingsLink(SettingsPage.AI, "Gemini API key and model selection", Icons.Rounded.Security),
        SettingsLink(SettingsPage.DICTATION, "Transcription mode and audio options", Icons.Rounded.Mic),
        SettingsLink(SettingsPage.PERMISSIONS, "Microphone, overlay and accessibility access", Icons.Rounded.Accessibility),
        onNavigate = onOpenPage
    )
    SettingsLinks("App",
        SettingsLink(SettingsPage.APPEARANCE, "Display mode and wallpaper colors", Icons.Rounded.Palette),
        SettingsLink(SettingsPage.DIAGNOSTICS, "View, copy or clear troubleshooting logs", Icons.Rounded.Tune),
        SettingsLink(SettingsPage.ABOUT, "Version, source and licenses", Icons.Rounded.Info),
        onNavigate = onOpenPage
    )
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Column(
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            content()
        }
    }
}

private data class SettingsLink(val page: SettingsPage, val summary: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsLinks(
    title: String,
    vararg links: SettingsLink,
    onNavigate: (SettingsPage) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            links.forEachIndexed { index, link ->
                SegmentedListItem(
                    onClick = { onNavigate(link.page) },
                    shapes = ListItemDefaults.segmentedShapes(index, links.size),
                    modifier = Modifier.fillMaxWidth(),
                    leadingContent = { Icon(link.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    supportingContent = { Text(link.summary) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) }
                ) {
                    Text(link.page.title, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun AppearanceSettings(
    appearance: AppearanceMode,
    onAppearanceChange: (AppearanceMode) -> Unit,
    dynamicColors: Boolean,
    onDynamicColorsChange: (Boolean) -> Unit
) {
    val rowColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    SettingsGroup("Display mode") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 304.dp * LocalDensity.current.fontScale) 4 else 2
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val colors = MaterialTheme.colorScheme
                val shape = MaterialTheme.shapes.medium
                AppearanceMode.entries.forEach { mode ->
                    val selected = appearance == mode
                    val icon = when (mode) {
                        AppearanceMode.SYSTEM -> Icons.Rounded.Settings
                        AppearanceMode.LIGHT -> Icons.Rounded.LightMode
                        AppearanceMode.DARK -> Icons.Rounded.DarkMode
                        AppearanceMode.AMOLED -> Icons.Rounded.Contrast
                    }
                    Column(
                        modifier = Modifier.weight(1f)
                            .clip(shape)
                            .selectable(selected, role = Role.RadioButton) { onAppearanceChange(mode) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = shape,
                            color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            border = if (selected) BorderStroke(2.dp, colors.primary) else null
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null)
                            }
                        }
                        Text(
                            mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        SettingsGroup("Color") {
            ListItem(
                modifier = Modifier.toggleable(dynamicColors, role = Role.Switch, onValueChange = onDynamicColorsChange),
                headlineContent = { Text("Wallpaper colors") },
                supportingContent = { Text("Use colors from your Android wallpaper") },
                trailingContent = { StateIconSwitch(dynamicColors, onCheckedChange = null) },
                colors = rowColors
            )
        }
    }
}

private data class GithubProfile(
    val name: String?,
    val login: String,
    val avatarUrl: String?
)

private suspend fun fetchGithubProfile(login: String): GithubProfile? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL("https://api.github.com/users/$login").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "VoFlow")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            val json = connection.inputStream.bufferedReader().use { reader -> reader.readText() }
            val objectJson = JSONObject(json)
            GithubProfile(
                name = objectJson.optString("name").takeIf { value -> value.isNotBlank() },
                login = objectJson.optString("login", login),
                avatarUrl = objectJson.optString("avatar_url").takeIf { value -> value.isNotBlank() }
            )
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

private suspend fun fetchGithubAvatar(url: String): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "VoFlow")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.use(BitmapFactory::decodeStream)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

@Composable
private fun AboutArchitectureCard(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = colorScheme.onPrimaryContainer)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text("How VoFlow Works", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Text(
                text = "VoFlow watches for editable text fields through Android Accessibility, shows the floating microphone only when typing, records your speech, and sends the audio to Gemini for transcription. Dictation is then inserted into the active field, with clipboard fallback when no field is available.",
                style = MaterialTheme.typography.bodySmall.copy(color = colorScheme.onSurfaceVariant, lineHeight = 20.sp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("The overlay hides automatically when you are not typing.", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DiagnosticLogsCard(
    expanded: Boolean,
    entries: List<DiagnosticLog.Entry>,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    onCopy: () -> Unit,
    copyLabel: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        onClick = onToggle
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Technical Logs", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        if (entries.isEmpty()) "No diagnostic events yet" else "${entries.size} recent event${if (entries.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (expanded && entries.isNotEmpty()) {
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = copyLabel)
                    }
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear logs")
                    }
                }
            }

            if (expanded) {
                Spacer(modifier = Modifier.height(12.dp))
                if (entries.isEmpty()) {
                    Text(
                        "Logs record model selection, performance timings, device/thermal snapshots, Shizuku availability, fallback attempts, and errors. API keys, audio, and transcripts are never stored here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colorScheme.surface)
                            .border(1.dp, colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        entries.asReversed().forEach { entry ->
                            Text(
                                "${entry.timestamp}  ${entry.message}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Logs stay in memory and are cleared when the app process ends or when you clear them.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
