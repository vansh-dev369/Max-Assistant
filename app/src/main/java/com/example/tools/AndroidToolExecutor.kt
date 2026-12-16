package com.example.tools

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.accessibility.MaxAccessibilityService
import com.example.data.local.MaxMemoryRepository
import kotlin.math.min

data class ToolExecutionResult(
    val toolName: String,
    val argsSummary: String,
    val success: Boolean,
    val outputMessage: String
)

private data class ContactMatch(
    val displayName: String,
    val phoneNumber: String
)

class AndroidToolExecutor(
    private val context: Context,
    private val memoryRepository: MaxMemoryRepository
) {
    @Volatile
    private var isTorchOn = false

    suspend fun execute(name: String, args: Map<String, String>): ToolExecutionResult {
        return when (name) {
            TOOL_MAKE_CALL -> makeCall(args["contact_name"].orEmpty())
            TOOL_SEND_SMS -> sendSms(
                contactName = args["contact_name"].orEmpty(),
                message = args["message"].orEmpty()
            )
            TOOL_SEND_VIA_APP -> sendMessageViaApp(
                appName = args["app_name"].orEmpty(),
                contactName = args["contact_name"].orEmpty(),
                message = args["message"].orEmpty()
            )
            TOOL_OPEN_APP -> openApp(args["app_name"].orEmpty())
            TOOL_WEB_SEARCH -> webSearch(
                query = args["query"].orEmpty(),
                platform = args["platform"].orEmpty()
            )
            TOOL_SYSTEM_CONTROL -> systemControl(
                action = args["action"].orEmpty(),
                value = args["value"]
            )
            TOOL_SCREEN_ACTION -> screenAction(
                command = args["command"].orEmpty(),
                targetText = args["target_text"]
            )
            TOOL_SAVE_MEMORY -> saveUserMemory(
                key = args["preference_key"].orEmpty(),
                value = args["preference_value"].orEmpty()
            )
            else -> ToolExecutionResult(
                toolName = name,
                argsSummary = args.entries.joinToString(", ") { "${it.key}=${it.value}" },
                success = false,
                outputMessage = "Unknown device tool: $name"
            )
        }
    }

    // 1. CALLS & SMS MODULE
    private fun makeCall(contactName: String): ToolExecutionResult {
        val target = contactName.trim()
        if (target.isEmpty()) {
            return ToolExecutionResult(TOOL_MAKE_CALL, "empty", false, "No contact name or phone number provided.")
        }

        val match = resolveContactNumber(target)
        val number = match?.phoneNumber
        val label = match?.displayName ?: target

        return try {
            if (number != null && hasPermission(Manifest.permission.CALL_PHONE)) {
                val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                ToolExecutionResult(
                    toolName = TOOL_MAKE_CALL,
                    argsSummary = "$label ($number)",
                    success = true,
                    outputMessage = "Calling $label ($number) now."
                )
            } else if (number != null) {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                ToolExecutionResult(
                    toolName = TOOL_MAKE_CALL,
                    argsSummary = "$label ($number)",
                    success = true,
                    outputMessage = "Phone call permission is not granted yet, so I opened the dialer for $label ($number)."
                )
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                val reason = if (hasPermission(Manifest.permission.READ_CONTACTS)) {
                    "No contact matching \"$target\" was found in your contacts"
                } else {
                    "Contacts permission is missing"
                }
                ToolExecutionResult(
                    toolName = TOOL_MAKE_CALL,
                    argsSummary = target,
                    success = false,
                    outputMessage = "$reason. Opened the phone dialer instead."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "makeCall failed", e)
            ToolExecutionResult(TOOL_MAKE_CALL, target, false, "Unable to place call: ${e.localizedMessage}")
        }
    }

    private fun sendSms(contactName: String, message: String): ToolExecutionResult {
        val target = contactName.trim()
        val body = message.trim()
        if (target.isEmpty() || body.isEmpty()) {
            return ToolExecutionResult(TOOL_SEND_SMS, target, false, "Both contact name and message text are required.")
        }

        val match = resolveContactNumber(target)
        val number = match?.phoneNumber
        val label = match?.displayName ?: target

        return try {
            if (number != null && hasPermission(Manifest.permission.SEND_SMS)) {
                val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                val parts = smsManager.divideMessage(body)
                if (parts.size > 1) {
                    smsManager.sendMultipartTextMessage(number, null, parts, null, null)
                } else {
                    smsManager.sendTextMessage(number, null, body, null, null)
                }
                ToolExecutionResult(
                    toolName = TOOL_SEND_SMS,
                    argsSummary = "$label • \"${body.take(28)}\"",
                    success = true,
                    outputMessage = "Sent SMS directly to $label ($number): \"$body\""
                )
            } else {
                val smsUri = if (number != null) {
                    Uri.parse("smsto:${Uri.encode(number)}")
                } else {
                    Uri.parse("smsto:")
                }
                val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                    putExtra("sms_body", body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(smsIntent)
                val note = when {
                    number == null -> "Contact \"$target\" was not resolved; opened SMS composer."
                    else -> "SEND_SMS permission is not granted; opened SMS composer for $label ($number)."
                }
                ToolExecutionResult(
                    toolName = TOOL_SEND_SMS,
                    argsSummary = "$label • \"${body.take(28)}\"",
                    success = true,
                    outputMessage = note
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "sendSms failed", e)
            ToolExecutionResult(TOOL_SEND_SMS, target, false, "Failed to send SMS: ${e.localizedMessage}")
        }
    }

    // 2. TELEGRAM, SIGNAL & WHATSAPP MESSAGING
    private fun sendMessageViaApp(
        appName: String,
        contactName: String,
        message: String
    ): ToolExecutionResult {
        val cleanApp = appName.trim().lowercase()
        val cleanContact = contactName.trim()
        val cleanMsg = message.trim()

        val targetPackage = when {
            "telegram" in cleanApp -> PKG_TELEGRAM
            "signal" in cleanApp -> PKG_SIGNAL
            "whatsapp" in cleanApp -> PKG_WHATSAPP
            else -> return ToolExecutionResult(
                TOOL_SEND_VIA_APP,
                "$appName -> $contactName",
                false,
                "Supported messaging apps are Telegram, Signal, and WhatsApp."
            )
        }

        if (!isPackageInstalled(targetPackage)) {
            return ToolExecutionResult(
                TOOL_SEND_VIA_APP,
                "$appName -> $cleanContact",
                false,
                "$appName ($targetPackage) is not installed on this device."
            )
        }

        val accessibility = MaxAccessibilityService.getInstance()
        return try {
            if (accessibility != null && cleanContact.isNotBlank() && cleanMsg.isNotBlank()) {
                MaxAccessibilityService.scheduleAutomatedMessage(
                    packageName = targetPackage,
                    contactName = cleanContact,
                    messageText = cleanMsg
                )
                val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    return ToolExecutionResult(
                        toolName = TOOL_SEND_VIA_APP,
                        argsSummary = "${appName.replaceFirstChar { it.uppercase() }} • $cleanContact",
                        success = true,
                        outputMessage = "Opened $appName and started automated delivery to $cleanContact via Max Accessibility Service."
                    )
                }
            }

            // Fallback: Targeted ACTION_SEND share intent (or WhatsApp direct deep-link if number resolved)
            if (targetPackage == PKG_WHATSAPP && cleanContact.isNotBlank()) {
                val contact = resolveContactNumber(cleanContact)
                if (contact != null) {
                    val digits = contact.phoneNumber.filter { it.isDigit() }
                    val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(cleanMsg)}")
                    val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                        setPackage(PKG_WHATSAPP)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(waIntent)
                    return ToolExecutionResult(
                        toolName = TOOL_SEND_VIA_APP,
                        argsSummary = "WhatsApp • ${contact.displayName}",
                        success = true,
                        outputMessage = "Opened WhatsApp chat with ${contact.displayName} with your message pre-filled."
                    )
                }
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, cleanMsg)
                setPackage(targetPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(shareIntent)
            val hint = if (accessibility == null) {
                "Opened $appName share picker with your message. Enable Max Accessibility Service in Permissions to automate selecting \"$cleanContact\" and pressing Send."
            } else {
                "Opened $appName share picker with your message."
            }
            ToolExecutionResult(
                toolName = TOOL_SEND_VIA_APP,
                argsSummary = "${appName.replaceFirstChar { it.uppercase() }} • $cleanContact",
                success = true,
                outputMessage = hint
            )
        } catch (e: Exception) {
            Log.e(TAG, "sendMessageViaApp failed", e)
            ToolExecutionResult(
                TOOL_SEND_VIA_APP,
                "$appName -> $cleanContact",
                false,
                "Unable to send via $appName: ${e.localizedMessage}"
            )
        }
    }

    // 3. FULL SYSTEM & APP CONTROL
    private fun openApp(appName: String): ToolExecutionResult {
        val query = appName.trim().lowercase()
        if (query.isEmpty()) {
            return ToolExecutionResult(TOOL_OPEN_APP, "empty", false, "No app name specified.")
        }

        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(mainIntent, 0)

            var bestPkg: String? = null
            var bestLabel: String? = null
            var bestScore = Int.MAX_VALUE

            for (info in resolveInfos) {
                val label = info.loadLabel(pm).toString().trim()
                val labelLower = label.lowercase()
                val pkg = info.activityInfo.packageName
                val score = when {
                    labelLower == query -> 0
                    labelLower.startsWith(query) -> 1
                    labelLower.contains(query) || query.contains(labelLower) -> 2
                    pkg.lowercase().contains(query) -> 3
                    else -> {
                        val dist = levenshtein(query, labelLower)
                        val maxLen = maxOf(query.length, labelLower.length)
                        if (maxLen > 0 && dist <= maxOf(2, maxLen / 3)) 10 + dist else Int.MAX_VALUE
                    }
                }
                if (score < bestScore) {
                    bestScore = score
                    bestPkg = pkg
                    bestLabel = label
                }
            }

            if (bestPkg != null && bestLabel != null) {
                val launchIntent = pm.getLaunchIntentForPackage(bestPkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launchIntent != null) {
                    context.startActivity(launchIntent)
                    return ToolExecutionResult(
                        toolName = TOOL_OPEN_APP,
                        argsSummary = bestLabel,
                        success = true,
                        outputMessage = "Launched $bestLabel."
                    )
                }
            }

            ToolExecutionResult(
                toolName = TOOL_OPEN_APP,
                argsSummary = appName,
                success = false,
                outputMessage = "Could not find an installed app matching \"$appName\"."
            )
        } catch (e: Exception) {
            Log.e(TAG, "openApp failed", e)
            ToolExecutionResult(TOOL_OPEN_APP, appName, false, "Failed to launch $appName: ${e.localizedMessage}")
        }
    }

    private fun webSearch(query: String, platform: String): ToolExecutionResult {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return ToolExecutionResult(TOOL_WEB_SEARCH, "empty", false, "Search query was empty.")
        }
        val targetPlatform = platform.trim().lowercase()

        return try {
            when {
                "youtube" in targetPlatform -> {
                    val ytUri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
                    val ytIntent = Intent(Intent.ACTION_VIEW, ytUri).apply {
                        if (isPackageInstalled(PKG_YOUTUBE)) {
                            setPackage(PKG_YOUTUBE)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(ytIntent)
                    ToolExecutionResult(
                        toolName = TOOL_WEB_SEARCH,
                        argsSummary = "YouTube • $cleanQuery",
                        success = true,
                        outputMessage = "Opened YouTube search for \"$cleanQuery\"."
                    )
                }
                "chrome" in targetPlatform -> {
                    val url = Uri.parse("https://www.google.com/search?q=${Uri.encode(cleanQuery)}")
                    val chromeIntent = Intent(Intent.ACTION_VIEW, url).apply {
                        if (isPackageInstalled(PKG_CHROME)) {
                            setPackage(PKG_CHROME)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chromeIntent)
                    ToolExecutionResult(
                        toolName = TOOL_WEB_SEARCH,
                        argsSummary = "Chrome • $cleanQuery",
                        success = true,
                        outputMessage = "Searched \"$cleanQuery\" in Chrome."
                    )
                }
                else -> {
                    val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, cleanQuery)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (searchIntent.resolveActivity(context.packageManager) != null) {
                        context.startActivity(searchIntent)
                    } else {
                        val browserIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/search?q=${Uri.encode(cleanQuery)}")
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(browserIntent)
                    }
                    ToolExecutionResult(
                        toolName = TOOL_WEB_SEARCH,
                        argsSummary = "Web • $cleanQuery",
                        success = true,
                        outputMessage = "Opened web search for \"$cleanQuery\"."
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "webSearch failed", e)
            ToolExecutionResult(TOOL_WEB_SEARCH, cleanQuery, false, "Web search failed: ${e.localizedMessage}")
        }
    }

    private fun systemControl(action: String, value: String?): ToolExecutionResult {
        val cmd = action.trim().uppercase()
        val valStr = value?.trim().orEmpty()

        return when (cmd) {
            "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> controlFlashlight(cmd)
            "VOLUME_SET", "VOLUME_UP", "VOLUME_DOWN", "VOLUME_MUTE" -> controlVolume(cmd, valStr)
            "BRIGHTNESS_SET" -> controlBrightness(valStr)
            "SET_ALARM" -> controlAlarm(valStr)
            "SET_TIMER" -> controlTimer(valStr)
            "BATTERY_STATUS" -> readBatteryStatus()
            "NETWORK_STATUS" -> readNetworkStatus()
            "WIFI_PANEL" -> openWifiPanel()
            "BLUETOOTH_SETTINGS" -> openBluetoothSettings()
            else -> ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                cmd,
                false,
                "Unsupported system control action: $action"
            )
        }
    }

    private fun controlFlashlight(cmd: String): ToolExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                cmd,
                false,
                "No camera flash hardware found on this device."
            )

            val desiredState = when (cmd) {
                "FLASHLIGHT_ON" -> true
                "FLASHLIGHT_OFF" -> false
                else -> !isTorchOn
            }
            cm.setTorchMode(cameraId, desiredState)
            isTorchOn = desiredState
            val stateWord = if (desiredState) "ON" else "OFF"
            ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                "Flashlight $stateWord",
                true,
                "Turned flashlight $stateWord."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight error", e)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, cmd, false, "Flashlight unavailable: ${e.localizedMessage}")
        }
    }

    private fun controlVolume(cmd: String, value: String): ToolExecutionResult {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            when (cmd) {
                "VOLUME_UP" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Media Volume Up", true, "Increased media volume.")
                }
                "VOLUME_DOWN" -> {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Media Volume Down", true, "Decreased media volume.")
                }
                "VOLUME_MUTE" -> {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Media Muted", true, "Muted media volume.")
                }
                else -> {
                    val percent = value.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100) ?: 50
                    val targetLevel = ((percent / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, targetLevel, AudioManager.FLAG_SHOW_UI)
                    ToolExecutionResult(
                        TOOL_SYSTEM_CONTROL,
                        "Volume $percent%",
                        true,
                        "Set media volume to $percent% ($targetLevel/$maxVol)."
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Volume error", e)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, cmd, false, "Failed adjusting volume: ${e.localizedMessage}")
        }
    }

    private fun controlBrightness(value: String): ToolExecutionResult {
        val percent = value.filter { it.isDigit() }.toIntOrNull()?.coerceIn(5, 100) ?: 60
        return try {
            if (!Settings.System.canWrite(context)) {
                val writeIntent = Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(writeIntent)
                return ToolExecutionResult(
                    TOOL_SYSTEM_CONTROL,
                    "Brightness $percent%",
                    false,
                    "Modify System Settings permission is required to change brightness. Opened system settings so you can allow it."
                )
            }
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val rawBrightness = ((percent / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, rawBrightness)
            ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                "Brightness $percent%",
                true,
                "Set screen brightness to $percent%."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Brightness error", e)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Brightness", false, "Unable to set brightness: ${e.localizedMessage}")
        }
    }

    private fun controlAlarm(value: String): ToolExecutionResult {
        // Expected format "HH:mm" or "HH:mm|label"
        val parts = value.split("|", limit = 2)
        val timeParts = parts.firstOrNull().orEmpty().split(":")
        val hour = timeParts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = timeParts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val label = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        val formatted = String.format("%02d:%02d", hour, minute)

        return try {
            val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                if (label != null) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(alarmIntent)
            ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                "Alarm $formatted",
                true,
                "Opened alarm setup for $formatted${label?.let { " ($it)" }.orEmpty()}."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Alarm error", e)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Alarm $formatted", false, "Failed setting alarm: ${e.localizedMessage}")
        }
    }

    private fun controlTimer(value: String): ToolExecutionResult {
        // Value in seconds (or "120|Tea")
        val parts = value.split("|", limit = 2)
        val seconds = parts.firstOrNull()?.filter { it.isDigit() }?.toIntOrNull()?.coerceAtLeast(1) ?: 60
        val label = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

        return try {
            val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                if (label != null) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(timerIntent)
            ToolExecutionResult(
                TOOL_SYSTEM_CONTROL,
                "Timer ${seconds}s",
                true,
                "Opened timer for $seconds seconds${label?.let { " ($it)" }.orEmpty()}."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Timer error", e)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Timer", false, "Failed setting timer: ${e.localizedMessage}")
        }
    }

    private fun readBatteryStatus(): ToolExecutionResult {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val chargingLabel = if (isCharging) "charging" else "not charging"
        return ToolExecutionResult(
            TOOL_SYSTEM_CONTROL,
            "Battery $pct%",
            true,
            "Battery level is $pct% ($chargingLabel)."
        )
    }

    private fun readNetworkStatus(): ToolExecutionResult {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val status = when {
            caps == null -> "Offline (no active network)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Connected via Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Connected via Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Connected via Ethernet"
            else -> "Connected to network"
        }
        return ToolExecutionResult(
            TOOL_SYSTEM_CONTROL,
            "Network Status",
            true,
            status
        )
    }

    private fun openWifiPanel(): ToolExecutionResult {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Wi-Fi Panel", true, "Opened Wi-Fi settings panel.")
        } catch (e: Exception) {
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Wi-Fi Panel", false, "Failed opening Wi-Fi panel: ${e.localizedMessage}")
        }
    }

    private fun openBluetoothSettings(): ToolExecutionResult {
        return try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Bluetooth Settings", true, "Opened Bluetooth settings.")
        } catch (e: Exception) {
            ToolExecutionResult(TOOL_SYSTEM_CONTROL, "Bluetooth Settings", false, "Failed opening Bluetooth settings: ${e.localizedMessage}")
        }
    }

    private fun screenAction(command: String, targetText: String?): ToolExecutionResult {
        val service = MaxAccessibilityService.getInstance()
            ?: return ToolExecutionResult(
                TOOL_SCREEN_ACTION,
                command,
                false,
                "Max Accessibility Service is not enabled. Enable it in the Permissions Dashboard to use screen actions."
            )

        val (ok, msg) = service.executeScreenCommand(command, targetText)
        val summary = if (!targetText.isNullOrBlank()) "$command • \"$targetText\"" else command
        return ToolExecutionResult(
            toolName = TOOL_SCREEN_ACTION,
            argsSummary = summary,
            success = ok,
            outputMessage = msg
        )
    }

    private suspend fun saveUserMemory(key: String, value: String): ToolExecutionResult {
        if (key.isBlank() || value.isBlank()) {
            return ToolExecutionResult(TOOL_SAVE_MEMORY, "invalid", false, "Memory key and value cannot be empty.")
        }
        memoryRepository.saveUserMemory(key, value)
        return ToolExecutionResult(
            toolName = TOOL_SAVE_MEMORY,
            argsSummary = "$key = $value",
            success = true,
            outputMessage = "Saved preference \"$key\" as \"$value\" in local memory."
        )
    }

    private fun resolveContactNumber(input: String): ContactMatch? {
        val strippedDigits = input.filter { it.isDigit() || it == '+' }
        if (strippedDigits.count { it.isDigit() } >= 5 && input.none { it.isLetter() }) {
            return ContactMatch(displayName = strippedDigits, phoneNumber = strippedDigits)
        }
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) return null

        val queryLower = input.trim().lowercase()
        var bestMatch: ContactMatch? = null
        var bestScore = Int.MAX_VALUE

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx < 0 || numberIdx < 0) return null

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim() ?: continue
                    val number = cursor.getString(numberIdx)?.trim() ?: continue
                    val nameLower = name.lowercase()
                    val tokens = nameLower.split(" ")

                    val score = when {
                        nameLower == queryLower -> 0
                        tokens.any { it == queryLower } -> 1
                        nameLower.startsWith(queryLower) -> 2
                        nameLower.contains(queryLower) -> 3
                        else -> {
                            val tokenMinDist = tokens.minOfOrNull { levenshtein(queryLower, it) } ?: Int.MAX_VALUE
                            val fullDist = levenshtein(queryLower, nameLower)
                            val minDist = min(tokenMinDist, fullDist)
                            if (minDist <= maxOf(2, queryLower.length / 3)) 10 + minDist else Int.MAX_VALUE
                        }
                    }

                    if (score < bestScore) {
                        bestScore = score
                        bestMatch = ContactMatch(displayName = name, phoneNumber = number)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Contacts query failed", e)
        }
        return bestMatch
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = i - 1
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    companion object {
        private const val TAG = "AndroidToolExecutor"
        private const val PKG_TELEGRAM = "org.telegram.messenger"
        private const val PKG_SIGNAL = "org.thoughtcrime.securesms"
        private const val PKG_WHATSAPP = "com.whatsapp"
        private const val PKG_CHROME = "com.android.chrome"
        private const val PKG_YOUTUBE = "com.google.android.youtube"

        const val TOOL_MAKE_CALL = "makeCall"
        const val TOOL_SEND_SMS = "sendSms"
        const val TOOL_SEND_VIA_APP = "sendMessageViaApp"
        const val TOOL_OPEN_APP = "openApp"
        const val TOOL_WEB_SEARCH = "webSearch"
        const val TOOL_SYSTEM_CONTROL = "systemControl"
        const val TOOL_SCREEN_ACTION = "screenAction"
        const val TOOL_SAVE_MEMORY = "save_user_preference"
    }
}
