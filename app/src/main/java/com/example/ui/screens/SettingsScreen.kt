package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AssistantLanguage
import com.example.ui.MaxUiState
import com.example.ui.theme.HudBorderSubtle
import com.example.ui.theme.HudCoralError
import com.example.ui.theme.HudCyanPrimary
import com.example.ui.theme.HudDeepSlate
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceElevated
import com.example.ui.theme.HudTealAccent
import com.example.ui.theme.HudTextPrimary
import com.example.ui.theme.HudTextSecondary
import com.example.ui.theme.HudVoidBackground

@Composable
fun SettingsScreen(
    uiState: MaxUiState,
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onToggleUseCustomKey: (Boolean) -> Unit,
    onSetLanguage: (AssistantLanguage) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenPermissionsDashboard: () -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearChatHistory: () -> Unit,
    onClearAllMemories: () -> Unit
) {
    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = HudVoidBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_cd),
                        tint = HudCyanPrimary
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = HudCyanPrimary
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // 1. Encrypted API Key Vault & Gemini Engine
                item {
                    SettingsSectionCard(
                        icon = Icons.Filled.Key,
                        title = "GEMINI AI VAULT (ENCRYPTED)"
                    ) {
                        val engineLabel = if (uiState.settings.useCustomApiKey && uiState.settings.hasCustomApiKey) {
                            "Active: Custom Gemini API Key (EncryptedSharedPreferences)"
                        } else {
                            "Active: Firebase AI Logic (Zero-Config App Check)"
                        }
                        Text(
                            text = engineLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTealAccent
                        )
                        if (uiState.settings.hasCustomApiKey) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Stored Key: ${uiState.settings.maskedApiKey}",
                                style = MaterialTheme.typography.labelLarge,
                                color = HudTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("Optional Gemini API Key") },
                            placeholder = { Text("Paste AIza... key to override default") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle key visibility",
                                        tint = HudTextSecondary
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HudCyanPrimary,
                                unfocusedBorderColor = HudBorderSubtle,
                                focusedTextColor = HudTextPrimary,
                                unfocusedTextColor = HudTextPrimary,
                                focusedLabelColor = HudCyanPrimary,
                                unfocusedLabelColor = HudTextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_key_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    if (apiKeyInput.isNotBlank()) {
                                        onSaveApiKey(apiKeyInput)
                                        apiKeyInput = ""
                                    }
                                },
                                enabled = apiKeyInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HudCyanPrimary,
                                    contentColor = HudVoidBackground
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_api_key_button")
                            ) {
                                Text("Save Key")
                            }
                            if (uiState.settings.hasCustomApiKey) {
                                OutlinedButton(
                                    onClick = onClearApiKey,
                                    border = BorderStroke(1.dp, HudCoralError),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HudCoralError),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("clear_api_key_button")
                                ) {
                                    Text("Clear")
                                }
                            }
                        }

                        if (uiState.settings.hasCustomApiKey) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Route AI calls through custom key",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HudTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = uiState.settings.useCustomApiKey,
                                    onCheckedChange = onToggleUseCustomKey,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = HudVoidBackground,
                                        checkedTrackColor = HudCyanPrimary
                                    ),
                                    modifier = Modifier.testTag("use_custom_key_switch")
                                )
                            }
                        }
                    }
                }

                // 2. Voice & Language Calibration
                item {
                    SettingsSectionCard(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "VOICE & SPEECH SYNTHESIS"
                    ) {
                        Text(
                            text = "Assistant Language (STT & TTS)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AssistantLanguage.entries.forEach { lang ->
                                val selected = uiState.settings.language == lang
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSetLanguage(lang) },
                                    label = { Text("${lang.shortCode} • ${lang.displayName}") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HudCyanPrimary.copy(alpha = 0.22f),
                                        selectedLabelColor = HudCyanPrimary,
                                        containerColor = HudDeepSlate,
                                        labelColor = HudTextSecondary
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Voice Pitch: ${String.format("%.2fx", uiState.settings.ttsPitch)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = HudTextPrimary
                        )
                        Slider(
                            value = uiState.settings.ttsPitch,
                            onValueChange = onSetPitch,
                            valueRange = 0.6f..1.6f,
                            colors = SliderDefaults.colors(
                                thumbColor = HudCyanPrimary,
                                activeTrackColor = HudCyanPrimary
                            ),
                            modifier = Modifier.testTag("tts_pitch_slider")
                        )

                        Text(
                            text = "Speech Speed: ${String.format("%.2fx", uiState.settings.ttsSpeechRate)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = HudTextPrimary
                        )
                        Slider(
                            value = uiState.settings.ttsSpeechRate,
                            onValueChange = onSetSpeechRate,
                            valueRange = 0.6f..1.8f,
                            colors = SliderDefaults.colors(
                                thumbColor = HudTealAccent,
                                activeTrackColor = HudTealAccent
                            ),
                            modifier = Modifier.testTag("tts_speed_slider")
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onTestVoice,
                            border = BorderStroke(1.dp, HudCyanPrimary),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = HudCyanPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("test_voice_button")
                        ) {
                            Text("Test Max Voice")
                        }
                    }
                }

                // 3. Background Wake-Word Sentry & Device Access
                item {
                    SettingsSectionCard(
                        icon = Icons.Filled.Contacts,
                        title = "WAKE SENTRY & DEVICE ACCESS"
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Background Wake Word (\"Max\")",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HudTextPrimary
                                )
                                Text(
                                    text = "Runs a persistent notification so saying \"Max\" wakes the HUD and speaks immediately.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HudTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.isWakeServiceRunning || uiState.settings.wakeWordEnabled,
                                onCheckedChange = onToggleWakeWord,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = HudVoidBackground,
                                    checkedTrackColor = HudTealAccent
                                ),
                                modifier = Modifier.testTag("wake_word_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Contacts Lookup",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = HudTextPrimary
                                )
                                Text(
                                    text = if (uiState.hasContactsPermission) {
                                        "Granted — Max can resolve contact names for dial/SMS."
                                    } else {
                                        "Optional — grant access to look up phone numbers by name."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (uiState.hasContactsPermission) HudTealAccent else HudTextSecondary
                                )
                            }
                            if (!uiState.hasContactsPermission) {
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onRequestContactsPermission,
                                    border = BorderStroke(1.dp, HudCyanPrimary),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HudCyanPrimary),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("grant_contacts_button")
                                ) {
                                    Text("Allow")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenPermissionsDashboard,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HudCyanPrimary,
                                contentColor = HudVoidBackground
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_permissions_dashboard_button")
                        ) {
                            Text("Open Permissions & Onboarding Dashboard")
                        }
                    }
                }

                // 4. Local Room Memory Vault
                item {
                    SettingsSectionCard(
                        icon = Icons.Filled.Memory,
                        title = "LOCAL ROOM MEMORY (${uiState.memories.size} FACTS)"
                    ) {
                        if (uiState.memories.isEmpty()) {
                            Text(
                                text = "No saved preferences yet. Tell Max things like \"Remember my name is Alex\" or \"Remember I prefer concise answers\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onClearChatHistory,
                                border = BorderStroke(1.dp, HudBorderSubtle),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HudTextPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("clear_history_button")
                            ) {
                                Text("Clear Chat")
                            }
                            OutlinedButton(
                                onClick = onClearAllMemories,
                                border = BorderStroke(1.dp, HudCoralError.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HudCoralError),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("wipe_memory_button")
                            ) {
                                Text("Wipe Memory")
                            }
                        }
                    }
                }

                items(uiState.memories, key = { it.key }) { memory ->
                    Surface(
                        color = HudSurface,
                        border = BorderStroke(1.dp, HudBorderSubtle),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = memory.key.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HudCyanPrimary
                                )
                                Text(
                                    text = memory.value,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = HudTextPrimary
                                )
                            }
                            IconButton(
                                onClick = { onDeleteMemory(memory.key) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete memory ${memory.key}",
                                    tint = HudCoralError
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = HudSurfaceElevated.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, HudBorderSubtle),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = HudCyanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = HudCyanPrimary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
