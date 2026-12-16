package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AssistantLanguage
import com.example.data.local.ConversationMessageEntity
import com.example.ui.MaxOrbState
import com.example.ui.MaxUiState
import com.example.ui.components.WaveformOrb
import com.example.ui.theme.HudAmberThinking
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaxHudScreen(
    uiState: MaxUiState,
    onToggleMic: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSendCommand: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onReplayMessage: (String) -> Unit,
    onDismissError: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = HudVoidBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(HudVoidBackground, HudDeepSlate, HudVoidBackground)
                        )
                    )
                    // Subtle tactical HUD grid lines
                    val step = 44.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = HudCyanPrimary.copy(alpha = 0.035f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += step
                    }
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = HudCyanPrimary.copy(alpha = 0.03f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += step
                    }
                }
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.Center)
                    .statusBarsPadding()
            ) {
                // 1. Top HUD Header
                HudTopBar(
                    orbState = uiState.orbState,
                    language = uiState.settings.language,
                    isWakeActive = uiState.isWakeServiceRunning,
                    onToggleLanguage = onToggleLanguage,
                    onToggleWake = { onToggleWakeWord(!uiState.isWakeServiceRunning) },
                    onOpenPermissions = onOpenPermissions,
                    onOpenSettings = onOpenSettings
                )

                // 2. Permission banner if mic access isn't granted
                AnimatedVisibility(visible = !uiState.hasMicPermission) {
                    Surface(
                        color = HudSurfaceElevated,
                        border = BorderStroke(1.dp, HudAmberThinking.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.permission_mic_required),
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onRequestMicPermission,
                                border = BorderStroke(1.dp, HudCyanPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HudCyanPrimary),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("grant_mic_button")
                            ) {
                                Text(stringResource(R.string.permission_grant), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // 3. Error telemetry banner
                AnimatedVisibility(visible = uiState.errorMessage != null) {
                    Surface(
                        color = HudCoralError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, HudCoralError.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = uiState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudCoralError,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = HudCoralError)
                            }
                        }
                    }
                }

                // 4. Central Reactive Audio Waveform Orb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                ) {
                    WaveformOrb(
                        orbState = uiState.orbState,
                        audioLevel = uiState.audioLevel,
                        onClick = onToggleMic
                    )
                    if (uiState.orbState == MaxOrbState.SPEAKING) {
                        FilledIconButton(
                            onClick = onStopSpeaking,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = HudSurfaceElevated,
                                contentColor = HudTealAccent
                            ),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(48.dp)
                                .testTag("stop_speaking_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = "Stop speaking")
                        }
                    }
                }

                // Live partial voice transcript readout
                AnimatedVisibility(visible = uiState.partialTranscript.isNotBlank()) {
                    Surface(
                        color = HudSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, HudCyanPrimary.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "“${uiState.partialTranscript}”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudCyanPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // 5. Chat & Tool Telemetry Feed
                if (uiState.messages.isEmpty()) {
                    EmptyHudState(
                        language = uiState.settings.language,
                        onQuickPrompt = onQuickPrompt,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("chat_history_list")
                    ) {
                        items(uiState.messages, key = { it.id }) { msg ->
                            ChatFeedItem(
                                message = msg,
                                onReplay = { onReplayMessage(msg.content) }
                            )
                        }
                    }
                }

                // 6. Bottom Command Input Bar + Manual Mic Toggle
                HudCommandInputBar(
                    draft = uiState.inputDraft,
                    orbState = uiState.orbState,
                    language = uiState.settings.language,
                    onDraftChange = onDraftChange,
                    onSend = onSendCommand,
                    onToggleMic = onToggleMic
                )
            }
        }
    }
}

@Composable
private fun HudTopBar(
    orbState: MaxOrbState,
    language: AssistantLanguage,
    isWakeActive: Boolean,
    onToggleLanguage: () -> Unit,
    onToggleWake: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val statusText = when (orbState) {
        MaxOrbState.IDLE -> stringResource(R.string.hud_state_idle)
        MaxOrbState.LISTENING -> stringResource(R.string.hud_state_listening)
        MaxOrbState.THINKING -> stringResource(R.string.hud_state_thinking)
        MaxOrbState.SPEAKING -> stringResource(R.string.hud_state_speaking)
        MaxOrbState.ERROR -> stringResource(R.string.hud_state_error)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column {
            Text(
                text = stringResource(R.string.hud_brand_title),
                style = MaterialTheme.typography.titleLarge,
                color = HudCyanPrimary
            )
            Text(
                text = "CORE // $statusText",
                style = MaterialTheme.typography.labelSmall,
                color = HudTextSecondary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Wake-word quick status chip
            Surface(
                onClick = onToggleWake,
                shape = RoundedCornerShape(20.dp),
                color = if (isWakeActive) HudTealAccent.copy(alpha = 0.16f) else HudSurface,
                border = BorderStroke(
                    1.dp,
                    if (isWakeActive) HudTealAccent else HudBorderSubtle
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("wake_sentry_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hearing,
                        contentDescription = "Toggle Max wake word",
                        tint = if (isWakeActive) HudTealAccent else HudTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isWakeActive) "SENTRY ON" else "SENTRY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isWakeActive) HudTealAccent else HudTextSecondary
                    )
                }
            }

            // Quick EN / HI toggle
            Surface(
                onClick = onToggleLanguage,
                shape = RoundedCornerShape(20.dp),
                color = HudSurfaceElevated,
                border = BorderStroke(1.dp, HudCyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("language_toggle_button")
            ) {
                Text(
                    text = language.shortCode,
                    style = MaterialTheme.typography.labelLarge,
                    color = HudCyanPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            IconButton(
                onClick = onOpenPermissions,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("permissions_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = stringResource(R.string.permissions_button_cd),
                    tint = HudTealAccent
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.settings_button_cd),
                    tint = HudCyanPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyHudState(
    language: AssistantLanguage,
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = if (language == AssistantLanguage.HINDI) {
        listOf(
            "टॉर्च चालू करो",
            "बैटरी कितनी है?",
            "YouTube पर Lo-Fi खोजो",
            "सुबह 7 बजे का अलार्म लगाओ"
        )
    } else {
        listOf(
            "Turn on flashlight",
            "Check battery & network",
            "Search YouTube for space docs",
            "Message Mom on Telegram"
        )
    }

    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 20.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = HudCyanPrimary.copy(alpha = 0.7f),
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_state_title),
            style = MaterialTheme.typography.labelLarge,
            color = HudCyanPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.empty_state_body),
            style = MaterialTheme.typography.bodyMedium,
            color = HudTextSecondary
        )
        Spacer(modifier = Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { prompt ->
                AssistChip(
                    onClick = { onQuickPrompt(prompt) },
                    label = {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = HudSurface,
                        labelColor = HudTextPrimary
                    ),
                    border = BorderStroke(1.dp, HudBorderSubtle)
                )
            }
        }
    }
}

@Composable
private fun ChatFeedItem(
    message: ConversationMessageEntity,
    onReplay: () -> Unit
) {
    when (message.role) {
        "USER" -> {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = HudCyanPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, HudCyanPrimary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = HudTextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        "TOOL" -> {
            Surface(
                color = HudSurfaceElevated.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, HudTealAccent.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = "Action executed",
                        tint = HudTealAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTION // ${message.toolName.orEmpty().uppercase()} • ${message.toolArgsSummary.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HudTealAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = HudTextPrimary
                        )
                    }
                }
            }
        }

        else -> {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = HudSurface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, HudBorderSubtle),
                    shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                    modifier = Modifier.widthIn(max = 320.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MAX",
                                style = MaterialTheme.typography.labelSmall,
                                color = HudCyanPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = HudTextPrimary
                            )
                        }
                        IconButton(
                            onClick = onReplay,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = "Speak reply again",
                                tint = HudCyanPrimary.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudCommandInputBar(
    draft: String,
    orbState: MaxOrbState,
    language: AssistantLanguage,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onToggleMic: () -> Unit
) {
    val isListening = orbState == MaxOrbState.LISTENING
    val hintText = if (language == AssistantLanguage.HINDI) {
        stringResource(R.string.input_hint_hi)
    } else {
        stringResource(R.string.input_hint_en)
    }

    Surface(
        color = HudDeepSlate.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, HudBorderSubtle),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HudTextSecondary
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HudCyanPrimary,
                    unfocusedBorderColor = HudBorderSubtle,
                    focusedTextColor = HudTextPrimary,
                    unfocusedTextColor = HudTextPrimary,
                    cursorColor = HudCyanPrimary,
                    focusedContainerColor = HudSurface,
                    unfocusedContainerColor = HudSurface
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_text_input")
            )

            Spacer(modifier = Modifier.width(8.dp))

            if (draft.isNotBlank()) {
                FilledIconButton(
                    onClick = onSend,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = HudCyanPrimary,
                        contentColor = HudVoidBackground
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send_button_cd)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            FilledIconButton(
                onClick = onToggleMic,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isListening) HudCoralError else HudSurfaceElevated,
                    contentColor = if (isListening) Color.White else HudCyanPrimary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Transparent, CircleShape)
                    .testTag("mic_toggle_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.mic_button_cd)
                )
            }
        }
    }
}
