package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.JustUsSoundManager
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.LocalPrefs
import com.example.data.MediaUtils
import com.example.data.NotifSoundStyle
import com.example.data.RingtoneStyle
import com.example.data.UserProfile
import com.example.data.VibrationPattern
import com.example.notifications.JustUsNotificationManager
import com.example.ui.components.InviteCodeDisplayCard
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.RomanticGlowBackground
import com.example.ui.theme.AppThemePalette
import com.example.ui.theme.ChatBackgroundPattern
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.ThemeMode
import com.example.widget.JustUsDoodleWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UsScreen(
    profile: UserProfile?,
    couple: CoupleSpace?,
    partner: CoupleMember?,
    localPrefs: LocalPrefs,
    isBusy: Boolean,
    onCreateSpace: () -> Unit,
    onRegenerateInvite: () -> Unit,
    onJoinSpace: (String) -> Unit,
    onDeleteSoloSpace: () -> Unit = {},
    onUpdateProfile: (name: String, avatarBase64: String?) -> Unit,
    onUpdateSpaceCustomization: (spaceTitle: String, spaceMotto: String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetThemePalette: (AppThemePalette) -> Unit,
    onSetChatBubbleStyle: (ChatBubbleStyle) -> Unit,
    onSetChatBackgroundPattern: (ChatBackgroundPattern) -> Unit,
    onSetPartnerNickname: (String) -> Unit,
    onSetAutoSaveCallMoments: (Boolean) -> Unit,
    onSetAutoSaveChatMoments: (Boolean) -> Unit,
    onSetAutoAiCaptionMemories: (Boolean) -> Unit = {},
    onSetRingtoneStyle: (RingtoneStyle) -> Unit,
    onSetNotifSoundStyle: (NotifSoundStyle) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetBackgroundAlertsEnabled: (Boolean) -> Unit = {},
    onSetVibrationEnabled: (Boolean) -> Unit,
    onSetVibrationPattern: (VibrationPattern) -> Unit = {},
    onSetQuietHoursEnabled: (Boolean) -> Unit = {},
    onSetQuietHours: (Int, Int) -> Unit = { _, _ -> },
    onSetQuietAllowCalls: (Boolean) -> Unit = {},
    onSetAlertCategory: (String, Boolean) -> Unit = { _, _ -> },
    onOpenDoodle: () -> Unit,
    onSetTurnConfig: (url: String, username: String, credential: String) -> Unit,
    onSignOut: () -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifAllowed by remember { mutableStateOf(JustUsNotificationManager.areNotificationsAllowed(context)) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifAllowed = JustUsNotificationManager.areNotificationsAllowed(context)
        if (granted || notifAllowed) {
            JustUsNotificationManager.ensureChannels(context, localPrefs)
            onShowToast("Notifications enabled!")
        } else {
            onShowToast("Notifications blocked — open Android Settings to enable them.")
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifAllowed = JustUsNotificationManager.areNotificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            JustUsSoundManager.stopPlayback()
        }
    }

    var inviteInput by remember { mutableStateOf("") }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }

    var showSpaceEditDialog by remember { mutableStateOf(false) }
    var draftSpaceTitle by remember(couple?.spaceTitle) { mutableStateOf(couple?.spaceTitle ?: "") }
    var draftSpaceMotto by remember(couple?.spaceMotto) { mutableStateOf(couple?.spaceMotto ?: "") }
    var draftPartnerNick by remember(localPrefs.partnerNickname) { mutableStateOf(localPrefs.partnerNickname) }

    var showTurnDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteSpaceConfirm by remember { mutableStateOf(false) }
    var draftTurnUrl by remember(localPrefs.turnServerUrl) { mutableStateOf(localPrefs.turnServerUrl) }
    var draftTurnUser by remember(localPrefs.turnUsername) { mutableStateOf(localPrefs.turnUsername) }
    var draftTurnPass by remember(localPrefs.turnCredential) { mutableStateOf(localPrefs.turnCredential) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    MediaUtils.compressImageToBase64(context, uri, maxEdgePx = 360, maxBase64Chars = 160_000)
                }
                res.onSuccess { media ->
                    onUpdateProfile(profile?.displayName ?: "My Love", media.base64)
                }.onFailure {
                    onShowToast(it.localizedMessage ?: "Failed to update photo.")
                }
            }
        }
    }

    RomanticGlowBackground(
        pattern = localPrefs.chatBackgroundPattern,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = "Us ♥",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Account Profile Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier.clickable {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    PartnerAvatar(
                                        name = profile?.displayName ?: "You",
                                        avatarBase64 = profile?.avatarBase64,
                                        size = 64.dp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.displayName?.ifBlank { "My Love" } ?: "Loading…",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = profile?.email ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "Signed-in account",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("change_photo_button")
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Change photo")
                                }
                                OutlinedButton(
                                    onClick = {
                                        draftName = profile?.displayName ?: ""
                                        showEditNameDialog = true
                                    },
                                    modifier = Modifier.weight(1f).testTag("edit_name_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Edit name")
                                }
                            }
                        }
                    }
                }

                // Private Couple Space Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Private couple space", style = MaterialTheme.typography.titleMedium)
                                }
                                if (couple != null) {
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "${couple.memberUids.size} / 2 members",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            if (couple == null) {
                                Text(
                                    text = "Create your private room and share the single-use invitation code with your partner — or join using their code.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onCreateSpace,
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().testTag("create_space_button")
                                ) {
                                    Text(stringResource(R.string.create_space_title))
                                }

                                OutlinedTextField(
                                    value = inviteInput,
                                    onValueChange = { inviteInput = it.uppercase().take(14) },
                                    label = { Text("Invitation code") },
                                    placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                                )
                                OutlinedButton(
                                    onClick = { onJoinSpace(inviteInput) },
                                    enabled = !isBusy && inviteInput.trim().length >= 12,
                                    modifier = Modifier.fillMaxWidth().testTag("join_space_button")
                                ) {
                                    Text(stringResource(R.string.join_space_title))
                                }
                            } else {
                                if (couple.memberUids.size < 2) {
                                    val code = couple.activeInviteCode
                                    if (!code.isNullOrBlank()) {
                                        InviteCodeDisplayCard(
                                            code = code,
                                            onCopy = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("JustUs Invite", code))
                                                onShowToast("Invitation code copied!")
                                            },
                                            onShare = {
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Join my private JustUs space with code: $code"
                                                    )
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Share invitation code"))
                                            }
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onRegenerateInvite,
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth().testTag("regenerate_invite_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Generate new invitation code")
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                    Text(
                                        text = "Both created a space? Enter your partner's code to switch right in — your empty solo space will be cleaned up automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = inviteInput,
                                        onValueChange = { inviteInput = it.uppercase().take(14) },
                                        label = { Text("Partner's invitation code") },
                                        placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("invite_code_input_switch")
                                    )
                                    Button(
                                        onClick = {
                                            val codeToJoin = inviteInput
                                            inviteInput = ""
                                            onJoinSpace(codeToJoin)
                                        },
                                        enabled = !isBusy && inviteInput.trim().length >= 12,
                                        modifier = Modifier.fillMaxWidth().testTag("switch_space_button")
                                    ) {
                                        Text("Switch to partner's space")
                                    }
                                    OutlinedButton(
                                        onClick = { showDeleteSpaceConfirm = true },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.fillMaxWidth().testTag("delete_solo_space_button")
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Delete this space")
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Connected with ${localPrefs.partnerNickname.ifBlank { partner?.displayName ?: "your partner" }}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "Space is locked at 2/2 members. No third account can join.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        draftSpaceTitle = couple.spaceTitle ?: ""
                                        draftSpaceMotto = couple.spaceMotto ?: ""
                                        draftPartnerNick = localPrefs.partnerNickname
                                        showSpaceEditDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("customize_space_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Customize space title, motto & nickname")
                                }
                            }
                        }
                    }
                }

                // Theme & Customization Studio
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    if (localPrefs.themeMode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("Themes & customization", style = MaterialTheme.typography.titleMedium)
                            }

                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val options = listOf(
                                    ThemeMode.LIGHT to "Light",
                                    ThemeMode.DARK to "Dark",
                                    ThemeMode.SYSTEM to "System"
                                )
                                options.forEachIndexed { idx, (mode, label) ->
                                    SegmentedButton(
                                        selected = localPrefs.themeMode == mode,
                                        onClick = { onSetThemeMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                                        modifier = Modifier.testTag("theme_${label.lowercase()}")
                                    ) {
                                        Text(label)
                                    }
                                }
                            }

                            Text("Color palette", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(AppThemePalette.entries) { palette ->
                                    val selected = localPrefs.themePalette == palette
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { onSetThemePalette(palette) }
                                            .testTag("palette_${palette.name.lowercase()}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(palette.swatchColor, palette.accentColor)
                                                    )
                                                )
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Selected ${palette.displayName}",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = palette.displayName.substringBefore(' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Text("Background pattern", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChatBackgroundPattern.entries.forEach { pat ->
                                    FilterChip(
                                        selected = localPrefs.chatBackgroundPattern == pat,
                                        onClick = { onSetChatBackgroundPattern(pat) },
                                        label = { Text(pat.label) }
                                    )
                                }
                            }

                            Text("Chat bubble style", style = MaterialTheme.typography.labelLarge)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ChatBubbleStyle.entries.forEachIndexed { idx, style ->
                                    SegmentedButton(
                                        selected = localPrefs.chatBubbleStyle == style,
                                        onClick = { onSetChatBubbleStyle(style) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, ChatBubbleStyle.entries.size)
                                    ) {
                                        Text(style.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // Auto-Save Moments & Calling Settings
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Calls & automatic memories", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Works automatically — just call, chat, or snap!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Auto-save call moments", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Saves a snapshot during video/screen calls & a milestone card after calls > 15s.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = localPrefs.autoSaveCallMoments,
                                    onCheckedChange = onSetAutoSaveCallMoments,
                                    modifier = Modifier.testTag("toggle_auto_save_calls")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Auto-save chat highlights", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Automatically archives photos, voice notes & Love Notes you send in chat.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = localPrefs.autoSaveChatMoments,
                                    onCheckedChange = onSetAutoSaveChatMoments,
                                    modifier = Modifier.testTag("toggle_auto_save_chat")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Auto AI titles & captions", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Automatically writes romantic titles & stories whenever you attach a photo or clip.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = localPrefs.autoAiCaptionMemories,
                                    onCheckedChange = onSetAutoAiCaptionMemories,
                                    modifier = Modifier.testTag("toggle_auto_ai_captions")
                                )
                            }
                        }
                    }
                }

                // Notifications, Ringtones & Widget Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Sounds & notifications", style = MaterialTheme.typography.titleMedium)
                                }
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = if (notifAllowed) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = if (notifAllowed) "Allowed" else "Blocked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (notifAllowed) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (!notifAllowed) {
                                OutlinedButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Partner alerts", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Calls, chat messages, Love Touches, doodles & game turns.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = localPrefs.notificationsEnabled,
                                    onCheckedChange = onSetNotificationsEnabled,
                                    modifier = Modifier.testTag("toggle_notifications")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Always-on background alerts", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Delivers calls, chats, touches & doodles even when JustUs is closed.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = localPrefs.backgroundAlertsEnabled,
                                    onCheckedChange = onSetBackgroundAlertsEnabled,
                                    enabled = localPrefs.notificationsEnabled,
                                    modifier = Modifier.testTag("toggle_background_alerts")
                                )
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
                                modifier = Modifier.fillMaxWidth().testTag("battery_settings_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Keep alerts instant (Battery settings)")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Vibration", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = localPrefs.vibrationEnabled,
                                    onCheckedChange = onSetVibrationEnabled,
                                    modifier = Modifier.testTag("toggle_vibration")
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Vibration pattern (tap to feel)", style = MaterialTheme.typography.labelLarge)
                            }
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

                            Text("Alert categories", style = MaterialTheme.typography.labelLarge)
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

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text("Quiet hours", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "Mute chimes while you sleep (${formatHour12(localPrefs.quietStartHour)} – ${formatHour12(localPrefs.quietEndHour)}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = localPrefs.quietHoursEnabled,
                                    onCheckedChange = onSetQuietHoursEnabled,
                                    modifier = Modifier.testTag("toggle_quiet_hours")
                                )
                            }

                            if (localPrefs.quietHoursEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("Start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                IconButton(
                                                    onClick = { onSetQuietHours((localPrefs.quietStartHour + 23) % 24, localPrefs.quietEndHour) },
                                                    modifier = Modifier.testTag("quiet_start_minus")
                                                ) {
                                                    Icon(Icons.Rounded.Remove, contentDescription = "Earlier start hour")
                                                }
                                                Text(
                                                    formatHour12(localPrefs.quietStartHour),
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                IconButton(
                                                    onClick = { onSetQuietHours((localPrefs.quietStartHour + 1) % 24, localPrefs.quietEndHour) },
                                                    modifier = Modifier.testTag("quiet_start_plus")
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = "Later start hour")
                                                }
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text("End", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                IconButton(
                                                    onClick = { onSetQuietHours(localPrefs.quietStartHour, (localPrefs.quietEndHour + 23) % 24) },
                                                    modifier = Modifier.testTag("quiet_end_minus")
                                                ) {
                                                    Icon(Icons.Rounded.Remove, contentDescription = "Earlier end hour")
                                                }
                                                Text(
                                                    formatHour12(localPrefs.quietEndHour),
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                                IconButton(
                                                    onClick = { onSetQuietHours(localPrefs.quietStartHour, (localPrefs.quietEndHour + 1) % 24) },
                                                    modifier = Modifier.testTag("quiet_end_plus")
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = "Later end hour")
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Let partner calls ring through",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = localPrefs.quietAllowCalls,
                                        onCheckedChange = onSetQuietAllowCalls,
                                        modifier = Modifier.testTag("toggle_quiet_allow_calls")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            Text("Call ringtone — ${RingtoneStyle.entries.size} options (tap to preview)", style = MaterialTheme.typography.labelLarge)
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

                            Text("Message & alert chime — ${NotifSoundStyle.entries.size} options (tap to preview)", style = MaterialTheme.typography.labelLarge)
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

                            Button(
                                onClick = {
                                    notifAllowed = JustUsNotificationManager.areNotificationsAllowed(context)
                                    val sent = JustUsNotificationManager.showTestNotification(context, localPrefs)
                                    onShowToast(
                                        if (sent) "Test notification sent!"
                                        else "Enable notifications above to receive alerts."
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("test_notification_button")
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Send test notification")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenDoodle,
                                    modifier = Modifier.weight(1f).testTag("us_open_doodle_button")
                                ) {
                                    Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Draw note")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val ok = JustUsDoodleWidgetProvider.requestPinWidget(context)
                                        onShowToast(
                                            if (ok) "Add JustUs Live Note to your home or lock screen!"
                                            else "Long-press your home or lock screen to add JustUs Live Note."
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("us_pin_widget_button")
                                ) {
                                    Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pin widget")
                                }
                            }
                        }
                    }
                }

                // Privacy & Technical Transparency Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Privacy & security", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "• Strictly two-account access enforced by database security rules.\n• Your email is private to your account only.\n• Audio, video & screen-sharing calls connect peer-to-peer over WebRTC.\n• Call voice moment recording only starts when BOTH partners tap to consent.\n• Signing out ends active calls and clears live location and activity status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    draftTurnUrl = localPrefs.turnServerUrl
                                    draftTurnUser = localPrefs.turnUsername
                                    draftTurnPass = localPrefs.turnCredential
                                    showTurnDialog = true
                                },
                                modifier = Modifier.testTag("turn_config_button")
                            ) {
                                Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (localPrefs.turnServerUrl.isBlank()) "Advanced call relay (optional)"
                                    else "Custom call relay active ✓",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                // Sign Out Button
                item {
                    OutlinedButton(
                        onClick = { showSignOutConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out (clears live sharing)")
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Edit display name") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(60) },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftName.isNotBlank()) {
                            onUpdateProfile(draftName.trim(), null)
                            showEditNameDialog = false
                        }
                    },
                    enabled = draftName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSpaceEditDialog) {
        AlertDialog(
            onDismissRequest = { showSpaceEditDialog = false },
            title = { Text("Customize couple space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftSpaceTitle,
                        onValueChange = { draftSpaceTitle = it.take(50) },
                        label = { Text("Space title (shared)") },
                        placeholder = { Text("e.g. Alex & Sam's World") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("space_title_input")
                    )
                    OutlinedTextField(
                        value = draftSpaceMotto,
                        onValueChange = { draftSpaceMotto = it.take(120) },
                        label = { Text("Space motto (shared)") },
                        placeholder = { Text("e.g. Always & Forever ♥") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("space_motto_input")
                    )
                    OutlinedTextField(
                        value = draftPartnerNick,
                        onValueChange = { draftPartnerNick = it.take(40) },
                        label = { Text("Partner nickname (private to you)") },
                        placeholder = { Text("e.g. Babe, Sunshine") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("partner_nick_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSpaceCustomization(draftSpaceTitle, draftSpaceMotto)
                        onSetPartnerNickname(draftPartnerNick)
                        showSpaceEditDialog = false
                    },
                    modifier = Modifier.testTag("save_space_custom_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSpaceEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showTurnDialog) {
        AlertDialog(
            onDismissRequest = { showTurnDialog = false },
            title = { Text("Optional TURN relay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Only needed if strict mobile/corporate firewalls block direct peer-to-peer WebRTC calls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draftTurnUrl,
                        onValueChange = { draftTurnUrl = it.take(200) },
                        label = { Text("TURN URI (e.g. turn:host:3478)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftTurnUser,
                        onValueChange = { draftTurnUser = it.take(120) },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftTurnPass,
                        onValueChange = { draftTurnPass = it.take(120) },
                        label = { Text("Credential / Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSetTurnConfig(draftTurnUrl, draftTurnUser, draftTurnPass)
                    showTurnDialog = false
                    onShowToast("TURN settings saved")
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTurnDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteSpaceConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteSpaceConfirm = false },
            title = { Text("Delete this solo space?") },
            text = { Text("Your invitation code will stop working and any draft items inside this unpaired space will be removed so you can join your partner's space.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSpaceConfirm = false
                        onDeleteSoloSpace()
                    },
                    modifier = Modifier.testTag("confirm_delete_solo_space")
                ) {
                    Text("Delete space", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSpaceConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign out of JustUs?") },
            text = { Text("This will end any active call and clear your live location and activity status.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onSignOut()
                }) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

private fun formatHour12(hour24: Int): String {
    val h = ((hour24 % 24) + 24) % 24
    return when {
        h == 0 -> "12 AM"
        h < 12 -> "$h AM"
        h == 12 -> "12 PM"
        else -> "${h - 12} PM"
    }
}

