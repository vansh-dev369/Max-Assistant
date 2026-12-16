package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.local.AssistantLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

class MaxTtsEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var currentPitch = 1.0f
    private var currentRate = 1.05f
    private var pendingSpeak: (() -> Unit)? = null
    private var onCompleteCallback: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechLevel = MutableStateFlow(0f)
    val speechLevel: StateFlow<Float> = _speechLevel.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setPitch(currentPitch)
                tts?.setSpeechRate(currentRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        startSpeechLevelCadence()
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        _speechLevel.value = 0f
                        scope.launch {
                            onCompleteCallback?.invoke()
                            onCompleteCallback = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _speechLevel.value = 0f
                        scope.launch {
                            onCompleteCallback?.invoke()
                            onCompleteCallback = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        _speechLevel.value = 0f
                        scope.launch {
                            onCompleteCallback?.invoke()
                            onCompleteCallback = null
                        }
                    }
                })
                pendingSpeak?.invoke()
                pendingSpeak = null
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    private fun startSpeechLevelCadence() {
        scope.launch {
            var phase = 0f
            while (isActive && _isSpeaking.value) {
                phase += 0.45f
                val level = (0.45f + 0.4f * kotlin.math.sin(phase) + 0.15f * kotlin.math.cos(phase * 2.3f))
                    .coerceIn(0.15f, 1f)
                _speechLevel.value = level
                delay(55)
            }
            _speechLevel.value = 0f
        }
    }

    fun updateVoiceParams(pitch: Float, speechRate: Float) {
        currentPitch = pitch.coerceIn(0.6f, 1.6f)
        currentRate = speechRate.coerceIn(0.6f, 1.8f)
        if (isReady) {
            tts?.setPitch(currentPitch)
            tts?.setSpeechRate(currentRate)
        }
    }

    fun speak(
        rawText: String,
        language: AssistantLanguage,
        onDone: (() -> Unit)? = null
    ) {
        val cleanText = cleanForSpeech(rawText)
        if (cleanText.isBlank()) {
            onDone?.invoke()
            return
        }

        val action: () -> Unit = {
            val engine = tts
            if (engine != null && isReady) {
                val locale = Locale.forLanguageTag(language.ttsLocaleTag)
                val avail = engine.isLanguageAvailable(locale)
                if (avail >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = locale
                } else if (language == AssistantLanguage.HINDI) {
                    engine.language = Locale("hi", "IN")
                } else {
                    engine.language = Locale.US
                }
                engine.setPitch(currentPitch)
                engine.setSpeechRate(currentRate)
                onCompleteCallback = onDone
                val utteranceId = UUID.randomUUID().toString()
                engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            } else {
                onDone?.invoke()
            }
        }

        if (isReady) {
            action()
        } else {
            pendingSpeak = action
        }
    }

    fun stop() {
        onCompleteCallback = null
        _isSpeaking.value = false
        _speechLevel.value = 0f
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }

    private fun cleanForSpeech(text: String): String {
        return text
            .replace(Regex("[*#`~_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        private const val TAG = "MaxTtsEngine"
    }
}
