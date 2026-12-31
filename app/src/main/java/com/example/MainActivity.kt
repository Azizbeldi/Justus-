package com.example

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.data.ActivityDetectionHelper
import com.example.data.ActivityMode
import com.example.data.CallType
import com.example.data.CoupleFunData
import com.example.data.GameType
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.MediaLaunchHelper
import com.example.data.MemorySource
import com.example.data.MemoryType
import com.example.data.MessageType
import com.example.ui.screens.WatchPartyScreen
import com.example.data.NotifSoundStyle
import com.example.data.RingtoneStyle
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.authStateFlow
import com.example.data.performSafeSignOut
import com.example.notifications.JustUsNotificationManager
import com.example.notifications.NotificationDedupStore
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallExperienceLayer
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DoodleCanvasScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoriesScreen
import com.example.ui.screens.MinimizedCallFloatingBar
import com.example.ui.screens.TogetherScreen
import com.example.ui.screens.UsScreen
import com.example.ui.theme.AppThemePalette
import com.example.ui.theme.ChatBackgroundPattern
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.JustUsTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.JustUsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val JustUsTabs = listOf(
    NavTab("Home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab("Chat", "Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NavTab("Together", "Together", Icons.Rounded.LocationOn, Icons.Outlined.LocationOn),
    NavTab("Memories", "Memories", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab("Us", "Us", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder)
)

class MainActivity : ComponentActivity() {
    private val pendingTab = mutableStateOf<String?>(null)
    private val pendingScreen = mutableStateOf<String?>(null)
    private val pendingCallAcceptId = mutableStateOf<String?>(null)
    private val isInPipModeState = mutableStateOf(false)
    private var isCallActiveForPip = false
    private var isVideoCallForPip = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // MUST run before setContent, ViewModels, or any Firebase operations.
        configureAppCheck(this, intent)
        handleDeepLinkIntent(intent)
        enableEdgeToEdge()
        setContent {
            val context = applicationContext
            val themePrefs = remember(context) { ThemePreferences(context) }
            val localPrefs by themePrefs.prefsFlow.collectAsStateWithLifecycle(initialValue = LocalPrefs())

            JustUsTheme(
                themeMode = localPrefs.themeMode,
                palette = localPrefs.themePalette
            ) {
                JustUsRoot(
                    themePrefs = themePrefs,
                    localPrefs = localPrefs,
                    deepLinkTab = pendingTab.value,
                    deepLinkScreen = pendingScreen.value,
                    deepLinkAcceptCallId = pendingCallAcceptId.value,
                    isInPipMode = isInPipModeState.value,
                    onUpdatePipState = { active, isVideo ->
                        isCallActiveForPip = active
                        isVideoCallForPip = isVideo
                        updatePipParams()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            setShowWhenLocked(active)
                            setTurnScreenOn(active)
                        }
                    },
                    onEnterPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && supportsPip()) {
                        { enterCallPipMode() }
                    } else null,
                    onConsumeDeepLink = {
                        pendingTab.value = null
                        pendingScreen.value = null
                        pendingCallAcceptId.value = null
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        NotificationDedupStore.isAppInForeground = true
    }

    override fun onStop() {
        super.onStop()
        NotificationDedupStore.isAppInForeground = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isCallActiveForPip && !isInPipModeState.value) {
            enterCallPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    private fun supportsPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val ratio = if (isVideoCallForPip) Rational(9, 16) else Rational(4, 5)
        val builder = PictureInPictureParams.Builder().setAspectRatio(ratio)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isCallActiveForPip)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updatePipParams() {
        if (!supportsPip()) return
        val params = buildPipParams() ?: return
        runCatching { setPictureInPictureParams(params) }
    }

    private fun enterCallPipMode() {
        if (!supportsPip()) return
        val params = buildPipParams() ?: return
        runCatching { enterPictureInPictureMode(params) }
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        if (intent == null) return
        val tab = intent.getStringExtra(JustUsNotificationManager.EXTRA_OPEN_TAB)
        val screen = intent.getStringExtra(JustUsNotificationManager.EXTRA_OPEN_SCREEN)
        val callAction = intent.getStringExtra(JustUsNotificationManager.EXTRA_CALL_ACTION)
        val callId = intent.getStringExtra(JustUsNotificationManager.EXTRA_CALL_ID)
        if (!tab.isNullOrBlank()) {
            pendingTab.value = tab
            intent.removeExtra(JustUsNotificationManager.EXTRA_OPEN_TAB)
        }
        if (!screen.isNullOrBlank()) {
            pendingScreen.value = screen
            intent.removeExtra(JustUsNotificationManager.EXTRA_OPEN_SCREEN)
        }
        if (callAction == JustUsNotificationManager.CALL_ACTION_ACCEPT && !callId.isNullOrBlank()) {
            pendingCallAcceptId.value = callId
            intent.removeExtra(JustUsNotificationManager.EXTRA_CALL_ACTION)
            intent.removeExtra(JustUsNotificationManager.EXTRA_CALL_ID)
        }
    }
}

@Composable
private fun JustUsRoot(
    themePrefs: ThemePreferences,
    localPrefs: LocalPrefs,
    deepLinkTab: String?,
    deepLinkScreen: String?,
    deepLinkAcceptCallId: String?,
    isInPipMode: Boolean,
    onUpdatePipState: (active: Boolean, isVideo: Boolean) -> Unit,
    onEnterPip: (() -> Unit)?,
    onConsumeDeepLink: () -> Unit,
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        LaunchedEffect(Unit) { onUpdatePipState(false, false) }
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives navigation */ })
    } else {
        key(user.uid) {
            JustUsAuthenticatedShell(
                currentUserId = user.uid,
                themePrefs = themePrefs,
                localPrefs = localPrefs,
                deepLinkTab = deepLinkTab,
                deepLinkScreen = deepLinkScreen,
                deepLinkAcceptCallId = deepLinkAcceptCallId,
                isInPipMode = isInPipMode,
                onUpdatePipState = onUpdatePipState,
                onEnterPip = onEnterPip,
                onConsumeDeepLink = onConsumeDeepLink
            )
        }
    }
}

@Composable
private fun JustUsAuthenticatedShell(
    currentUserId: String,
    themePrefs: ThemePreferences,
    localPrefs: LocalPrefs,
    deepLinkTab: String?,
    deepLinkScreen: String?,
    deepLinkAcceptCallId: String?,
    isInPipMode: Boolean,
    onUpdatePipState: (active: Boolean, isVideo: Boolean) -> Unit,
    onEnterPip: (() -> Unit)?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: JustUsViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                JustUsViewModel(app.applicationContext, JustUsRepository(db), currentUserId)
            }
        }
    )

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val coupleState by viewModel.coupleSpace.collectAsStateWithLifecycle()
    val membersState by viewModel.members.collectAsStateWithLifecycle()
    val messagesState by viewModel.messages.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memories.collectAsStateWithLifecycle()
    val datesState by viewModel.specialDates.collectAsStateWithLifecycle()
    val touchesState by viewModel.touches.collectAsStateWithLifecycle()
    val promptAnswersState by viewModel.promptAnswers.collectAsStateWithLifecycle()
    val latestDoodleState by viewModel.latestDoodle.collectAsStateWithLifecycle()
    val gamesState by viewModel.games.collectAsStateWithLifecycle()
    val watchPartyState by viewModel.watchParty.collectAsStateWithLifecycle()
    val watchPartyChatState by viewModel.watchPartyChat.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val aiGamePackState by viewModel.aiGamePackState.collectAsStateWithLifecycle()
    val hasMoreMessages by viewModel.hasMoreMessages.collectAsStateWithLifecycle()
    val isLoadingOlderMessages by viewModel.isLoadingOlderMessages.collectAsStateWithLifecycle()
    val hasMoreMemories by viewModel.hasMoreMemories.collectAsStateWithLifecycle()
    val isLoadingOlderMemories by viewModel.isLoadingOlderMemories.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val couple = (coupleState as? UiState.Success)?.data
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val memories = (memoriesState as? UiState.Success)?.data.orEmpty()
    val dates = (datesState as? UiState.Success)?.data.orEmpty()
    val touches = (touchesState as? UiState.Success)?.data.orEmpty()
    val promptAnswers = (promptAnswersState as? UiState.Success)?.data.orEmpty()
    val latestDoodle = (latestDoodleState as? UiState.Success)?.data
    val games = (gamesState as? UiState.Success)?.data.orEmpty()
    val activeWatchParty = (watchPartyState as? UiState.Success)?.data
    val watchPartyChat = (watchPartyChatState as? UiState.Success)?.data.orEmpty()

    val me = members.firstOrNull { it.userId == currentUserId }
    val partner = members.firstOrNull { it.userId != currentUserId }
    val partnerDisplayName = localPrefs.partnerNickname.ifBlank {
        partner?.displayName?.ifBlank { "Partner" } ?: "Partner"
    }

    LaunchedEffect(couple?.id) {
        themePrefs.setLastCoupleId(couple?.id)
    }

    LaunchedEffect(couple, partner, localPrefs, profile?.displayName) {
        viewModel.syncCallContext(couple, partner, localPrefs)
    }

    val isCallActive = callState.activeCall != null
    val isCallOverlayVisible = (callState.activeCall != null && !callState.isMinimized) || callState.incomingCall != null
    val isVideoLikeCall = callState.hasRemoteVideo &&
        (!callState.partnerCameraMuted || callState.partnerScreenSharing)
    LaunchedEffect(isCallActive, isCallOverlayVisible, isVideoLikeCall) {
        NotificationDedupStore.isCallOverlayVisible = isCallOverlayVisible
        onUpdatePipState(isCallActive || callState.incomingCall != null, isVideoLikeCall)
    }

    LaunchedEffect(deepLinkAcceptCallId, callState.incomingCall?.id) {
        if (!deepLinkAcceptCallId.isNullOrBlank() && callState.incomingCall != null) {
            viewModel.acceptCallById(deepLinkAcceptCallId)
            onConsumeDeepLink()
        }
    }

    val unreadCount = remember(messages, currentUserId) {
        messages.count { it.senderUid != currentUserId && currentUserId !in it.seenByUids }
    }

    var selectedTab by rememberSaveable { mutableStateOf("Home") }
    var activeSubScreen by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(deepLinkTab, deepLinkScreen) {
        if (deepLinkScreen != null) {
            activeSubScreen = deepLinkScreen
            onConsumeDeepLink()
        } else if (deepLinkTab != null) {
            selectedTab = deepLinkTab
            activeSubScreen = null
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(selectedTab, activeSubScreen) {
        viewModel.setChatVisible(selectedTab == "Chat" && activeSubScreen == null)
    }

    if (activeSubScreen == null && selectedTab != "Home") {
        BackHandler { selectedTab = "Home" }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Call permissions & MediaProjection Screen Share launchers
    var pendingCallType by remember { mutableStateOf<CallType?>(null) }
    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val requested = pendingCallType
        pendingCallType = null
        if (requested != null) {
            val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val camOk = grants[Manifest.permission.CAMERA] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            when {
                !micOk -> viewModel.showToast("Microphone permission is needed to place a call.")
                requested == CallType.VIDEO && !camOk -> {
                    viewModel.showToast("Camera denied — starting voice call.")
                    viewModel.startCall(CallType.AUDIO)
                }
                else -> viewModel.startCall(requested)
            }
        }
    }

    fun launchCall(callType: CallType) {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (callType == CallType.VIDEO &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) {
            viewModel.startCall(callType)
        } else {
            pendingCallType = callType
            callPermissionLauncher.launch(needed.toTypedArray())
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenShare(data)
        } else {
            viewModel.showToast("Screen sharing was cancelled.")
        }
    }

    fun requestScreenShare() {
        runCatching {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenShareLauncher.launch(mpm.createScreenCaptureIntent())
        }.onFailure {
            viewModel.showToast("Screen sharing is not available on this device.")
        }
    }

    // Live auto-detection for foreground app & now-playing music (on resume + foreground polling)
    val lifecycleOwner = LocalLifecycleOwner.current
    fun refreshLiveDetection() {
        if (couple == null) return
        if (localPrefs.shareMusicEnabled && ActivityDetectionHelper.hasMediaSessionAccess(context)) {
            val track = ActivityDetectionHelper.getNowPlayingTrack(
                context, localPrefs.excludedPackages, localPrefs.shareAppName
            )
            if (track != null) {
                viewModel.updateNowPlaying(
                    title = track.title,
                    artist = track.artist,
                    appName = track.appName,
                    packageName = track.packageName,
                    positionMs = track.positionMs,
                    durationMs = track.durationMs
                )
            } else {
                viewModel.updateNowPlaying("", "", "")
            }
        }
        if (localPrefs.autoActivityEnabled && ActivityDetectionHelper.hasUsageAccess(context)) {
            val detected = ActivityDetectionHelper.getForegroundActivity(
                context, localPrefs.excludedPackages, localPrefs.shareAppName
            )
            if (detected != null) {
                viewModel.updateActivityStatus(detected.label, detected.appName, ActivityMode.AUTO)
            }
        }
    }

    DisposableEffect(lifecycleOwner, localPrefs.autoActivityEnabled, localPrefs.shareMusicEnabled, localPrefs.shareAppName, localPrefs.excludedPackages, couple?.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshLiveDetection()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(localPrefs.autoActivityEnabled, localPrefs.shareMusicEnabled, localPrefs.shareAppName, localPrefs.excludedPackages, couple?.id) {
        if (couple != null && (localPrefs.autoActivityEnabled || localPrefs.shareMusicEnabled)) {
            while (isActive) {
                refreshLiveDetection()
                delay(15_000L)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!isInPipMode) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && activeSubScreen == null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .shadow(12.dp, RoundedCornerShape(30.dp), ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                shape = RoundedCornerShape(30.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                tonalElevation = 6.dp
                            ) {
                                NavigationBar(
                                    containerColor = Color.Transparent,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets(0, 0, 0, 0),
                                    modifier = Modifier.height(68.dp)
                                ) {
                                    JustUsTabs.forEach { tab ->
                                        val selected = selectedTab == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { selectedTab = tab.route },
                                            icon = {
                                                BadgedBox(
                                                    badge = {
                                                        if (tab.route == "Chat" && unreadCount > 0) {
                                                            Badge {
                                                                Text(if (unreadCount > 9) "9+" else "$unreadCount")
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationBarItemDefaults.colors(
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary
                                            ),
                                            modifier = Modifier.testTag("nav_${tab.route.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (useRail && activeSubScreen == null) {
                        NavigationRail {
                            JustUsTabs.forEach { tab ->
                                val selected = selectedTab == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab.route },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("rail_${tab.route.lowercase()}")
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        MinimizedCallFloatingBar(
                            callState = callState,
                            partnerName = partnerDisplayName,
                            partnerAvatar = partner?.avatarBase64,
                            onExpand = { viewModel.setCallMinimized(false) },
                            onToggleMic = viewModel::toggleMicMute,
                            onHangUp = viewModel::hangUpCall
                        )

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (activeSubScreen) {
                                JustUsNotificationManager.SCREEN_DOODLE -> DoodleCanvasScreen(
                                    latestDoodle = latestDoodle,
                                    partnerDisplayName = partnerDisplayName,
                                    localPrefs = localPrefs,
                                    onSendDoodle = viewModel::sendDoodle,
                                    onSaveDoodleToMemory = { imgB64, note ->
                                        viewModel.addMemory(
                                            title = if (note.isNotBlank()) "Doodle: ${note.take(40)}" else "Shared Screen Doodle",
                                            caption = note.ifBlank { "Drawn inside JustUs Live Note" },
                                            type = MemoryType.PHOTO,
                                            dateMillis = System.currentTimeMillis(),
                                            mediaBase64 = imgB64,
                                            mediaMimeType = "image/png",
                                            source = MemorySource.MANUAL
                                        )
                                    },
                                    onShowToast = viewModel::showToast,
                                    onBack = { activeSubScreen = null }
                                )

                                JustUsNotificationManager.SCREEN_GAMES -> GamesScreen(
                                    currentUserId = currentUserId,
                                    couple = couple,
                                    partnerDisplayName = partnerDisplayName,
                                    localPrefs = localPrefs,
                                    games = games,
                                    aiGamePackState = aiGamePackState,
                                    onGenerateAiPack = { vibe ->
                                        viewModel.generateAiGamePack(vibe, partnerDisplayName)
                                    },
                                    onTicTacToeMove = viewModel::playTicTacToeMove,
                                    onResetTicTacToe = viewModel::resetTicTacToe,
                                    onSubmitWyrPick = { opt ->
                                        viewModel.submitGamePick(GameType.WOULD_YOU_RATHER, "would_you_rather", opt)
                                    },
                                    onNextWyrRound = {
                                        viewModel.advanceGameRound(
                                            GameType.WOULD_YOU_RATHER,
                                            "would_you_rather",
                                            CoupleFunData.WouldYouRatherList.size
                                        )
                                    },
                                    onSubmitQuizPick = { opt ->
                                        viewModel.submitGamePick(GameType.QUIZ, "couple_quiz", opt)
                                    },
                                    onNextQuizRound = {
                                        viewModel.advanceGameRound(
                                            GameType.QUIZ,
                                            "couple_quiz",
                                            CoupleFunData.CoupleQuizList.size
                                        )
                                    },
                                    onSendTruthOrDareToChat = { type, prompt ->
                                        viewModel.sendMessage(
                                            type = MessageType.LOVE_NOTE,
                                            body = "🎲 $type: $prompt",
                                            autoSaveToMemories = localPrefs.autoSaveChatMoments
                                        ) {
                                            viewModel.showToast("$type sent to Chat!")
                                        }
                                    },
                                    onBack = { activeSubScreen = null }
                                )

                                JustUsNotificationManager.SCREEN_WATCH_PARTY -> WatchPartyScreen(
                                    currentUserId = currentUserId,
                                    partner = partner,
                                    partnerName = partnerDisplayName,
                                    session = activeWatchParty,
                                    chatMessages = watchPartyChat,
                                    onBack = { activeSubScreen = null },
                                    onStartFromLink = viewModel::startWatchPartyFromLink,
                                    onStartExternalPreset = { appName, pkg, title, url ->
                                        viewModel.startWatchPartyExternal(appName, pkg, title, mediaUrl = url)
                                    },
                                    onStartListenTogetherFromPartner = viewModel::startListenTogetherFromPartner,
                                    onSetPlaybackState = viewModel::setWatchPartyPlaybackState,
                                    onTogglePlayback = viewModel::toggleWatchPartyPlayback,
                                    onSeek = viewModel::seekWatchParty,
                                    onReportDuration = viewModel::reportWatchPartyDuration,
                                    onTriggerCountdown = viewModel::triggerWatchPartyCountdown,
                                    onSendReaction = viewModel::sendWatchPartyReaction,
                                    onSendChat = viewModel::sendWatchPartyChat,
                                    onInvitePartner = viewModel::invitePartnerToWatchParty,
                                    onEndParty = viewModel::endWatchParty,
                                    onStartVideoCall = { launchCall(CallType.VIDEO) }
                                )

                                else -> when (selectedTab) {
                                    "Home" -> HomeScreen(
                                        currentUserId = currentUserId,
                                        profile = profile,
                                        couple = couple,
                                        me = me,
                                        partner = partner,
                                        partnerDisplayName = partnerDisplayName,
                                        localPrefs = localPrefs,
                                        messages = messages,
                                        memories = memories,
                                        dates = dates,
                                        touches = touches,
                                        promptAnswers = promptAnswers,
                                        onSendTouch = viewModel::sendLoveTouch,
                                        onStartCall = ::launchCall,
                                        onUpdateMood = viewModel::updateMood,
                                        onSubmitPromptAnswer = viewModel::submitPromptAnswer,
                                        onSavePromptToMemory = { title, caption ->
                                            viewModel.addMemory(
                                                title = title,
                                                caption = caption,
                                                type = MemoryType.NOTE,
                                                dateMillis = System.currentTimeMillis(),
                                                source = MemorySource.MANUAL
                                            )
                                        },
                                        onSendDateIdeaToChat = { idea ->
                                            viewModel.sendMessage(
                                                type = MessageType.LOVE_NOTE,
                                                body = "${idea.emoji} Date Night Idea: ${idea.title}\n${idea.description}",
                                                autoSaveToMemories = localPrefs.autoSaveChatMoments
                                            ) {
                                                viewModel.showToast("Date idea sent to Chat!")
                                            }
                                        },
                                        onNavigateToTab = { selectedTab = it },
                                        onOpenDoodle = { activeSubScreen = JustUsNotificationManager.SCREEN_DOODLE },
                                        onOpenGames = { activeSubScreen = JustUsNotificationManager.SCREEN_GAMES },
                                        activeWatchParty = activeWatchParty,
                                        onOpenWatchParty = { activeSubScreen = JustUsNotificationManager.SCREEN_WATCH_PARTY },
                                        onListenToPartner = {
                                            val p = partner ?: return@HomeScreen
                                            val res = MediaLaunchHelper.listenAlongToPartner(
                                                context = context,
                                                title = p.nowPlayingTitle.orEmpty(),
                                                artist = p.nowPlayingArtist.orEmpty(),
                                                appName = p.nowPlayingApp.orEmpty(),
                                                packageName = p.nowPlayingPackage
                                            )
                                            viewModel.showToast(res.getOrElse { it.message ?: "Could not open music app" })
                                        }
                                    )

                                "Chat" -> ChatScreen(
                                    currentUserId = currentUserId,
                                    couple = couple,
                                    partner = partner,
                                    partnerDisplayName = partnerDisplayName,
                                    localPrefs = localPrefs,
                                    messages = messages,
                                    hasMoreMessages = hasMoreMessages,
                                    isLoadingOlderMessages = isLoadingOlderMessages,
                                    onLoadOlderMessages = viewModel::loadOlderMessages,
                                    onSendMessage = { type, body, b64, mime, file, dur, reply, onSent ->
                                        viewModel.sendMessage(
                                            type = type,
                                            body = body,
                                            mediaBase64 = b64,
                                            mediaMimeType = mime,
                                            fileName = file,
                                            durationSec = dur,
                                            replyTo = reply,
                                            autoSaveToMemories = localPrefs.autoSaveChatMoments,
                                            onSent = onSent
                                        )
                                    },
                                    onMarkSeen = viewModel::markSeen,
                                    onDeleteMessage = viewModel::deleteMessage,
                                    onSaveMessageToMemory = viewModel::saveChatMessageToMemory,
                                    onStartCall = ::launchCall,
                                    onSetTyping = viewModel::setTyping,
                                    onShowToast = viewModel::showToast,
                                    onOpenUsTab = { selectedTab = "Us" },
                                    onListenToPartner = {
                                        val p = partner ?: return@ChatScreen
                                        val res = MediaLaunchHelper.listenAlongToPartner(
                                            context = context,
                                            title = p.nowPlayingTitle.orEmpty(),
                                            artist = p.nowPlayingArtist.orEmpty(),
                                            appName = p.nowPlayingApp.orEmpty(),
                                            packageName = p.nowPlayingPackage
                                        )
                                        viewModel.showToast(res.getOrElse { it.message ?: "Could not open music app" })
                                    }
                                )

                                "Together" -> TogetherScreen(
                                    couple = couple,
                                    me = me,
                                    partner = partner,
                                    partnerDisplayName = partnerDisplayName,
                                    localPrefs = localPrefs,
                                    onStartCall = ::launchCall,
                                    onUpdateLocation = viewModel::updateLiveLocation,
                                    onClearLocation = viewModel::clearLiveLocation,
                                    onUpdateActivity = viewModel::updateActivityStatus,
                                    onUpdateNowPlaying = { title, artist, appName, force ->
                                        viewModel.updateNowPlaying(title, artist, appName, force = force)
                                    },
                                    onSetAutoActivityPref = { enabled ->
                                        scope.launch { themePrefs.setAutoActivityEnabled(enabled) }
                                    },
                                    onSetShareMusicPref = { enabled ->
                                        scope.launch { themePrefs.setShareMusicEnabled(enabled) }
                                    },
                                    onSetShareAppNamePref = { enabled ->
                                        scope.launch { themePrefs.setShareAppName(enabled) }
                                    },
                                    onToggleExcludedPackage = { pkg ->
                                        scope.launch { themePrefs.toggleExcludedPackage(pkg) }
                                    },
                                    onSendTouch = viewModel::sendLoveTouch,
                                    onShowToast = viewModel::showToast,
                                    onOpenUsTab = { selectedTab = "Us" },
                                    activeWatchParty = activeWatchParty,
                                    onOpenWatchParty = { activeSubScreen = JustUsNotificationManager.SCREEN_WATCH_PARTY },
                                    onStartListenTogetherFromPartner = viewModel::startListenTogetherFromPartner
                                )

                                "Memories" -> MemoriesScreen(
                                    couple = couple,
                                    localPrefs = localPrefs,
                                    memories = memories,
                                    dates = dates,
                                    hasMoreMemories = hasMoreMemories,
                                    isLoadingOlderMemories = isLoadingOlderMemories,
                                    onLoadOlderMemories = viewModel::loadOlderMemories,
                                    onAddMemory = { title, caption, type, dateMillis, b64, thumbB64, mime, dur, onSaved ->
                                        viewModel.addMemory(
                                            title = title,
                                            caption = caption,
                                            type = type,
                                            dateMillis = dateMillis,
                                            mediaBase64 = b64,
                                            thumbnailBase64 = thumbB64,
                                            mediaMimeType = mime,
                                            durationSec = dur,
                                            source = MemorySource.MANUAL,
                                            onSaved = onSaved
                                        )
                                    },
                                    onLoadMemoryMedia = { mem ->
                                        viewModel.loadMemoryMediaBase64(mem)
                                    },
                                    onWriteCaptionWithAi = { hint, vibe, mediaTypeLabel, bmp, cb ->
                                        viewModel.writeMemoryCaptionWithAi(hint, vibe, mediaTypeLabel, bmp, cb)
                                    },
                                    onToggleFavorite = viewModel::toggleMemoryFavorite,
                                    onDeleteMemory = viewModel::deleteMemory,
                                    onAddSpecialDate = viewModel::addSpecialDate,
                                    onDeleteSpecialDate = viewModel::deleteSpecialDate,
                                    onShowToast = viewModel::showToast,
                                    onOpenUsTab = { selectedTab = "Us" }
                                )

                                else -> UsScreen(
                                    profile = profile,
                                    couple = couple,
                                    partner = partner,
                                    localPrefs = localPrefs,
                                    isBusy = isBusy,
                                    onCreateSpace = viewModel::createSpace,
                                    onRegenerateInvite = viewModel::regenerateInvite,
                                    onJoinSpace = viewModel::joinSpace,
                                    onDeleteSoloSpace = viewModel::deleteSoloSpace,
                                    onUpdateProfile = viewModel::updateProfile,
                                    onUpdateSpaceCustomization = viewModel::updateSpaceCustomization,
                                    onSetThemeMode = { mode: ThemeMode ->
                                        scope.launch { themePrefs.setThemeMode(mode) }
                                    },
                                    onSetThemePalette = { palette: AppThemePalette ->
                                        scope.launch { themePrefs.setThemePalette(palette) }
                                    },
                                    onSetChatBubbleStyle = { style: ChatBubbleStyle ->
                                        scope.launch { themePrefs.setChatBubbleStyle(style) }
                                    },
                                    onSetChatBackgroundPattern = { pattern: ChatBackgroundPattern ->
                                        scope.launch { themePrefs.setChatBackgroundPattern(pattern) }
                                    },
                                    onSetPartnerNickname = { nick ->
                                        scope.launch { themePrefs.setPartnerNickname(nick) }
                                    },
                                    onSetAutoSaveCallMoments = { enabled ->
                                        scope.launch { themePrefs.setAutoSaveCallMoments(enabled) }
                                    },
                                    onSetAutoSaveChatMoments = { enabled ->
                                        scope.launch { themePrefs.setAutoSaveChatMoments(enabled) }
                                    },
                                    onSetAutoAiCaptionMemories = { enabled ->
                                        scope.launch { themePrefs.setAutoAiCaptionMemories(enabled) }
                                    },
                                    onSetRingtoneStyle = { style: RingtoneStyle ->
                                        scope.launch { themePrefs.setRingtoneStyle(style) }
                                    },
                                    onSetNotifSoundStyle = { style: NotifSoundStyle ->
                                        scope.launch { themePrefs.setNotifSoundStyle(style) }
                                    },
                                    onSetNotificationsEnabled = { enabled ->
                                        scope.launch { themePrefs.setNotificationsEnabled(enabled) }
                                    },
                                    onSetBackgroundAlertsEnabled = { enabled ->
                                        scope.launch { themePrefs.setBackgroundAlertsEnabled(enabled) }
                                    },
                                    onSetVibrationEnabled = { enabled ->
                                        scope.launch { themePrefs.setVibrationEnabled(enabled) }
                                    },
                                    onSetVibrationPattern = { pattern ->
                                        scope.launch { themePrefs.setVibrationPattern(pattern) }
                                    },
                                    onSetQuietHoursEnabled = { enabled ->
                                        scope.launch { themePrefs.setQuietHoursEnabled(enabled) }
                                    },
                                    onSetQuietHours = { start, end ->
                                        scope.launch { themePrefs.setQuietHours(start, end) }
                                    },
                                    onSetQuietAllowCalls = { allow ->
                                        scope.launch { themePrefs.setQuietAllowCalls(allow) }
                                    },
                                    onSetAlertCategory = { cat, enabled ->
                                        scope.launch { themePrefs.setAlertCategory(cat, enabled) }
                                    },
                                    onOpenDoodle = { activeSubScreen = JustUsNotificationManager.SCREEN_DOODLE },
                                    onSetTurnConfig = { url, user, pass ->
                                        scope.launch { themePrefs.setTurnConfig(url, user, pass) }
                                    },
                                    onSignOut = {
                                        scope.launch {
                                            performSafeSignOut(credentialManager) {
                                                viewModel.clearSharingBeforeSignOut()
                                                themePrefs.clearSharingPreferencesOnSignOut()
                                                ActivityDetectionHelper.cancelSharingNotification(context)
                                            }
                                        }
                                    },
                                    onShowToast = viewModel::showToast
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
        }

        CallExperienceLayer(
            callState = callState,
            partner = partner,
            partnerDisplayName = partnerDisplayName,
            eglContext = if (callState.activeCall != null && (!callState.isMinimized || isInPipMode)) {
                viewModel.callCoordinator.eglContext
            } else {
                null
            },
            localVideoSink = viewModel.callCoordinator.localVideoSink,
            remoteVideoSink = viewModel.callCoordinator.remoteVideoSink,
            onAcceptCall = viewModel::acceptCall,
            onDeclineCall = viewModel::declineCall,
            onHangUp = viewModel::hangUpCall,
            onToggleMic = viewModel::toggleMicMute,
            onToggleSpeaker = viewModel::toggleSpeakerphone,
            onToggleCamera = viewModel::toggleCamera,
            onFlipCamera = viewModel::switchCamera,
            onRequestScreenShare = ::requestScreenShare,
            onStopScreenShare = viewModel::stopScreenShare,
            onCaptureSnapshot = viewModel::captureCallSnapshot,
            onToggleRecordingConsent = viewModel::toggleRecordingConsent,
            onSendReaction = viewModel::sendCallReaction,
            onSetMinimized = viewModel::setCallMinimized,
            onShowToast = viewModel::showToast,
            isInPipMode = isInPipMode,
            onEnterPip = onEnterPip,
            ringtoneStyle = localPrefs.ringtoneStyle,
            vibrationEnabled = localPrefs.vibrationEnabled,
            vibrationPattern = localPrefs.vibrationPattern
        )
    }
}
