package com.example

import android.content.Intent
import android.net.Uri
import com.example.service.OverlayState
import com.example.service.OverlayService
import android.os.Build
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.SettingsPage
import com.example.ui.components.SettingsScreen
import com.example.ui.components.HistoryScreen
import com.example.ui.components.DashboardScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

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
                val inSettingsPage = selectedDestination == AppDestination.SETTINGS && settingsPage != SettingsPage.ROOT
                val goBack = {
                    if (inSettingsPage) settingsPage = SettingsPage.ROOT
                    else selectedDestination = AppDestination.HOME
                }
                BackHandler(enabled = selectedDestination != AppDestination.HOME, onBack = goBack)
                val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
                    viewModel.refreshPermissionStates()
                    if (!isGranted) Toast.makeText(this, "Microphone permission is required for dictation", Toast.LENGTH_SHORT).show()
                }
                LaunchedEffect(selectedDestination) {
                    if (selectedDestination == AppDestination.SETTINGS) viewModel.loadAvailableModels()
                }
                LaunchedEffect(uiState.feedbackMessage) {
                    uiState.feedbackMessage?.let { msg -> snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short); viewModel.clearFeedback() }
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val useRail = !inSettingsPage && maxWidth >= 840.dp && maxHeight >= 480.dp
                    val railWidth = 96.dp
                    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                    if (useRail) {
                        NavigationRail(modifier = Modifier.width(railWidth)) {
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
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            if (!useRail && !inSettingsPage && !keyboardVisible) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppBottomNavigation(
                                        selectedDestination = selectedDestination,
                                        onDestinationSelected = { selectedDestination = it }
                                    )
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
                                    transcriptionMode = uiState.transcriptionMode,
                                    onModeSelect = { viewModel.setTranscriptionMode(it) },
                                    useExperimentalOpus = uiState.useExperimentalOpus,
                                    isOpusSupported = uiState.isOpusSupported,
                                    isDictationBusy = overlayState == OverlayState.RECORDING || overlayState == OverlayState.PROCESSING,
                                    onExperimentalOpusChange = { viewModel.setExperimentalOpusEnabled(it) },
                                    hasAudioPermission = uiState.hasAudioPermission,
                                    hasOverlayPermission = uiState.hasOverlayPermission,
                                    hasAccessibilityPermission = uiState.hasAccessibilityPermission,
                                    onRequestAudioPermission = { audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                                    onRequestOverlayPermission = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                                    onRequestAccessibilityPermission = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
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
                                    onBack = goBack,
                                    bottomPadding = bottomPadding,
                                    modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()
                                )
                                AppDestination.HISTORY -> HistoryScreen(
                                    modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                                    bottomPadding = bottomPadding
                                )
                                AppDestination.HOME -> DashboardScreen(
                                    uiState = uiState,
                                    onToggleOverlay = { viewModel.toggleOverlayService(it) },
                                    onSandboxTextChange = { viewModel.updateSandboxText(it) },
                                    onClearSandboxText = { viewModel.clearSandboxText() },
                                    onCopySandboxText = { viewModel.copySandboxText() },
                                    onOpenSettings = { selectedDestination = AppDestination.SETTINGS },
                                    onRequestAudioPermission = { audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                                    onRequestOverlayPermission = { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                                    onRequestAccessibilityPermission = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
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

    override fun onResume() { super.onResume(); viewModel.refreshPermissionStates() }
}

private enum class AppDestination(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("Home", Icons.Outlined.Home, Icons.Filled.Home),
    HISTORY("History", Icons.Outlined.History, Icons.Filled.History),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Filled.Settings)
}

@Composable
private fun AppBottomNavigation(
    selectedDestination: AppDestination,
    onDestinationSelected: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        color = colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        shape = CircleShape
    ) {
        BoxWithConstraints(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
            val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
            val labelWidth = with(LocalDensity.current) {
                rememberTextMeasurer().measure(selectedDestination.label, labelStyle).size.width.toDp()
            }
            val showLabel = maxWidth >= 184.dp + labelWidth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppDestination.entries.forEach { destination ->
                    ExpressivePillNavItem(
                        destination = destination,
                        selected = selectedDestination == destination,
                        showLabel = showLabel,
                        onClick = { onDestinationSelected(destination) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpressivePillNavItem(
    destination: AppDestination,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "navContainerColor"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "navContentColor"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.96f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "navScale"
    )

    Surface(
        modifier = Modifier
            .height(52.dp)
            .widthIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .semantics { this.selected = selected }
            .clickable(
                role = Role.Tab,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (selected) 16.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (selected) destination.selectedIcon else destination.icon,
                contentDescription = destination.label,
                modifier = Modifier.size(22.dp)
            )
            AnimatedVisibility(
                visible = selected && showLabel,
                enter = expandHorizontally(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                ) + fadeIn(),
                exit = shrinkHorizontally(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                ) + fadeOut()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
