package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.RomanticGlowBackground
import com.example.ui.screens.us.CallsMemoriesCategoryPage
import com.example.ui.screens.us.OurSpaceCategoryPage
import com.example.ui.screens.us.PrivacyCategoryPage
import com.example.ui.screens.us.SoundsCategoryPage
import com.example.ui.screens.us.StyleCategoryPage
import com.example.ui.screens.us.UsCategoryTile
import com.example.ui.screens.us.UsSettingsCategory
import com.example.ui.screens.us.UsSubPageHeader
import com.example.ui.screens.us.WidgetsCategoryPage
import com.example.ui.theme.AppThemePalette
import com.example.ui.theme.ChatBackgroundPattern
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    var activeCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeCategory = activeCategoryName?.let { name ->
        UsSettingsCategory.entries.firstOrNull { it.name == name }
    }

    LaunchedEffect(activeCategory) {
        if (activeCategory != UsSettingsCategory.SOUNDS) {
            JustUsSoundManager.stopPlayback()
        }
    }

    BackHandler(enabled = activeCategory != null) {
        activeCategoryName = null
    }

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

    val cs = MaterialTheme.colorScheme
    val categoryAccents: Map<UsSettingsCategory, Pair<Color, Color>> = remember(cs) {
        mapOf(
            UsSettingsCategory.OUR_SPACE to (cs.primaryContainer to cs.tertiaryContainer),
            UsSettingsCategory.STYLE to (cs.tertiaryContainer to cs.secondaryContainer),
            UsSettingsCategory.SOUNDS to (cs.secondaryContainer to cs.primaryContainer),
            UsSettingsCategory.AUTO_MEMORIES to (cs.primaryContainer to cs.secondaryContainer),
            UsSettingsCategory.WIDGETS to (cs.tertiaryContainer to cs.primaryContainer),
            UsSettingsCategory.PRIVACY to (cs.surfaceContainerHighest to cs.secondaryContainer)
        )
    }

    val partnerLabel = localPrefs.partnerNickname.ifBlank { partner?.displayName ?: "Partner" }
    val spaceSubtitle = when {
        couple == null -> "Create or join with code"
        couple.memberUids.size < 2 -> "Code ready · tap to pair"
        else -> "With $partnerLabel"
    }
    val autoCount = listOf(
        localPrefs.autoSaveCallMoments,
        localPrefs.autoSaveChatMoments,
        localPrefs.autoAiCaptionMemories
    ).count { it }
    val soundsSubtitle = when {
        !notifAllowed -> "Alerts blocked"
        !localPrefs.notificationsEnabled -> "Alerts muted"
        localPrefs.quietHoursEnabled -> "${localPrefs.ringtoneStyle.label} · Quiet ON"
        else -> "${localPrefs.ringtoneStyle.label} · ${localPrefs.notifSoundStyle.label}"
    }
    val styleSubtitle = "${localPrefs.themePalette.displayName.substringBefore(' ')} · ${
        when (localPrefs.themeMode) {
            ThemeMode.LIGHT -> "Light"
            ThemeMode.DARK -> "Dark"
            ThemeMode.SYSTEM -> "Auto"
        }
    }"

    RomanticGlowBackground(
        pattern = localPrefs.chatBackgroundPattern,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(
                targetState = activeCategory,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(160)))
                    } else {
                        (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(160)))
                    }
                },
                label = "us_settings_nav",
                modifier = Modifier.fillMaxSize().widthIn(max = 640.dp)
            ) { currentCat ->
                if (currentCat == null) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Cute Couple Hero Header
                        item {
                            CoupleHeroCard(
                                profile = profile,
                                couple = couple,
                                partner = partner,
                                partnerLabel = partnerLabel,
                                onPickAvatar = {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onOpenSpace = { activeCategoryName = UsSettingsCategory.OUR_SPACE.name }
                            )
                        }

                        // Cozy Section Label
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Customize your world",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "6 cozy corners",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Row 1: Our Space | Look & Feel
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val spaceAcc = categoryAccents.getValue(UsSettingsCategory.OUR_SPACE)
                                UsCategoryTile(
                                    category = UsSettingsCategory.OUR_SPACE,
                                    subtitle = spaceSubtitle,
                                    badgeText = when {
                                        couple == null -> "Pair"
                                        couple.memberUids.size < 2 -> "1/2"
                                        else -> "2/2"
                                    },
                                    badgeTint = if (couple?.memberUids?.size == 2) cs.primaryContainer else cs.tertiaryContainer,
                                    badgeContentColor = if (couple?.memberUids?.size == 2) cs.onPrimaryContainer else cs.onTertiaryContainer,
                                    accentStart = spaceAcc.first,
                                    accentEnd = spaceAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.OUR_SPACE.name },
                                    modifier = Modifier.weight(1f)
                                )
                                val styleAcc = categoryAccents.getValue(UsSettingsCategory.STYLE)
                                UsCategoryTile(
                                    category = UsSettingsCategory.STYLE,
                                    subtitle = styleSubtitle,
                                    accentStart = styleAcc.first,
                                    accentEnd = styleAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.STYLE.name },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Row 2: Sounds & Alerts | Calls & Auto
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val sndAcc = categoryAccents.getValue(UsSettingsCategory.SOUNDS)
                                UsCategoryTile(
                                    category = UsSettingsCategory.SOUNDS,
                                    subtitle = soundsSubtitle,
                                    badgeText = if (!notifAllowed) "Fix" else "${RingtoneStyle.entries.size} tones",
                                    badgeTint = if (!notifAllowed) cs.errorContainer else cs.secondaryContainer,
                                    badgeContentColor = if (!notifAllowed) cs.onErrorContainer else cs.onSecondaryContainer,
                                    accentStart = sndAcc.first,
                                    accentEnd = sndAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.SOUNDS.name },
                                    modifier = Modifier.weight(1f)
                                )
                                val autoAcc = categoryAccents.getValue(UsSettingsCategory.AUTO_MEMORIES)
                                UsCategoryTile(
                                    category = UsSettingsCategory.AUTO_MEMORIES,
                                    subtitle = "Snapshots & AI captions",
                                    badgeText = "$autoCount/3 on",
                                    accentStart = autoAcc.first,
                                    accentEnd = autoAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.AUTO_MEMORIES.name },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Row 3: Cute Extras | Privacy & Lock
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val widAcc = categoryAccents.getValue(UsSettingsCategory.WIDGETS)
                                UsCategoryTile(
                                    category = UsSettingsCategory.WIDGETS,
                                    subtitle = "Live notes & home widget",
                                    accentStart = widAcc.first,
                                    accentEnd = widAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.WIDGETS.name },
                                    modifier = Modifier.weight(1f)
                                )
                                val privAcc = categoryAccents.getValue(UsSettingsCategory.PRIVACY)
                                UsCategoryTile(
                                    category = UsSettingsCategory.PRIVACY,
                                    subtitle = "Two-person lock & account",
                                    accentStart = privAcc.first,
                                    accentEnd = privAcc.second,
                                    onClick = { activeCategoryName = UsSettingsCategory.PRIVACY.name },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Sweet footer pill + discreet sign out
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = cs.surfaceContainerHigh.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "Made for just the two of you ♥",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                                TextButton(
                                    onClick = { showSignOutConfirm = true },
                                    modifier = Modifier.testTag("sign_out_quick_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = null,
                                        tint = cs.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sign out", color = cs.error)
                                }
                            }
                        }
                    }
                } else {
                    val acc = categoryAccents.getValue(currentCat)
                    val headerSub = when (currentCat) {
                        UsSettingsCategory.OUR_SPACE -> "Profile, invite code & couple details"
                        UsSettingsCategory.STYLE -> "Colors, theme mode & chat bubbles"
                        UsSettingsCategory.SOUNDS -> "Ringtones, chimes, vibration & quiet hours"
                        UsSettingsCategory.AUTO_MEMORIES -> "Hands-free call moments & AI captions"
                        UsSettingsCategory.WIDGETS -> "Draw live notes & pin widgets"
                        UsSettingsCategory.PRIVACY -> "Security promise & account controls"
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            UsSubPageHeader(
                                category = currentCat,
                                subtitle = headerSub,
                                accentStart = acc.first,
                                accentEnd = acc.second,
                                onBack = { activeCategoryName = null }
                            )
                        }
                        item {
                            when (currentCat) {
                                UsSettingsCategory.OUR_SPACE -> OurSpaceCategoryPage(
                                    profile = profile,
                                    couple = couple,
                                    partner = partner,
                                    localPrefs = localPrefs,
                                    isBusy = isBusy,
                                    inviteInput = inviteInput,
                                    onInviteInputChange = { inviteInput = it },
                                    onPickAvatar = {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onEditName = {
                                        draftName = profile?.displayName ?: ""
                                        showEditNameDialog = true
                                    },
                                    onCreateSpace = onCreateSpace,
                                    onRegenerateInvite = onRegenerateInvite,
                                    onJoinSpace = onJoinSpace,
                                    onRequestDeleteSoloSpace = { showDeleteSpaceConfirm = true },
                                    onOpenSpaceEdit = {
                                        draftSpaceTitle = couple?.spaceTitle ?: ""
                                        draftSpaceMotto = couple?.spaceMotto ?: ""
                                        draftPartnerNick = localPrefs.partnerNickname
                                        showSpaceEditDialog = true
                                    },
                                    onShowToast = onShowToast
                                )

                                UsSettingsCategory.STYLE -> StyleCategoryPage(
                                    localPrefs = localPrefs,
                                    onSetThemeMode = onSetThemeMode,
                                    onSetThemePalette = onSetThemePalette,
                                    onSetChatBackgroundPattern = onSetChatBackgroundPattern,
                                    onSetChatBubbleStyle = onSetChatBubbleStyle
                                )

                                UsSettingsCategory.SOUNDS -> SoundsCategoryPage(
                                    localPrefs = localPrefs,
                                    notifAllowed = notifAllowed,
                                    onRequestNotifPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onRefreshNotifAllowed = {
                                        notifAllowed = JustUsNotificationManager.areNotificationsAllowed(context)
                                    },
                                    onSetNotificationsEnabled = onSetNotificationsEnabled,
                                    onSetBackgroundAlertsEnabled = onSetBackgroundAlertsEnabled,
                                    onSetVibrationEnabled = onSetVibrationEnabled,
                                    onSetVibrationPattern = onSetVibrationPattern,
                                    onSetQuietHoursEnabled = onSetQuietHoursEnabled,
                                    onSetQuietHours = onSetQuietHours,
                                    onSetQuietAllowCalls = onSetQuietAllowCalls,
                                    onSetAlertCategory = onSetAlertCategory,
                                    onSetRingtoneStyle = onSetRingtoneStyle,
                                    onSetNotifSoundStyle = onSetNotifSoundStyle,
                                    onShowToast = onShowToast
                                )

                                UsSettingsCategory.AUTO_MEMORIES -> CallsMemoriesCategoryPage(
                                    localPrefs = localPrefs,
                                    onSetAutoSaveCallMoments = onSetAutoSaveCallMoments,
                                    onSetAutoSaveChatMoments = onSetAutoSaveChatMoments,
                                    onSetAutoAiCaptionMemories = onSetAutoAiCaptionMemories
                                )

                                UsSettingsCategory.WIDGETS -> WidgetsCategoryPage(
                                    onOpenDoodle = onOpenDoodle,
                                    onShowToast = onShowToast
                                )

                                UsSettingsCategory.PRIVACY -> PrivacyCategoryPage(
                                    localPrefs = localPrefs,
                                    onOpenTurnDialog = {
                                        draftTurnUrl = localPrefs.turnServerUrl
                                        draftTurnUser = localPrefs.turnUsername
                                        draftTurnPass = localPrefs.turnCredential
                                        showTurnDialog = true
                                    },
                                    onRequestSignOut = { showSignOutConfirm = true }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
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

@Composable
private fun CoupleHeroCard(
    profile: UserProfile?,
    couple: CoupleSpace?,
    partner: CoupleMember?,
    partnerLabel: String,
    onPickAvatar: () -> Unit,
    onOpenSpace: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isPaired = couple != null && couple.memberUids.size >= 2
    val isWaiting = couple != null && couple.memberUids.size < 2

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSpace)
            .testTag("couple_hero_card"),
        shape = RoundedCornerShape(30.dp),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.22f)),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            cs.primaryContainer.copy(alpha = 0.65f),
                            cs.tertiaryContainer.copy(alpha = 0.35f),
                            cs.surfaceContainerLow
                        )
                    )
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Overlapping couple avatars with cute heart badge
                Box(modifier = Modifier.width(106.dp).height(62.dp)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clickable(onClick = onPickAvatar)
                    ) {
                        PartnerAvatar(
                            name = profile?.displayName ?: "You",
                            avatarBase64 = profile?.avatarBase64,
                            size = 58.dp,
                            borderColor = cs.surface
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(x = (-2).dp)
                    ) {
                        if (isPaired) {
                            PartnerAvatar(
                                name = partnerLabel,
                                avatarBase64 = partner?.avatarBase64,
                                size = 58.dp,
                                borderColor = cs.surface
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(cs.secondaryContainer.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("💌", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = cs.primary,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.Center)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = cs.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onOpenSpace,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.surface.copy(alpha = 0.65f))
                        .testTag("hero_edit_space_button")
                ) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Manage space and profile",
                        tint = cs.primary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = couple?.spaceTitle?.takeIf { it.isNotBlank() }
                        ?: if (isPaired) "${profile?.displayName?.ifBlank { "You" } ?: "You"} & $partnerLabel"
                        else profile?.displayName?.ifBlank { "Us ♥" } ?: "Us ♥",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = couple?.spaceMotto?.takeIf { it.isNotBlank() }
                        ?: when {
                            isPaired -> "Your private corner of the world ♥"
                            isWaiting -> "Invite code ready — or paste your partner's code"
                            else -> "Tap to create your space or enter a code"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(50.dp),
                color = if (isPaired) cs.primaryContainer else cs.tertiaryContainer
            ) {
                Text(
                    text = when {
                        isPaired -> "2 / 2 · Connected with $partnerLabel"
                        isWaiting -> "1 / 2 · Tap to pair, switch, or delete"
                        else -> "Tap to set up your couple space"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isPaired) cs.onPrimaryContainer else cs.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}
