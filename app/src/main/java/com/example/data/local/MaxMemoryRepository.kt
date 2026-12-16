package com.example.data.local

import kotlinx.coroutines.flow.Flow

class MaxMemoryRepository(
    private val dao: MaxDao,
    private val settingsManager: SecureSettingsManager
) {
    val messages: Flow<List<ConversationMessageEntity>> = dao.observeMessages()
    val memories: Flow<List<UserMemoryEntity>> = dao.observeMemories()
    val settings = settingsManager.settings

    suspend fun addUserMessage(text: String, languageCode: String) {
        dao.insertMessage(
            ConversationMessageEntity(
                role = "USER",
                content = text,
                languageCode = languageCode
            )
        )
    }

    suspend fun addAssistantMessage(text: String, languageCode: String) {
        dao.insertMessage(
            ConversationMessageEntity(
                role = "ASSISTANT",
                content = text,
                languageCode = languageCode
            )
        )
    }

    suspend fun addToolActionMessage(
        toolName: String,
        argsSummary: String,
        resultMessage: String,
        languageCode: String
    ) {
        dao.insertMessage(
            ConversationMessageEntity(
                role = "TOOL",
                content = resultMessage,
                toolName = toolName,
                toolArgsSummary = argsSummary,
                languageCode = languageCode
            )
        )
    }

    suspend fun getRecentMessages(limit: Int = 16): List<ConversationMessageEntity> {
        return dao.getRecentMessages(limit).reversed()
    }

    suspend fun getAllMemories(): List<UserMemoryEntity> {
        return dao.getAllMemories()
    }

    suspend fun saveUserMemory(key: String, value: String) {
        val cleanKey = key.trim().lowercase().replace(" ", "_")
        val cleanVal = value.trim()
        if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
            dao.upsertMemory(UserMemoryEntity(key = cleanKey, value = cleanVal))
        }
    }

    suspend fun deleteMemory(key: String) = dao.deleteMemory(key)

    suspend fun clearConversationHistory() = dao.clearMessages()

    suspend fun clearAllMemories() = dao.clearMemories()
}
