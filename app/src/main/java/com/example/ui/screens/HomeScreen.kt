package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.ChatMessage
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.LoveTouch
import com.example.data.MediaUtils
import com.example.data.MemoryItem
import com.example.data.SpecialDate
import com.example.data.UserProfile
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
    messages: List<ChatMessage>,
    memories: List<MemoryItem>,
    dates: List<SpecialDate>,
    touches: List<LoveTouch>,
    onSendTouch: (emoji: String, label: String) -> Unit,
    onNavigateToTab: (String) -> Unit,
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

    RomanticGlowBackground(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header with overlapping couple avatars
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "JustUs ♥",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when {
                                    couple == null -> "Welcome home, ${myName.substringBefore(' ')}"
                                    partner != null -> "${myName.substringBefore(' ')} & ${partner.displayName.substringBefore(' ')}"
                                    else -> "Waiting for your partner to join"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OverlappingCoupleAvatars(
                            myName = myName,
                            myAvatar = profile?.avatarBase64 ?: me?.avatarBase64,
                            partnerName = partner?.displayName,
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
                    // Hero Countdown Card
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToTab("Memories") }
                                .testTag("home_hero_card"),
                            shape = RoundedCornerShape(28.dp),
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
                                    .padding(22.dp)
                            ) {
                                Column {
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

                    // Partner Live Status card
                    item {
                        val locFresh = partner?.isLocationFresh() == true
                        val actFresh = partner?.isActivityFresh() == true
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
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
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
                                        imageVector = if (actFresh) Icons.Rounded.MusicNote else Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (partner != null) "${partner.displayName}'s Live Status" else "Together Status",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val statusLine = when {
                                        actFresh -> partner?.activityLabel ?: ""
                                        locFresh && me?.isLocationFresh() == true -> {
                                            val km = MediaUtils.distanceKm(
                                                me.latitude!!, me.longitude!!,
                                                partner!!.latitude!!, partner.longitude!!
                                            )
                                            MediaUtils.formatDistance(km)
                                        }
                                        locFresh -> "Live location active"
                                        partner != null -> "Sharing is currently paused"
                                        else -> "Share live location & what you're doing"
                                    }
                                    Text(
                                        text = statusLine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 2x2 Quick Feature Tiles (real destinations only — zero dead ends!)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

                item { Spacer(Modifier.height(16.dp)) }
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
