package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AssistantLanguage(val shortCode: String, val speechLocale: String, val ttsLocaleTag: String, val displayName: String) {
    ENGLISH("EN", "en-IN", "en-US", "English"),
    HINDI("HI", "hi-IN", "hi-IN", "हिन्दी")
}

data class AssistantSettings(
    val hasCustomApiKey: Boolean = false,
    val maskedApiKey: String = "",
    val useCustomApiKey: Boolean = false,
    val ttsPitch: Float = 1.0f,
    val ttsSpeechRate: Float = 1.05f,
    val language: AssistantLanguage = AssistantLanguage.ENGLISH,
    val wakeWordEnabled: Boolean = false
)

class SecureSettingsManager(context: Context) {
    private val appContext = context.applicationContext

    private val regularPrefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val encryptedPrefs: SharedPreferences by lazy {
        createEncryptedPrefs(appContext)
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AssistantSettings> = _settings.asStateFlow()

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "EncryptedSharedPreferences initialization failed, resetting keystore prefs", e)
            context.deleteSharedPreferences(ENCRYPTED_PREFS_NAME)
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    private fun loadSettings(): AssistantSettings {
        val apiKey = getGeminiApiKey().orEmpty()
        val langCode = regularPrefs.getString(KEY_LANGUAGE, AssistantLanguage.ENGLISH.shortCode)
        val language = AssistantLanguage.entries.firstOrNull { it.shortCode == langCode }
            ?: AssistantLanguage.ENGLISH
        return AssistantSettings(
            hasCustomApiKey = apiKey.isNotBlank(),
            maskedApiKey = maskKey(apiKey),
            useCustomApiKey = regularPrefs.getBoolean(KEY_USE_CUSTOM_KEY, false) && apiKey.isNotBlank(),
            ttsPitch = regularPrefs.getFloat(KEY_TTS_PITCH, 1.0f).coerceIn(0.6f, 1.6f),
            ttsSpeechRate = regularPrefs.getFloat(KEY_TTS_RATE, 1.05f).coerceIn(0.6f, 1.8f),
            language = language,
            wakeWordEnabled = regularPrefs.getBoolean(KEY_WAKE_WORD_ENABLED, false)
        )
    }

    fun getGeminiApiKey(): String? {
        return try {
            encryptedPrefs.getString(KEY_GEMINI_API_KEY, null)?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading encrypted API key", e)
            null
        }
    }

    fun saveGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        encryptedPrefs.edit().putString(KEY_GEMINI_API_KEY, trimmed).apply()
        if (trimmed.isNotBlank()) {
            regularPrefs.edit().putBoolean(KEY_USE_CUSTOM_KEY, true).apply()
        }
        _settings.value = loadSettings()
    }

    fun clearGeminiApiKey() {
        encryptedPrefs.edit().remove(KEY_GEMINI_API_KEY).apply()
        regularPrefs.edit().putBoolean(KEY_USE_CUSTOM_KEY, false).apply()
        _settings.value = loadSettings()
    }

    fun setUseCustomApiKey(enabled: Boolean) {
        regularPrefs.edit().putBoolean(KEY_USE_CUSTOM_KEY, enabled).apply()
        _settings.value = loadSettings()
    }

    fun setTtsPitch(pitch: Float) {
        regularPrefs.edit().putFloat(KEY_TTS_PITCH, pitch.coerceIn(0.6f, 1.6f)).apply()
        _settings.value = loadSettings()
    }

    fun setTtsSpeechRate(rate: Float) {
        regularPrefs.edit().putFloat(KEY_TTS_RATE, rate.coerceIn(0.6f, 1.8f)).apply()
        _settings.value = loadSettings()
    }

    fun setLanguage(language: AssistantLanguage) {
        regularPrefs.edit().putString(KEY_LANGUAGE, language.shortCode).apply()
        _settings.value = loadSettings()
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        regularPrefs.edit().putBoolean(KEY_WAKE_WORD_ENABLED, enabled).apply()
        _settings.value = loadSettings()
    }

    private fun maskKey(key: String): String {
        if (key.isBlank()) return ""
        if (key.length <= 8) return "••••••••"
        return "${key.take(4)}••••••••${key.takeLast(4)}"
    }

    companion object {
        private const val TAG = "SecureSettingsManager"
        private const val PREFS_NAME = "max_assistant_prefs"
        private const val ENCRYPTED_PREFS_NAME = "max_encrypted_secrets"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_USE_CUSTOM_KEY = "use_custom_api_key"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_TTS_RATE = "tts_speech_rate"
        private const val KEY_LANGUAGE = "assistant_language"
        private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"

        @Volatile
        private var INSTANCE: SecureSettingsManager? = null

        fun getInstance(context: Context): SecureSettingsManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SecureSettingsManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
