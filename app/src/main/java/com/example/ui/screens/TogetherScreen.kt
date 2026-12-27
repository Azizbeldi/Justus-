package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ActivityDetectionHelper
import com.example.data.ActivityMode
import com.example.data.CallType
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.InstalledAppOption
import com.example.data.LocalPrefs
import com.example.data.MediaUtils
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
    onShowToast: (String) -> Unit,
    onOpenUsTab: () -> Unit,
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
                            text = "Independent, opt-in live location, mood & activity sharing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (couple == null) {
                    item { PairingRequiredCard(onOpenUsTab = onOpenUsTab) }
                } else {
                    // Partner live overview card with mood + quick calls
                    item {
                        val locFresh = partner?.isLocationFresh() == true
                        val myLocFresh = me?.isLocationFresh() == true
                        val actFresh = partner?.isActivityFresh() == true
                        val meLat = me?.latitude
                        val meLon = me?.longitude
                        val pLat = partner?.latitude
                        val pLon = partner?.longitude

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PartnerAvatar(
                                        name = if (partner != null) partnerDisplayName else "Partner",
                                        avatarBase64 = partner?.avatarBase64,
                                        size = 52.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (partner != null) partnerDisplayName else "Waiting for partner",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                actFresh -> partner?.activityLabel.orEmpty()
                                                !partner?.moodLabel.isNullOrBlank() -> "${partner?.moodEmoji ?: "♥"} Feeling ${partner?.moodLabel}"
                                                partner != null -> "Not sharing an activity right now"
                                                else -> "Join on the Us tab to see each other live"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (couple.memberUids.size == 2) {
                                        IconButton(
                                            onClick = { onStartCall(CallType.AUDIO) },
                                            modifier = Modifier.testTag("together_audio_call_button")
                                        ) {
                                            Icon(Icons.Rounded.Call, contentDescription = "Voice call", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(
                                            onClick = { onStartCall(CallType.VIDEO) },
                                            modifier = Modifier.testTag("together_video_call_button")
                                        ) {
                                            Icon(Icons.Rounded.Videocam, contentDescription = "Video call", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }

                                if (partner?.isMusicFresh() == true) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Listening now" + (partner.nowPlayingApp?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(partner.nowPlayingTitle.orEmpty())
                                                        if (!partner.nowPlayingArtist.isNullOrBlank()) {
                                                            append(" — ")
                                                            append(partner.nowPlayingArtist)
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                if (locFresh && pLat != null && pLon != null) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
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
                            }
                        }
                    }

                    // My Live Location Control Card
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

                item { Spacer(Modifier.height(16.dp)) }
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
