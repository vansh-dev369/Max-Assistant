package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AssistantLanguage
import com.example.data.local.SecureSettingsManager

class WakeWordForegroundService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var wakeRecognizer: SpeechRecognizer? = null
    private var backgroundTts: MaxTtsEngine? = null
    private lateinit var settingsManager: SecureSettingsManager

    private var isStopping = false
    private var wakeCooldownUntilMs = 0L

    private val restartRunnable = Runnable {
        if (!isStopping) {
            startWakeListeningCycle()
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsManager = SecureSettingsManager.getInstance(this)
        backgroundTts = MaxTtsEngine(this)
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopWakeServiceCleanly()
            return START_NOT_STICKY
        }

        if (!hasAudioPermission()) {
            Log.w(TAG, "RECORD_AUDIO permission missing; stopping WakeWordForegroundService")
            settingsManager.setWakeWordEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildPersistentNotification()
        ServiceCompat.startForeground(
            this,
            PERSISTENT_NOTIF_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
        )

        isStopping = false
        WakeWordBus.setServiceRunning(true)
        scheduleRestart(delayMs = 200L)
        return START_STICKY
    }

    override fun onDestroy() {
        isStopping = true
        mainHandler.removeCallbacks(restartRunnable)
        destroyWakeRecognizer()
        backgroundTts?.shutdown()
        backgroundTts = null
        WakeWordBus.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopWakeServiceCleanly() {
        isStopping = true
        mainHandler.removeCallbacks(restartRunnable)
        destroyWakeRecognizer()
        settingsManager.setWakeWordEnabled(false)
        WakeWordBus.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startWakeListeningCycle() {
        if (isStopping || !hasAudioPermission()) return

        if (WakeWordBus.isPausedForCommand.value) {
            destroyWakeRecognizer()
            scheduleRestart(delayMs = 600L)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e(TAG, "SpeechRecognizer unavailable on device")
            scheduleRestart(delayMs = 3000L)
            return
        }

        destroyWakeRecognizer()
        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            wakeRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    if (isStopping) return
                    val backoff = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_AUDIO -> 1200L
                        else -> 400L
                    }
                    scheduleRestart(delayMs = backoff)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!checkAndHandleWakeMatch(matches)) {
                        scheduleRestart(delayMs = 350L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    checkAndHandleWakeMatch(matches)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val language = settingsManager.settings.value.language
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechLocale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting wake listener", e)
            scheduleRestart(delayMs = 1500L)
        }
    }

    private fun checkAndHandleWakeMatch(hypotheses: List<String>?): Boolean {
        val now = System.currentTimeMillis()
        if (now < wakeCooldownUntilMs || WakeWordBus.isPausedForCommand.value) return false
        if (hypotheses.isNullOrEmpty()) return false

        for (candidate in hypotheses) {
            val match = WAKE_WORD_REGEX.find(candidate)
            if (match != null) {
                wakeCooldownUntilMs = now + 3500L
                val trailingCommand = candidate.substring(match.range.last + 1)
                    .trim(' ', ',', '.', '!', '?', ':')
                    .takeIf { it.isNotBlank() }

                Log.i(TAG, "Wake word 'Max' detected! inlineCommand=$trailingCommand")
                handleWakeWordDetected(trailingCommand)
                return true
            }
        }
        return false
    }

    private fun handleWakeWordDetected(inlineCommand: String?) {
        destroyWakeRecognizer()
        WakeWordBus.setPausedForCommand(true)

        val settings = settingsManager.settings.value
        val greeting = if (inlineCommand == null) {
            if (settings.language == AssistantLanguage.HINDI) "जी, बोलिए।" else "Yes, I'm listening."
        } else {
            if (settings.language == AssistantLanguage.HINDI) "ठीक है।" else "On it."
        }

        // Speak voice response immediately AND bring up Max HUD screen
        backgroundTts?.updateVoiceParams(settings.ttsPitch, settings.ttsSpeechRate)
        backgroundTts?.speak(greeting, settings.language)

        launchOrNotifyHud(inlineCommand)
        WakeWordBus.emitWakeTriggered(inlineCommand)
        scheduleRestart(delayMs = 1500L)
    }

    private fun launchOrNotifyHud(inlineCommand: String?) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_TRIGGERED
            putExtra(EXTRA_INLINE_COMMAND, inlineCommand)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            1002,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Attempt direct launch (succeeds when app is visible or foreground exemptions apply)
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Background activity launch deferred to wake notification", e)
        }

        // Also post a high-priority wake notification with fullScreenIntent & tap action
        val wakeNotification = NotificationCompat.Builder(this, WAKE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wake_alert_notification_title))
            .setContentText(inlineCommand ?: getString(R.string.wake_alert_notification_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setTimeoutAfter(6000L)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(WAKE_ALERT_NOTIF_ID, wakeNotification)
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (!isStopping) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun destroyWakeRecognizer() {
        try {
            wakeRecognizer?.stopListening()
            wakeRecognizer?.cancel()
            wakeRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            wakeRecognizer = null
        }
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun buildPersistentNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, WakeWordForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1003,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, PERSISTENT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wake_service_notification_title))
            .setContentText(getString(R.string.wake_service_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Pause Sentry", stopPending)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val persistent = NotificationChannel(
                PERSISTENT_CHANNEL_ID,
                "Max Wake-Word Sentry",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Max listening in the background for the wake word."
                setShowBadge(false)
            }
            val alert = NotificationChannel(
                WAKE_ALERT_CHANNEL_ID,
                "Max Wake Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Immediate activation alert when Max hears your wake word."
            }
            nm.createNotificationChannel(persistent)
            nm.createNotificationChannel(alert)
        }
    }

    companion object {
        private const val TAG = "WakeWordService"
        private const val PERSISTENT_CHANNEL_ID = "max_wake_persistent_channel"
        private const val WAKE_ALERT_CHANNEL_ID = "max_wake_alert_channel"
        private const val PERSISTENT_NOTIF_ID = 4041
        private const val WAKE_ALERT_NOTIF_ID = 4042

        const val ACTION_START = "com.example.voice.ACTION_START_WAKE"
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE"
        const val ACTION_WAKE_TRIGGERED = "com.example.voice.ACTION_WAKE_TRIGGERED"
        const val EXTRA_INLINE_COMMAND = "extra_inline_command"

        // Matches standalone "max" (case-insensitive) or Hindi "मैक्स" without requiring "Hey"
        private val WAKE_WORD_REGEX = Regex("(?:^|\\b)(?:max|मैक्स)(?:\\b|$)", RegexOption.IGNORE_CASE)

        fun start(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
