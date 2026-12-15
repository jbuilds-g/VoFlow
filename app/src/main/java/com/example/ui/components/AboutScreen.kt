package com.example.ui.components

import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.BorderStroke
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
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
    val scrollState = key(page) { rememberScrollState() }
    val logEntries by DiagnosticLog.entries.collectAsState()
    var logsCopied by remember { mutableStateOf(false) }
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
            SettingsPage.ABOUT -> AboutVoFlow(githubProfile, githubAvatar)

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
}

@Composable
private fun SettingsIndex(onOpenPage: (SettingsPage) -> Unit) {
    val colors = MaterialTheme.colorScheme
    SettingsLinks(
        "VoFlow",
        SettingsLink(SettingsPage.AI, "Gemini API key and model selection", Icons.Rounded.Security, colors.primaryContainer),
        SettingsLink(SettingsPage.DICTATION, "Transcription mode and audio options", Icons.Rounded.Mic, colors.secondaryContainer),
        SettingsLink(SettingsPage.PERMISSIONS, "Microphone, overlay and accessibility access", Icons.Rounded.Accessibility, colors.tertiaryContainer),
        onNavigate = onOpenPage
    )
    SettingsLinks(
        "App",
        SettingsLink(SettingsPage.APPEARANCE, "Display mode and wallpaper colors", Icons.Rounded.Palette, colors.tertiaryContainer),
        SettingsLink(SettingsPage.DIAGNOSTICS, "View, copy or clear troubleshooting logs", Icons.Rounded.Tune, colors.secondaryContainer),
        SettingsLink(SettingsPage.ABOUT, "Version, source and licenses", Icons.Rounded.Info, colors.primaryContainer),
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

private data class SettingsLink(
    val page: SettingsPage,
    val summary: String,
    val icon: ImageVector,
    val iconContainerColor: Color
)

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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            links.forEachIndexed { index, link ->
                val topCorner = if (index == 0) 24.dp else 8.dp
                val bottomCorner = if (index == links.lastIndex) 24.dp else 8.dp
                Surface(
                    onClick = { onNavigate(link.page) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(
                        topStart = topCorner,
                        topEnd = topCorner,
                        bottomStart = bottomCorner,
                        bottomEnd = bottomCorner
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = link.iconContainerColor,
                            contentColor = contentColorFor(link.iconContainerColor)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(link.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                link.page.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                link.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsLinkRow(
    title: String,
    summary: String,
    icon: ImageVector,
    index: Int,
    count: Int,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.fillMaxWidth(),
        leadingContent = leadingContent ?: { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        supportingContent = { Text(summary) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) }
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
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
private fun AboutVoFlow(profile: GithubProfile?, avatar: Bitmap?) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var showLicenseDialog by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = Modifier.padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Icon(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(10.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("VoFlow", style = MaterialTheme.typography.titleLarge)
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
        }
    }

    SettingsGroup("Project") {
        SettingsLinkRow(
            title = "Source code",
            summary = "View the VoFlow repository on GitHub",
            icon = Icons.Rounded.Code,
            index = 0,
            count = 3
        ) { uriHandler.openUri("https://github.com/jbuilds-g/VoFlow") }
        SettingsLinkRow(
            title = profile?.name ?: "JBuilds",
            summary = "Developer · @${profile?.login ?: "jbuilds-g"}",
            icon = Icons.Rounded.Person,
            index = 1,
            count = 3,
            leadingContent = avatar?.let { bitmap ->
                {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(28.dp).clip(CircleShape)
                    )
                }
            }
        ) { uriHandler.openUri("https://github.com/jbuilds-g") }
        SettingsLinkRow(
            title = "Licenses & credits",
            summary = "Open-source licenses and Gemini attribution",
            icon = Icons.Rounded.Description,
            index = 2,
            count = 3
        ) { showLicenseDialog = true }
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            title = { Text("Licenses & credits") },
            text = {
                val fontLicense = remember(context) {
                    context.resources.openRawResource(R.raw.google_sans_flex_license).bufferedReader().use { it.readText() }
                }
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("VoFlow uses Google’s Gemini API for transcription.")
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
