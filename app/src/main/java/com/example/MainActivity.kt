package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.example.service.OverlayService
import com.example.service.OverlayState
import com.example.ui.components.AppTopBar
import com.example.ui.components.DashboardScreen
import com.example.ui.components.FloatingTabBar
import com.example.ui.components.HistoryScreen
import com.example.ui.components.SettingsPage
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SettingsTopBar
import com.example.ui.components.VoiceSandboxSection
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.screenBackground

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appearancePrefs = remember { getSharedPreferences("appearance", MODE_PRIVATE) }
            var appearance by remember {
                mutableStateOf(AppearanceMode.entries.firstOrNull {
                    it.name == appearancePrefs.getString("display_mode", null)
                } ?: AppearanceMode.SYSTEM)
            }
            var dynamicColors by remember { mutableStateOf(appearancePrefs.getBoolean("dynamic_color", true)) }

            MyApplicationTheme(appearance = appearance, dynamicColor = dynamicColors) {
                val uiState by viewModel.uiState.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val overlayState by OverlayService.overlayState.collectAsState()
                var selectedDestination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
                var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.ROOT) }
                var showDictationTest by rememberSaveable { mutableStateOf(false) }
                val pageStateHolder = rememberSaveableStateHolder()
                val inSettingsPage = selectedDestination == AppDestination.SETTINGS && settingsPage != SettingsPage.ROOT
                val showPrimaryNavigation = !inSettingsPage && !showDictationTest
                val goBack = {
                    when {
                        showDictationTest -> showDictationTest = false
                        inSettingsPage -> settingsPage = SettingsPage.ROOT
                        else -> selectedDestination = AppDestination.HOME
                    }
                }
                val openDictationTest = { showDictationTest = true }
                val openApiSettings = {
                    showDictationTest = false
                    selectedDestination = AppDestination.SETTINGS
                    settingsPage = SettingsPage.AI
                }
                BackHandler(enabled = showDictationTest || selectedDestination != AppDestination.HOME, onBack = goBack)
                val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
                    viewModel.refreshPermissionStates()
                    if (!isGranted) Toast.makeText(this, "Microphone permission is required for dictation", Toast.LENGTH_SHORT).show()
                }
                val requestAudioPermission = {
                    audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }
                val requestOverlayPermission = {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
                val requestAccessibilityPermission = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                LaunchedEffect(selectedDestination) {
                    if (selectedDestination == AppDestination.SETTINGS) viewModel.loadAvailableModels()
                }
                LaunchedEffect(uiState.feedbackMessage) {
                    uiState.feedbackMessage?.let { msg -> snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short); viewModel.clearFeedback() }
                }
                BoxWithConstraints(Modifier.fillMaxSize().screenBackground()) {
                    val useRail = showPrimaryNavigation && maxWidth >= 840.dp && maxHeight >= 480.dp
                    val railWidth = 96.dp
                    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight().width(railWidth),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            header = {
                                FloatingActionButton(
                                    onClick = openDictationTest,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = "Try voice dictation")
                                }
                            }
                        ) {
                            AppDestination.entries.forEach { destination ->
                                NavigationRailItem(
                                    selected = selectedDestination == destination,
                                    onClick = { selectedDestination = destination },
                                    icon = { Icon(destination.icon, contentDescription = null) },
                                    label = { Text(destination.label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.padding(start = if (useRail) railWidth else 0.dp),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        topBar = {
                            when {
                                showDictationTest -> SettingsTopBar("Try voice dictation", onBack = goBack)
                                selectedDestination == AppDestination.SETTINGS -> SettingsTopBar(settingsPage.title, onBack = goBack)
                                else -> AppTopBar("VoFlow")
                            }
                        },
                        bottomBar = {
                            if (!useRail && showPrimaryNavigation && !keyboardVisible) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FloatingTabBar(
                                        destinations = AppDestination.entries,
                                        current = selectedDestination,
                                        labelFor = { it.label },
                                        iconFor = { it.icon },
                                        onSelect = { selectedDestination = it },
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    FloatingToolbarDefaults.StandardFloatingActionButton(
                                        onClick = openDictationTest,
                                        modifier = Modifier.size(56.dp),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        Icon(Icons.Rounded.Mic, contentDescription = "Try voice dictation")
                                    }
                                }
                            }
                        },
                        snackbarHost = {
                            SnackbarHost(snackbarHostState, modifier = Modifier.imePadding())
                        }
                    ) { innerPadding ->
                        val direction = LocalLayoutDirection.current
                        val viewportPadding = PaddingValues(
                            start = innerPadding.calculateStartPadding(direction),
                            top = innerPadding.calculateTopPadding(),
                            end = innerPadding.calculateEndPadding(direction)
                        )
                        val bottomPadding = if (keyboardVisible) 0.dp else innerPadding.calculateBottomPadding()
                        Box(
                            modifier = Modifier.fillMaxSize()
                                .padding(viewportPadding)
                                .consumeWindowInsets(viewportPadding)
                                .imePadding(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (showDictationTest) {
                                Box(
                                    Modifier.widthIn(max = 640.dp).fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding + 16.dp)
                                ) {
                                    VoiceSandboxSection(
                                        uiState = uiState,
                                        onTranscribedTextChange = viewModel::updateSandboxText,
                                        onClearText = viewModel::clearSandboxText,
                                        onCopyText = viewModel::copySandboxText,
                                        onEnableMic = { viewModel.toggleOverlayService(true) },
                                        onOpenSettings = openApiSettings,
                                        onRequestAudioPermission = requestAudioPermission,
                                        onRequestOverlayPermission = requestOverlayPermission,
                                        onRequestAccessibilityPermission = requestAccessibilityPermission
                                    )
                                }
                            } else pageStateHolder.SaveableStateProvider(selectedDestination) {
                                when (selectedDestination) {
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        apiKey = uiState.apiKey,
                                        onApiKeyChange = { viewModel.updateApiKey(it) },
                                        isValidatingApiKey = uiState.isValidatingApiKey,
                                        apiKeyValidationResult = uiState.apiKeyValidationResult,
                                        isApiKeyValid = uiState.isApiKeyValid,
                                        onValidateApiKey = { viewModel.validateAndSaveApiKey() },
                                        selectedModel = uiState.selectedModel,
                                        availableModels = uiState.availableModels,
                                        hasSavedApiKey = uiState.hasValidApiKey,
                                        isLoadingModels = uiState.isLoadingModels,
                                        modelsLoadError = uiState.modelsLoadError,
                                        onRefreshModels = viewModel::loadAvailableModels,
                                        onModelSelect = { viewModel.setSelectedModel(it) },
                                        privateMode = uiState.privateMode,
                                        onPrivateMode = viewModel::setPrivateMode,
                                        vocabulary = uiState.vocabulary,
                                        onVocabulary = viewModel::setVocabulary,
                                        transcriptionMode = uiState.transcriptionMode,
                                        onModeSelect = { viewModel.setTranscriptionMode(it) },
                                        useExperimentalOpus = uiState.useExperimentalOpus,
                                        isOpusSupported = uiState.isOpusSupported,
                                        isDictationBusy = overlayState == OverlayState.RECORDING || overlayState == OverlayState.PROCESSING,
                                        onExperimentalOpusChange = { viewModel.setExperimentalOpusEnabled(it) },
                                        hasAudioPermission = uiState.hasAudioPermission,
                                        hasOverlayPermission = uiState.hasOverlayPermission,
                                        hasAccessibilityPermission = uiState.hasAccessibilityPermission,
                                        onRequestAudioPermission = requestAudioPermission,
                                        onRequestOverlayPermission = requestOverlayPermission,
                                        onRequestAccessibilityPermission = requestAccessibilityPermission,
                                        page = settingsPage,
                                        onOpenPage = { settingsPage = it },
                                        appearance = appearance,
                                        onAppearanceChange = {
                                            appearance = it
                                            appearancePrefs.edit().putString("display_mode", it.name).apply()
                                        },
                                        dynamicColors = dynamicColors,
                                        onDynamicColorsChange = {
                                            dynamicColors = it
                                            appearancePrefs.edit().putBoolean("dynamic_color", it).apply()
                                        },
                                        bottomPadding = bottomPadding,
                                        modifier = Modifier.widthIn(max = 640.dp).fillMaxSize()
                                    )
                                    AppDestination.HISTORY -> HistoryScreen(
                                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                                        bottomPadding = bottomPadding
                                    )
                                    AppDestination.HOME -> DashboardScreen(
                                        uiState = uiState,
                                        onToggleOverlay = { viewModel.toggleOverlayService(it) },
                                        onOpenDictationTest = openDictationTest,
                                        onOpenApiSettings = openApiSettings,
                                        onRequestAudioPermission = requestAudioPermission,
                                        onRequestOverlayPermission = requestOverlayPermission,
                                        onRequestAccessibilityPermission = requestAccessibilityPermission,
                                        onOpenHistory = { selectedDestination = AppDestination.HISTORY },
                                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                                        bottomPadding = bottomPadding
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); viewModel.refreshPermissionStates() }
}

private enum class AppDestination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    HISTORY("History", Icons.Rounded.History),
    SETTINGS("Settings", Icons.Rounded.Settings)
}
