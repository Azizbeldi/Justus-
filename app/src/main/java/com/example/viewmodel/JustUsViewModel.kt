package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiGamePack
import com.example.ai.AiMemoryCaption
import com.example.ai.JustUsAiService
import com.example.call.CallSessionCoordinator
import com.example.call.CallUiState
import com.example.data.ActivityMode
import com.example.data.CallSession
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.CoupleFunData
import com.example.data.CoupleGameSession
import com.example.data.CoupleMember
import com.example.data.CoupleSpace
import com.example.data.DailyPromptAnswer
import com.example.data.DateType
import com.example.data.GameStatus
import com.example.data.GameType
import com.example.data.JustUsRepository
import com.example.data.LocalPrefs
import com.example.data.LoveTouch
import com.example.data.MediaLaunchHelper
import com.example.data.MemoryItem
import com.example.data.MemorySource
import com.example.data.MemoryType
import com.example.data.MessageType
import com.example.data.SharedDoodle
import com.example.data.SpecialDate
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WatchPartyChatMessage
import com.example.data.WatchPartyPlaybackState
import com.example.data.WatchPartySession
import com.example.data.WatchPartySourceType
import com.example.data.friendlyFirestoreMessage
import com.example.notifications.JustUsBackgroundSyncService
import com.example.notifications.JustUsNotificationManager
import com.example.notifications.NotificationDedupStore
import com.example.widget.JustUsDoodleWidgetProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JustUsViewModel(
    private val appContext: Context,
    private val repository: JustUsRepository,
    val currentUserId: String
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _aiGamePackState = MutableStateFlow<UiState<AiGamePack?>>(UiState.Success(null))
    val aiGamePackState: StateFlow<UiState<AiGamePack?>> = _aiGamePackState.asStateFlow()

    private var activeLocalPrefs: LocalPrefs = LocalPrefs()
    private var isChatVisible: Boolean = false
    private var activePartnerName: String = "Partner"

    // Baselines so initial snapshot loads never spam old notifications
    private var messagesBaselineReady = false
    private val knownMessageIds = mutableSetOf<String>()
    private var touchesBaselineReady = false
    private val knownTouchIds = mutableSetOf<String>()
    private var doodleBaselineReady = false
    private var lastDoodleTimestampMs = 0L
    private var gamesBaselineReady = false
    private val lastGameUpdateMs = mutableMapOf<String, Long>()
    private var watchPartyBaselineReady = false
    private var lastWatchPartySeq = -1L
    private var lastWatchPartyCreatedMs = 0L
    private var lastWatchPartyMediaKey = ""
    private var lastRingingCallId: String? = null
    private var lastRingingCallerName: String = "Partner"
    private var lastRingingCallType: CallType = CallType.AUDIO
    private val handledCallIds = mutableSetOf<String>()
    private var lastSyncedMusicKey: String? = null
    private var lastSyncedActivityKey: String? = null
    private val syncedCoupleIds = mutableSetOf<String>()

    private val _olderMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _hasMoreMessages = MutableStateFlow(false)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()
    private val _isLoadingOlderMessages = MutableStateFlow(false)
    val isLoadingOlderMessages: StateFlow<Boolean> = _isLoadingOlderMessages.asStateFlow()
    private var messagesPaginationPrimedCoupleId: String? = null

    private val _olderMemories = MutableStateFlow<List<MemoryItem>>(emptyList())
    private val _hasMoreMemories = MutableStateFlow(false)
    val hasMoreMemories: StateFlow<Boolean> = _hasMoreMemories.asStateFlow()
    private val _isLoadingOlderMemories = MutableStateFlow(false)
    val isLoadingOlderMemories: StateFlow<Boolean> = _isLoadingOlderMemories.asStateFlow()
    private var memoriesPaginationPrimedCoupleId: String? = null

    val callCoordinator = CallSessionCoordinator(
        context = appContext,
        repository = repository,
        currentUserId = currentUserId,
        scope = viewModelScope,
        onToast = { _toastMessage.tryEmit(it) }
    )

    val callState: StateFlow<CallUiState> = callCoordinator.state

    init {
        viewModelScope.launch {
            repository.ensureUserProfile().onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load profile")

    val coupleSpace: StateFlow<UiState<CoupleSpace?>> =
        repository.observeCoupleSpace(currentUserId)
            .map { couple ->
                if (couple != null && couple.memberUids.size == 2 && syncedCoupleIds.add(couple.id)) {
                    viewModelScope.launch { repository.syncPreJoinMemberUids(couple) }
                }
                couple
            }
            .toUiStateFlow("Failed to load couple space")

    val members: StateFlow<UiState<List<CoupleMember>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeMembers(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load partners")

    val messages: StateFlow<UiState<List<ChatMessage>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) {
                messagesPaginationPrimedCoupleId = null
                _olderMessages.value = emptyList()
                _hasMoreMessages.value = false
                flowOf(emptyList())
            } else {
                if (messagesPaginationPrimedCoupleId != couple.id) {
                    messagesPaginationPrimedCoupleId = null
                    _olderMessages.value = emptyList()
                    _hasMoreMessages.value = false
                }
                combine(
                    repository.observeMessages(couple.id, currentUserId),
                    _olderMessages
                ) { live, older ->
                    if (messagesPaginationPrimedCoupleId != couple.id) {
                        messagesPaginationPrimedCoupleId = couple.id
                        _hasMoreMessages.value = live.size >= JustUsRepository.MESSAGES_PAGE_SIZE
                    } else if (older.isEmpty() && live.size >= JustUsRepository.MESSAGES_PAGE_SIZE) {
                        _hasMoreMessages.value = true
                    }
                    if (older.isEmpty()) live
                    else (older + live).distinctBy { it.id }
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
            }
        }.toUiStateFlow("Failed to load messages")

    val memories: StateFlow<UiState<List<MemoryItem>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) {
                memoriesPaginationPrimedCoupleId = null
                _olderMemories.value = emptyList()
                _hasMoreMemories.value = false
                flowOf(emptyList())
            } else {
                if (memoriesPaginationPrimedCoupleId != couple.id) {
                    memoriesPaginationPrimedCoupleId = null
                    _olderMemories.value = emptyList()
                    _hasMoreMemories.value = false
                }
                combine(
                    repository.observeMemories(couple.id, currentUserId),
                    _olderMemories
                ) { live, older ->
                    if (memoriesPaginationPrimedCoupleId != couple.id) {
                        memoriesPaginationPrimedCoupleId = couple.id
                        _hasMoreMemories.value = live.size >= JustUsRepository.MEMORIES_PAGE_SIZE
                    } else if (older.isEmpty() && live.size >= JustUsRepository.MEMORIES_PAGE_SIZE) {
                        _hasMoreMemories.value = true
                    }
                    if (older.isEmpty()) live
                    else (live + older).distinctBy { it.id }
                        .sortedByDescending { it.dateMillis }
                }
            }
        }.toUiStateFlow("Failed to load memories")

    val specialDates: StateFlow<UiState<List<SpecialDate>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeSpecialDates(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load countdowns")

    val touches: StateFlow<UiState<List<LoveTouch>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeTouches(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load touches")

    val promptAnswers: StateFlow<UiState<List<DailyPromptAnswer>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observePromptAnswers(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load daily prompts")

    val latestDoodle: StateFlow<UiState<SharedDoodle?>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(null)
            else repository.observeLatestDoodle(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load shared doodle")

    val games: StateFlow<UiState<List<CoupleGameSession>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeGames(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load couple games")

    val watchParty: StateFlow<UiState<WatchPartySession?>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(null)
            else repository.observeWatchParty(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load watch party")

    val watchPartyChat: StateFlow<UiState<List<WatchPartyChatMessage>>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeWatchPartyChat(couple.id, currentUserId)
        }.toUiStateFlow("Failed to load party chat")

    private val activeCallsFlow: Flow<List<CallSession>> =
        coupleSpace.flatMapLatest { state ->
            val couple = (state as? UiState.Success)?.data
            if (couple == null) flowOf(emptyList())
            else repository.observeActiveCalls(couple.id, currentUserId)
        }

    init {
        viewModelScope.launch {
            activeCallsFlow
                .catch { /* Handled via UiState flows */ }
                .collect { calls ->
                    callCoordinator.onActiveCallsSnapshot(calls)
                    val incoming = calls.firstOrNull {
                        it.parsedStatus == com.example.data.CallStatus.RINGING && it.callerUid != currentUserId
                    }
                    if (incoming != null) {
                        if (lastRingingCallId != incoming.id) {
                            lastRingingCallId = incoming.id
                            val callerLabel = activeLocalPrefs.partnerNickname.ifBlank {
                                incoming.callerName.ifBlank { activePartnerName }
                            }
                            lastRingingCallerName = callerLabel
                            lastRingingCallType = incoming.parsedCallType
                            if (NotificationDedupStore.markCallNotified(appContext, incoming.id)) {
                                JustUsNotificationManager.showIncomingCallNotification(
                                    context = appContext,
                                    partnerName = callerLabel,
                                    callType = incoming.parsedCallType,
                                    prefs = activeLocalPrefs,
                                    coupleId = currentCouple()?.id,
                                    callId = incoming.id
                                )
                            }
                        }
                    } else if (lastRingingCallId != null) {
                        val endedCallId = lastRingingCallId!!
                        lastRingingCallId = null
                        JustUsNotificationManager.cancelIncomingCallNotification(appContext)
                        val activeCallId = callCoordinator.state.value.activeCall?.id
                        if (activeCallId != endedCallId && endedCallId !in handledCallIds) {
                            JustUsNotificationManager.showMissedCallNotification(
                                context = appContext,
                                partnerName = lastRingingCallerName,
                                callType = lastRingingCallType,
                                prefs = activeLocalPrefs
                            )
                        }
                    }
                }
        }
        viewModelScope.launch {
            messages.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!messagesBaselineReady) {
                    knownMessageIds.addAll(list.map { it.id })
                    list.lastOrNull()?.id?.let { NotificationDedupStore.markMessageSeen(appContext, it) }
                    messagesBaselineReady = true
                    return@collect
                }
                val newPartnerMsgs = list.filter { it.id !in knownMessageIds && it.senderUid != currentUserId }
                knownMessageIds.addAll(list.map { it.id })
                if (!isChatVisible && newPartnerMsgs.isNotEmpty()) {
                    val newest = newPartnerMsgs.last()
                    if (NotificationDedupStore.markMessageSeen(appContext, newest.id)) {
                        val preview = when (newest.parsedType) {
                            MessageType.IMAGE -> "Sent a photo 📷"
                            MessageType.VOICE -> "Sent a voice note 🎤"
                            MessageType.FILE -> newest.fileName ?: "Sent a file"
                            else -> newest.body
                        }
                        val senderLabel = activeLocalPrefs.partnerNickname.ifBlank {
                            newest.senderName.ifBlank { activePartnerName }
                        }
                        JustUsNotificationManager.showMessageNotification(
                            context = appContext,
                            partnerName = senderLabel,
                            preview = preview,
                            isLoveNote = newest.parsedType == MessageType.LOVE_NOTE,
                            prefs = activeLocalPrefs,
                            coupleId = currentCouple()?.id
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            touches.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!touchesBaselineReady) {
                    knownTouchIds.addAll(list.map { it.id })
                    list.firstOrNull()?.id?.let { NotificationDedupStore.markTouchSeen(appContext, it) }
                    touchesBaselineReady = true
                    return@collect
                }
                val newestPartnerTouch = list.firstOrNull { it.id !in knownTouchIds && it.senderUid != currentUserId }
                knownTouchIds.addAll(list.map { it.id })
                if (newestPartnerTouch != null && NotificationDedupStore.markTouchSeen(appContext, newestPartnerTouch.id)) {
                    val senderLabel = activeLocalPrefs.partnerNickname.ifBlank {
                        newestPartnerTouch.senderName.ifBlank { activePartnerName }
                    }
                    JustUsNotificationManager.showTouchNotification(
                        context = appContext,
                        partnerName = senderLabel,
                        emoji = newestPartnerTouch.emoji,
                        label = newestPartnerTouch.label,
                        prefs = activeLocalPrefs,
                        coupleId = currentCouple()?.id
                    )
                }
            }
        }
        viewModelScope.launch {
            latestDoodle.collect { state ->
                val doodle = (state as? UiState.Success)?.data ?: return@collect
                // Always keep the Home/Lock screen widget synced with the latest doodle
                JustUsDoodleWidgetProvider.cacheAndRefresh(appContext, doodle)
                val ts = doodle.updatedAt?.toDate()?.time ?: 0L
                if (!doodleBaselineReady) {
                    lastDoodleTimestampMs = ts
                    NotificationDedupStore.markDoodleTimestampSeen(appContext, ts)
                    doodleBaselineReady = true
                    return@collect
                }
                if (ts > lastDoodleTimestampMs) {
                    lastDoodleTimestampMs = ts
                    if (doodle.authorUid != currentUserId && NotificationDedupStore.markDoodleTimestampSeen(appContext, ts)) {
                        val senderLabel = activeLocalPrefs.partnerNickname.ifBlank {
                            doodle.authorName.ifBlank { activePartnerName }
                        }
                        JustUsNotificationManager.showDoodleNotification(
                            context = appContext,
                            partnerName = senderLabel,
                            noteText = doodle.noteText,
                            prefs = activeLocalPrefs,
                            coupleId = currentCouple()?.id
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            games.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!gamesBaselineReady) {
                    list.forEach { g ->
                        val ts = g.updatedAt?.toDate()?.time ?: 0L
                        lastGameUpdateMs[g.id] = ts
                        NotificationDedupStore.markGameTimestampSeen(appContext, ts)
                    }
                    gamesBaselineReady = true
                    return@collect
                }
                list.forEach { game ->
                    val ts = game.updatedAt?.toDate()?.time ?: 0L
                    val prev = lastGameUpdateMs[game.id] ?: 0L
                    if (ts > prev) {
                        lastGameUpdateMs[game.id] = ts
                        if (game.lastMoveByUid != null &&
                            game.lastMoveByUid != currentUserId &&
                            NotificationDedupStore.markGameTimestampSeen(appContext, ts)
                        ) {
                            val label = when (game.parsedType) {
                                GameType.TIC_TAC_TOE -> if (game.parsedStatus == GameStatus.FINISHED) "Tic-Tac-Toe round finished!" else "Your turn in Heart Tic-Tac-Toe!"
                                GameType.WOULD_YOU_RATHER -> "Made a pick in Would You Rather!"
                                GameType.QUIZ -> "Answered the Sync Quiz!"
                            }
                            JustUsNotificationManager.showGameNotification(
                                context = appContext,
                                partnerName = activePartnerName,
                                message = label,
                                prefs = activeLocalPrefs
                            )
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            watchParty.collect { state ->
                val room = (state as? UiState.Success)?.data
                if (room == null) {
                    watchPartyBaselineReady = true
                    lastWatchPartySeq = -1L
                    lastWatchPartyCreatedMs = 0L
                    lastWatchPartyMediaKey = ""
                    return@collect
                }
                val createdMs = room.createdAt?.toDate()?.time ?: 0L
                val mediaKey = "${room.sourceType}|${room.mediaId.orEmpty()}|${room.mediaUrl.orEmpty()}|${room.title}"
                if (!watchPartyBaselineReady) {
                    watchPartyBaselineReady = true
                    lastWatchPartySeq = room.lastActionSeq
                    lastWatchPartyCreatedMs = createdMs
                    lastWatchPartyMediaKey = mediaKey
                    return@collect
                }
                val mediaChangedByPartner =
                    room.lastActionByUid != currentUserId &&
                        mediaKey != lastWatchPartyMediaKey &&
                        lastWatchPartyMediaKey.isNotEmpty()
                val isNewRoomByPartner =
                    (createdMs > lastWatchPartyCreatedMs && room.hostUid != currentUserId) ||
                        (lastWatchPartySeq < 0L && room.hostUid != currentUserId)
                lastWatchPartySeq = room.lastActionSeq
                lastWatchPartyMediaKey = mediaKey
                if (createdMs > lastWatchPartyCreatedMs) lastWatchPartyCreatedMs = createdMs
                if (isNewRoomByPartner || mediaChangedByPartner) {
                    val isMusic = room.parsedSourceType == WatchPartySourceType.AUDIO_URL ||
                        room.appName.orEmpty().contains("Spotify", ignoreCase = true) ||
                        room.appName.orEmpty().contains("Music", ignoreCase = true)
                    JustUsNotificationManager.showWatchPartyNotification(
                        context = appContext,
                        partnerName = activePartnerName,
                        title = room.title,
                        isMusic = isMusic,
                        prefs = activeLocalPrefs
                    )
                }
            }
        }
    }

    fun syncCallContext(couple: CoupleSpace?, partner: CoupleMember?, localPrefs: LocalPrefs) {
        activeLocalPrefs = localPrefs
        activePartnerName = localPrefs.partnerNickname.ifBlank {
            partner?.displayName?.ifBlank { "Partner" } ?: "Partner"
        }
        NotificationDedupStore.savePartnerName(appContext, activePartnerName)
        NotificationDedupStore.activeCoupleId = couple?.id
        JustUsNotificationManager.ensureChannels(appContext, localPrefs)
        callCoordinator.updateContext(
            couple = couple,
            myName = currentDisplayName(),
            partner = partner,
            localPrefs = localPrefs
        )
        if (couple != null && localPrefs.backgroundAlertsEnabled && localPrefs.notificationsEnabled) {
            JustUsBackgroundSyncService.start(appContext, couple.id)
        } else {
            JustUsBackgroundSyncService.stop(appContext)
        }
    }

    fun setChatVisible(visible: Boolean) {
        isChatVisible = visible
        NotificationDedupStore.isChatTabVisible = visible
        if (visible) {
            JustUsNotificationManager.cancelChatNotification(appContext)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(friendlyFirestoreMessage(firestoreError ?: error).ifBlank { fallbackError }))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun currentCouple(): CoupleSpace? =
        (coupleSpace.value as? UiState.Success)?.data

    private fun currentProfile(): UserProfile? =
        (userProfile.value as? UiState.Success)?.data

    private fun currentDisplayName(): String =
        currentProfile()?.displayName?.ifBlank { "My Love" } ?: "My Love"

    fun createSpace() {
        val profile = currentProfile()
        viewModelScope.launch {
            _isBusy.value = true
            repository.createCoupleSpace(
                displayName = profile?.displayName ?: "My Love",
                avatarBase64 = profile?.avatarBase64
            ).onSuccess { code ->
                _toastMessage.tryEmit("Private space created! Invite code: $code")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    fun regenerateInvite() {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.regenerateInviteCode(couple)
                .onSuccess { code -> _toastMessage.tryEmit("New invite code: $code") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun deleteSoloSpace() {
        val couple = currentCouple() ?: return
        if (couple.memberUids.size != 1 || couple.createdBy != currentUserId) {
            _toastMessage.tryEmit("Only an unpaired space you created can be deleted.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteSoloSpace(couple, clearUserCoupleId = true)
                .onSuccess {
                    syncedCoupleIds.remove(couple.id)
                    _toastMessage.tryEmit("Space deleted — you can now enter your partner's code!")
                }.onFailure { err ->
                    _toastMessage.tryEmit(friendlyFirestoreMessage(err))
                }
            _isBusy.value = false
        }
    }

    fun joinSpace(code: String) {
        val profile = currentProfile()
        val solo = currentCouple()?.takeIf { it.memberUids.size == 1 && it.createdBy == currentUserId }
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinCoupleWithInvite(
                rawCode = code,
                displayName = profile?.displayName ?: "My Love",
                avatarBase64 = profile?.avatarBase64,
                currentSoloSpace = solo
            ).onSuccess {
                if (solo != null) {
                    syncedCoupleIds.remove(solo.id)
                }
                _toastMessage.tryEmit(
                    if (solo != null) "Switched into your partner's space together!"
                    else "Welcome to your private space together!"
                )
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    fun updateProfile(name: String, avatarBase64: String? = null) {
        val coupleId = currentCouple()?.id
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(name, avatarBase64, coupleId)
                .onSuccess { _toastMessage.tryEmit("Profile saved") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun updateSpaceCustomization(spaceTitle: String, spaceMotto: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateSpaceCustomization(couple.id, spaceTitle, spaceMotto)
                .onSuccess { _toastMessage.tryEmit("Couple space updated!") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun updateMood(emoji: String, label: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.updateMood(couple.id, emoji, label)
                .onSuccess {
                    if (emoji.isNotBlank() || label.isNotBlank()) {
                        _toastMessage.tryEmit("Vibe updated: $emoji $label")
                    }
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun submitPromptAnswer(promptKey: String, questionText: String, answerText: String) {
        val couple = currentCouple() ?: return
        if (answerText.isBlank()) return
        viewModelScope.launch {
            repository.submitPromptAnswer(couple, currentDisplayName(), promptKey, questionText, answerText)
                .onSuccess { _toastMessage.tryEmit("Answer shared with your partner!") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun sendMessage(
        type: MessageType,
        body: String,
        mediaBase64: String? = null,
        mediaMimeType: String? = null,
        fileName: String? = null,
        durationSec: Long? = null,
        replyTo: ChatMessage? = null,
        autoSaveToMemories: Boolean = false,
        onSent: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.sendMessage(
                couple = couple,
                senderName = currentDisplayName(),
                type = type,
                body = body,
                mediaBase64 = mediaBase64,
                mediaMimeType = mediaMimeType,
                fileName = fileName,
                durationSec = durationSec,
                replyTo = replyTo
            ).onSuccess { messageId ->
                onSent()
                repository.setTyping(couple.id, false)
                if (autoSaveToMemories && (type == MessageType.IMAGE || type == MessageType.VOICE || type == MessageType.LOVE_NOTE)) {
                    val memoryType = when (type) {
                        MessageType.IMAGE -> MemoryType.PHOTO
                        MessageType.VOICE -> MemoryType.VOICE
                        else -> MemoryType.NOTE
                    }
                    val title = when (type) {
                        MessageType.IMAGE -> "Photo shared in chat"
                        MessageType.VOICE -> "Voice note in chat"
                        MessageType.LOVE_NOTE -> "Love note from ${currentDisplayName()}"
                        else -> "Chat moment"
                    }
                    repository.addMemory(
                        couple = couple,
                        authorName = currentDisplayName(),
                        title = title,
                        caption = body.ifBlank { fileName ?: "" },
                        type = memoryType,
                        dateMillis = System.currentTimeMillis(),
                        mediaBase64 = mediaBase64,
                        mediaMimeType = mediaMimeType,
                        durationSec = durationSec,
                        source = MemorySource.CHAT_AUTO,
                        sourceRefId = messageId,
                        customMemoryId = "chat_$messageId"
                    )
                }
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun saveChatMessageToMemory(msg: ChatMessage) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            val memoryType = when (msg.parsedType) {
                MessageType.IMAGE -> MemoryType.PHOTO
                MessageType.VOICE -> MemoryType.VOICE
                else -> MemoryType.NOTE
            }
            val title = when (msg.parsedType) {
                MessageType.IMAGE -> "Photo from ${msg.senderName}"
                MessageType.VOICE -> "Voice note from ${msg.senderName}"
                MessageType.LOVE_NOTE -> "Love note from ${msg.senderName}"
                MessageType.FILE -> msg.fileName ?: "Shared file"
                MessageType.TEXT -> "Quote from ${msg.senderName}"
            }
            val caption = when (msg.parsedType) {
                MessageType.IMAGE -> msg.body
                MessageType.VOICE -> "Saved voice note (${msg.durationSec ?: 0}s)."
                else -> msg.body.ifBlank { msg.fileName ?: "" }
            }
            repository.addMemory(
                couple = couple,
                authorName = msg.senderName.ifBlank { currentDisplayName() },
                title = title,
                caption = caption,
                type = memoryType,
                dateMillis = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                mediaBase64 = if (memoryType == MemoryType.PHOTO || memoryType == MemoryType.VOICE) msg.mediaBase64 else null,
                mediaMimeType = if (memoryType == MemoryType.PHOTO || memoryType == MemoryType.VOICE) msg.mediaMimeType else null,
                durationSec = msg.durationSec,
                source = MemorySource.CHAT_MANUAL,
                sourceRefId = msg.id,
                customMemoryId = "chat_${msg.id}"
            ).onSuccess {
                _toastMessage.tryEmit("Saved to Our Moments ♥")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun markSeen(items: List<ChatMessage>) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.markMessagesSeen(couple.id, items)
        }
    }

    fun loadOlderMessages() {
        val couple = currentCouple() ?: return
        if (_isLoadingOlderMessages.value || !_hasMoreMessages.value) return
        val currentList = (messages.value as? UiState.Success)?.data.orEmpty()
        val oldestTs = currentList.firstNotNullOfOrNull { it.createdAt } ?: return
        viewModelScope.launch {
            _isLoadingOlderMessages.value = true
            repository.loadOlderMessages(couple.id, currentUserId, oldestTs)
                .onSuccess { (olderPage, hasMore) ->
                    // Register IDs before merging so notification watcher never alerts on history
                    knownMessageIds.addAll(olderPage.map { it.id })
                    _olderMessages.value = (olderPage + _olderMessages.value).distinctBy { it.id }
                    _hasMoreMessages.value = hasMore
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isLoadingOlderMessages.value = false
        }
    }

    fun deleteMessage(messageId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteMessage(couple.id, messageId)
                .onSuccess {
                    _olderMessages.value = _olderMessages.value.filterNot { it.id == messageId }
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun setTyping(typing: Boolean) {
        val couple = currentCouple() ?: return
        viewModelScope.launch { repository.setTyping(couple.id, typing) }
    }

    fun updateLiveLocation(latitude: Double, longitude: Double) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.updateLiveLocation(couple.id, latitude, longitude)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun clearLiveLocation() {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.clearLiveLocation(couple.id)
                .onSuccess { _toastMessage.tryEmit("Live location stopped and cleared.") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun updateActivityStatus(label: String, appName: String, mode: ActivityMode, force: Boolean = false) {
        val couple = currentCouple() ?: return
        val key = "${mode.name}|$label|$appName"
        if (!force && mode == ActivityMode.AUTO && key == lastSyncedActivityKey) return
        lastSyncedActivityKey = key
        viewModelScope.launch {
            repository.updateActivityStatus(couple.id, label, appName, mode)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun updateNowPlaying(
        title: String,
        artist: String,
        appName: String,
        packageName: String = "",
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        force: Boolean = false
    ) {
        val couple = currentCouple() ?: return
        val key = "$title|$artist|$appName|$packageName"
        if (!force && key == lastSyncedMusicKey) return
        lastSyncedMusicKey = key
        viewModelScope.launch {
            repository.updateNowPlaying(
                coupleId = couple.id,
                title = title,
                artist = artist,
                appName = appName,
                packageName = packageName,
                positionMs = positionMs,
                durationMs = durationMs
            ).onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    // --- Real-Time Watch & Listen Together (Teleparty) ---

    fun startWatchPartyFromLink(rawUrl: String, titleOverride: String = "") {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        val parsed = MediaLaunchHelper.parseSharedMediaLink(rawUrl, titleOverride) ?: run {
            _toastMessage.tryEmit("Paste a valid YouTube, Netflix, Spotify, audio, or video link.")
            return
        }
        viewModelScope.launch {
            repository.startOrReplaceWatchParty(
                couple = couple,
                hostName = currentDisplayName(),
                sourceType = parsed.sourceType,
                title = parsed.title,
                appName = parsed.appName,
                packageName = parsed.packageName,
                mediaUrl = parsed.mediaUrl,
                mediaId = parsed.mediaId,
                startPlaying = parsed.sourceType != WatchPartySourceType.EXTERNAL_APP,
                positionMs = 0L,
                durationMs = 0L
            ).onSuccess {
                _toastMessage.tryEmit("${parsed.appName} room ready! 🎉")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun startWatchPartyExternal(
        appName: String,
        packageName: String?,
        title: String,
        artist: String = "",
        mediaUrl: String? = null,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.startOrReplaceWatchParty(
                couple = couple,
                hostName = currentDisplayName(),
                sourceType = WatchPartySourceType.EXTERNAL_APP,
                title = title.ifBlank { "$appName together" },
                artist = artist.takeIf { it.isNotBlank() },
                appName = appName,
                packageName = packageName?.takeIf { it.isNotBlank() },
                mediaUrl = mediaUrl?.takeIf { it.isNotBlank() },
                startPlaying = false,
                positionMs = positionMs,
                durationMs = durationMs
            ).onSuccess {
                _toastMessage.tryEmit("Started $appName sync room!")
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
        }
    }

    fun startListenTogetherFromPartner(partner: CoupleMember) {
        val title = partner.nowPlayingTitle.orEmpty()
        if (title.isBlank()) {
            _toastMessage.tryEmit("Partner isn't sharing a song right now.")
            return
        }
        val appName = partner.nowPlayingApp.orEmpty().ifBlank { "Music" }
        startWatchPartyExternal(
            appName = appName,
            packageName = partner.nowPlayingPackage,
            title = title,
            artist = partner.nowPlayingArtist.orEmpty(),
            positionMs = partner.estimatedMusicPositionMs(),
            durationMs = partner.nowPlayingDurationMs ?: 0L
        )
    }

    fun setWatchPartyPlaybackState(playing: Boolean, positionMs: Long, durationMs: Long? = null) {
        val couple = currentCouple() ?: return
        val room = (watchParty.value as? UiState.Success)?.data ?: return
        val next = if (playing) WatchPartyPlaybackState.PLAYING else WatchPartyPlaybackState.PAUSED
        if (room.parsedPlaybackState == next && kotlin.math.abs(room.estimatedPositionMs() - positionMs) < 2500L) return
        viewModelScope.launch {
            repository.updateWatchPartyPlayback(
                coupleId = couple.id,
                playbackState = next,
                positionMs = positionMs,
                durationMs = durationMs,
                clearCountdown = true
            ).onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun toggleWatchPartyPlayback(positionMs: Long, durationMs: Long? = null) {
        val couple = currentCouple() ?: return
        val room = (watchParty.value as? UiState.Success)?.data ?: return
        val next = if (room.parsedPlaybackState == WatchPartyPlaybackState.PLAYING) {
            WatchPartyPlaybackState.PAUSED
        } else {
            WatchPartyPlaybackState.PLAYING
        }
        viewModelScope.launch {
            repository.updateWatchPartyPlayback(
                coupleId = couple.id,
                playbackState = next,
                positionMs = positionMs,
                durationMs = durationMs,
                clearCountdown = true
            ).onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun seekWatchParty(positionMs: Long, durationMs: Long? = null) {
        val couple = currentCouple() ?: return
        val room = (watchParty.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateWatchPartyPlayback(
                coupleId = couple.id,
                playbackState = room.parsedPlaybackState,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs
            ).onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun reportWatchPartyDuration(durationMs: Long, currentPositionMs: Long) {
        val couple = currentCouple() ?: return
        val room = (watchParty.value as? UiState.Success)?.data ?: return
        if (durationMs <= 0L || kotlin.math.abs(room.durationMs - durationMs) < 1500L) return
        viewModelScope.launch {
            repository.updateWatchPartyPlayback(
                coupleId = couple.id,
                playbackState = room.parsedPlaybackState,
                positionMs = currentPositionMs.coerceAtLeast(0L),
                durationMs = durationMs
            )
        }
    }

    fun triggerWatchPartyCountdown(positionMs: Long) {
        val couple = currentCouple() ?: return
        val targetStartAt = System.currentTimeMillis() + 3500L
        viewModelScope.launch {
            repository.updateWatchPartyPlayback(
                coupleId = couple.id,
                playbackState = WatchPartyPlaybackState.PLAYING,
                positionMs = positionMs.coerceAtLeast(0L),
                countdownAtMs = targetStartAt
            ).onSuccess {
                _toastMessage.tryEmit("3-2-1 Sync started for both of you!")
            }.onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun sendWatchPartyReaction(emoji: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.sendWatchPartyReaction(couple.id, emoji)
        }
    }

    fun sendWatchPartyChat(body: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.sendWatchPartyChat(couple, currentDisplayName(), body)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun endWatchParty() {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.endWatchParty(couple.id)
                .onSuccess { _toastMessage.tryEmit("Party ended.") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun invitePartnerToWatchParty(session: WatchPartySession) {
        val icon = if (session.parsedSourceType == WatchPartySourceType.AUDIO_URL ||
            session.appName.orEmpty().contains("Spotify", ignoreCase = true) ||
            session.appName.orEmpty().contains("Music", ignoreCase = true)
        ) "🎧" else "🍿"
        val note = "$icon Come join me in Watch & Listen Together! Now queued: \"${session.title}\"" +
            (session.appName?.let { " ($it)" } ?: "")
        sendMessage(
            type = MessageType.LOVE_NOTE,
            body = note,
            autoSaveToMemories = false
        ) {
            _toastMessage.tryEmit("Sent invite to Chat! 💌")
        }
    }

    fun sendDoodle(imageBase64: String, noteText: String, bgHex: String) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.saveSharedDoodle(couple, currentDisplayName(), imageBase64, noteText, bgHex)
                .onSuccess {
                    JustUsDoodleWidgetProvider.cacheAndRefresh(
                        appContext,
                        SharedDoodle(
                            id = "latest",
                            coupleId = couple.id,
                            authorUid = currentUserId,
                            authorName = currentDisplayName(),
                            memberUids = couple.memberUids,
                            imageBase64 = imageBase64,
                            noteText = noteText.takeIf { it.isNotBlank() },
                            bgHex = bgHex
                        )
                    )
                    _toastMessage.tryEmit("Sent to your partner's widget! 🎨")
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(friendlyFirestoreMessage(err))
                }
        }
    }

    // --- Real-Time Couple Mini-Games ---

    private fun currentGamesList(): List<CoupleGameSession> =
        (games.value as? UiState.Success)?.data.orEmpty()

    private fun partnerUidOf(couple: CoupleSpace): String =
        couple.memberUids.firstOrNull { it != currentUserId } ?: currentUserId

    fun playTicTacToeMove(cellIndex: Int) {
        val couple = currentCouple() ?: return
        if (cellIndex !in 0..8) return
        val existing = currentGamesList().firstOrNull { it.gameType == GameType.TIC_TAC_TOE.name }
        val board = (existing?.boardState ?: "_________").padEnd(9, '_').take(9).toCharArray()
        if (existing != null && existing.parsedStatus == GameStatus.FINISHED) return
        if (existing != null && existing.turnUid != null && existing.turnUid != currentUserId) return
        if (board[cellIndex] != '_') return

        val creatorUid = existing?.creatorUid?.takeIf { it.isNotBlank() } ?: currentUserId
        val amCreator = creatorUid == currentUserId
        board[cellIndex] = if (amCreator) 'X' else 'O'
        val newBoard = String(board)

        val winLines = listOf(
            intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
            intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
            intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
        )
        val hasWin = winLines.any { (a, b, c) ->
            board[a] != '_' && board[a] == board[b] && board[b] == board[c]
        }
        val isDraw = !hasWin && '_' !in newBoard
        val nextStatus = if (hasWin || isDraw) GameStatus.FINISHED else GameStatus.ACTIVE
        val winner = when {
            hasWin -> currentUserId
            isDraw -> "DRAW"
            else -> null
        }
        val nextTurn = if (hasWin || isDraw) currentUserId else partnerUidOf(couple)
        val creatorWins = (existing?.creatorWins ?: 0L) + if (hasWin && amCreator) 1L else 0L
        val partnerWins = (existing?.partnerWins ?: 0L) + if (hasWin && !amCreator) 1L else 0L
        val round = existing?.round ?: 1L

        val full = mutableMapOf<String, Any>(
            "creatorUid" to creatorUid,
            "gameType" to GameType.TIC_TAC_TOE.name,
            "status" to nextStatus.name,
            "boardState" to newBoard,
            "turnUid" to nextTurn,
            "promptIndex" to 0L,
            "round" to round,
            "creatorWins" to creatorWins,
            "partnerWins" to partnerWins,
            "lastMoveByUid" to currentUserId
        )
        if (winner != null) full["winnerUid"] = winner
        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus.name,
            "boardState" to newBoard,
            "turnUid" to nextTurn,
            "winnerUid" to (winner ?: FieldValue.delete()),
            "creatorWins" to creatorWins,
            "partnerWins" to partnerWins,
            "lastMoveByUid" to currentUserId
        )
        viewModelScope.launch {
            repository.saveGameState(couple, "tic_tac_toe", full, updates)
                .onFailure { _toastMessage.tryEmit(friendlyFirestoreMessage(it)) }
        }
    }

    fun resetTicTacToe() {
        val couple = currentCouple() ?: return
        val existing = currentGamesList().firstOrNull { it.gameType == GameType.TIC_TAC_TOE.name }
        val creatorUid = existing?.creatorUid?.takeIf { it.isNotBlank() } ?: currentUserId
        val nextRound = (existing?.round ?: 1L) + 1L
        val full = mapOf<String, Any>(
            "creatorUid" to creatorUid,
            "gameType" to GameType.TIC_TAC_TOE.name,
            "status" to GameStatus.ACTIVE.name,
            "boardState" to "_________",
            "turnUid" to currentUserId,
            "promptIndex" to 0L,
            "round" to nextRound,
            "creatorWins" to (existing?.creatorWins ?: 0L),
            "partnerWins" to (existing?.partnerWins ?: 0L),
            "lastMoveByUid" to currentUserId
        )
        val updates = mapOf<String, Any>(
            "status" to GameStatus.ACTIVE.name,
            "boardState" to "_________",
            "turnUid" to currentUserId,
            "winnerUid" to FieldValue.delete(),
            "round" to nextRound,
            "lastMoveByUid" to currentUserId
        )
        viewModelScope.launch {
            repository.saveGameState(couple, "tic_tac_toe", full, updates)
                .onFailure { _toastMessage.tryEmit(friendlyFirestoreMessage(it)) }
        }
    }

    fun submitGamePick(gameType: GameType, docId: String, option: String) {
        val couple = currentCouple() ?: return
        val cleanOpt = option.trim().take(200)
        if (cleanOpt.isEmpty()) return
        val existing = currentGamesList().firstOrNull { it.gameType == gameType.name }
        val creatorUid = existing?.creatorUid?.takeIf { it.isNotBlank() } ?: currentUserId
        val amCreator = creatorUid == currentUserId
        val pickField = if (amCreator) "pickCreator" else "pickPartner"
        val promptIndex = existing?.promptIndex ?: 0L
        val round = existing?.round ?: 1L
        val full = mapOf<String, Any>(
            "creatorUid" to creatorUid,
            "gameType" to gameType.name,
            "status" to GameStatus.ACTIVE.name,
            "promptIndex" to promptIndex,
            pickField to cleanOpt,
            "round" to round,
            "creatorWins" to (existing?.creatorWins ?: 0L),
            "partnerWins" to (existing?.partnerWins ?: 0L),
            "lastMoveByUid" to currentUserId
        )
        val updates = mapOf<String, Any>(
            pickField to cleanOpt,
            "lastMoveByUid" to currentUserId
        )
        viewModelScope.launch {
            repository.saveGameState(couple, docId, full, updates)
                .onFailure { _toastMessage.tryEmit(friendlyFirestoreMessage(it)) }
        }
    }

    fun advanceGameRound(gameType: GameType, docId: String, poolSize: Int) {
        val couple = currentCouple() ?: return
        val existing = currentGamesList().firstOrNull { it.gameType == gameType.name }
        val creatorUid = existing?.creatorUid?.takeIf { it.isNotBlank() } ?: currentUserId
        val nextIndex = (((existing?.promptIndex ?: 0L) + 1L) % poolSize.coerceAtLeast(1)).coerceAtLeast(0L)
        val nextRound = (existing?.round ?: 1L) + 1L
        val full = mapOf<String, Any>(
            "creatorUid" to creatorUid,
            "gameType" to gameType.name,
            "status" to GameStatus.ACTIVE.name,
            "promptIndex" to nextIndex,
            "round" to nextRound,
            "creatorWins" to (existing?.creatorWins ?: 0L),
            "partnerWins" to (existing?.partnerWins ?: 0L),
            "lastMoveByUid" to currentUserId
        )
        val updates = mapOf<String, Any>(
            "promptIndex" to nextIndex,
            "round" to nextRound,
            "pickCreator" to FieldValue.delete(),
            "pickPartner" to FieldValue.delete(),
            "lastMoveByUid" to currentUserId
        )
        viewModelScope.launch {
            repository.saveGameState(couple, docId, full, updates)
                .onFailure { _toastMessage.tryEmit(friendlyFirestoreMessage(it)) }
        }
    }

    fun addMemory(
        title: String,
        caption: String,
        type: MemoryType,
        dateMillis: Long,
        mediaBase64: String? = null,
        thumbnailBase64: String? = null,
        mediaMimeType: String? = null,
        durationSec: Long? = null,
        source: MemorySource = MemorySource.MANUAL,
        onSaved: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.addMemory(
                couple = couple,
                authorName = currentDisplayName(),
                title = title,
                caption = caption,
                type = type,
                dateMillis = dateMillis,
                mediaBase64 = mediaBase64,
                thumbnailBase64 = thumbnailBase64,
                mediaMimeType = mediaMimeType,
                durationSec = durationSec,
                source = source
            ).onSuccess {
                _toastMessage.tryEmit("Memory saved to Our Moments")
                onSaved()
            }.onFailure { err ->
                _toastMessage.tryEmit(friendlyFirestoreMessage(err))
            }
            _isBusy.value = false
        }
    }

    suspend fun loadMemoryMediaBase64(memory: MemoryItem): Result<String> {
        val couple = currentCouple() ?: return Result.failure(IllegalStateException("No couple space connected."))
        return repository.loadMemoryMediaBase64(couple.id, memory)
    }

    fun generateAiGamePack(vibe: String, partnerName: String) {
        viewModelScope.launch {
            _aiGamePackState.value = UiState.Loading
            JustUsAiService.generateCouplePack(vibe, partnerName)
                .onSuccess { pack ->
                    _aiGamePackState.value = UiState.Success(pack)
                }
                .onFailure { err ->
                    _aiGamePackState.value = UiState.Error(
                        err.localizedMessage ?: "Could not generate AI game pack."
                    )
                }
        }
    }

    fun writeMemoryCaptionWithAi(
        titleHint: String,
        vibe: String,
        mediaTypeLabel: String,
        photoBitmap: Bitmap?,
        onResult: (Result<AiMemoryCaption>) -> Unit
    ) {
        viewModelScope.launch {
            val result = JustUsAiService.writeMemoryCaption(titleHint, vibe, mediaTypeLabel, photoBitmap)
            onResult(result)
        }
    }

    fun toggleMemoryFavorite(memory: MemoryItem) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.toggleMemoryFavorite(couple.id, memory.id, !memory.favorite)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun loadOlderMemories() {
        val couple = currentCouple() ?: return
        if (_isLoadingOlderMemories.value || !_hasMoreMemories.value) return
        val currentList = (memories.value as? UiState.Success)?.data.orEmpty()
        val oldestDateMillis = currentList.minOfOrNull { it.dateMillis } ?: return
        viewModelScope.launch {
            _isLoadingOlderMemories.value = true
            repository.loadOlderMemories(couple.id, currentUserId, oldestDateMillis)
                .onSuccess { (olderPage, hasMore) ->
                    _olderMemories.value = (_olderMemories.value + olderPage).distinctBy { it.id }
                    _hasMoreMemories.value = hasMore
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isLoadingOlderMemories.value = false
        }
    }

    fun deleteMemory(memoryId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteMemory(couple.id, memoryId)
                .onSuccess {
                    _olderMemories.value = _olderMemories.value.filterNot { it.id == memoryId }
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun addSpecialDate(
        title: String,
        note: String,
        type: DateType,
        targetDateMillis: Long,
        recurringYearly: Boolean,
        onSaved: () -> Unit = {}
    ) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.addSpecialDate(couple, title, note, type, targetDateMillis, recurringYearly)
                .onSuccess {
                    _toastMessage.tryEmit("Countdown added")
                    onSaved()
                }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
            _isBusy.value = false
        }
    }

    fun deleteSpecialDate(dateId: String) {
        val couple = currentCouple() ?: return
        viewModelScope.launch {
            repository.deleteSpecialDate(couple.id, dateId)
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    fun sendLoveTouch(emoji: String, label: String) {
        val couple = currentCouple() ?: run {
            _toastMessage.tryEmit("Create or join your private space on the Us tab first.")
            return
        }
        viewModelScope.launch {
            repository.sendLoveTouch(couple, currentDisplayName(), emoji, label)
                .onSuccess { _toastMessage.tryEmit("Sent $emoji $label") }
                .onFailure { err -> _toastMessage.tryEmit(friendlyFirestoreMessage(err)) }
        }
    }

    // --- Call Actions ---

    fun startCall(callType: CallType) = callCoordinator.startOutgoingCall(callType)
    fun acceptCall(call: CallSession, withVideo: Boolean) {
        handledCallIds.add(call.id)
        callCoordinator.acceptIncomingCall(call, withVideo)
    }
    fun acceptCallById(callId: String) {
        handledCallIds.add(callId)
        callCoordinator.acceptIncomingCallById(callId)
    }
    fun declineCall(call: CallSession) {
        handledCallIds.add(call.id)
        callCoordinator.declineIncomingCall(call)
    }
    fun hangUpCall() = callCoordinator.hangUp()
    fun toggleMicMute() = callCoordinator.toggleMicMute()
    fun toggleSpeakerphone() = callCoordinator.toggleSpeakerphone()
    fun toggleCamera() = callCoordinator.toggleCamera()
    fun switchCamera() = callCoordinator.switchCamera()
    fun startScreenShare(projectionData: Intent) = callCoordinator.startScreenShare(projectionData)
    fun stopScreenShare() = callCoordinator.stopScreenShare()
    fun setCallMinimized(minimized: Boolean) = callCoordinator.setMinimized(minimized)
    fun captureCallSnapshot() = callCoordinator.captureAiCallMoment(manual = true)
    fun toggleRecordingConsent() = callCoordinator.toggleRecordingConsent()
    fun sendCallReaction(emoji: String) = callCoordinator.sendLiveReaction(emoji)

    fun showToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    suspend fun clearSharingBeforeSignOut() {
        JustUsBackgroundSyncService.stop(appContext)
        JustUsNotificationManager.cancelIncomingCallNotification(appContext)
        JustUsNotificationManager.cancelChatNotification(appContext)
        NotificationDedupStore.clearOnSignOut(appContext)
        callCoordinator.teardownForSignOut()
        repository.clearAllSharingOnSignOut(currentCouple()?.id)
    }

    override fun onCleared() {
        callCoordinator.dispose()
        super.onCleared()
    }
}

