package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.ui.MaxViewModel
import com.example.ui.screens.MaxHudScreen
import com.example.ui.screens.PermissionsDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MaxTheme
import com.example.voice.WakeWordForegroundService

class MainActivity : ComponentActivity() {

    private val viewModel: MaxViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleWakeIntent(intent)

        setContent {
            MaxTheme {
                val navController = rememberNavController()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshPermissions()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val multiPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.refreshPermissions()
                }

                val singlePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    viewModel.refreshPermissions()
                }

                val requestAudioAndNotify = {
                    val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    multiPermissionLauncher.launch(perms.toTypedArray())
                }

                val requestAllStandardRuntime = {
                    val perms = mutableListOf(
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.SEND_SMS,
                        Manifest.permission.CALL_PHONE
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    multiPermissionLauncher.launch(perms.toTypedArray())
                }

                LaunchedEffect(Unit) {
                    viewModel.refreshPermissions()
                    if (!uiState.hasMicPermission) {
                        requestAudioAndNotify()
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HUD
                ) {
                    composable(ROUTE_HUD) {
                        MaxHudScreen(
                            uiState = uiState,
                            onToggleMic = {
                                if (!uiState.hasMicPermission) {
                                    requestAudioAndNotify()
                                } else {
                                    viewModel.toggleMicListening()
                                }
                            },
                            onStopSpeaking = viewModel::stopSpeaking,
                            onDraftChange = viewModel::onInputDraftChanged,
                            onSendCommand = viewModel::sendDraftCommand,
                            onQuickPrompt = viewModel::sendQuickPrompt,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onToggleWakeWord = { enable ->
                                if (enable && !uiState.hasMicPermission) {
                                    requestAudioAndNotify()
                                } else {
                                    viewModel.setWakeWordEnabled(enable)
                                }
                            },
                            onRequestMicPermission = requestAudioAndNotify,
                            onReplayMessage = viewModel::speakMessageAgain,
                            onDismissError = viewModel::dismissError,
                            onOpenPermissions = { navController.navigate(ROUTE_PERMISSIONS) },
                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSaveApiKey = viewModel::saveApiKey,
                            onClearApiKey = viewModel::clearApiKey,
                            onToggleUseCustomKey = viewModel::setUseCustomApiKey,
                            onSetLanguage = viewModel::setLanguage,
                            onSetPitch = viewModel::setTtsPitch,
                            onSetSpeechRate = viewModel::setTtsSpeechRate,
                            onTestVoice = viewModel::testTtsVoice,
                            onToggleWakeWord = { enable ->
                                if (enable && !uiState.hasMicPermission) {
                                    requestAudioAndNotify()
                                } else {
                                    viewModel.setWakeWordEnabled(enable)
                                }
                            },
                            onRequestContactsPermission = {
                                singlePermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            },
                            onOpenPermissionsDashboard = { navController.navigate(ROUTE_PERMISSIONS) },
                            onDeleteMemory = viewModel::deleteMemory,
                            onClearChatHistory = viewModel::clearConversationHistory,
                            onClearAllMemories = viewModel::clearAllMemories
                        )
                    }

                    composable(ROUTE_PERMISSIONS) {
                        PermissionsDashboardScreen(
                            permissions = uiState.permissions,
                            onBack = { navController.popBackStack() },
                            onGrantAllRuntime = requestAllStandardRuntime,
                            onRequestMicrophone = {
                                singlePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onRequestContacts = {
                                singlePermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            },
                            onRequestSms = {
                                singlePermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            },
                            onRequestPhone = {
                                singlePermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                            },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    singlePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppDetailsSettings()
                                }
                            },
                            onOpenOverlaySettings = {
                                startSafeSettingsIntent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName")
                                )
                            },
                            onOpenBatterySettings = {
                                val direct = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:$packageName")
                                )
                                if (direct.resolveActivity(packageManager) != null) {
                                    startActivity(direct)
                                } else {
                                    startSafeSettingsIntent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, null)
                                }
                            },
                            onOpenAccessibilitySettings = {
                                startSafeSettingsIntent(Settings.ACTION_ACCESSIBILITY_SETTINGS, null)
                            },
                            onOpenWriteSettings = {
                                startSafeSettingsIntent(
                                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:$packageName")
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.action == WakeWordForegroundService.ACTION_WAKE_TRIGGERED) {
            val inlineCommand = intent.getStringExtra(WakeWordForegroundService.EXTRA_INLINE_COMMAND)
            viewModel.handleWakeWordLaunchIntent(inlineCommand)
        }
    }

    private fun startSafeSettingsIntent(action: String, dataUri: Uri?) {
        val intent = if (dataUri != null) Intent(action, dataUri) else Intent(action)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            openAppDetailsSettings()
        }
    }

    private fun openAppDetailsSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    companion object {
        const val ROUTE_HUD = "hud"
        const val ROUTE_SETTINGS = "settings"
        const val ROUTE_PERMISSIONS = "permissions"
    }
}
