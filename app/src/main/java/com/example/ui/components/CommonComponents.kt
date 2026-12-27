package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import com.example.data.MediaUtils
import com.example.ui.theme.ChatBackgroundPattern

@Composable
fun PartnerAvatar(
    name: String,
    avatarBase64: String?,
    size: Dp = 48.dp,
    borderColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
    modifier: Modifier = Modifier
) {
    val bitmap = remember(avatarBase64) { MediaUtils.decodeBase64Bitmap(avatarBase64) }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "♥"
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            )
            .border(2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "$name profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = (size.value * 0.4).sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun OverlappingCoupleAvatars(
    myName: String,
    myAvatar: String?,
    partnerName: String?,
    partnerAvatar: String?,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val ring = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier.width(size * 1.72f).height(size),
        contentAlignment = Alignment.CenterStart
    ) {
        PartnerAvatar(
            name = myName,
            avatarBase64 = myAvatar,
            size = size,
            borderColor = ring,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        Box(
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            if (partnerName != null) {
                PartnerAvatar(
                    name = partnerName,
                    avatarBase64 = partnerAvatar,
                    size = size,
                    borderColor = ring
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(2.dp, ring, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = "Waiting for partner",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        modifier = Modifier.size(size * 0.42f)
                    )
                }
            }
        }
    }
}

@Composable
fun RomanticGlowBackground(
    modifier: Modifier = Modifier,
    pattern: ChatBackgroundPattern = ChatBackgroundPattern.GLOW,
    content: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val background = MaterialTheme.colorScheme.background
    Box(modifier = modifier.background(background)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.08f),
                radius = size.width * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.48f),
                    radius = size.width * 0.65f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.48f),
                radius = size.width * 0.65f
            )
            when (pattern) {
                ChatBackgroundPattern.GLOW -> Unit
                ChatBackgroundPattern.HEARTS -> {
                    val stepX = 110.dp.toPx()
                    val stepY = 120.dp.toPx()
                    var row = 0
                    var y = 40.dp.toPx()
                    while (y < size.height) {
                        var x = if (row % 2 == 0) 36.dp.toPx() else 90.dp.toPx()
                        while (x < size.width) {
                            val r = 7.dp.toPx()
                            val path = Path().apply {
                                moveTo(x, y + r * 0.35f)
                                cubicTo(x - r, y - r * 0.55f, x - r * 1.4f, y + r * 0.55f, x, y + r * 1.35f)
                                cubicTo(x + r * 1.4f, y + r * 0.55f, x + r, y - r * 0.55f, x, y + r * 0.35f)
                                close()
                            }
                            drawPath(path = path, color = primary.copy(alpha = 0.06f), style = Fill)
                            x += stepX
                        }
                        y += stepY
                        row++
                    }
                }
                ChatBackgroundPattern.STARS -> {
                    val stepX = 95.dp.toPx()
                    val stepY = 105.dp.toPx()
                    var row = 0
                    var y = 32.dp.toPx()
                    while (y < size.height) {
                        var x = if (row % 2 == 0) 28.dp.toPx() else 74.dp.toPx()
                        while (x < size.width) {
                            val arm = 6.dp.toPx()
                            val path = Path().apply {
                                moveTo(x, y - arm)
                                quadraticTo(x, y, x + arm, y)
                                quadraticTo(x, y, x, y + arm)
                                quadraticTo(x, y, x - arm, y)
                                quadraticTo(x, y, x, y - arm)
                                close()
                            }
                            drawPath(path = path, color = tertiary.copy(alpha = 0.11f), style = Fill)
                            x += stepX
                        }
                        y += stepY
                        row++
                    }
                }
                ChatBackgroundPattern.CONFETTI -> {
                    val stepX = 72.dp.toPx()
                    val stepY = 78.dp.toPx()
                    var row = 0
                    var y = 26.dp.toPx()
                    while (y < size.height) {
                        var x = if (row % 2 == 0) 24.dp.toPx() else 58.dp.toPx()
                        var col = 0
                        while (x < size.width) {
                            val dotColor = if ((row + col) % 2 == 0) primary.copy(alpha = 0.075f)
                            else tertiary.copy(alpha = 0.085f)
                            drawCircle(color = dotColor, radius = 3.2.dp.toPx(), center = Offset(x, y))
                            x += stepX
                            col++
                        }
                        y += stepY
                        row++
                    }
                }
            }
        }
        content()
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTag: String = "empty_state_action",
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.testTag(actionTag)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun InviteCodeDisplayCard(
    code: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "YOUR PRIVATE INVITATION",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = code,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Single-use • Expires in 7 days • Max 2 members",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("copy_invite_button")
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy invitation code",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text("Copy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("share_invite_button")
                ) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "Share invitation code",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text("Share", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun VoiceNoteRow(
    isPlaying: Boolean,
    durationSec: Long,
    tintColor: Color,
    containerColor: Color,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("voice_play_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = tintColor
                )
            }
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = tintColor.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isPlaying) "Playing…" else "Voice note",
                style = MaterialTheme.typography.labelMedium,
                color = tintColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = MediaUtils.formatDuration(durationSec),
                style = MaterialTheme.typography.labelSmall,
                color = tintColor.copy(alpha = 0.8f)
            )
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
fun AnimatedStatusPill(
    visible: Boolean,
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + scaleIn(initialScale = 0.92f)
    ) {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(50.dp),
            color = containerColor
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PairingRequiredCard(
    onOpenUsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    EmptyStateCard(
        icon = Icons.Rounded.Favorite,
        title = "Create your private space first",
        subtitle = "Open the Us tab to create your two-person room and generate an invitation code, or enter your partner's code to join.",
        actionLabel = "Go to Us tab",
        onAction = onOpenUsTab,
        actionTag = "go_to_us_button",
        modifier = modifier
    )
}
