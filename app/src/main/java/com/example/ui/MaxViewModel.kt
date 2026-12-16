package com.example.ui

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.MaxAccessibilityService
import com.example.ai.MaxBrainEngine
import com.example.data.local.AssistantLanguage
import com.example.data.local.AssistantSettings
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.MaxDatabase
import com.example.data.local.MaxMemoryRepository
import com.example.data.local.SecureSettingsManager
import com.example.data.local.UserMemoryEntity
import com.example.tools.AndroidToolExecutor
import com.example.voice.MaxSpeechRecognizer
import com.example.voice.MaxTtsEngine
import com.example.voice.WakeWordBus
import com.example.voice.WakeWordForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MaxOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

data class PermissionSnapshot(
    val microphone: Boolean = false,
    val contacts: Boolean = false,
    val sms: Boolean = false,
    val phone: Boolean = false,
    val notifications: Boolean = false,
    val overlay: Boolean = false,
    val batteryExempt: Boolean = false,
    val accessibility: Boolean = false,
    val writeSettings: Boolean = false
)

data class MaxUiState(
    val orbState: MaxOrbState = MaxOrbState.IDLE,
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val inputDraft: String = "",
    val errorMessage: String? = null,
    val messages: List<ConversationMessageEntity> = emptyList(),
    val memories: List<UserMemoryEntity> = emptyList(),
    val settings: AssistantSettings = AssistantSettings(),
    val isWakeServiceRunning: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val permissions: PermissionSnapshot = PermissionSnapshot()
)

class MaxViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsManager = SecureSettingsManager.getInstance(appContext)
    private val database = MaxDatabase.getInstance(appContext)
    private val memoryRepository = MaxMemoryRepository(database.maxDao(), settingsManager)
    private val toolExecutor = AndroidToolExecutor(appContext, memoryRepository)
    private val brainEngine = MaxBrainEngine(settingsManager, memoryRepository, toolExecutor)
    private val speechRecognizer = MaxSpeechRecognizer(appContext)
    private val ttsEngine = MaxTtsEngine(appContext)

    private val _orbState = MutableStateFlow(MaxOrbState.IDLE)
    private val _inputDraft = MutableStateFlow("")
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _permissions = MutableStateFlow(readPermissionSnapshot())

    private val audioLevelFlow = combine(
        speechRecognizer.isListening,
        speechRecognizer.rmsLevel,
        ttsEngine.isSpeaking,
        ttsEngine.speechLevel
    ) { listening, rms, speaking, ttsLvl ->
        when {
            listening -> rms
            speaking -> ttsLvl
            else -> 0f
        }
    }

    private val transientFlow = combine(
        _orbState,
        audioLevelFlow,
        speechRecognizer.partialText,
        _inputDraft,
        _errorMessage
    ) { orb, audio, partial, draft, err ->
        TransientTuple(orb, audio, partial, draft, err)
    }

    private val permissionsAndWakeFlow = combine(
        WakeWordBus.isServiceRunning,
        _permissions,
        MaxAccessibilityService.isConnected
    ) { wakeRunning, perms, accessibilityLive ->
        wakeRunning to perms.copy(accessibility = perms.accessibility || accessibilityLive)
    }

    val uiState: StateFlow<MaxUiState> = combine(
        transientFlow,
        memoryRepository.messages,
        memoryRepository.memories,
        settingsManager.settings,
        permissionsAndWakeFlow
    ) { transient, msgs, mems, settings, permsAndWake ->
        val effectiveOrbState = when {
            speechRecognizer.isListening.value -> MaxOrbState.LISTENING
            ttsEngine.isSpeaking.value && transient.orbState != MaxOrbState.THINKING -> MaxOrbState.SPEAKING
            else -> transient.orbState
        }
        val perms = permsAndWake.second
        MaxUiState(
            orbState = effectiveOrbState,
            audioLevel = transient.audioLevel,
            partialTranscript = transient.partialText,
            inputDraft = transient.inputDraft,
            errorMessage = transient.errorMessage,
            messages = msgs,
            memories = mems,
            settings = settings,
            isWakeServiceRunning = permsAndWake.first,
            hasMicPermission = perms.microphone,
            hasContactsPermission = perms.contacts,
            permissions = perms
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MaxUiState(
            settings = settingsManager.settings.value,
            hasMicPermission = _permissions.value.microphone,
            hasContactsPermission = _permissions.value.contacts,
            permissions = _permissions.value
        )
    )

    init {
        val currentSettings = settingsManager.settings.value
        ttsEngine.updateVoiceParams(currentSettings.ttsPitch, currentSettings.ttsSpeechRate)

        if (currentSettings.wakeWordEnabled && _permissions.value.microphone && !WakeWordBus.isServiceRunning.value) {
            WakeWordForegroundService.start(appContext)
        }

        viewModelScope.launch {
            WakeWordBus.wakeEvents.collect { event ->
                handleWakeWordEvent(event.inlineCommand)
            }
        }
    }

    fun refreshPermissions() {
        _permissions.value = readPermissionSnapshot()
    }

    fun handleWakeWordLaunchIntent(inlineCommand: String?) {
        if (!inlineCommand.isNullOrBlank()) {
            submitPrompt(inlineCommand, speakReply = true)
        } else {
            viewModelScope.launch {
                // Give service TTS greeting a moment to finish before opening command mic
                delay(1100L)
                if (_orbState.value == MaxOrbState.IDLE && _permissions.value.microphone) {
                    startListeningInternal()
                }
            }
        }
    }

    private fun handleWakeWordEvent(inlineCommand: String?) {
        if (!inlineCommand.isNullOrBlank()) {
            submitPrompt(inlineCommand, speakReply = true)
        } else {
            viewModelScope.launch {
                delay(1100L)
                if (_orbState.value == MaxOrbState.IDLE && _permissions.value.microphone) {
                    startListeningInternal()
                }
            }
        }
    }

    fun onInputDraftChanged(newDraft: String) {
        _inputDraft.value = newDraft
    }

    fun sendDraftCommand() {
        val text = _inputDraft.value.trim()
        if (text.isEmpty()) return
        _inputDraft.value = ""
        submitPrompt(text, speakReply = true)
    }

    fun sendQuickPrompt(prompt: String) {
        submitPrompt(prompt, speakReply = true)
    }

    fun toggleMicListening() {
        refreshPermissions()
        if (!_permissions.value.microphone) {
            _errorMessage.value = "Microphone permission is required for voice input."
            _orbState.value = MaxOrbState.ERROR
            return
        }

        when {
            speechRecognizer.isListening.value || _orbState.value == MaxOrbState.LISTENING -> {
                speechRecognizer.stopListening()
                WakeWordBus.setPausedForCommand(false)
                _orbState.value = MaxOrbState.IDLE
            }
            ttsEngine.isSpeaking.value || _orbState.value == MaxOrbState.SPEAKING -> {
                ttsEngine.stop()
                startListeningInternal()
            }
            _orbState.value == MaxOrbState.THINKING -> {
                // Ignore while processing request
            }
            else -> {
                startListeningInternal()
            }
        }
    }

    fun stopSpeaking() {
        ttsEngine.stop()
        WakeWordBus.setPausedForCommand(false)
        if (_orbState.value == MaxOrbState.SPEAKING) {
            _orbState.value = MaxOrbState.IDLE
        }
    }

    fun speakMessageAgain(text: String) {
        val settings = settingsManager.settings.value
        ttsEngine.updateVoiceParams(settings.ttsPitch, settings.ttsSpeechRate)
        _orbState.value = MaxOrbState.SPEAKING
        ttsEngine.speak(text, settings.language) {
            if (_orbState.value == MaxOrbState.SPEAKING) {
                _orbState.value = MaxOrbState.IDLE
            }
        }
    }

    private fun startListeningInternal() {
        _errorMessage.value = null
        ttsEngine.stop()
        WakeWordBus.setPausedForCommand(true)
        _orbState.value = MaxOrbState.LISTENING

        val activeLang = settingsManager.settings.value.language
        speechRecognizer.startListening(
            language = activeLang,
            onResult = { transcript ->
                submitPrompt(transcript, speakReply = true)
            },
            onError = { msg ->
                WakeWordBus.setPausedForCommand(false)
                _errorMessage.value = msg
                _orbState.value = MaxOrbState.ERROR
            }
        )
    }

    private fun submitPrompt(prompt: String, speakReply: Boolean) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return

        viewModelScope.launch {
            val activeLang = settingsManager.settings.value.language
            _errorMessage.value = null
            _orbState.value = MaxOrbState.THINKING
            WakeWordBus.setPausedForCommand(true)

            try {
                val recentMessages = memoryRepository.getRecentMessages(limit = 16)
                val memories = memoryRepository.getAllMemories()
                memoryRepository.addUserMessage(cleanPrompt, activeLang.shortCode)

                val result = brainEngine.processUserTurn(
                    userMessage = cleanPrompt,
                    recentMessages = recentMessages,
                    memories = memories,
                    language = activeLang
                )

                result.executedTools.forEach { toolResult ->
                    memoryRepository.addToolActionMessage(
                        toolName = toolResult.toolName,
                        argsSummary = toolResult.argsSummary,
                        resultMessage = toolResult.outputMessage,
                        languageCode = activeLang.shortCode
                    )
                }

                memoryRepository.addAssistantMessage(result.replyText, activeLang.shortCode)

                if (speakReply) {
                    val settings = settingsManager.settings.value
                    ttsEngine.updateVoiceParams(settings.ttsPitch, settings.ttsSpeechRate)
                    _orbState.value = MaxOrbState.SPEAKING
                    ttsEngine.speak(result.replyText, activeLang) {
                        WakeWordBus.setPausedForCommand(false)
                        if (_orbState.value == MaxOrbState.SPEAKING) {
                            _orbState.value = MaxOrbState.IDLE
                        }
                    }
                } else {
                    WakeWordBus.setPausedForCommand(false)
                    _orbState.value = MaxOrbState.IDLE
                }
            } catch (e: CancellationException) {
                WakeWordBus.setPausedForCommand(false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MaxBrainEngine failed", e)
                WakeWordBus.setPausedForCommand(false)
                val friendlyError = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Max encountered a connection fault. Please try again."
                _errorMessage.value = friendlyError
                _orbState.value = MaxOrbState.ERROR
            }
        }
    }

    fun toggleLanguage() {
        val next = if (settingsManager.settings.value.language == AssistantLanguage.ENGLISH) {
            AssistantLanguage.HINDI
        } else {
            AssistantLanguage.ENGLISH
        }
        settingsManager.setLanguage(next)
    }

    fun setLanguage(language: AssistantLanguage) {
        settingsManager.setLanguage(language)
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        refreshPermissions()
        if (enabled && !_permissions.value.microphone) {
            _errorMessage.value = "Grant Microphone access before enabling Wake-Word Sentry."
            settingsManager.setWakeWordEnabled(false)
            return
        }
        settingsManager.setWakeWordEnabled(enabled)
        if (enabled) {
            WakeWordForegroundService.start(appContext)
        } else {
            WakeWordForegroundService.stop(appContext)
        }
    }

    fun saveApiKey(key: String) {
        settingsManager.saveGeminiApiKey(key)
    }

    fun clearApiKey() {
        settingsManager.clearGeminiApiKey()
    }

    fun setUseCustomApiKey(enabled: Boolean) {
        settingsManager.setUseCustomApiKey(enabled)
    }

    fun setTtsPitch(pitch: Float) {
        settingsManager.setTtsPitch(pitch)
        ttsEngine.updateVoiceParams(pitch, settingsManager.settings.value.ttsSpeechRate)
    }

    fun setTtsSpeechRate(rate: Float) {
        settingsManager.setTtsSpeechRate(rate)
        ttsEngine.updateVoiceParams(settingsManager.settings.value.ttsPitch, rate)
    }

    fun testTtsVoice() {
        val s = settingsManager.settings.value
        val sample = if (s.language == AssistantLanguage.HINDI) {
            "नमस्ते, मैं मैक्स हूँ। आपकी सहायता के लिए तैयार हूँ।"
        } else {
            "Max neural voice calibrated and ready for your command."
        }
        speakMessageAgain(sample)
    }

    fun deleteMemory(key: String) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(key)
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            memoryRepository.clearConversationHistory()
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryRepository.clearAllMemories()
        }
    }

    fun dismissError() {
        _errorMessage.value = null
        if (_orbState.value == MaxOrbState.ERROR) {
            _orbState.value = MaxOrbState.IDLE
        }
    }

    private fun readPermissionSnapshot(): PermissionSnapshot {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            checkPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else true

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) ?: false

        val accessibilityActive = MaxAccessibilityService.getInstance() != null || isAccessibilityServiceEnabled()

        return PermissionSnapshot(
            microphone = checkPermission(Manifest.permission.RECORD_AUDIO),
            contacts = checkPermission(Manifest.permission.READ_CONTACTS),
            sms = checkPermission(Manifest.permission.SEND_SMS),
            phone = checkPermission(Manifest.permission.CALL_PHONE),
            notifications = notificationsGranted,
            overlay = Settings.canDrawOverlays(appContext),
            batteryExempt = batteryExempt,
            accessibility = accessibilityActive,
            writeSettings = Settings.System.canWrite(appContext)
        )
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        return try {
            val enabled = Settings.Secure.getInt(
                appContext.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            )
            if (enabled != 1) return false
            val expected = ComponentName(appContext, MaxAccessibilityService::class.java).flattenToString()
            val settingValue = Settings.Secure.getString(
                appContext.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(settingValue)
            while (splitter.hasNext()) {
                if (splitter.next().equals(expected, ignoreCase = true)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun checkPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    override fun onCleared() {
        speechRecognizer.stopListening()
        ttsEngine.shutdown()
        super.onCleared()
    }

    private data class TransientTuple(
        val orbState: MaxOrbState,
        val audioLevel: Float,
        val partialText: String,
        val inputDraft: String,
        val errorMessage: String?
    )

    companion object {
        private const val TAG = "MaxViewModel"
    }
}
