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
import com.example.audio.AudioCaptureEngine
import com.example.data.GeminiApiClient
import com.example.data.SecurePreferences
import com.example.data.TranscriptionHistory
import com.example.service.AuraAccessibilityService
import com.example.service.OverlayService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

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
    val availableModels: List<String> = emptyList(),
    val isLoadingModels: Boolean = false,
    val modelsLoadError: String? = null,
    val canRetrySandbox: Boolean = false,
    val isSandboxRecording: Boolean = false,
    val isSandboxProcessing: Boolean = false,
    val sandboxRecordingSeconds: Int = 0,
    val sandboxTranscribedText: String = "",
    val lastErrorMessage: String? = null,
    val lastAudioInfo: String? = null,
    val feedbackMessage: String? = null
)

class MainViewModel internal constructor(
    application: Application,
    private val geminiApiClient: GeminiApiClient,
    private val audioCaptureEngine: AudioCaptureEngine,
    private val securePreferences: SecurePreferences
) : AndroidViewModel(application) {
    constructor(application: Application) : this(
        application, GeminiApiClient(), AudioCaptureEngine(application), SecurePreferences(application)
    )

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
    private var timerJob: Job? = null
    private var recordedAudioFile: File? = null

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
        val key = _uiState.value.apiKey.trim()
        if (key.isBlank()) {
            _uiState.update { it.copy(apiKeyValidationResult = "API Key cannot be blank.", isApiKeyValid = false, hasValidApiKey = false) }
            return
        }
        _uiState.update { it.copy(isValidatingApiKey = true, apiKeyValidationResult = null) }
        viewModelScope.launch {
            val result = geminiApiClient.testApiKey(key)
            if (result.isSuccess) {
                if (!securePreferences.setApiKey(key)) {
                    _uiState.update { it.copy(isValidatingApiKey = false, isApiKeyValid = false,
                        apiKeyValidationResult = "Could not save the key to secure storage. Try again.") }
                    return@launch
                }
                _uiState.update { it.copy(isValidatingApiKey = false, apiKeyValidationResult = "API Key validated & securely encrypted with AES-256!", isApiKeyValid = true, hasValidApiKey = true) }
                loadAvailableModels()
            } else {
                val err = result.exceptionOrNull()?.message ?: "Validation failed"
                _uiState.update { it.copy(isValidatingApiKey = false, apiKeyValidationResult = "Validation failed: $err", isApiKeyValid = false, hasValidApiKey = false) }
            }
        }
    }

    fun loadAvailableModels(forceRefresh: Boolean = false) {
        val key = securePreferences.getApiKey()
        if (key.isBlank()) return
        _uiState.update { it.copy(isLoadingModels = true, modelsLoadError = null) }
        viewModelScope.launch {
            val result = geminiApiClient.getAvailableFlashModels(key, forceRefresh)
            _uiState.update {
                val models = result.getOrElse { emptyList() }
                it.copy(isLoadingModels = false, availableModels = models, modelsLoadError = if (result.isFailure) result.exceptionOrNull()?.message ?: "Could not load models. Check your API key and connection." else null)
            }
        }
    }

    fun setSelectedModel(model: String) {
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

    fun startSandboxRecording() {
        if (_uiState.value.run { isSandboxRecording || isSandboxProcessing || canRetrySandbox }) return
        val key = securePreferences.getApiKey()
        if (key.isBlank()) { _uiState.update { it.copy(lastErrorMessage = "Please enter and save your Google AI Studio API key first.", feedbackMessage = "Please configure your Gemini API Key in settings.") }; return }
        val res = audioCaptureEngine.startRecording()
        if (res.isSuccess) {
            recordedAudioFile = res.getOrNull()
            _uiState.update { it.copy(isSandboxRecording = true, sandboxRecordingSeconds = 0, lastErrorMessage = null, lastAudioInfo = null, feedbackMessage = null) }
            timerJob?.cancel()
            timerJob = viewModelScope.launch { while (true) { delay(1000); _uiState.update { it.copy(sandboxRecordingSeconds = it.sandboxRecordingSeconds + 1) } } }
        } else { val err = res.exceptionOrNull()?.message ?: "Microphone error"; _uiState.update { it.copy(lastErrorMessage = "Microphone error: $err", feedbackMessage = "Microphone error: $err") } }
    }

    fun stopSandboxRecording() {
        if (!_uiState.value.isSandboxRecording) return
        timerJob?.cancel()
        _uiState.update { it.copy(isSandboxRecording = false, isSandboxProcessing = true) }
        viewModelScope.launch {
            val file = audioCaptureEngine.stopRecording()
            if (file == null) {
                recordedAudioFile = null
                _uiState.update { it.copy(isSandboxProcessing = false, lastErrorMessage = "Recording too short. Try again.") }
                return@launch
            }
            _uiState.update { it.copy(lastAudioInfo = "Recorded ${file.length() / 1024}KB (${it.sandboxRecordingSeconds}s)") }
            transcribeSandbox(file)
        }
    }

    fun retrySandbox() {
        if (!_uiState.value.canRetrySandbox) return
        val file = recordedAudioFile
        if (file == null || !file.exists()) {
            discardSandbox()
            return
        }
        _uiState.update { it.copy(canRetrySandbox = false, isSandboxProcessing = true, lastErrorMessage = null) }
        viewModelScope.launch { transcribeSandbox(file) }
    }

    fun discardSandbox() {
        if (!_uiState.value.canRetrySandbox) return
        recordedAudioFile?.delete()
        recordedAudioFile = null
        _uiState.update { it.copy(canRetrySandbox = false, lastErrorMessage = null, lastAudioInfo = null) }
    }

    private suspend fun transcribeSandbox(file: File) {
        val mode = _uiState.value.transcriptionMode
        val selectedModel = _uiState.value.selectedModel
        val result = geminiApiClient.transcribeAudio(apiKey = securePreferences.getApiKey(), audioFile = file, mode = mode, selectedModel = selectedModel)
        if (result.isSuccess) {
            val newText = (result.getOrNull() ?: "").trim()
            if (newText.isBlank()) {
                file.delete()
                recordedAudioFile = null
                _uiState.update { it.copy(isSandboxProcessing = false, lastErrorMessage = "No speech detected in audio.") }
                return
            }
            val historyEntry = TranscriptionHistory.save(
                context = getApplication(),
                sourceAudioFile = file,
                text = newText,
                durationMs = audioCaptureEngine.lastRecordingDurationMs,
                model = geminiApiClient.resolveModel(selectedModel),
                mode = mode
            )
            if (historyEntry == null) file.delete()
            recordedAudioFile = null
            _uiState.update { current ->
                val currentText = current.sandboxTranscribedText
                val combined = if (currentText.isNotBlank()) { if (currentText.endsWith(" ") || currentText.endsWith("\n")) "$currentText$newText" else "$currentText $newText" } else newText
                current.copy(isSandboxProcessing = false, sandboxTranscribedText = combined, lastErrorMessage = null, feedbackMessage = "Dictated ${newText.split(" ").size} words successfully!")
            }
        } else {
            val retry = result.exceptionOrNull() !is GeminiApiClient.NoSpeechDetectedException && file.exists()
            if (!retry) {
                file.delete()
                recordedAudioFile = null
            }
            val err = result.exceptionOrNull()?.message ?: "Transcription error"
            _uiState.update { it.copy(isSandboxProcessing = false, canRetrySandbox = retry, lastErrorMessage = err, feedbackMessage = "Dictation error: $err") }
        }
    }

    fun updateSandboxText(newText: String) { _uiState.update { it.copy(sandboxTranscribedText = newText) } }
    fun clearSandboxText() { _uiState.update { it.copy(sandboxTranscribedText = "", lastErrorMessage = null) } }
    fun clearErrorMessage() { _uiState.update { it.copy(lastErrorMessage = null) } }
    fun copySandboxText() { val text = _uiState.value.sandboxTranscribedText; if (text.isNotBlank()) { val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; clipboard.setPrimaryClip(ClipData.newPlainText("AuraVoice", text)); _uiState.update { it.copy(feedbackMessage = "Text copied to clipboard") } } }
    fun clearFeedback() { _uiState.update { it.copy(feedbackMessage = null) } }
    override fun onCleared() { super.onCleared(); timerJob?.cancel(); audioCaptureEngine.cancelRecording(); recordedAudioFile?.delete() }
}
