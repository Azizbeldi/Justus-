package com.example.ui.screens.us

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.LocalPrefs
import com.example.data.UserProfile
import com.example.ui.components.InviteCodeDisplayCard
import com.example.ui.components.PartnerAvatar
import com.example.ui.theme.AppThemePalette
import com.example.ui.theme.ChatBackgroundPattern
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.ThemeMode
import com.example.widget.JustUsDoodleWidgetProvider

@Composable
fun OurSpaceCategoryPage(
    profile: UserProfile?,
    couple: CoupleSpace?,
    partner: CoupleMember?,
    localPrefs: LocalPrefs,
    isBusy: Boolean,
    inviteInput: String,
    onInviteInputChange: (String) -> Unit,
    onPickAvatar: () -> Unit,
    onEditName: () -> Unit,
    onCreateSpace: () -> Unit,
    onRegenerateInvite: () -> Unit,
    onJoinSpace: (String) -> Unit,
    onRequestDeleteSoloSpace: () -> Unit,
    onOpenSpaceEdit: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Profile card
        CuteSectionCard(title = "Your profile", icon = Icons.Rounded.Edit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.clickable(onClick = onPickAvatar)) {
                    PartnerAvatar(
                        name = profile?.displayName ?: "You",
                        avatarBase64 = profile?.avatarBase64,
                        size = 64.dp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName?.ifBlank { "My Love" } ?: "Loading…",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPickAvatar,
                    modifier = Modifier.weight(1f).testTag("change_photo_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Change photo")
                }
                OutlinedButton(
                    onClick = onEditName,
                    modifier = Modifier.weight(1f).testTag("edit_name_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit name")
                }
            }
        }

        // Private couple space card
        CuteSectionCard(
            title = "Private couple space",
            icon = Icons.Rounded.Favorite,
            trailing = if (couple != null) {
                {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${couple.memberUids.size} / 2",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            } else null
        ) {
            if (couple == null) {
                Text(
                    text = "Create your private room and share the single-use code with your partner — or join using theirs.",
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
                    onValueChange = { onInviteInputChange(it.uppercase().take(14)) },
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
                        onValueChange = { onInviteInputChange(it.uppercase().take(14)) },
                        label = { Text("Partner's invitation code") },
                        placeholder = { Text(stringResource(R.string.invite_code_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("invite_code_input_switch")
                    )
                    Button(
                        onClick = {
                            val codeToJoin = inviteInput
                            onInviteInputChange("")
                            onJoinSpace(codeToJoin)
                        },
                        enabled = !isBusy && inviteInput.trim().length >= 12,
                        modifier = Modifier.fillMaxWidth().testTag("switch_space_button")
                    ) {
                        Text("Switch to partner's space")
                    }
                    OutlinedButton(
                        onClick = onRequestDeleteSoloSpace,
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
                                    text = "Locked at 2/2 members. No third account can join.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenSpaceEdit,
                    modifier = Modifier.fillMaxWidth().testTag("customize_space_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Customize title, motto & nickname")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleCategoryPage(
    localPrefs: LocalPrefs,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetThemePalette: (AppThemePalette) -> Unit,
    onSetChatBackgroundPattern: (ChatBackgroundPattern) -> Unit,
    onSetChatBubbleStyle: (ChatBubbleStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CuteSectionCard(
            title = "Appearance mode",
            icon = if (localPrefs.themeMode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.Palette
        ) {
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
        }

        CuteSectionCard(title = "Color palette", icon = Icons.Rounded.Palette) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                .size(50.dp)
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
        }

        CuteSectionCard(title = "Chat vibes & bubbles") {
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
            Spacer(Modifier.height(4.dp))
            Text("Bubble shape", style = MaterialTheme.typography.labelLarge)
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

@Composable
fun CallsMemoriesCategoryPage(
    localPrefs: LocalPrefs,
    onSetAutoSaveCallMoments: (Boolean) -> Unit,
    onSetAutoSaveChatMoments: (Boolean) -> Unit,
    onSetAutoAiCaptionMemories: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("✨", style = MaterialTheme.typography.titleLarge)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Works automatically — no setup needed!",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Just call, chat, or snap a photo. We capture and caption the sweet moments for you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        CuteSectionCard(title = "Automatic keepsakes", icon = Icons.Rounded.AutoAwesome) {
            CuteToggleRow(
                title = "Auto-save call moments",
                subtitle = "Saves a snapshot during video/screen calls & a milestone card after calls > 15s.",
                checked = localPrefs.autoSaveCallMoments,
                onCheckedChange = onSetAutoSaveCallMoments,
                testTag = "toggle_auto_save_calls"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            CuteToggleRow(
                title = "Auto-save chat highlights",
                subtitle = "Automatically archives photos, voice notes & Love Notes you send in chat.",
                checked = localPrefs.autoSaveChatMoments,
                onCheckedChange = onSetAutoSaveChatMoments,
                testTag = "toggle_auto_save_chat"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            CuteToggleRow(
                title = "Auto AI titles & captions",
                subtitle = "Automatically writes romantic titles & stories whenever you attach a photo or clip.",
                checked = localPrefs.autoAiCaptionMemories,
                onCheckedChange = onSetAutoAiCaptionMemories,
                testTag = "toggle_auto_ai_captions"
            )
        }
    }
}

@Composable
fun WidgetsCategoryPage(
    onOpenDoodle: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CuteSectionCard(title = "Live Note widget", icon = Icons.Rounded.Draw) {
            Text(
                text = "Draw a cute doodle or leave a tiny love note that pops right onto your partner's home or lock screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onOpenDoodle,
                modifier = Modifier.fillMaxWidth().testTag("us_open_doodle_button")
            ) {
                Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Draw a live note")
            }
            OutlinedButton(
                onClick = {
                    val ok = JustUsDoodleWidgetProvider.requestPinWidget(context)
                    onShowToast(
                        if (ok) "Add JustUs Live Note to your home or lock screen!"
                        else "Long-press your home or lock screen to add JustUs Live Note."
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("us_pin_widget_button")
            ) {
                Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pin widget to home screen")
            }
        }
    }
}

@Composable
fun PrivacyCategoryPage(
    localPrefs: LocalPrefs,
    onOpenTurnDialog: () -> Unit,
    onRequestSignOut: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CuteSectionCard(title = "Your privacy promise", icon = Icons.Rounded.Lock) {
            val items = listOf(
                "Strictly two-account access enforced by database security rules.",
                "Your email stays private to your account only.",
                "Audio, video & screen-sharing calls connect peer-to-peer over WebRTC.",
                "Call voice moment recording starts only when BOTH partners consent.",
                "Signing out ends active calls and clears live location and activity."
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { line ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            TextButton(
                onClick = onOpenTurnDialog,
                modifier = Modifier.testTag("turn_config_button")
            ) {
                Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (localPrefs.turnServerUrl.isBlank()) "Advanced call relay (optional)"
                    else "Custom call relay active ✓",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        OutlinedButton(
            onClick = onRequestSignOut,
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
}
