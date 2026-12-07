package com.example

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GeminiApiClient
import com.example.data.GeminiModel
import com.example.data.SecurePreferences
import com.example.service.AuraAccessibilityService
import com.example.service.OverlayService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val hasAudioPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val isOverlayServiceRunning: Boolean = false,
    val apiKey: String = "",
    val hasValidApiKey: Boolean = false,
    val isValidatingApiKey: Boolean = false,
    val apiKeyValidationResult: String? = null,
    val isApiKeyValid: Boolean? = null,
    val transcriptionMode: String = "smart",
    val selectedModel: String = "auto",
    val useExperimentalOpus: Boolean = false,
    val isOpusSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
    val availableModels: List<GeminiModel> = emptyList(),
    val isLoadingModels: Boolean = false,
    val modelsLoadError: String? = null,
    val sandboxTranscribedText: String = "",
    val feedbackMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val geminiApiClient = GeminiApiClient()
    private val securePreferences = SecurePreferences(application)
    private var modelLoadJob: Job? = null

    private val _uiState = MutableStateFlow(
        MainUiState(
            apiKey = securePreferences.getApiKey(),
            hasValidApiKey = securePreferences.hasValidApiKey(),
            transcriptionMode = securePreferences.getTranscriptionMode(),
            selectedModel = securePreferences.getSelectedModel(),
            useExperimentalOpus = securePreferences.isExperimentalOpusEnabled()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        refreshPermissionStates()
        viewModelScope.launch {
            OverlayService.isServiceRunning.collect { isRunning ->
                _uiState.update { it.copy(isOverlayServiceRunning = isRunning) }
            }
        }
    }

    fun refreshPermissionStates() {
        val context = getApplication<Application>()
        val hasAudio = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        val hasAccessibility = AuraAccessibilityService.isAccessibilitySettingsEnabled(context)
        _uiState.update { it.copy(hasAudioPermission = hasAudio, hasOverlayPermission = hasOverlay, hasAccessibilityPermission = hasAccessibility, hasValidApiKey = securePreferences.hasValidApiKey()) }
    }

    fun updateApiKey(newKey: String) { _uiState.update { it.copy(apiKey = newKey, apiKeyValidationResult = null, isApiKeyValid = null) } }

    fun validateAndSaveApiKey() {
        if (_uiState.value.isValidatingApiKey) return
        val key = _uiState.value.apiKey.trim()
        if (key.isBlank()) {
            _uiState.update { it.copy(apiKeyValidationResult = "API key cannot be blank.", isApiKeyValid = false) }
            return
        }
        _uiState.update { it.copy(isValidatingApiKey = true, apiKeyValidationResult = null) }
        viewModelScope.launch {
            val result = geminiApiClient.getAvailableModels(key)
            if (_uiState.value.apiKey.trim() != key) {
                _uiState.update { it.copy(isValidatingApiKey = false) }
                return@launch
            }
            val error = when {
                result.isFailure -> result.exceptionOrNull()?.message ?: "Validation failed."
                !securePreferences.setApiKey(key) -> "Could not save the key to secure storage. Try again."
                else -> null
            }
            if (error == null) modelLoadJob?.cancel()
            _uiState.update {
                val validated = it.copy(
                    isValidatingApiKey = false,
                    isApiKeyValid = error == null,
                    apiKeyValidationResult = error ?: "API key validated and securely saved."
                )
                if (error == null) validated.copy(
                    hasValidApiKey = true,
                    availableModels = result.getOrThrow(),
                    isLoadingModels = false,
                    modelsLoadError = null
                ) else validated
            }
        }
    }

    fun loadAvailableModels() {
        if (modelLoadJob?.isActive == true) return
        val key = securePreferences.getApiKey()
        if (key.isBlank()) return
        _uiState.update { it.copy(isLoadingModels = true, modelsLoadError = null) }
        modelLoadJob = viewModelScope.launch {
            val result = geminiApiClient.getAvailableModels(key)
            _uiState.update {
                it.copy(
                    isLoadingModels = false,
                    availableModels = result.getOrElse { _ -> it.availableModels },
                    modelsLoadError = result.exceptionOrNull()?.let { error ->
                        error.message ?: "Check your API key and connection."
                    }
                )
            }
        }
    }

    fun setSelectedModel(model: String) {
        if (_uiState.value.availableModels.none { it.id == model }) return
        securePreferences.setSelectedModel(model)
        _uiState.update { it.copy(selectedModel = model) }
    }

    fun setTranscriptionMode(mode: String) { securePreferences.setTranscriptionMode(mode); _uiState.update { it.copy(transcriptionMode = mode) } }

    fun setExperimentalOpusEnabled(enabled: Boolean) {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val value = enabled && supported
        securePreferences.setExperimentalOpusEnabled(value)
        _uiState.update { it.copy(useExperimentalOpus = value, isOpusSupported = supported) }
    }

    fun toggleOverlayService(enable: Boolean) {
        val context = getApplication<Application>()
        if (enable) {
            if (!_uiState.value.hasAudioPermission || !_uiState.value.hasOverlayPermission) { _uiState.update { it.copy(feedbackMessage = "Please grant Microphone and Overlay permissions first.") }; return }
            if (!_uiState.value.hasValidApiKey) { _uiState.update { it.copy(feedbackMessage = "Please enter and save your Gemini API Key first.") }; return }
            OverlayService.start(context); securePreferences.setOverlayActive(true)
        } else { OverlayService.stop(context); securePreferences.setOverlayActive(false) }
    }

    fun updateSandboxText(newText: String) { _uiState.update { it.copy(sandboxTranscribedText = newText) } }
    fun clearSandboxText() { _uiState.update { it.copy(sandboxTranscribedText = "") } }
    fun copySandboxText() { val text = _uiState.value.sandboxTranscribedText; if (text.isNotBlank()) { val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; clipboard.setPrimaryClip(ClipData.newPlainText("AuraVoice", text)); _uiState.update { it.copy(feedbackMessage = "Text copied to clipboard") } } }
    fun clearFeedback() { _uiState.update { it.copy(feedbackMessage = null) } }
}
