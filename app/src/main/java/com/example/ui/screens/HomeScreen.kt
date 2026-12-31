package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.CoupleFunData
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.DailyPromptAnswer
import com.example.data.DateNightIdea
import com.example.data.LocalPrefs
import com.example.data.LoveTouch
import com.example.data.MediaUtils
import com.example.data.MemoryItem
import com.example.data.SpecialDate
import com.example.data.UserProfile
import com.example.data.WatchPartySession
import com.example.ui.components.OverlappingCoupleAvatars
import com.example.ui.components.PairingRequiredCard
import com.example.ui.components.RomanticGlowBackground

private val QuickTouches = listOf(
    "❤️" to "Thinking of you",
    "🥺" to "Miss you",
    "🤗" to "Big hug",
    "💋" to "Sending a kiss",
    "🌙" to "Goodnight love"
)

@Composable
fun HomeScreen(
    currentUserId: String,
    profile: UserProfile?,
    couple: CoupleSpace?,
    me: CoupleMember?,
    partner: CoupleMember?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    messages: List<ChatMessage>,
    memories: List<MemoryItem>,
    dates: List<SpecialDate>,
    touches: List<LoveTouch>,
    promptAnswers: List<DailyPromptAnswer>,
    onSendTouch: (emoji: String, label: String) -> Unit,
    onStartCall: (CallType) -> Unit,
    onUpdateMood: (emoji: String, label: String) -> Unit,
    onSubmitPromptAnswer: (promptKey: String, questionText: String, answerText: String) -> Unit,
    onSavePromptToMemory: (title: String, caption: String) -> Unit,
    onSendDateIdeaToChat: (DateNightIdea) -> Unit,
    onNavigateToTab: (String) -> Unit,
    onOpenDoodle: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    activeWatchParty: WatchPartySession? = null,
    onOpenWatchParty: () -> Unit = {},
    onListenToPartner: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val myName = profile?.displayName?.ifBlank { "You" } ?: "You"
    val nextCountdown = dates
        .map { it to MediaUtils.daysUntil(it.targetDateMillis, it.recurringYearly) }
        .filter { it.second >= 0L }
        .minByOrNull { it.second }
    val latestPartnerTouch = touches.firstOrNull { it.senderUid != currentUserId }
    val lastMessage = messages.lastOrNull()
    val favoriteMemory = memories.firstOrNull { it.favorite } ?: memories.firstOrNull()

    var promptShuffleStep by remember { mutableIntStateOf(0) }
    val activePrompt = remember(promptShuffleStep) { CoupleFunData.promptForToday(promptShuffleStep) }
    val myPromptAnswer = promptAnswers.firstOrNull { it.promptKey == activePrompt.promptKey && it.authorUid == currentUserId }
    val partnerPromptAnswer = promptAnswers.firstOrNull { it.promptKey == activePrompt.promptKey && it.authorUid != currentUserId }
    var showPromptDialog by remember { mutableStateOf(false) }
    var draftPromptAnswer by remember(activePrompt.promptKey, myPromptAnswer?.answerText) {
        mutableStateOf(myPromptAnswer?.answerText ?: "")
    }

    var dateIdeaIndex by remember { mutableIntStateOf(0) }
    val activeDateIdea = CoupleFunData.DateIdeas[dateIdeaIndex]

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
                // Header with customizable space title + overlapping avatars
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = couple?.spaceTitle?.ifBlank { null } ?: "JustUs ♥",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    couple == null -> "Welcome home, ${myName.substringBefore(' ')}"
                                    !couple.spaceMotto.isNullOrBlank() -> couple.spaceMotto
                                    partner != null -> "${myName.substringBefore(' ')} & ${partnerDisplayName.substringBefore(' ')}"
                                    else -> "Waiting for your partner to join"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (partner != null) {
                                Spacer(Modifier.height(6.dp))
                                val liveActive = partner.isLocationFresh() || partner.isActivityFresh() || partner.isMusicFresh()
                                Surface(
                                    shape = RoundedCornerShape(50.dp),
                                    color = if (liveActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (liveActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (liveActive) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.outline
                                                )
                                        )
                                        val pillText = when {
                                            partner.isMusicFresh() -> "${partnerDisplayName.substringBefore(' ')} · Listening"
                                            !partner.moodLabel.isNullOrBlank() -> "${partner.moodEmoji ?: "♥"} ${partner.moodLabel}"
                                            liveActive -> "${partnerDisplayName.substringBefore(' ')} · Active now"
                                            else -> "${partnerDisplayName.substringBefore(' ')} · Paired"
                                        }
                                        Text(
                                            text = pillText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (liveActive) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        OverlappingCoupleAvatars(
                            myName = myName,
                            myAvatar = profile?.avatarBase64 ?: me?.avatarBase64,
                            partnerName = partner?.let { partnerDisplayName },
                            partnerAvatar = partner?.avatarBase64,
                            size = 48.dp,
                            modifier = Modifier.clickable { onNavigateToTab("Us") }
                        )
                    }
                }

                // Latest Love Touch banner from partner
                item {
                    AnimatedVisibility(visible = latestPartnerTouch != null) {
                        latestPartnerTouch?.let { touch ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(touch.emoji, fontSize = 26.sp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${touch.senderName} sent a touch",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = touch.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    touch.createdAt?.toDate()?.time?.let { ms ->
                                        Text(
                                            text = MediaUtils.formatRelativeAge(ms),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (couple == null) {
                    item {
                        PairingRequiredCard(onOpenUsTab = { onNavigateToTab("Us") })
                    }
                } else {
                    // Quick Voice & Video Call Row when paired
                    if (couple.memberUids.size == 2) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CallLaunchCard(
                                    title = "Voice Call",
                                    subtitle = "Private audio",
                                    icon = Icons.Rounded.Call,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onStartCall(CallType.AUDIO) },
                                    modifier = Modifier.weight(1f).testTag("home_voice_call_button")
                                )
                                CallLaunchCard(
                                    title = "Video & Screen",
                                    subtitle = "Call + share screen",
                                    icon = Icons.Rounded.Videocam,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    onClick = { onStartCall(CallType.VIDEO) },
                                    modifier = Modifier.weight(1f).testTag("home_video_call_button")
                                )
                            }
                        }
                    }

                    // Hero Countdown Card with subtle layered shine
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToTab("Memories") }
                                .testTag("home_hero_card"),
                            shape = RoundedCornerShape(30.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary
                                            )
                                        )
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = 0.22f),
                                                    Color.Transparent
                                                ),
                                                radius = 560f
                                            )
                                        )
                                )
                                Column(modifier = Modifier.padding(24.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (nextCountdown != null) Icons.Rounded.CalendarMonth else Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = nextCountdown?.first?.parsedType?.label?.uppercase() ?: "OUR LITTLE WORLD",
                                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    if (nextCountdown != null) {
                                        val (event, days) = nextCountdown
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                text = if (days == 0L) "Today" else "$days",
                                                style = MaterialTheme.typography.displayLarge,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            if (days > 0L) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = if (days == 1L) "day left" else "days left",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = event.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        if (event.note.isNotBlank()) {
                                            Text(
                                                text = event.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "One space.\nTwo people.",
                                            style = MaterialTheme.typography.displayMedium,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "Tap to add your anniversary or next meeting countdown.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Invite banner if still 1/2 members
                    if (couple.memberUids.size < 2) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToTab("Us") }
                                    .testTag("home_invite_banner"),
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "1 / 2 members joined",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                        Text(
                                            text = couple.activeInviteCode?.let { "Share code $it from the Us tab" }
                                                ?: "Generate an invite code on the Us tab",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Mood / Vibe Check-in Picker + Partner's Mood
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Mood & vibe check-in",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!partner?.moodLabel.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = "${partner?.moodEmoji ?: "♥"} $partnerDisplayName: ${partner?.moodLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CoupleFunData.MoodPresets) { preset ->
                                    val selected = me?.moodLabel == preset.label && me.moodEmoji == preset.emoji
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (selected) onUpdateMood("", "")
                                            else onUpdateMood(preset.emoji, preset.label)
                                        },
                                        label = { Text("${preset.emoji} ${preset.label}") }
                                    )
                                }
                            }
                        }
                    }

                    // Send a Romantic Touch row
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Send a touch",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(QuickTouches) { (emoji, label) ->
                                    Surface(
                                        modifier = Modifier
                                            .clickable { onSendTouch(emoji, label) }
                                            .testTag("touch_${label.lowercase().replace(" ", "_")}"),
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(emoji, fontSize = 18.sp)
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Daily Couple Spark Question Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("daily_spark_card"),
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
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Text(
                                            text = "DAILY COUPLE SPARK",
                                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { promptShuffleStep++ },
                                        modifier = Modifier.testTag("shuffle_prompt_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            contentDescription = "Try another question",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = activePrompt.question,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (myPromptAnswer != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("You", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(myPromptAnswer.answerText, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }

                                if (partnerPromptAnswer != null) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(partnerDisplayName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                            Text(
                                                text = if (myPromptAnswer != null) partnerPromptAnswer.answerText
                                                else "Answered! Write your answer to unlock & reveal.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (myPromptAnswer != null) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            draftPromptAnswer = myPromptAnswer?.answerText ?: ""
                                            showPromptDialog = true
                                        },
                                        modifier = Modifier.weight(1f).testTag("answer_prompt_button")
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (myPromptAnswer == null) "Answer" else "Edit answer")
                                    }
                                    if (myPromptAnswer != null && partnerPromptAnswer != null) {
                                        OutlinedButton(
                                            onClick = {
                                                onSavePromptToMemory(
                                                    "Daily Spark: ${activePrompt.promptKey}",
                                                    "Q: ${activePrompt.question}\n\nYou: ${myPromptAnswer.answerText}\n$partnerDisplayName: ${partnerPromptAnswer.answerText}"
                                                )
                                            },
                                            modifier = Modifier.testTag("save_prompt_memory_button")
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Fun Date-Night / Love Jar Idea Spinner
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("date_idea_spinner_card"),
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
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(activeDateIdea.emoji, fontSize = 22.sp)
                                        Column {
                                            Text(
                                                text = "LOVE JAR DATE SPINNER",
                                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = activeDateIdea.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text(
                                            text = activeDateIdea.vibe,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = activeDateIdea.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            dateIdeaIndex = (dateIdeaIndex + 1 + (0..3).random()) % CoupleFunData.DateIdeas.size
                                        },
                                        modifier = Modifier.weight(1f).testTag("spin_date_idea_button")
                                    ) {
                                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Spin idea")
                                    }
                                    Button(
                                        onClick = { onSendDateIdeaToChat(activeDateIdea) },
                                        modifier = Modifier.weight(1f).testTag("send_date_idea_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Send to Chat")
                                    }
                                }
                            }
                        }
                    }

                    // Partner Live Status & Music card
                    item {
                        val locFresh = partner?.isLocationFresh() == true
                        val actFresh = partner?.isActivityFresh() == true
                        val musicFresh = partner?.isMusicFresh() == true
                        val meLat = me?.latitude
                        val meLon = me?.longitude
                        val pLat = partner?.latitude
                        val pLon = partner?.longitude
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToTab("Together") }
                                .testTag("home_together_card"),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (musicFresh || actFresh) Icons.Rounded.MusicNote else Icons.Rounded.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (partner != null) "$partnerDisplayName's Live Status" else "Together Status",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val statusLine = when {
                                            musicFresh -> buildString {
                                                append("🎵 ")
                                                append(partner?.nowPlayingTitle.orEmpty())
                                                if (!partner?.nowPlayingArtist.isNullOrBlank()) {
                                                    append(" · ")
                                                    append(partner?.nowPlayingArtist.orEmpty())
                                                }
                                            }
                                            actFresh -> partner?.activityLabel.orEmpty()
                                            locFresh && me?.isLocationFresh() == true &&
                                                meLat != null && meLon != null && pLat != null && pLon != null -> {
                                                MediaUtils.formatDistance(MediaUtils.distanceKm(meLat, meLon, pLat, pLon))
                                            }
                                            locFresh -> "Live location active"
                                            partner != null -> "Sharing is currently paused"
                                            else -> "Share live location, apps & music"
                                        }
                                        Text(
                                            text = statusLine,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (musicFresh) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (musicFresh) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onListenToPartner() }
                                                .testTag("home_listen_along_btn")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Listen to partner's song",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Listen",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                    }
                                }
                                if (musicFresh && actFresh && !partner?.activityLabel.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Also: ${partner?.activityLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Quick Feature Tiles (Doodle Widget, Couple Games, Chat, Memories)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Play & create together",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FeatureTile(
                                    title = "Screen Doodle",
                                    subtitle = "Draw on widget",
                                    icon = Icons.Rounded.Draw,
                                    onClick = onOpenDoodle,
                                    modifier = Modifier.weight(1f).testTag("tile_doodle")
                                )
                                FeatureTile(
                                    title = "Couple Games",
                                    subtitle = "Tic-Tac-Toe & Quiz",
                                    icon = Icons.Rounded.SportsEsports,
                                    onClick = onOpenGames,
                                    modifier = Modifier.weight(1f).testTag("tile_games")
                                )
                            }
                            FeatureTile(
                                title = if (activeWatchParty != null) "LIVE · Watch & Listen" else "Watch & Listen",
                                subtitle = activeWatchParty?.title ?: "Teleparty, YouTube, Netflix & Spotify together",
                                icon = Icons.Rounded.Movie,
                                onClick = onOpenWatchParty,
                                modifier = Modifier.fillMaxWidth().testTag("tile_watch_party")
                            )
                            Text(
                                text = "Quick actions",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FeatureTile(
                                    title = "Private Chat",
                                    subtitle = lastMessage?.body?.ifBlank { lastMessage.parsedType.name } ?: "Start talking",
                                    icon = Icons.Rounded.ChatBubble,
                                    onClick = { onNavigateToTab("Chat") },
                                    modifier = Modifier.weight(1f).testTag("tile_chat")
                                )
                                FeatureTile(
                                    title = "Voice Note",
                                    subtitle = "Record up to 60s",
                                    icon = Icons.Rounded.Mic,
                                    onClick = { onNavigateToTab("Chat") },
                                    modifier = Modifier.weight(1f).testTag("tile_voice")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FeatureTile(
                                    title = "Our Moments",
                                    subtitle = favoriteMemory?.title ?: "${memories.size} saved",
                                    icon = Icons.Rounded.AutoAwesome,
                                    onClick = { onNavigateToTab("Memories") },
                                    modifier = Modifier.weight(1f).testTag("tile_memories")
                                )
                                FeatureTile(
                                    title = "Share Photo",
                                    subtitle = "Snap or pick",
                                    icon = Icons.Rounded.CameraAlt,
                                    onClick = { onNavigateToTab("Chat") },
                                    modifier = Modifier.weight(1f).testTag("tile_photo")
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showPromptDialog) {
        AlertDialog(
            onDismissRequest = { showPromptDialog = false },
            title = { Text("Daily Spark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(activePrompt.question, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = draftPromptAnswer,
                        onValueChange = { draftPromptAnswer = it.take(500) },
                        label = { Text("Your answer") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("daily_prompt_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitPromptAnswer(activePrompt.promptKey, activePrompt.question, draftPromptAnswer)
                        showPromptDialog = false
                    },
                    enabled = draftPromptAnswer.isNotBlank(),
                    modifier = Modifier.testTag("submit_prompt_button")
                ) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { showPromptDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CallLaunchCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = contentColor, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = contentColor, maxLines = 1)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
