package com.example.ai

import android.util.Log
import com.example.data.local.AssistantLanguage
import com.example.data.local.ConversationMessageEntity
import com.example.data.local.MaxMemoryRepository
import com.example.data.local.SecureSettingsManager
import com.example.data.local.UserMemoryEntity
import com.example.tools.AndroidToolExecutor
import com.example.tools.ToolExecutionResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class MaxBrainResponse(
    val replyText: String,
    val executedTools: List<ToolExecutionResult>
)

class MaxBrainEngine(
    private val settingsManager: SecureSettingsManager,
    private val memoryRepository: MaxMemoryRepository,
    private val toolExecutor: AndroidToolExecutor
) {
    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val functionDeclarations by lazy {
        listOf(
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_MAKE_CALL,
                description = "Calls a contact by name (resolved via Android Contacts) or dials a phone number directly.",
                parameters = mapOf(
                    "contact_name" to Schema.string(description = "Contact name or phone number to call.")
                )
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_SEND_SMS,
                description = "Sends an SMS text message directly to a contact name or phone number.",
                parameters = mapOf(
                    "contact_name" to Schema.string(description = "Recipient contact name or phone number."),
                    "message" to Schema.string(description = "Exact text message content to send.")
                )
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_SEND_VIA_APP,
                description = "Sends a message to a contact via a third-party messaging app (Telegram, Signal, or WhatsApp).",
                parameters = mapOf(
                    "app_name" to Schema.string(description = "Target messaging app: Telegram, Signal, or WhatsApp."),
                    "contact_name" to Schema.string(description = "Recipient name inside the messaging app."),
                    "message" to Schema.string(description = "Exact text message to send.")
                )
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_OPEN_APP,
                description = "Scans installed Android apps with fuzzy matching and launches the requested application.",
                parameters = mapOf(
                    "app_name" to Schema.string(description = "Name of the app to launch (e.g. YouTube, Spotify, Settings, Telegram, Camera).")
                )
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_WEB_SEARCH,
                description = "Searches the web or YouTube using Chrome, YouTube app, or default browser.",
                parameters = mapOf(
                    "query" to Schema.string(description = "Search query string."),
                    "platform" to Schema.string(description = "Target platform: chrome, youtube, or browser.")
                ),
                optionalParameters = listOf("platform")
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_SYSTEM_CONTROL,
                description = "Controls Android hardware/system settings: flashlight, media volume, screen brightness, alarms, timers, battery status, network status, Wi-Fi panel, or Bluetooth settings.",
                parameters = mapOf(
                    "action" to Schema.enumeration(
                        values = listOf(
                            "FLASHLIGHT_ON",
                            "FLASHLIGHT_OFF",
                            "FLASHLIGHT_TOGGLE",
                            "VOLUME_SET",
                            "VOLUME_UP",
                            "VOLUME_DOWN",
                            "VOLUME_MUTE",
                            "BRIGHTNESS_SET",
                            "SET_ALARM",
                            "SET_TIMER",
                            "BATTERY_STATUS",
                            "NETWORK_STATUS",
                            "WIFI_PANEL",
                            "BLUETOOTH_SETTINGS"
                        ),
                        description = "System control command to execute."
                    ),
                    "value" to Schema.string(
                        description = "Optional parameter: percentage 0-100 for VOLUME_SET/BRIGHTNESS_SET, 'HH:mm|label' for SET_ALARM, or 'seconds|label' for SET_TIMER."
                    )
                ),
                optionalParameters = listOf("value")
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_SCREEN_ACTION,
                description = "Performs an accessibility screen action or navigation command across Android.",
                parameters = mapOf(
                    "command" to Schema.enumeration(
                        values = listOf(
                            "BACK",
                            "HOME",
                            "RECENTS",
                            "NOTIFICATIONS",
                            "SCREENSHOT",
                            "SCROLL_DOWN",
                            "SCROLL_UP",
                            "TAP_TEXT"
                        ),
                        description = "Screen or global navigation action."
                    ),
                    "target_text" to Schema.string(description = "Visible label text to tap when command is TAP_TEXT.")
                ),
                optionalParameters = listOf("target_text")
            ),
            FunctionDeclaration(
                name = AndroidToolExecutor.TOOL_SAVE_MEMORY,
                description = "Saves a persistent user preference or personal fact into local Room memory across sessions.",
                parameters = mapOf(
                    "preference_key" to Schema.string(description = "Short snake_case key, e.g. user_name or favorite_topic."),
                    "preference_value" to Schema.string(description = "Value to remember.")
                )
            )
        )
    }

    private val tools by lazy {
        listOf(Tool.functionDeclarations(functionDeclarations))
    }

    private fun buildSystemInstructionText(
        memories: List<UserMemoryEntity>,
        language: AssistantLanguage
    ): String {
        val memoryBlock = if (memories.isEmpty()) {
            "No saved user preferences yet."
        } else {
            memories.joinToString("\n") { "- ${it.key}: ${it.value}" }
        }
        val languageDirective = when (language) {
            AssistantLanguage.ENGLISH -> "Respond in crisp, natural English unless the user explicitly writes or speaks in Hindi."
            AssistantLanguage.HINDI -> "Respond primarily in natural conversational Hindi (Devanagari script) unless the user asks for English."
        }
        return """
            You are Max, a sharp, loyal, and highly efficient personal AI assistant embedded inside a futuristic Android HUD.
            Keep answers clear, helpful, and concise enough to sound natural when spoken aloud via Text-to-Speech (avoid markdown symbols or asterisks).
            $languageDirective

            Behavior rules:
            1. For general knowledge, study, coding, or conversational questions, answer directly and accurately.
            2. When asked to call someone -> use makeCall. When asked to send an SMS/text -> use sendSms.
            3. When asked to message via Telegram, Signal, or WhatsApp -> use sendMessageViaApp.
            4. When asked to open an app -> use openApp. When asked to search YouTube/Chrome/web -> use webSearch.
            5. For flashlight, volume, brightness, alarm, timer, battery, network, Wi-Fi, or Bluetooth -> use systemControl.
            6. For navigation or screen gestures (back, home, recents, screenshot, scroll up/down, tap text) -> use screenAction.
            7. When the user shares personal info or preferences to remember -> call save_user_preference proactively.

            Persistent User Memory:
            $memoryBlock
        """.trimIndent()
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = tools,
            systemInstruction = content { text(systemPrompt) }
        )
    }

    suspend fun processUserTurn(
        userMessage: String,
        recentMessages: List<ConversationMessageEntity>,
        memories: List<UserMemoryEntity>,
        language: AssistantLanguage
    ): MaxBrainResponse {
        val currentSettings = settingsManager.settings.value
        val customApiKey = settingsManager.getGeminiApiKey()
        val systemPrompt = buildSystemInstructionText(memories, language)

        return if (currentSettings.useCustomApiKey && !customApiKey.isNullOrBlank()) {
            processWithCustomApiKey(
                apiKey = customApiKey,
                userMessage = userMessage,
                recentMessages = recentMessages,
                systemPrompt = systemPrompt
            )
        } else {
            processWithFirebaseAiLogic(
                userMessage = userMessage,
                recentMessages = recentMessages,
                systemPrompt = systemPrompt
            )
        }
    }

    private suspend fun processWithFirebaseAiLogic(
        userMessage: String,
        recentMessages: List<ConversationMessageEntity>,
        systemPrompt: String
    ): MaxBrainResponse {
        val history = buildFirebaseHistory(recentMessages)
        val primaryModel = createFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemPrompt)
        val fallbackModel = createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt)

        return runWithFallback(primaryModel, fallbackModel) { model ->
            val chat = model.startChat(history = history)
            val executedTools = mutableListOf<ToolExecutionResult>()
            var response = chat.sendMessage(userMessage)
            var safetySteps = 0

            while (response.functionCalls.isNotEmpty() && safetySteps < 5) {
                safetySteps++
                val responseParts = mutableListOf<FunctionResponsePart>()
                for (call in response.functionCalls) {
                    val stringArgs = call.args.mapValues { (_, v) ->
                        extractJsonElementText(v)
                    }
                    val execResult = toolExecutor.execute(call.name, stringArgs)
                    executedTools.add(execResult)
                    responseParts.add(
                        FunctionResponsePart(
                            name = call.name,
                            response = buildJsonObject {
                                put("success", JsonPrimitive(execResult.success))
                                put("message", JsonPrimitive(execResult.outputMessage))
                            },
                            id = call.id
                        )
                    )
                }
                val toolContent = Content(role = "function", parts = responseParts)
                response = chat.sendMessage(toolContent)
            }

            val finalText = response.text?.trim().orEmpty().ifBlank {
                executedTools.lastOrNull()?.outputMessage ?: "Done."
            }
            MaxBrainResponse(replyText = finalText, executedTools = executedTools)
        }
    }

    private fun extractJsonElementText(element: kotlinx.serialization.json.JsonElement): String {
        return try {
            element.jsonPrimitive.content
        } catch (_: Exception) {
            element.toString().trim('"')
        }
    }

    private fun buildFirebaseHistory(recentMessages: List<ConversationMessageEntity>): List<Content> {
        return recentMessages
            .filter { it.role == "USER" || it.role == "ASSISTANT" }
            .takeLast(12)
            .map { msg ->
                val role = if (msg.role == "USER") "user" else "model"
                content(role) { text(msg.content) }
            }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun processWithCustomApiKey(
        apiKey: String,
        userMessage: String,
        recentMessages: List<ConversationMessageEntity>,
        systemPrompt: String
    ): MaxBrainResponse = withContext(Dispatchers.IO) {
        val contents = JSONArray()
        recentMessages
            .filter { it.role == "USER" || it.role == "ASSISTANT" }
            .takeLast(12)
            .forEach { msg ->
                val role = if (msg.role == "USER") "user" else "model"
                contents.put(
                    JSONObject().apply {
                        put("role", role)
                        put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                    }
                )
            }
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            }
        )

        val executedTools = mutableListOf<ToolExecutionResult>()
        var finalReply = ""
        var step = 0

        while (step < 5) {
            step++
            val bodyJson = JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                put("contents", contents)
                put("tools", buildRestToolsJson())
            }

            val responseJson = postGeminiRest(apiKey, bodyJson)
            val candidates = responseJson.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini API returned no candidates.")
            val firstCandidate = candidates.getJSONObject(0)
            val modelContent = firstCandidate.getJSONObject("content")
            contents.put(modelContent)

            val parts = modelContent.optJSONArray("parts") ?: JSONArray()
            val functionCalls = mutableListOf<JSONObject>()
            val textBuilder = StringBuilder()

            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.has("functionCall")) {
                    functionCalls.add(part.getJSONObject("functionCall"))
                } else if (part.has("text")) {
                    textBuilder.append(part.getString("text"))
                }
            }

            if (functionCalls.isEmpty()) {
                finalReply = textBuilder.toString().trim()
                break
            }

            val functionResponseParts = JSONArray()
            for (fc in functionCalls) {
                val fnName = fc.getString("name")
                val argsObj = fc.optJSONObject("args") ?: JSONObject()
                val argsMap = mutableMapOf<String, String>()
                argsObj.keys().forEach { k ->
                    argsMap[k] = argsObj.opt(k)?.toString().orEmpty()
                }
                val execResult = toolExecutor.execute(fnName, argsMap)
                executedTools.add(execResult)

                functionResponseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject().apply {
                            put("name", fnName)
                            put(
                                "response",
                                JSONObject().apply {
                                    put("success", execResult.success)
                                    put("message", execResult.outputMessage)
                                }
                            )
                        }
                    )
                )
            }
            contents.put(
                JSONObject().apply {
                    put("role", "function")
                    put("parts", functionResponseParts)
                }
            )
        }

        MaxBrainResponse(
            replyText = finalReply.ifBlank {
                executedTools.lastOrNull()?.outputMessage ?: "Done."
            },
            executedTools = executedTools
        )
    }

    private fun postGeminiRest(apiKey: String, payload: JSONObject): JSONObject {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errorMessage = try {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                } catch (_: Exception) {
                    null
                } ?: "Gemini API error HTTP ${response.code}"
                throw IllegalStateException(errorMessage)
            }
            return JSONObject(raw)
        }
    }

    private fun buildRestToolsJson(): JSONArray {
        val declarations = JSONArray()
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_MAKE_CALL,
                "Calls a contact by name or dials a phone number.",
                JSONObject().put("contact_name", JSONObject().put("type", "STRING").put("description", "Contact name or phone number.")),
                listOf("contact_name")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_SEND_SMS,
                "Sends an SMS text message directly to a contact name or number.",
                JSONObject()
                    .put("contact_name", JSONObject().put("type", "STRING").put("description", "Contact name or number."))
                    .put("message", JSONObject().put("type", "STRING").put("description", "Message content.")),
                listOf("contact_name", "message")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_SEND_VIA_APP,
                "Sends a message via Telegram, Signal, or WhatsApp.",
                JSONObject()
                    .put("app_name", JSONObject().put("type", "STRING").put("description", "Telegram, Signal, or WhatsApp."))
                    .put("contact_name", JSONObject().put("type", "STRING").put("description", "Contact name."))
                    .put("message", JSONObject().put("type", "STRING").put("description", "Message text.")),
                listOf("app_name", "contact_name", "message")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_OPEN_APP,
                "Launches any installed app on Android.",
                JSONObject().put("app_name", JSONObject().put("type", "STRING").put("description", "App name.")),
                listOf("app_name")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_WEB_SEARCH,
                "Searches YouTube, Chrome, or default browser.",
                JSONObject()
                    .put("query", JSONObject().put("type", "STRING").put("description", "Search query."))
                    .put("platform", JSONObject().put("type", "STRING").put("description", "youtube, chrome, or browser.")),
                listOf("query")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_SYSTEM_CONTROL,
                "Controls flashlight, volume, brightness, alarm, timer, battery, network, Wi-Fi, or Bluetooth.",
                JSONObject()
                    .put("action", JSONObject().put("type", "STRING").put("description", "System control action."))
                    .put("value", JSONObject().put("type", "STRING").put("description", "Optional value.")),
                listOf("action")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_SCREEN_ACTION,
                "Performs Back, Home, Recents, Notifications, Screenshot, Scroll Up/Down, or Tap visible text.",
                JSONObject()
                    .put("command", JSONObject().put("type", "STRING").put("description", "Screen action command."))
                    .put("target_text", JSONObject().put("type", "STRING").put("description", "Visible text for TAP_TEXT.")),
                listOf("command")
            )
        )
        declarations.put(
            restFn(
                AndroidToolExecutor.TOOL_SAVE_MEMORY,
                "Saves a persistent user preference or personal fact in local Room memory.",
                JSONObject()
                    .put("preference_key", JSONObject().put("type", "STRING").put("description", "Short snake_case key."))
                    .put("preference_value", JSONObject().put("type", "STRING").put("description", "Value to remember.")),
                listOf("preference_key", "preference_value")
            )
        )
        return JSONArray().put(JSONObject().put("functionDeclarations", declarations))
    }

    private fun restFn(
        name: String,
        description: String,
        props: JSONObject,
        required: List<String>
    ): JSONObject {
        return JSONObject().apply {
            put("name", name)
            put("description", description)
            put(
                "parameters",
                JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", props)
                    put("required", JSONArray(required))
                }
            )
        }
    }

    companion object {
        private const val TAG = "MaxBrainEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
