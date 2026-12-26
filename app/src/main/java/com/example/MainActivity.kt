package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ActivityDetectionHelper
import com.example.data.ActivityMode
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.authStateFlow
import com.example.data.performSafeSignOut
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoriesScreen
import com.example.ui.screens.TogetherScreen
import com.example.ui.screens.UsScreen
import com.example.ui.theme.JustUsTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.JustUsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = applicationContext
            val themePrefs = remember(context) { ThemePreferences(context) }
            val localPrefs by themePrefs.prefsFlow.collectAsStateWithLifecycle(initialValue = LocalPrefs())

            JustUsTheme(themeMode = localPrefs.themeMode) {
                JustUsRoot(
                    themePrefs = themePrefs,
                    localPrefs = localPrefs
                )
            }
        }
    }
}

@Composable
private fun JustUsRoot(
    themePrefs: ThemePreferences,
    localPrefs: LocalPrefs,
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives navigation */ })
    } else {
        key(user.uid) {
            JustUsAuthenticatedShell(
                currentUserId = user.uid,
                themePrefs = themePrefs,
                localPrefs = localPrefs
            )
        }
    }
}

@Composable
private fun JustUsAuthenticatedShell(
    currentUserId: String,
    themePrefs: ThemePreferences,
    localPrefs: LocalPrefs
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
                JustUsViewModel(JustUsRepository(db), currentUserId)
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
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val couple = (coupleState as? UiState.Success)?.data
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val memories = (memoriesState as? UiState.Success)?.data.orEmpty()
    val dates = (datesState as? UiState.Success)?.data.orEmpty()
    val touches = (touchesState as? UiState.Success)?.data.orEmpty()

    val me = members.firstOrNull { it.userId == currentUserId }
    val partner = members.firstOrNull { it.userId != currentUserId }

    var selectedTab by rememberSaveable { mutableStateOf("Home") }

    // Back press from secondary tab returns to Home
    if (selectedTab != "Home") {
        BackHandler { selectedTab = "Home" }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Refresh auto-detected foreground app when user returns to JustUs
    DisposableEffect(localPrefs.autoActivityEnabled, localPrefs.shareAppName, localPrefs.excludedPackages, couple?.id) {
        if (couple != null && localPrefs.autoActivityEnabled && ActivityDetectionHelper.hasUsageAccess(context)) {
            val detected = ActivityDetectionHelper.getForegroundActivity(
                context, localPrefs.excludedPackages, localPrefs.shareAppName
            )
            if (detected != null) {
                viewModel.updateActivityStatus(detected.label, detected.appName, ActivityMode.AUTO)
            }
        }
        onDispose { }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        JustUsTabs.forEach { tab ->
                            val selected = selectedTab == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab.route },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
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

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        "Home" -> HomeScreen(
                            currentUserId = currentUserId,
                            profile = profile,
                            couple = couple,
                            me = me,
                            partner = partner,
                            messages = messages,
                            memories = memories,
                            dates = dates,
                            touches = touches,
                            onSendTouch = viewModel::sendLoveTouch,
                            onNavigateToTab = { selectedTab = it }
                        )

                        "Chat" -> ChatScreen(
                            currentUserId = currentUserId,
                            couple = couple,
                            partner = partner,
                            messages = messages,
                            onSendMessage = viewModel::sendMessage,
                            onMarkSeen = viewModel::markSeen,
                            onDeleteMessage = viewModel::deleteMessage,
                            onSetTyping = viewModel::setTyping,
                            onShowToast = viewModel::showToast,
                            onOpenUsTab = { selectedTab = "Us" }
                        )

                        "Together" -> TogetherScreen(
                            couple = couple,
                            me = me,
                            partner = partner,
                            localPrefs = localPrefs,
                            onUpdateLocation = viewModel::updateLiveLocation,
                            onClearLocation = viewModel::clearLiveLocation,
                            onUpdateActivity = viewModel::updateActivityStatus,
                            onSetAutoActivityPref = { enabled ->
                                scope.launch { themePrefs.setAutoActivityEnabled(enabled) }
                            },
                            onSetShareAppNamePref = { enabled ->
                                scope.launch { themePrefs.setShareAppName(enabled) }
                            },
                            onToggleExcludedPackage = { pkg ->
                                scope.launch { themePrefs.toggleExcludedPackage(pkg) }
                            },
                            onShowToast = viewModel::showToast,
                            onOpenUsTab = { selectedTab = "Us" }
                        )

                        "Memories" -> MemoriesScreen(
                            couple = couple,
                            memories = memories,
                            dates = dates,
                            onAddMemory = viewModel::addMemory,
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
                            themeMode = localPrefs.themeMode,
                            isBusy = isBusy,
                            onCreateSpace = viewModel::createSpace,
                            onRegenerateInvite = viewModel::regenerateInvite,
                            onJoinSpace = viewModel::joinSpace,
                            onUpdateProfile = viewModel::updateProfile,
                            onSetThemeMode = { mode: ThemeMode ->
                                scope.launch { themePrefs.setThemeMode(mode) }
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
