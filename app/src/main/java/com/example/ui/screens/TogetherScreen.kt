package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.ActivityDetectionHelper
import com.example.data.ActivityMode
import com.example.data.CallType
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.InstalledAppOption
import com.example.data.LocalPrefs
import com.example.data.MediaLaunchHelper
import com.example.data.MediaUtils
import com.example.data.WatchPartySession
import com.example.ui.components.PairingRequiredCard
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.RomanticGlowBackground
import kotlinx.coroutines.launch

private val ManualActivityPresets = listOf(
    "🎵 Listening to music",
    "🎬 Watching something",
    "🎮 Playing a game",
    "💻 Working or studying",
    "☕ Taking a break",
    "Busy right now"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TogetherScreen(
    couple: CoupleSpace?,
    me: CoupleMember?,
    partner: CoupleMember?,
    partnerDisplayName: String,
    localPrefs: LocalPrefs,
    onStartCall: (CallType) -> Unit,
    onUpdateLocation: (Double, Double) -> Unit,
    onClearLocation: () -> Unit,
    onUpdateActivity: (label: String, appName: String, mode: ActivityMode, force: Boolean) -> Unit,
    onUpdateNowPlaying: (title: String, artist: String, appName: String, force: Boolean) -> Unit,
    onSetAutoActivityPref: (Boolean) -> Unit,
    onSetShareMusicPref: (Boolean) -> Unit,
    onSetShareAppNamePref: (Boolean) -> Unit,
    onToggleExcludedPackage: (String) -> Unit,
    onSendTouch: (emoji: String, label: String) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit,
    onOpenUsTab: () -> Unit,
    activeWatchParty: WatchPartySession? = null,
    onOpenWatchParty: () -> Unit = {},
    onStartListenTogetherFromPartner: (CoupleMember) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsageAccess by remember { mutableStateOf(ActivityDetectionHelper.hasUsageAccess(context)) }
    var hasMediaAccess by remember { mutableStateOf(ActivityDetectionHelper.hasMediaSessionAccess(context)) }
    var customStatus by remember { mutableStateOf("") }
    var showExcludedAppsDialog by remember { mutableStateOf(false) }
    var launchableApps by remember { mutableStateOf<List<InstalledAppOption>>(emptyList()) }
    var isRefreshingLocation by remember { mutableStateOf(false) }
    var showMySharingControls by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageAccess = ActivityDetectionHelper.hasUsageAccess(context)
                hasMediaAccess = ActivityDetectionHelper.hasMediaSessionAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        hasUsageAccess = ActivityDetectionHelper.hasUsageAccess(context)
        hasMediaAccess = ActivityDetectionHelper.hasMediaSessionAccess(context)
    }

    fun fetchAndShareLocation() {
        scope.launch {
            isRefreshingLocation = true
            ActivityDetectionHelper.fetchCurrentLocation(context)
                .onSuccess { (lat, lon) ->
                    onUpdateLocation(lat, lon)
                    ActivityDetectionHelper.showSharingNotification(
                        context,
                        activeLocation = true,
                        activeActivity = me?.activitySharingEnabled == true
                    )
                    onShowToast("Live location updated.")
                }
                .onFailure { err ->
                    onShowToast(err.localizedMessage ?: "Unable to fetch location.")
                }
            isRefreshingLocation = false
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> fetchAndShareLocation() }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                fetchAndShareLocation()
            }
        } else {
            onShowToast("Location permission is needed to share your live location.")
        }
    }

    fun requestLocationAndShare() {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            fetchAndShareLocation()
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            )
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
                            text = "Together",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (partner != null) "See what $partnerDisplayName is doing live right now." else "Independent, opt-in live partner activity & music.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (couple == null) {
                    item { PairingRequiredCard(onOpenUsTab = onOpenUsTab) }
                } else {
                    // Partner Live App, Music & Location Hero Card (PRIMARY FOCUS!)
                    item {
                        val locFresh = partner?.isLocationFresh() == true
                        val myLocFresh = me?.isLocationFresh() == true
                        val actFresh = partner?.isActivityFresh() == true
                        val musicFresh = partner?.isMusicFresh() == true
                        val anyPartnerLive = actFresh || musicFresh || locFresh
                        val meLat = me?.latitude
                        val meLon = me?.longitude
                        val pLat = partner?.latitude
                        val pLon = partner?.longitude

                        val pulseTransition = rememberInfiniteTransition(label = "partner_live_pulse")
                        val liveDotAlpha by pulseTransition.animateFloat(
                            initialValue = 0.4f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                            label = "dot_alpha"
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("partner_live_hero_card"),
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (anyPartnerLive) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (anyPartnerLive) 0.55f else 0.28f),
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            )
                                        )
                                    )
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        PartnerAvatar(
                                            name = if (partner != null) partnerDisplayName else "Partner",
                                            avatarBase64 = partner?.avatarBase64,
                                            size = 56.dp,
                                            borderColor = if (anyPartnerLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        )
                                        if (anyPartnerLive) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .padding(2.dp)
                                                    .alpha(liveDotAlpha)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (partner != null) partnerDisplayName else "Waiting for partner",
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (anyPartnerLive) {
                                                Surface(
                                                    shape = RoundedCornerShape(50.dp),
                                                    color = MaterialTheme.colorScheme.primary
                                                ) {
                                                    Text(
                                                        text = "LIVE",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = 1.sp
                                                        ),
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = when {
                                                !partner?.moodLabel.isNullOrBlank() -> "${partner?.moodEmoji ?: "♥"} Feeling ${partner?.moodLabel}"
                                                anyPartnerLive -> "Sharing live with you"
                                                partner != null -> "Waiting for $partnerDisplayName to share"
                                                else -> "Join on the Us tab to connect"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Partner's Detected App / Activity Spotlight
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                ) {
                                    if (actFresh && partner != null) {
                                        val actLower = (partner.activityLabel.orEmpty() + " " + partner.activityAppName.orEmpty()).lowercase()
                                        val actIcon = when {
                                            "music" in actLower || "listening" in actLower || "spotify" in actLower -> Icons.Rounded.MusicNote
                                            "watching" in actLower || "youtube" in actLower || "netflix" in actLower -> Icons.Rounded.Movie
                                            "game" in actLower || "playing" in actLower -> Icons.Rounded.SportsEsports
                                            "chat" in actLower || "whatsapp" in actLower || "instagram" in actLower || "snapchat" in actLower -> Icons.Rounded.Forum
                                            "work" in actLower || "study" in actLower -> Icons.Rounded.Work
                                            else -> Icons.Rounded.Smartphone
                                        }
                                        val actAge = partner.activityUpdatedAt?.toDate()?.time
                                            ?.let { MediaUtils.formatRelativeAge(it) } ?: "just now"
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = actIcon,
                                                    contentDescription = "Partner current app",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (partner.activityMode == ActivityMode.AUTO.name) "DETECTED APP · $actAge" else "STATUS · $actAge",
                                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = partner.activityLabel.orEmpty(),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (!partner.activityAppName.isNullOrBlank()) {
                                                    Text(
                                                        text = "Open now: ${partner.activityAppName}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Smartphone,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (partner != null) "$partnerDisplayName's app isn't shared yet" else "No partner paired yet",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = if (partner != null) {
                                                        "Ask $partnerDisplayName to turn on Auto-Detect on their phone so you see what app & song they're on live."
                                                    } else {
                                                        "Pair on the Us tab to see each other's live activity."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                // Partner's Live Music / Now Playing card with one-tap Listen Along!
                                if (musicFresh && partner != null) {
                                    val estPosMs = partner.estimatedMusicPositionMs()
                                    val durMs = partner.nowPlayingDurationMs ?: 0L
                                    val progress = if (durMs > 0L) (estPosMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val res = MediaLaunchHelper.listenAlongToPartner(
                                                    context = context,
                                                    title = partner.nowPlayingTitle.orEmpty(),
                                                    artist = partner.nowPlayingArtist.orEmpty(),
                                                    appName = partner.nowPlayingApp.orEmpty(),
                                                    packageName = partner.nowPlayingPackage
                                                )
                                                onShowToast(res.getOrElse { it.message ?: "Could not open music app" })
                                            }
                                            .testTag("together_listen_along_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "LISTENING NOW" + (partner.nowPlayingApp?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.82f)
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append(partner.nowPlayingTitle.orEmpty())
                                                            if (!partner.nowPlayingArtist.isNullOrBlank()) {
                                                                append(" — ")
                                                                append(partner.nowPlayingArtist)
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (durMs > 0L) {
                                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    LinearProgressIndicator(
                                                        progress = { progress },
                                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                                        color = MaterialTheme.colorScheme.primary,
                                                        trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.16f)
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            MediaLaunchHelper.formatTimeMs(estPosMs),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
                                                        )
                                                        Text(
                                                            MediaLaunchHelper.formatTimeMs(durMs),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
                                                        )
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = {
                                                        val res = MediaLaunchHelper.listenAlongToPartner(
                                                            context = context,
                                                            title = partner.nowPlayingTitle.orEmpty(),
                                                            artist = partner.nowPlayingArtist.orEmpty(),
                                                            appName = partner.nowPlayingApp.orEmpty(),
                                                            packageName = partner.nowPlayingPackage
                                                        )
                                                        onShowToast(res.getOrElse { it.message ?: "Could not open music app" })
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("together_listen_now_btn")
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Listen now")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onStartListenTogetherFromPartner(partner)
                                                        onOpenWatchParty()
                                                    },
                                                    modifier = Modifier.testTag("together_listen_sync_room_btn")
                                                ) {
                                                    Text("Together")
                                                }
                                            }
                                        }
                                    }
                                }

                                // Teleparty Watch & Listen Together room launcher
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (activeWatchParty != null) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenWatchParty() }
                                        .testTag("together_watch_party_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = if (activeWatchParty != null) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (activeWatchParty != null) "● LIVE WATCH PARTY" else "Watch & Listen Together",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp),
                                                color = if (activeWatchParty != null) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            )
                                            Text(
                                                text = activeWatchParty?.title ?: "YouTube, Netflix, Spotify & audio in sync",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (activeWatchParty != null) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = if (activeWatchParty != null) "Join →" else "Start →",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (activeWatchParty != null) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }

                                // Partner's Distance & Map shortcut
                                if (locFresh && pLat != null && pLon != null && partner != null) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                val headline = if (myLocFresh && meLat != null && meLon != null) {
                                                    MediaUtils.formatDistance(
                                                        MediaUtils.distanceKm(meLat, meLon, pLat, pLon)
                                                    )
                                                } else {
                                                    "Live location active"
                                                }
                                                Text(
                                                    text = headline,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                val age = partner.locationUpdatedAt?.toDate()?.time
                                                    ?.let { "Updated ${MediaUtils.formatRelativeAge(it)}" }
                                                    ?: "Fresh"
                                                Text(
                                                    text = age,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val uri = Uri.parse(
                                                        "geo:$pLat,$pLon?q=$pLat,$pLon(${Uri.encode(partnerDisplayName)})"
                                                    )
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                    }.onFailure {
                                                        onShowToast("No maps app found.")
                                                    }
                                                },
                                                modifier = Modifier.testTag("open_partner_map_button")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Map,
                                                    contentDescription = "Open partner location in Maps",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }

                                // Quick Actions: Nudge / Voice Call / Video Call
                                if (couple.memberUids.size == 2) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (actFresh) {
                                                    onSendTouch("👀", "What are you up to?")
                                                } else {
                                                    onSendTouch("📱", "Turn on Live Activity so I can see you!")
                                                }
                                            },
                                            modifier = Modifier.weight(1.2f).testTag("nudge_partner_activity_button")
                                        ) {
                                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (actFresh) "Peek" else "Nudge",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = { onStartCall(CallType.AUDIO) },
                                            modifier = Modifier.weight(1f).testTag("together_audio_call_button")
                                        ) {
                                            Icon(Icons.Rounded.Call, contentDescription = "Voice call", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Call", maxLines = 1)
                                        }
                                        Button(
                                            onClick = { onStartCall(CallType.VIDEO) },
                                            modifier = Modifier.weight(1f).testTag("together_video_call_button")
                                        ) {
                                            Icon(Icons.Rounded.Videocam, contentDescription = "Video call", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Video", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Expandable "My sharing & privacy" section (keeps partner's live feed as the focus!)
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showMySharingControls = !showMySharingControls }
                                        .padding(horizontal = 18.dp, vertical = 14.dp)
                                        .testTag("toggle_my_sharing_drawer"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Share my status with $partnerDisplayName",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = buildString {
                                                append("Location: ")
                                                append(if (me?.locationSharingEnabled == true) "On" else "Off")
                                                append(" · Auto app: ")
                                                append(if (localPrefs.autoActivityEnabled) "On" else "Off")
                                                append(" · Music: ")
                                                append(if (localPrefs.shareMusicEnabled) "On" else "Off")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showMySharingControls) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (showMySharingControls) "Hide my sharing settings" else "Show my sharing settings",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (showMySharingControls) {
                                    Text(
                                        text = "These controls choose what $partnerDisplayName sees from your phone (runs automatically even in the background).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // My Live Location Control Card (shown when drawer expanded)
                    if (showMySharingControls) {
                    item {
                        val isSharingLoc = me?.locationSharingEnabled == true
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
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                "Share my location",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "Expires after 5 min • Clears instantly when OFF",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isSharingLoc,
                                        onCheckedChange = { enabled ->
                                            if (enabled) {
                                                requestLocationAndShare()
                                            } else {
                                                onClearLocation()
                                                if (me?.activitySharingEnabled != true) {
                                                    ActivityDetectionHelper.cancelSharingNotification(context)
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("toggle_location_sharing")
                                    )
                                }

                                if (isSharingLoc) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val lastAge = me.locationUpdatedAt?.toDate()?.time
                                            ?.let { "Last sent ${MediaUtils.formatRelativeAge(it)}" }
                                            ?: "Sending…"
                                        Text(
                                            text = lastAge,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = { requestLocationAndShare() },
                                            enabled = !isRefreshingLocation,
                                            modifier = Modifier.testTag("refresh_location_button")
                                        ) {
                                            Icon(
                                                Icons.Rounded.MyLocation,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (isRefreshingLocation) "Updating…" else "Update now")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // What I'm Doing — Manual & Automatic Activity Sharing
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "What I'm doing",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    if (me?.activitySharingEnabled == true) {
                                        TextButton(
                                            onClick = {
                                                onSetAutoActivityPref(false)
                                                onUpdateActivity("", "", ActivityMode.OFF, true)
                                                if (me.locationSharingEnabled != true) {
                                                    ActivityDetectionHelper.cancelSharingNotification(context)
                                                }
                                            },
                                            modifier = Modifier.testTag("stop_activity_button")
                                        ) {
                                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Stop")
                                        }
                                    }
                                }

                                if (me?.activitySharingEnabled == true && !me.activityLabel.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Currently sharing",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = me.activityLabel,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Text(
                                                text = if (me.activityMode == ActivityMode.AUTO.name) "Auto" else "Manual",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ManualActivityPresets.forEach { preset ->
                                        FilterChip(
                                            selected = me?.activityLabel == preset && me.activitySharingEnabled,
                                            onClick = {
                                                onSetAutoActivityPref(false)
                                                onUpdateActivity(preset, "", ActivityMode.MANUAL, true)
                                                ActivityDetectionHelper.showSharingNotification(
                                                    context,
                                                    activeLocation = me?.locationSharingEnabled == true,
                                                    activeActivity = true
                                                )
                                            },
                                            label = { Text(preset) }
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customStatus,
                                        onValueChange = { customStatus = it.take(80) },
                                        placeholder = { Text("e.g. Using Spotify, Cooking dinner…") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.weight(1f).testTag("custom_activity_input")
                                    )
                                    Button(
                                        onClick = {
                                            val label = customStatus.trim()
                                            if (label.isNotEmpty()) {
                                                onSetAutoActivityPref(false)
                                                onUpdateActivity(label, "", ActivityMode.MANUAL, true)
                                                customStatus = ""
                                            }
                                        },
                                        modifier = Modifier.testTag("share_custom_activity_button")
                                    ) {
                                        Text("Share")
                                    }
                                }
                            }
                        }
                    }

                    // Automatic Foreground App & Live Music Detection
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Apps,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "Auto app & live music detection",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Text(
                                    "Optional & private. Usage Access shows which app is open; Media Access reads only the active song title, artist & app name (never chat notifications or messages).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // Permission status badges
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = if (hasUsageAccess) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = if (hasUsageAccess) "✓ Usage Access ready" else "• Usage Access off",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasUsageAccess) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50.dp),
                                        color = if (hasMediaAccess) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = if (hasMediaAccess) "✓ Music Access ready" else "• Music Access off",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (hasMediaAccess) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Detect foreground app automatically",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = localPrefs.autoActivityEnabled,
                                        onCheckedChange = { enabled ->
                                            hasUsageAccess = ActivityDetectionHelper.hasUsageAccess(context)
                                            if (enabled && !hasUsageAccess) {
                                                onShowToast("Enable Usage Data Access for JustUs in Android Settings.")
                                                ActivityDetectionHelper.openUsageAccessSettings(context)
                                                return@Switch
                                            }
                                            onSetAutoActivityPref(enabled)
                                            if (enabled) {
                                                val detected = ActivityDetectionHelper.getForegroundActivity(
                                                    context, localPrefs.excludedPackages, localPrefs.shareAppName
                                                )
                                                if (detected != null) {
                                                    onUpdateActivity(detected.label, detected.appName, ActivityMode.AUTO, true)
                                                    onShowToast("Sharing: ${detected.label}")
                                                } else {
                                                    onShowToast("Auto detection enabled! Open another app, then come back.")
                                                }
                                            } else {
                                                onUpdateActivity("", "", ActivityMode.OFF, true)
                                            }
                                        },
                                        modifier = Modifier.testTag("toggle_auto_activity")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Share live song (Now Playing)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = localPrefs.shareMusicEnabled,
                                        onCheckedChange = { enabled ->
                                            hasMediaAccess = ActivityDetectionHelper.hasMediaSessionAccess(context)
                                            if (enabled && !hasMediaAccess) {
                                                onShowToast("Allow JustUs Now Playing access in Android Settings.")
                                                ActivityDetectionHelper.openNotificationListenerSettings(context)
                                                return@Switch
                                            }
                                            onSetShareMusicPref(enabled)
                                            if (enabled) {
                                                val track = ActivityDetectionHelper.getNowPlayingTrack(
                                                    context, localPrefs.excludedPackages, localPrefs.shareAppName
                                                )
                                                if (track != null) {
                                                    onUpdateNowPlaying(track.title, track.artist, track.appName, true)
                                                    onShowToast("Sharing song: ${track.title}")
                                                } else {
                                                    onShowToast("Music sharing on — play a song on Spotify, YouTube Music, etc.")
                                                }
                                            } else {
                                                onUpdateNowPlaying("", "", "", true)
                                            }
                                        },
                                        modifier = Modifier.testTag("toggle_share_music")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Share app name (e.g. Spotify)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = localPrefs.shareAppName,
                                        onCheckedChange = onSetShareAppNamePref,
                                        modifier = Modifier.testTag("toggle_share_app_name")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { ActivityDetectionHelper.openUsageAccessSettings(context) },
                                        modifier = Modifier.weight(1f).testTag("open_usage_settings_button")
                                    ) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (hasUsageAccess) "Usage ✓" else "Usage access",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { ActivityDetectionHelper.openNotificationListenerSettings(context) },
                                        modifier = Modifier.weight(1f).testTag("open_media_settings_button")
                                    ) {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (hasMediaAccess) "Music ✓" else "Music access",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        launchableApps = ActivityDetectionHelper.queryLaunchableApps(context)
                                        showExcludedAppsDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("exclude_apps_button")
                                ) {
                                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Excluded apps (${localPrefs.excludedPackages.size})")
                                }

                                if (hasUsageAccess || hasMediaAccess) {
                                    Button(
                                        onClick = {
                                            hasUsageAccess = ActivityDetectionHelper.hasUsageAccess(context)
                                            hasMediaAccess = ActivityDetectionHelper.hasMediaSessionAccess(context)
                                            var updatedAny = false
                                            if (localPrefs.shareMusicEnabled && hasMediaAccess) {
                                                val track = ActivityDetectionHelper.getNowPlayingTrack(
                                                    context, localPrefs.excludedPackages, localPrefs.shareAppName
                                                )
                                                if (track != null) {
                                                    onUpdateNowPlaying(track.title, track.artist, track.appName, true)
                                                    onShowToast("Now Playing: ${track.title}")
                                                    updatedAny = true
                                                } else {
                                                    onUpdateNowPlaying("", "", "", true)
                                                }
                                            }
                                            if (localPrefs.autoActivityEnabled && hasUsageAccess) {
                                                val detected = ActivityDetectionHelper.getForegroundActivity(
                                                    context, localPrefs.excludedPackages, localPrefs.shareAppName
                                                )
                                                if (detected != null) {
                                                    onUpdateActivity(detected.label, detected.appName, ActivityMode.AUTO, true)
                                                    if (!updatedAny) onShowToast("Updated: ${detected.label}")
                                                    updatedAny = true
                                                }
                                            }
                                            if (!updatedAny) {
                                                onShowToast("Turn on a toggle above or open an app/song first.")
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("refresh_activity_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Detect & refresh now")
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showExcludedAppsDialog) {
        AlertDialog(
            onDismissRequest = { showExcludedAppsDialog = false },
            title = { Text("Exclude apps from sharing") },
            text = {
                if (launchableApps.isEmpty()) {
                    Text("No other apps found.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(launchableApps, key = { it.packageName }) { app ->
                            val excluded = app.packageName in localPrefs.excludedPackages
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleExcludedPackage(app.packageName) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = excluded,
                                    onCheckedChange = { onToggleExcludedPackage(app.packageName) }
                                )
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExcludedAppsDialog = false }) { Text("Done") }
            }
        )
    }
}
