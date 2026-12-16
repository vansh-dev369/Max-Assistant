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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.PermissionSnapshot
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

private data class PermissionCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean,
    val isSystemSettings: Boolean,
    val onAction: () -> Unit
)

@Composable
fun PermissionsDashboardScreen(
    permissions: PermissionSnapshot,
    onBack: () -> Unit,
    onGrantAllRuntime: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestSms: () -> Unit,
    onRequestPhone: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit
) {
    val itemsList = listOf(
        PermissionCardItem(
            id = "mic",
            title = "Microphone",
            subtitle = "Voice commands and background \"Max\" wake-word detection.",
            icon = Icons.Filled.Mic,
            granted = permissions.microphone,
            isSystemSettings = false,
            onAction = onRequestMicrophone
        ),
        PermissionCardItem(
            id = "contacts",
            title = "Contacts",
            subtitle = "Resolve spoken contact names into numbers for calls, SMS, and WhatsApp.",
            icon = Icons.Filled.Contacts,
            granted = permissions.contacts,
            isSystemSettings = false,
            onAction = onRequestContacts
        ),
        PermissionCardItem(
            id = "sms",
            title = "Direct SMS",
            subtitle = "Send SMS messages directly via SmsManager without extra taps.",
            icon = Icons.Filled.Sms,
            granted = permissions.sms,
            isSystemSettings = false,
            onAction = onRequestSms
        ),
        PermissionCardItem(
            id = "phone",
            title = "Phone Calls",
            subtitle = "Place direct calls via ACTION_CALL when you ask Max to call someone.",
            icon = Icons.Filled.Call,
            granted = permissions.phone,
            isSystemSettings = false,
            onAction = onRequestPhone
        ),
        PermissionCardItem(
            id = "overlay",
            title = "Display Over Other Apps",
            subtitle = "Required for background wake-word HUD launch over active screens.",
            icon = Icons.Filled.Layers,
            granted = permissions.overlay,
            isSystemSettings = true,
            onAction = onOpenOverlaySettings
        ),
        PermissionCardItem(
            id = "battery",
            title = "Battery Optimization Exemption",
            subtitle = "Prevents Android from killing Max's background wake-word service.",
            icon = Icons.Filled.BatteryChargingFull,
            granted = permissions.batteryExempt,
            isSystemSettings = true,
            onAction = onOpenBatterySettings
        ),
        PermissionCardItem(
            id = "accessibility",
            title = "Accessibility Service",
            subtitle = "Automates Telegram/Signal/WhatsApp sending and voice screen navigation.",
            icon = Icons.Filled.AccessibilityNew,
            granted = permissions.accessibility,
            isSystemSettings = true,
            onAction = onOpenAccessibilitySettings
        ),
        PermissionCardItem(
            id = "notifications",
            title = "Notifications",
            subtitle = "Displays the persistent \"Max is listening...\" sentry notification.",
            icon = Icons.Filled.Notifications,
            granted = permissions.notifications,
            isSystemSettings = false,
            onAction = onRequestNotifications
        ),
        PermissionCardItem(
            id = "write_settings",
            title = "Modify System Settings",
            subtitle = "Allows Max to adjust screen brightness directly by voice.",
            icon = Icons.Filled.Brightness6,
            granted = permissions.writeSettings,
            isSystemSettings = true,
            onAction = onOpenWriteSettings
        )
    )

    val grantedCount = itemsList.count { it.granted }
    val totalCount = itemsList.size
    val progress = grantedCount.toFloat() / totalCount.toFloat()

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
                        .testTag("permissions_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_cd),
                        tint = HudCyanPrimary
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.permissions_dashboard_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = HudCyanPrimary
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // Readiness Hero Card
                item {
                    Surface(
                        color = HudSurfaceElevated,
                        border = BorderStroke(1.dp, HudCyanPrimary.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = HudCyanPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "SYSTEM READINESS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = HudCyanPrimary
                                    )
                                }
                                Text(
                                    text = "$grantedCount / $totalCount GRANTED",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (grantedCount == totalCount) HudTealAccent else HudAmberThinking
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (grantedCount == totalCount) HudTealAccent else HudCyanPrimary,
                                trackColor = HudDeepSlate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Grant runtime permissions in one tap or toggle system-level services below. Status updates automatically when you return from Android Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = HudTextSecondary
                            )

                            val missingRuntime = !permissions.microphone || !permissions.contacts ||
                                !permissions.sms || !permissions.phone || !permissions.notifications
                            if (missingRuntime) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onGrantAllRuntime,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HudCyanPrimary,
                                        contentColor = HudVoidBackground
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("grant_all_runtime_button")
                                ) {
                                    Text("Grant All Standard Permissions")
                                }
                            }
                        }
                    }
                }

                items(itemsList, key = { it.id }) { item ->
                    Surface(
                        onClick = item.onAction,
                        color = HudSurface,
                        border = BorderStroke(
                            1.dp,
                            if (item.granted) HudTealAccent.copy(alpha = 0.55f) else HudBorderSubtle
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perm_card_${item.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = if (item.granted) HudTealAccent else HudCyanPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = HudTextPrimary
                                    )
                                    StatusPill(granted = item.granted)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HudTextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = item.granted,
                                onCheckedChange = { item.onAction() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = HudVoidBackground,
                                    checkedTrackColor = HudTealAccent,
                                    uncheckedThumbColor = HudTextSecondary,
                                    uncheckedTrackColor = HudDeepSlate
                                ),
                                modifier = Modifier.testTag("perm_toggle_${item.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(granted: Boolean) {
    Surface(
        color = if (granted) HudTealAccent.copy(alpha = 0.16f) else HudCoralError.copy(alpha = 0.16f),
        border = BorderStroke(
            1.dp,
            if (granted) HudTealAccent.copy(alpha = 0.6f) else HudCoralError.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = if (granted) HudTealAccent else HudCoralError,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (granted) "GRANTED" else "MISSING",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) HudTealAccent else HudCoralError
            )
        }
    }
}
