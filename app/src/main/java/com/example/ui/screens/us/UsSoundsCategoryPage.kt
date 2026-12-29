package com.example.ui.screens.us

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.JustUsSoundManager
import com.example.data.LocalPrefs
import com.example.data.NotifSoundStyle
import com.example.data.RingtoneStyle
import com.example.data.VibrationPattern
import com.example.notifications.JustUsNotificationManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundsCategoryPage(
    localPrefs: LocalPrefs,
    notifAllowed: Boolean,
    onRequestNotifPermission: () -> Unit,
    onRefreshNotifAllowed: () -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetBackgroundAlertsEnabled: (Boolean) -> Unit,
    onSetVibrationEnabled: (Boolean) -> Unit,
    onSetVibrationPattern: (VibrationPattern) -> Unit,
    onSetQuietHoursEnabled: (Boolean) -> Unit,
    onSetQuietHours: (Int, Int) -> Unit,
    onSetQuietAllowCalls: (Boolean) -> Unit,
    onSetAlertCategory: (String, Boolean) -> Unit,
    onSetRingtoneStyle: (RingtoneStyle) -> Unit,
    onSetNotifSoundStyle: (NotifSoundStyle) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Delivery & master toggles
        CuteSectionCard(
            title = "Delivery & status",
            icon = Icons.Rounded.NotificationsActive,
            trailing = {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (notifAllowed) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (notifAllowed) "Allowed" else "Blocked",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (notifAllowed) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        ) {
            if (!notifAllowed) {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            onRequestNotifPermission()
                        } else {
                            runCatching {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                runCatching {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("allow_notifications_button")
                ) {
                    Text("Allow notifications")
                }
            }

            CuteToggleRow(
                title = "Partner alerts",
                subtitle = "Calls, messages, touches, doodles & game turns.",
                checked = localPrefs.notificationsEnabled,
                onCheckedChange = onSetNotificationsEnabled,
                testTag = "toggle_notifications"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            CuteToggleRow(
                title = "Always-on background alerts",
                subtitle = "Delivers alerts even when JustUs is closed.",
                checked = localPrefs.backgroundAlertsEnabled,
                onCheckedChange = onSetBackgroundAlertsEnabled,
                enabled = localPrefs.notificationsEnabled,
                testTag = "toggle_background_alerts"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onRefreshNotifAllowed()
                        val sent = JustUsNotificationManager.showTestNotification(context, localPrefs)
                        onShowToast(
                            if (sent) "Test notification sent!"
                            else "Enable notifications above to receive alerts."
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("test_notification_button")
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test alert", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }.onFailure {
                            runCatching {
                                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(fallback)
                            }.onFailure {
                                onShowToast("Open Android Settings → Apps → JustUs → Battery → Unrestricted.")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("battery_settings_button")
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Instant mode", maxLines = 1)
                }
            }
        }

        // Alert Categories
        CuteSectionCard(title = "What should notify you?") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple("calls", "Calls", localPrefs.alertCallsEnabled),
                    Triple("messages", "Messages", localPrefs.alertMessagesEnabled),
                    Triple("touches", "Touches", localPrefs.alertTouchesEnabled),
                    Triple("doodles", "Doodles", localPrefs.alertDoodlesEnabled),
                    Triple("games", "Games", localPrefs.alertGamesEnabled)
                ).forEach { (key, label, enabled) ->
                    FilterChip(
                        selected = enabled,
                        onClick = { onSetAlertCategory(key, !enabled) },
                        label = { Text(label) },
                        leadingIcon = if (enabled) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("alert_cat_$key")
                    )
                }
            }
        }

        // Ringtones & Chimes
        CuteSectionCard(title = "Ringtones & chimes", icon = Icons.Rounded.MusicNote) {
            Text(
                text = "Call ringtone · ${RingtoneStyle.entries.size} options (tap to preview)",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RingtoneStyle.entries.forEach { style ->
                    FilterChip(
                        selected = localPrefs.ringtoneStyle == style,
                        onClick = {
                            onSetRingtoneStyle(style)
                            JustUsSoundManager.previewRingtone(context, style)
                        },
                        label = { Text(style.label) },
                        modifier = Modifier.testTag("ringtone_${style.name.lowercase()}")
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Text(
                text = "Message & alert chime · ${NotifSoundStyle.entries.size} options (tap to preview)",
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NotifSoundStyle.entries.forEach { style ->
                    FilterChip(
                        selected = localPrefs.notifSoundStyle == style,
                        onClick = {
                            onSetNotifSoundStyle(style)
                            JustUsSoundManager.previewNotificationSound(context, style)
                        },
                        label = { Text(style.label) },
                        modifier = Modifier.testTag("chime_${style.name.lowercase()}")
                    )
                }
            }
        }

        // Vibration & Quiet Hours
        CuteSectionCard(title = "Vibration & quiet hours", icon = Icons.Rounded.Vibration) {
            CuteToggleRow(
                title = "Vibration",
                checked = localPrefs.vibrationEnabled,
                onCheckedChange = onSetVibrationEnabled,
                testTag = "toggle_vibration"
            )
            Text("Pattern (tap to feel)", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VibrationPattern.entries.forEach { pattern ->
                    FilterChip(
                        selected = localPrefs.vibrationPattern == pattern,
                        onClick = {
                            onSetVibrationPattern(pattern)
                            JustUsSoundManager.previewVibrationPattern(context, pattern)
                        },
                        label = { Text(pattern.label) },
                        modifier = Modifier.testTag("vib_pattern_${pattern.name.lowercase()}")
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    CuteToggleRow(
                        title = "Quiet hours",
                        subtitle = "Mute chimes while sleeping (${formatHour12(localPrefs.quietStartHour)} – ${formatHour12(localPrefs.quietEndHour)}).",
                        checked = localPrefs.quietHoursEnabled,
                        onCheckedChange = onSetQuietHoursEnabled,
                        testTag = "toggle_quiet_hours"
                    )
                }
            }
            if (localPrefs.quietHoursEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HourStepperBox(
                        label = "Start",
                        hour = localPrefs.quietStartHour,
                        onMinus = { onSetQuietHours((localPrefs.quietStartHour + 23) % 24, localPrefs.quietEndHour) },
                        onPlus = { onSetQuietHours((localPrefs.quietStartHour + 1) % 24, localPrefs.quietEndHour) },
                        minusTag = "quiet_start_minus",
                        plusTag = "quiet_start_plus",
                        modifier = Modifier.weight(1f)
                    )
                    HourStepperBox(
                        label = "End",
                        hour = localPrefs.quietEndHour,
                        onMinus = { onSetQuietHours(localPrefs.quietStartHour, (localPrefs.quietEndHour + 23) % 24) },
                        onPlus = { onSetQuietHours(localPrefs.quietStartHour, (localPrefs.quietEndHour + 1) % 24) },
                        minusTag = "quiet_end_minus",
                        plusTag = "quiet_end_plus",
                        modifier = Modifier.weight(1f)
                    )
                }
                CuteToggleRow(
                    title = "Let partner calls ring through",
                    checked = localPrefs.quietAllowCalls,
                    onCheckedChange = onSetQuietAllowCalls,
                    testTag = "toggle_quiet_allow_calls"
                )
            }
        }
    }
}

@Composable
private fun HourStepperBox(
    label: String,
    hour: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusTag: String,
    plusTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = onMinus, modifier = Modifier.testTag(minusTag)) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Earlier $label hour")
                }
                Text(formatHour12(hour), style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onPlus, modifier = Modifier.testTag(plusTag)) {
                    Icon(Icons.Rounded.Add, contentDescription = "Later $label hour")
                }
            }
        }
    }
}
